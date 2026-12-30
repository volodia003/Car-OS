package app.ray.player;
import app.ray.player.bridge.MacBridge;

import app.ray.player.bridge.GocBridge;
import app.ray.player.bridge.RadioBridge;
import app.ray.player.data.UsbPlayer;
import app.ray.player.bridge.KernelBridge;
import app.ray.player.bridge.SwcBridge;

import android.app.Service;
import app.ray.player.core.PlaybackClock;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import app.ray.player.data.PrefsStore;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Lightweight background service keeping BT state, SWC remapping, and call monitoring alive
 * even when Yandex Navigator, Radio, or Chrome is in the foreground.
 */
public final class RayCoreService extends Service implements GocBridge.Listener, SwcBridge.Listener {
    public static final String ACTION_WAKE_UP = "com.nwd.ACTION_OS_WAKE_UP";
    public static final String ACTION_MUTE_CHANGE = "com.nwd.ACTION_MUTE_STATE_CHANGE";

    public interface UiListener extends GocBridge.Listener, SwcBridge.Listener {
        void onMuteChanged(boolean muted);
    }

    public final class LocalBinder extends Binder {
        public RayCoreService getService() {
            return RayCoreService.this;
        }
    }

    private final LocalBinder binder = new LocalBinder();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private PrefsStore prefs;
    private GocBridge goc;
    private KernelBridge kernel;
    private SwcBridge swc;
    private UiListener ui;
    private final PlaybackClock clock = new PlaybackClock();
    public PlaybackClock clock() { return clock; }
    private RadioBridge radio;
    private UsbPlayer usb;
    private volatile boolean closed;

    public RadioBridge radio() { return radio; }
    public UsbPlayer usb() { return usb; }

    public void detach(UiListener owner) {
        if (ui != owner) return;
        ui = null;
        goc.setPhoneListener(null);
        radio.setListener(null);
        usb.setListener(null);
    }

