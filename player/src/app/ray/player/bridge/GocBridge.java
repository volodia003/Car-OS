package app.ray.player.bridge;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Real Bluetooth & Speaker Volume bridge to com.bt.bc03.BTService (com.bt.BTFeature AIDL)
 * + com.bt.ACTION_* broadcasts (verified directly against /system/app/com.nwd.bt.music.apk).
 */
public final class GocBridge {
    private static final String SVC_DESC = "com.bt.BTFeature";
    private static final String BT_PKG = "com.bt.bc03";
    private static final String BT_CLS = "com.bt.bc03.BTService";

    // Verified com.bt.BTFeature$Stub$Proxy transaction codes
    private static final int TX_DISCONNECT_DEVICE = 5;
    private static final int TX_START_SEARCH = 7;
    private static final int TX_STOP_SEARCH = 8;
    private static final int TX_SET_LOCAL_NAME = 9;
    private static final int TX_GET_LOCAL_NAME = 10;
    private static final int TX_SET_PIN_CODE = 11;
    private static final int TX_GET_PIN_CODE = 12;
    private static final int TX_DIAL = 13;
    private static final int TX_ANSWER_CALL = 14;
    private static final int TX_CANCEL_CALL = 15;
    private static final int TX_PLAY_CONTROL = 23;
    private static final int TX_IS_BT_MUSIC_PLAYING = 24;
    private static final int TX_GET_CONTACT_CB = 25;
    private static final int TX_CHANGE_SOUND_CHANNEL = 28;
    private static final int TX_GET_PAIR_RECORDS = 31;
    private static final int TX_DELETE_PAIR_RECORD = 32;
    private static final int TX_REGIST_PIM_CB = 33;
    private static final int TX_UNREGIST_PIM_CB = 34;
    private static final int TX_IS_CONNECT_A2DP = 36;
    private static final int TX_IS_CONNECT_AVRCP = 37;
    private static final int TX_SET_BT_MUSIC_MUTE = 39;
    private static final int TX_GET_CALL_STATE = 52;
    private static final int TX_CONNECT_A2DP = 53;
    private static final int TX_SET_SPEAKER_VOLUME = 55;
    private static final int TX_GET_MAX_SPEAKER_VOLUME = 56;
    private static final int TX_GET_SPEAKER_VOLUME = 57;
    private static final int TX_SET_MUTE = 58;
    private static final int TX_IS_BT_MUSIC_MUTE = 59;
    private static final int TX_QUERY_ID3 = 60;
    private static final int TX_LOAD_CONTACTS = 62;
    private static final String PIM_CB_DESC = "com.bt.BTPIMCallback";

    // Verified com.bt.BTConstant$MusicCommand
    private static final int CMD_PLAY = 0;
    private static final int CMD_PAUSE = 1;
    private static final int CMD_NEXT = 2;
    private static final int CMD_PREVIOUS = 3;

    // Real broadcasts emitted by com.bt.bc03.BTService
    private static final String ACT_A2DP_EST = "com.bt.ACTION_A2DP_ESTABLISHED";
    private static final String ACT_A2DP_REL = "com.bt.ACTION_A2DP_RELEASE";
    private static final String ACT_AVRCP_EST = "com.bt.ACTION_AVRCP_ESTABLISHED";
    private static final String ACT_AVRCP_REL = "com.bt.ACTION_AVRCP_RELEASE";
    private static final String ACT_HFP_EST = "com.bt.ACTION_BT_HFP_ESTABLISHED";
    private static final String ACT_HFP_REL = "com.bt.ACTION_BT_HFP_RELEASE";
    private static final String ACT_CONN_CHANGE = "com.bt.ACTION_BT_CONNECTION_CHANGE";
    private static final String ACT_ID3 = "com.bt.ACTION_AVRCP_MUSIC_ID3";
    private static final String ACT_PLAY = "com.bt.ACTION_BT_MUSIC_PLAY";
    private static final String ACT_PAUSE = "com.bt.ACTION_BT_MUSIC_PAUSE";
    private static final String ACT_INCOMING = "com.bt.ACTION_BT_INCOMING_CALL";
    private static final String ACT_INCOMING_NUM = "com.bt.ACTION_BT_INCOMING_NUMBER";
    private static final String ACT_INCOMING_NAME = "com.bt.ACTION_BT_INCOMING_NAME";
    private static final String ACT_CALL_ONLINE = "com.bt.ACTION_BT_BEGIN_CALL_ONLINE";
    private static final String ACT_CALL_END = "com.bt.ACTION_BT_END_CALL";
    private static final String ACT_OUTGOING = "com.bt.ACTION_BT_OUTGOING_CALL";
    private static final String ACT_OUTGOING_NUM = "com.bt.ACTION_BT_OUTGOING_NUMBER";
    private static final String ACT_OUTGOING_NAME = "com.bt.ACTION_BT_OUTGOING_NAME";
    private static final String ACT_SOUND_CH = "com.bt.ACTION_SOUND_CHANNEL_CHANGE";
    private static final String ACT_PAIR_RECORD = "com.bt.ACTION_GET_PAIR_DEVICE_RECORD";
    private static final String ACT_DEV_FOUND = "com.bt.ACTION_BT_DEVICE_FOUND";
    private static final String ACT_DISCOVER_END = "com.bt.ACTION_BT_DISCOVER_FINISH";
    private static final String ACT_PIM_FINISH = "com.bt.ACTION_BT_PIM_SYNC_FINISH";