    public void refreshHardware() {
        goc.bind();
        kernel.bind();
        if (goc.isConnected()) goc.inquiryAll();
    }

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (closed) return;
            if (!goc.isConnected()) goc.bind();
            else {
                goc.pollConnectionState();
                if (a2dpConnected && title.isEmpty()) goc.inquiryMusicInfo();
            }
            handler.postDelayed(this, ui == null ? 6000 : 2000);
        }
    };

    private final MacBridge mac = new MacBridge();

    private void updateMac(org.json.JSONObject state) {
        if (state == null) {
            onServiceState(false);
            return;
        }
        if (!serviceConnected) onServiceState(true);
        if (ui != null) ui.onMuteChanged(MacBridge.muted);
        String track = state.optString("title");
        String performer = state.optString("artist");
        boolean playing = state.optBoolean("playing");
        if (track.isEmpty() && !title.isEmpty()) onA2dpState(false);
        if (!a2dpConnected && state.optBoolean("available")) onA2dpState(true);
        if (a2dpConnected && !state.optBoolean("available")) onA2dpState(false);
        if (!track.isEmpty() && (!track.equals(title) || !performer.equals(artist))) {
            onMusicInfo(track, performer);
        }
        if (playing != isPlaying) onPlaybackState(playing);
        if (callState == 0) clock.synchronize(state.optLong("position"));
    }

    private boolean bluetoothSelected() {
        return callState == 0 && prefs.getLastSourceTab() == MediaSourceController.BT;
    }
    private boolean sysRxRegistered;
    private boolean autoPlayPending = true, handlerHasAutoPlay;

    private final Runnable autoPlayTask = new Runnable() {
        @Override
        public void run() {
            handlerHasAutoPlay = false;
            if (!bluetoothSelected() || !autoPlayPending || !isAutoPlayEnabled()) return;
            autoPlayPending = false;
            switchToBtNow();
            goc.playIfPaused();
        }
    };

    // Last known state cached so Activity renders instantly on open
    public boolean serviceConnected;
    public boolean a2dpConnected;
    public boolean isPlaying;
    public boolean isMuted;
    public String title = "";
    public String artist = "";
    public int callState;
    long onlineSince;
    public String callNumber = "";

    private final BroadcastReceiver sysReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            String a = intent.getAction();
            if (ACTION_WAKE_UP.equals(a) || Intent.ACTION_SCREEN_ON.equals(a)) {
                autoPlayPending = true;
                goc.bind();
                kernel.bind();
                switchToBtNow();
                goc.inquiryAll();
                bringRayToFront();
                // Re-assert BT source & foreground multiple times to beat NWD's delayed Radio restore
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        switchToBtNow();
                        bringRayToFront();
                    }
                }, 1000);
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        switchToBtNow();
                        bringRayToFront();
                    }
                }, 2500);
            } else if (ACTION_MUTE_CHANGE.equals(a)) {
                byte mb = intent.getByteExtra("extra_mute_state", (byte) -1);
                boolean m;
                if (mb != (byte) -1) {
                    m = mb != 0;
                } else {
                    m = intent.getIntExtra("extra_mute_state", 0) != 0;
                }
                isMuted = m;
                if (ui != null) ui.onMuteChanged(m);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new PrefsStore(this);
        goc = new GocBridge(this, this);
        mac.start(this::updateMac);
        kernel = new KernelBridge(this);
        swc = new SwcBridge(this, this);
        radio = new RadioBridge(this);
        usb = new UsbPlayer(null);
        handler.postDelayed(poll, 2000);
        goc.bind();
        kernel.bind();
        swc.start();

        IntentFilter f = new IntentFilter();
        f.addAction(ACTION_WAKE_UP);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(ACTION_MUTE_CHANGE);
        registerReceiver(sysReceiver, f);
        sysRxRegistered = true;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getBooleanExtra("from_boot", false)) {
            autoPlayPending = true;
            scheduleBtSourceAssert(true);
            goc.inquiryAll();
        }
        return START_STICKY;
    }

    private void scheduleBtSourceAssert(final boolean bringFront) {
        int[] delays = new int[]{800, 2800};
        for (int i = 0; i < delays.length; i++) {
            final boolean doFront = bringFront && i == 0;
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!isPlaying) switchToBtNow();
                    if (doFront && callState == 0) bringRayToFront();
                }
            }, delays[i]);
        }
    }

    private void switchToBtNow() {
        if (!bluetoothSelected()) return;
        kernel.requestBtMusicSource();
        goc.claimBtAudioSource();
    }

    private void bringRayToFront() {
        if (callState != 0) return;
        try {
            Intent i = new Intent(this, MainLayout.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            i.putExtra("from_wake", true);
            startActivity(i);
        } catch (Throwable ignored) {}
    }

    public boolean isAutoPlayEnabled() {
        return prefs == null || prefs.isAutoPlayEnabled();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    public void setUiListener(UiListener listener) {
        this.ui = listener;
        if (listener != null) {
            listener.onServiceState(serviceConnected);
            listener.onA2dpState(a2dpConnected);
            listener.onPlaybackState(isPlaying);

            if (title.length() > 0 || artist.length() > 0) {
                listener.onMusicInfo(title, artist);
            }
            listener.onCallState(callState, callNumber);
        }
    }

    public GocBridge goc() { return goc; }
    public KernelBridge kernel() { return kernel; }
    public SwcBridge swc() { return swc; }

    @Override
    public void onDestroy() {
        if (sysRxRegistered) {
            try { unregisterReceiver(sysReceiver); } catch (IllegalArgumentException ignored) {}
            sysRxRegistered = false;
        }
        closed = true;
        mac.close();
        detach(ui);
        usb.close();
        radio.unbind();
        handler.removeCallbacksAndMessages(null);
        swc.stop();
        kernel.unbind();
        goc.unbind();
        super.onDestroy();
    }

    @Override
    public void onServiceState(boolean connected) {
        if (closed) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post(() -> onServiceState(connected));
            return;
        }
        if (!connected && a2dpConnected) onA2dpState(false);
        serviceConnected = connected;
        if (ui != null) ui.onServiceState(connected);
    }

    @Override
    public void onA2dpState(boolean connected) {
        if (closed) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post(() -> onA2dpState(connected));
            return;
        }
        boolean wasDisconnected = !a2dpConnected;
        if (!connected) clock.clear();
        if (a2dpConnected && !connected) {
            title = "";
            artist = "";
            isPlaying = false;
            autoPlayPending = callState == 0; // Re-arm auto-play for the next phone connection!
            handler.removeCallbacks(autoPlayTask);
            handlerHasAutoPlay = false;
        }
        a2dpConnected = connected;
        if (connected && callState == 0 && !MacBridge.active() && (wasDisconnected || autoPlayPending) && isAutoPlayEnabled()) {
            if (!handlerHasAutoPlay) {
                handlerHasAutoPlay = true;
                handler.postDelayed(autoPlayTask, 1200);
            }
        }
        if (ui != null) ui.onA2dpState(connected);
    }

    @Override
    public void onDeviceName(String name) {}

    @Override
    public void onMusicInfo(String t, String a) {
        if (closed) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post(() -> onMusicInfo(t, a));
            return;
        }
        String nt = t == null ? "" : t.trim();
        String na = a == null ? "" : a.trim();
        int separator = nt.indexOf('•');
        if (separator > 0 && separator < nt.length() - 1 &&
                na.toLowerCase(java.util.Locale.ROOT).startsWith("играет тут")) {
            na = nt.substring(separator + 1).trim();
            nt = nt.substring(0, separator).trim();
        }
        if (nt.length() > 0) {
            if (na.isEmpty() && nt.equals(title)) na = artist;
            clock.track(na, nt);
            title = nt;
            artist = na;
            a2dpConnected = true;
        }
        if (ui != null) ui.onMusicInfo(nt, na);
    }

    @Override
    public void onPlaybackState(boolean playing) {
        if (closed) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post(() -> onPlaybackState(playing));
            return;
        }
        clock.playing(playing && callState == 0);
        isPlaying = playing;
        if (playing) a2dpConnected = true;
        if (ui != null) ui.onPlaybackState(playing);
    }

    @Override
    public void onCallState(int state, String number) {
        if (closed) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post(() -> onCallState(state, number));
            return;
        }
        final int previous = callState;
        if (previous != state) android.util.Log.i("RayCall", "state " + previous + " -> " + state);
        callState = state;
        if (state == 2 && previous != 2) onlineSince = android.os.SystemClock.elapsedRealtime();
        if (previous == 0 && state != 0) {
            handler.removeCallbacks(autoPlayTask);
            handlerHasAutoPlay = autoPlayPending = false;
            usb.interruptForCall();
        } else if (previous != 0 && state == 0) {
            usb.finishCall(prefs.getLastSourceTab() == MediaSourceController.USB);
            // HFP controls routing. Never force Play on a phone that may be paused.
            if (bluetoothSelected() && a2dpConnected && !MacBridge.active()) goc.inquiryAll();
        }
        clock.playing(isPlaying && state == 0);
        callNumber = number == null ? "" : number;
        if (ui != null) ui.onCallState(state, callNumber);
    }

    @Override
    public void onKeyObserved(String keyId, String detail) {
        if (ui != null) {
            ui.onKeyObserved(keyId, detail);
        }
}

    @Override
    public void onActionTriggered(int actionId) {

        if (ui != null) {
            ui.onActionTriggered(actionId);
        } else {
            if (actionId == SwcBridge.ACT_PLAY_PAUSE || actionId == SwcBridge.ACT_NEXT ||
                    actionId == SwcBridge.ACT_PREV) {
                int dir = actionId == SwcBridge.ACT_PLAY_PAUSE ? 0 : actionId == SwcBridge.ACT_NEXT ? 1 : -1;
                if (callState != 0 || MediaSourceController.transport(prefs.getLastSourceTab(), usb, radio, dir)) return;
            }
            switch (actionId) {
                case SwcBridge.ACT_PLAY_PAUSE: if (bluetoothSelected()) goc.playPause(); break;
                case SwcBridge.ACT_NEXT: if (bluetoothSelected()) goc.next(); break;
                case SwcBridge.ACT_PREV: if (bluetoothSelected()) goc.prev(); break;
                case SwcBridge.ACT_MUTE:
                    isMuted = !isMuted;
                    goc.setMuted(isMuted);
                    break;
                case SwcBridge.ACT_VOL_UP: kernel.sendVolumeStep(true); break;
                case SwcBridge.ACT_VOL_DOWN: kernel.sendVolumeStep(false); break;
                case SwcBridge.ACT_ANSWER: goc.answerCall(); break;
                case SwcBridge.ACT_HANGUP: goc.hangUp(); break;
            }
        }
    }
}