    public interface PhoneListener {
        void onSoundChannelChanged(int channel);
        void onDeviceRecord(String name, String address, boolean paired, int pairIndex);
        void onDiscoveryFinished();
        void onContact(String name, String number);
        void onContactsSyncFinished();
    }

    public interface Listener {
        void onServiceState(boolean connected);
        void onA2dpState(boolean connected);
        void onDeviceName(String name);
        void onMusicInfo(String title, String artist);
        void onPlaybackState(boolean playing);
        void onCallState(int state, String number);
    }

    private final Context context;
    private final Listener listener;
    private PhoneListener phoneListener;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private IBinder remote;
    private boolean bound;
    private boolean rxRegistered;
    private boolean playingCache;
    private final CallSession call = new CallSession();

    private void endCallSession() {
        boolean active = call.state() != 0;
        call.end();
        if (active) listener.onCallState(0, "");
    }
    private boolean pimRegistered;

    private final Binder pimCallback = new Binder() {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == 1) { // onGetContact(String name, String number)
                data.enforceInterface(PIM_CB_DESC);
                String name = data.readString();
                String num = data.readString();
                PhoneListener pl = phoneListener;
                if (pl != null) pl.onContact(name == null ? "" : name, num == null ? "" : num);
                if (reply != null) reply.writeNoException();
                return true;
            } else if (code == 2 || code == 3) { // onGetCallLog / onGetSMS
                data.enforceInterface(PIM_CB_DESC);
                if (reply != null) reply.writeNoException();
                return true;
            } else if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(PIM_CB_DESC);
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            String a = intent.getAction();
            if (a == null) return;
            if (ACT_ID3.equals(a)) {
                String title = intent.getStringExtra("extra_avrcp_id3_title");
                String artist = intent.getStringExtra("extra_avrcp_id3_artist");
                listener.onMusicInfo(title, artist);
            } else if (ACT_PLAY.equals(a)) {
                playingCache = true;
                listener.onPlaybackState(true);
            } else if (ACT_PAUSE.equals(a)) {
                playingCache = false;
                listener.onPlaybackState(false);
            } else if (ACT_A2DP_EST.equals(a) || ACT_AVRCP_EST.equals(a)) {
                listener.onA2dpState(true);
                inquiryAll();
            } else if (ACT_A2DP_REL.equals(a) || ACT_AVRCP_REL.equals(a)) {
                playingCache = false;
                listener.onA2dpState(false);
                listener.onPlaybackState(false);
            } else if (ACT_HFP_REL.equals(a)) {
                endCallSession();
                pollConnectionState();
            } else if (ACT_CONN_CHANGE.equals(a) || ACT_HFP_EST.equals(a)) {
                pollConnectionState();
            } else if (ACT_CALL_END.equals(a)) {
                endCallSession();
            } else if (ACT_CALL_ONLINE.equals(a) || ACT_INCOMING.equals(a) || ACT_OUTGOING.equals(a)
                    || ACT_INCOMING_NUM.equals(a) || ACT_OUTGOING_NUM.equals(a)
                    || ACT_INCOMING_NAME.equals(a) || ACT_OUTGOING_NAME.equals(a)) {
                long now = android.os.SystemClock.elapsedRealtime();
                boolean outgoing = ACT_OUTGOING.equals(a) || ACT_OUTGOING_NUM.equals(a) || ACT_OUTGOING_NAME.equals(a);
                int type = outgoing ? CallSession.OUTGOING : CallSession.RINGING;
                if (ACT_CALL_ONLINE.equals(a)) call.online(now);
                else if (ACT_INCOMING.equals(a) || ACT_OUTGOING.equals(a)) call.begin(type,now);
                if (!ACT_CALL_ONLINE.equals(a))
                    call.identity(type,intent.getStringExtra("extra_phone_name"),
                        intent.getStringExtra("extra_phone_number"),now);
                if (call.state() != 0) listener.onCallState(call.state(),call.label());
            } else if (ACT_SOUND_CH.equals(a)) {
                int ch = intent.getIntExtra("extra_sound_channel", 0);
                PhoneListener pl = phoneListener;
                if (pl != null) pl.onSoundChannelChanged(ch);
            } else if (ACT_PAIR_RECORD.equals(a) || ACT_DEV_FOUND.equals(a)) {
                try {
                    intent.setExtrasClassLoader(com.bt.BTDevice.class.getClassLoader());
                    String nm = null;
                    String ad = null;
                    boolean paired = ACT_PAIR_RECORD.equals(a);
                    int idx = -1;
                    if (ACT_PAIR_RECORD.equals(a)) {
                        android.os.Parcelable p = intent.getParcelableExtra("extra_pair_device");
                        if (p instanceof com.bt.BTDevice) {
                            com.bt.BTDevice dev = (com.bt.BTDevice) p;
                            nm = dev.mName;
                            ad = dev.mAddress;
                            paired = dev.isPair || paired;
                            idx = dev.mPairRecordIndex;
                        }
                    }
                    if (ad == null || ad.length() == 0) {
                        ad = intent.getStringExtra("extra_bt_device_address");
                        nm = intent.getStringExtra("extra_bt_device_name");
                        paired = paired || intent.getBooleanExtra("extra_bt_device_paired", false);
                    }
                    PhoneListener pl = phoneListener;
                    if (pl != null && ad != null && ad.length() > 0) {
                        pl.onDeviceRecord((nm == null || nm.length() == 0) ? ad : nm, ad, paired, idx);
                    }
                } catch (Throwable ignored) {}
            } else if (ACT_DISCOVER_END.equals(a)) {
                PhoneListener pl = phoneListener;
                if (pl != null) pl.onDiscoveryFinished();
            } else if (ACT_PIM_FINISH.equals(a)) {
                PhoneListener pl = phoneListener;
                if (pl != null) pl.onContactsSyncFinished();
            }
        }
    };

    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            remote = service;
            if (phoneListener != null) registerPimCallback();
            listener.onServiceState(true);
            inquiryAll();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            remote = null;
            pimRegistered = false;
            endCallSession();
            listener.onServiceState(false);
        }
    };

    public GocBridge(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    public void setPhoneListener(PhoneListener pl) {
        this.phoneListener = pl;
        if (remote != null && pl != null && !pimRegistered) {
            registerPimCallback();
        }
    }

    public boolean bind() {
        if (!rxRegistered) {
            IntentFilter f = new IntentFilter();
            f.addAction(ACT_A2DP_EST);
            f.addAction(ACT_A2DP_REL);
            f.addAction(ACT_AVRCP_EST);
            f.addAction(ACT_AVRCP_REL);
            f.addAction(ACT_HFP_EST);
            f.addAction(ACT_HFP_REL);
            f.addAction(ACT_CONN_CHANGE);
            f.addAction(ACT_ID3);
            f.addAction(ACT_PLAY);
            f.addAction(ACT_PAUSE);
            f.addAction(ACT_INCOMING);
            f.addAction(ACT_INCOMING_NUM);
            f.addAction(ACT_INCOMING_NAME);
            f.addAction(ACT_CALL_ONLINE);
            f.addAction(ACT_CALL_END);
            f.addAction(ACT_OUTGOING);
            f.addAction(ACT_OUTGOING_NUM);
            f.addAction(ACT_OUTGOING_NAME);
            f.addAction(ACT_SOUND_CH);
            f.addAction(ACT_PAIR_RECORD);
            f.addAction(ACT_DEV_FOUND);
            f.addAction(ACT_DISCOVER_END);
            f.addAction(ACT_PIM_FINISH);
            context.registerReceiver(receiver, f);
            rxRegistered = true;
        }
        if (bound) return true;
        Intent intent = new Intent();
        intent.setClassName(BT_PKG, BT_CLS);
        try {
            bound = context.bindService(intent, conn, Context.BIND_AUTO_CREATE);
            return bound;
        } catch (SecurityException e) {
            listener.onServiceState(false);
            return false;
        }
    }

    public void unbind() {
        if (rxRegistered) {
            try { context.unregisterReceiver(receiver); } catch (IllegalArgumentException ignored) {}
            rxRegistered = false;
        }
        remote = null;
        if (bound) {
            try { context.unbindService(conn); } catch (IllegalArgumentException ignored) {}
            bound = false;
        }
    }

    public boolean isConnected() {
        return remote != null;
    }

    public void inquiryAll() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                pollConnectionStateSync();
                callVoid(TX_QUERY_ID3);
            }
        });
    }

    public void pollConnectionState() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                pollConnectionStateSync();
            }
        });
    }

    private void pollConnectionStateSync() {
        if (remote == null) return;
        boolean a2dp = callBool(TX_IS_CONNECT_A2DP) || callBool(TX_IS_CONNECT_AVRCP);
        listener.onA2dpState(a2dp);
        if (!a2dp) {
            playingCache = false;
            listener.onPlaybackState(false);
            return;
        }
        boolean playing = callBool(TX_IS_BT_MUSIC_PLAYING);
        playingCache = playing;
        listener.onPlaybackState(playing);
    }

    public void inquiryMusicInfo() {
        callVoid(TX_QUERY_ID3);
    }

    public void inquiryDeviceName() {
        // Handled via BT status
    }

    /** Lightweight BT A2DP unmute (AT#VB) without touching NWD SourceMgr or stopping other players. */
    public void unmuteBtMusic() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (call.state() != 0) return;
                try {
                    callBoolArgVoid(TX_SET_BT_MUSIC_MUTE, false);
                } catch (Throwable ignored) {}
            }
        });
    }

    public void claimBtAudioSource() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (call.state() != 0) return;
                try {
                    // Tell NWD audio sources (Radio/USB/Video) to release the MCU audio mux
                    for (String stopAction : new String[]{
                        "com.nwd.radio.stop",
                        "com.nwd.music.stop",
                        "com.nwd.video.stop",
                        "com.nwd.ipod.stop"
                    }) {
                        context.sendBroadcast(new Intent(stopAction));
                    }
                    // Also unmute BT music path if it was muted by source switch
                    callBoolArgVoid(TX_SET_BT_MUSIC_MUTE, false);
                } catch (Throwable ignored) {}
            }
        });
    }

    /**
     * Sends Play or Pause command WITHOUT faking/pre-updating UI state.
     * The real phone response arrives via ACTION_BT_MUSIC_PLAY / ACTION_BT_MUSIC_PAUSE.
     * Returns the target playing state requested.
     */
    public boolean playPauseAwaitResponse() {
        if (call.state() != 0) return playingCache;
        if (MacBridge.send("toggle")) return !playingCache;
        final boolean targetPlay = !playingCache;
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (call.state() != 0) return;
                if (targetPlay) {
                    for (String stopAction : new String[]{"com.nwd.radio.stop", "com.nwd.music.stop", "com.nwd.video.stop"}) {
                        try { context.sendBroadcast(new Intent(stopAction)); } catch (Throwable ignored) {}
                    }
                }
                callIntReturnsBool(TX_PLAY_CONTROL, targetPlay ? CMD_PLAY : CMD_PAUSE);
            }
        });
        return targetPlay;
    }

    public void playPause() {
        if (call.state() != 0) return;
        if (MacBridge.send("toggle")) return;
        // Flip state immediately (zero pre-flight IPC lag!)
        final boolean targetPlay = !playingCache;
        playingCache = targetPlay;
        listener.onPlaybackState(targetPlay);
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (call.state() != 0) return;
                if (targetPlay) {
                    for (String stopAction : new String[]{"com.nwd.radio.stop", "com.nwd.music.stop", "com.nwd.video.stop"}) {
                        try { context.sendBroadcast(new Intent(stopAction)); } catch (Throwable ignored) {}
                    }
                }
                callIntReturnsBool(TX_PLAY_CONTROL, targetPlay ? CMD_PLAY : CMD_PAUSE);
            }
        });
    }

    public void playIfPaused() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (call.state() != 0) return;
                if (remote == null) return;
                boolean playing = callBool(TX_IS_BT_MUSIC_PLAYING);
                if (!playing) {
                    callIntReturnsBool(TX_PLAY_CONTROL, CMD_PLAY);
                    playingCache = true;
                    listener.onPlaybackState(true);
                }
            }
        });
    }

    public void pause() {
        if (call.state() != 0) return;
        if (MacBridge.send("pause")) return;
        playingCache = false;
        listener.onPlaybackState(false);
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (call.state() != 0) return;
                callIntReturnsBool(TX_PLAY_CONTROL, CMD_PAUSE);
            }
        });
    }

    public void next() {
        if (call.state() != 0) return;
        if (MacBridge.send("next")) return;
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (call.state() != 0) return;
                callIntReturnsBool(TX_PLAY_CONTROL, CMD_NEXT);
            }
        });
    }

    public void prev() {
        if (call.state() != 0) return;
        if (MacBridge.send("prev")) return;
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (call.state() != 0) return;
                callIntReturnsBool(TX_PLAY_CONTROL, CMD_PREVIOUS);
            }
        });
    }

    public void stop() {
        pause();
    }

    public void connectLast() {
        inquiryAll();
    }

    public void answerCall() {
        sendCallCommand(true);
    }

    public void hangUp() {
        sendCallCommand(false);
    }

    private void sendCallCommand(boolean answer) {
        final int generation = call.generation();
        if (!call.allowCommand(answer, android.os.SystemClock.elapsedRealtime())) return;
        io.execute(() -> {
            if (generation == call.generation() && call.state() != 0)
                callBool(answer ? TX_ANSWER_CALL : TX_CANCEL_CALL);
        });
    }

    public void setMuted(final boolean muted) {
        io.execute(new Runnable() {
            @Override
            public void run() {
                callBoolArgVoid(TX_SET_BT_MUSIC_MUTE, muted);
                callBoolArgVoid(TX_SET_MUTE, muted);
            }
        });
    }

    public boolean isMuted() {
        return callBool(TX_IS_BT_MUSIC_MUTE);
    }

    public int getSpeakerVolume() {
        return callInt(TX_GET_SPEAKER_VOLUME, -1);
    }

    public int getMaxSpeakerVolume() {
        int m = callInt(TX_GET_MAX_SPEAKER_VOLUME, 15);
        return m > 0 ? m : 15;
    }

    public void setSpeakerVolume(int vol) {
        callIntArgVoid(TX_SET_SPEAKER_VOLUME, vol);
    }

    private void callVoid(int code) {
        IBinder r = remote;
        if (r == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            r.transact(code, data, reply, 0);
            reply.readException();
        } catch (RemoteException ignored) {
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private boolean callBool(int code) {
        IBinder r = remote;
        if (r == null) return false;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            r.transact(code, data, reply, 0);
            reply.readException();
            return reply.readInt() != 0;
        } catch (RemoteException e) {
            return false;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private int callInt(int code, int fallback) {
        IBinder r = remote;
        if (r == null) return fallback;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            r.transact(code, data, reply, 0);
            reply.readException();
            return reply.readInt();
        } catch (RemoteException e) {
            return fallback;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private boolean callIntReturnsBool(int code, int value) {
        IBinder r = remote;
        if (r == null) return false;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            data.writeInt(value);
            r.transact(code, data, reply, 0);
            reply.readException();
            return reply.readInt() != 0;
        } catch (RemoteException e) {
            return false;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private void callIntArgVoid(int code, int value) {
        IBinder r = remote;
        if (r == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            data.writeInt(value);
            r.transact(code, data, reply, 0);
            reply.readException();
        } catch (RemoteException ignored) {
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private void callBoolArgVoid(int code, boolean value) {
        IBinder r = remote;
        if (r == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            data.writeInt(value ? 1 : 0);
            r.transact(code, data, reply, 0);
            reply.readException();
        } catch (RemoteException ignored) {
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private void callStringArgVoid(int code, String value) {
        IBinder r = remote;
        if (r == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            data.writeString(value);
            r.transact(code, data, reply, 0);
            reply.readException();
        } catch (RemoteException ignored) {
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private boolean callStringArgBool(int code, String value) {
        IBinder r = remote;
        if (r == null) return false;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            data.writeString(value);
            r.transact(code, data, reply, 0);
            reply.readException();
            return reply.readInt() != 0;
        } catch (RemoteException e) {
            return false;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private String callStringRet(int code) {
        IBinder r = remote;
        if (r == null) return "";
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            r.transact(code, data, reply, 0);
            reply.readException();
            String s = reply.readString();
            return s == null ? "" : s;
        } catch (RemoteException e) {
            return "";
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private int callIntRet(int code) {
        IBinder r = remote;
        if (r == null) return -1;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            r.transact(code, data, reply, 0);
            reply.readException();
            return reply.readInt();
        } catch (RemoteException e) {
            return -1;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private void registerPimCallback() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                IBinder r = remote;
                if (r == null) return;
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(SVC_DESC);
                    data.writeStrongBinder(pimCallback);
                    r.transact(TX_REGIST_PIM_CB, data, reply, 0);
                    reply.readException();
                    pimRegistered = true;
                } catch (RemoteException ignored) {
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }
        });
    }

    public void dial(final String number) {
        if (number == null || number.trim().length() == 0) return;
        io.execute(new Runnable() {
            @Override
            public void run() { callStringArgBool(TX_DIAL, number.trim()); }
        });
    }

    public void changeSoundChannel() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (call.state() != CallSession.ONLINE) return;
                int ch = callIntRet(TX_CHANGE_SOUND_CHANNEL);
                PhoneListener pl = phoneListener;
                if (pl != null && ch >= 0) pl.onSoundChannelChanged(ch);
            }
        });
    }

    public void startSearch() {
        io.execute(new Runnable() {
            @Override
            public void run() { callBool(TX_START_SEARCH); }
        });
    }

    public void stopSearch() {
        io.execute(new Runnable() {
            @Override
            public void run() { callBool(TX_STOP_SEARCH); }
        });
    }

    public void requestPairedDevices() {
        io.execute(new Runnable() {
            @Override
            public void run() { callBool(TX_GET_PAIR_RECORDS); }
        });
    }

    public void deletePairedDevice(final int pairIndex) {
        io.execute(new Runnable() {
            @Override
            public void run() { callIntArgVoid(TX_DELETE_PAIR_RECORD, pairIndex); }
        });
    }

    public void connectA2dp(final String address) {
        if (address == null || address.length() == 0) return;
        io.execute(new Runnable() {
            @Override
            public void run() { callStringArgVoid(TX_CONNECT_A2DP, address); }
        });
    }

    public void disconnectDevice() {
        io.execute(new Runnable() {
            @Override
            public void run() { callBool(TX_DISCONNECT_DEVICE); }
        });
    }

    public void loadContactsFromPhone() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (!pimRegistered) registerPimCallback();
                callVoid(TX_LOAD_CONTACTS);
                callBool(TX_GET_CONTACT_CB);
            }
        });
    }

    public void fetchCachedContacts() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (!pimRegistered) registerPimCallback();
                callBool(TX_GET_CONTACT_CB);
            }
        });
    }

    public interface LocalInfoCallback {
        void onInfo(String name, String pin);
    }

    public void fetchLocalInfo(final LocalInfoCallback cb) {
        io.execute(new Runnable() {
            @Override
            public void run() {
                String n = callStringRet(TX_GET_LOCAL_NAME);
                String p = callStringRet(TX_GET_PIN_CODE);
                if (cb != null) cb.onInfo(n, p);
            }
        });
    }

    public void setLocalName(final String name, final Runnable onDone) {
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (name != null && name.trim().length() > 0) {
                    callStringArgBool(TX_SET_LOCAL_NAME, name.trim());
                }
                if (onDone != null) onDone.run();
            }
        });
    }

    public void setPinCode(final String pin, final Runnable onDone) {
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (pin != null && pin.trim().length() > 0) {
                    callStringArgBool(TX_SET_PIN_CODE, pin.trim());
                }
                if (onDone != null) onDone.run();
            }
        });
    }
}
