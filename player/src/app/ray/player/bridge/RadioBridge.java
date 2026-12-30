package app.ray.player.bridge;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;
import app.ray.player.data.PrefsStore;
import app.ray.player.core.RadioBand;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Native FM/AM Radio bridge to com.nwd.radio.service/.RadioService (com.nwd.radio.service.RadioFeature).
 * All transaction codes & Parcel signatures verified directly from com.nwd.radio.apk via dexdump:
 *   1  setCurrentFrequency(int freq, byte band, int area)
 *   13 setRadioBackServiceOn(boolean on)
 *   20 saveCurrentFrequency(byte index)
 */
public final class RadioBridge {
    private static final String TAG = "RayRadio";
    private static final String SVC_ACT = "com.nwd.radio.service.ACTION_RADIO_SERVICE";
    private static final String SVC_PKG = "com.nwd.radio.service";
    private static final String SVC_CLS = "com.nwd.radio.service.RadioService";
    private static final String SVC_DESC = "com.nwd.radio.service.RadioFeature";

    private static final int TX_SET_FREQ = 1;
    private static final int TX_SET_BACK_SERVICE_ON = 13;
    private static final int TX_SAVE_CURRENT_FREQ = 20;

    public static final String[] BANDS = {"FM1", "FM2", "AM"};
    private static final int[] AM_PRESETS = {540, 693, 810, 999, 1206, 1440};
    private static final int[] DEFAULT_PRESETS = {8950, 9170, 9560, 10170, 10420, 10680};

    private final Context context;
    private final PrefsStore prefs;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private volatile IBinder remote;
    private boolean bound;

    private int bandIdx = 0; // 0=FM1, 1=FM2, 2=AM
    private int freq = 10170; // FM in kHz/10 (10170 = 101.7 FM), AM in kHz
    private boolean active;
    private final int[] presets = new int[6];
    private final String[] presetNames = new String[6];

    public interface Listener {
        void onRadioState(boolean active, int bandIdx, int freq, String rds);
    }

    private Listener listener;

    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            remote = service;
            Log.d(TAG, "Bound to com.nwd.radio.service/.RadioService");
            if (active) {
                io.execute(new Runnable() {
                    @Override
                    public void run() {
                        callBoolArg(TX_SET_BACK_SERVICE_ON, true);
                        callSetFrequency(freq, (byte) bandIdx, 0);
                    }
                });
            }
            notifyUi();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            remote = null;
            Log.d(TAG, "RadioService disconnected");
            notifyUi();
        }
    };

    public RadioBridge(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = new PrefsStore(this.context);
        bandIdx = Math.max(0, Math.min(2, prefs.getRadioBand()));
        freq = RadioBand.snap(bandIdx, prefs.getRadioFreq());
        loadPresets();
    }

    private void loadPresets() {
        for (int i = 0; i < presets.length; i++) {
            // Keep the original FM1 keys and isolate the other two banks.
            int key = bandIdx * 6 + i;
            int fallback = bandIdx == 2 ? AM_PRESETS[i] : DEFAULT_PRESETS[i];
            int value = prefs.getRadioPreset(key, fallback);
            boolean valid = RadioBand.snap(bandIdx, value) == value;
            presets[i] = valid ? value : fallback;
            presetNames[i] = valid ? prefs.getRadioPresetName(key) : "";
        }
    }

    public void setListener(Listener l) {
        this.listener = l;
        notifyUi();
    }

    public void bind() {
        if (bound) return;
        try {
            Intent i = new Intent(SVC_ACT);
            i.setClassName(SVC_PKG, SVC_CLS);
            bound = context.bindService(i, conn, Context.BIND_AUTO_CREATE);
            Log.d(TAG, "bindService result=" + bound);
        } catch (Throwable t) {
            Log.w(TAG, "bindService failed: " + t);
        }
    }

    public void unbind() {
        remote = null;
        if (bound) {
            try { context.unbindService(conn); } catch (IllegalArgumentException ignored) {}
            bound = false;
        }
    }

    public boolean isHardwareConnected() {
        return remote != null;
    }

    public boolean isActive() { return active; }
    public int getBandIdx() { return bandIdx; }
    public int getFreq() { return freq; }
    public int getPreset(int idx) { return (idx >= 0 && idx < 6) ? presets[idx] : DEFAULT_PRESETS[0]; }
    public String getPresetName(int idx) { return (idx >= 0 && idx < 6 && presetNames[idx] != null) ? presetNames[idx] : ""; }

    public String formatFreq(int value) { return RadioBand.format(bandIdx, value); }

    public void powerOn() {
        if (active) return;
        active = true;
        bind();
        io.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Intent i = new Intent("com.nwd.action.ACTION_REQUEST_CHANGE_SOURCE");
                    i.putExtra("extra_source_id", (byte) 4);
                    context.sendBroadcast(i);
                } catch (Throwable ignored) {}
                callBoolArg(TX_SET_BACK_SERVICE_ON, true);
                callSetFrequency(freq, (byte) bandIdx, 0);
            }
        });
        notifyUi();
    }

    public void powerOff() {
        if (!active) return;
        active = false;
        io.execute(new Runnable() {
            @Override
            public void run() {
                callBoolArg(TX_SET_BACK_SERVICE_ON, false);
                try { context.sendBroadcast(new Intent("com.nwd.radio.stop")); } catch (Throwable ignored) {}
            }
        });
        notifyUi();
    }

    public void setFreq(int nextFreq) {
        freq = RadioBand.snap(bandIdx, nextFreq);
        prefs.setRadioState(bandIdx, freq);
        if (!active) {
            powerOn();
            return;
        }
        final int target = freq;
        final byte band = (byte) bandIdx;
        io.execute(() -> callSetFrequency(target, band, 0));
        notifyUi();
    }

    public void step(int direction) {
        setFreq(RadioBand.move(bandIdx, freq, direction));
    }

    public void nextPreset(int direction) {
        for (int i = 0; i < presets.length; i++) {
            if (presets[i] == freq) {
                for (int offset = 1; offset < presets.length; offset++) {
                    int candidate = (i + direction * offset + presets.length) % presets.length;
                    if (presets[candidate] != freq) {
                        selectPreset(candidate);
                        return;
                    }
                }
                return;
            }
        }
        int nearest = -1;
        for (int value : presets) {
            if ((value - freq) * direction > 0 && (nearest < 0 || (value - nearest) * direction < 0))
                nearest = value;
        }
        setFreq(nearest < 0 ? presets[direction > 0 ? 0 : presets.length - 1] : nearest);
    }

    public void selectBand(int band) {
        if (band < 0 || band >= BANDS.length || band == bandIdx) return;
        prefs.setRadioState(bandIdx, freq);
        bandIdx = band;
        loadPresets();
        setFreq(prefs.getBandFrequency(band, band == 2 ? 999 : 10170));
    }

    public void selectPreset(int idx) {
        if (idx >= 0 && idx < presets.length) setFreq(presets[idx]);
    }

    public void savePreset(final int idx) {
        if (idx < 0 || idx >= 6) return;
        if (presets[idx] != freq) {
            presetNames[idx] = "";
            prefs.setRadioPresetName(bandIdx * 6 + idx, "");
        }
        presets[idx] = freq;
        prefs.setRadioPreset(bandIdx * 6 + idx, freq);
        if (!active) powerOn();
        io.execute(new Runnable() {
            @Override
            public void run() {
                callByteArg(TX_SAVE_CURRENT_FREQ, (byte) idx);
            }
        });
        notifyUi();
    }

    public void setPresetName(int idx, String name) {
        if (idx < 0 || idx >= 6) return;
        presetNames[idx] = name == null ? "" : name.trim();
        prefs.setRadioPresetName(bandIdx * 6 + idx, presetNames[idx]);
        notifyUi();
    }

    public void launchStockRadio() {
        try {
            Intent i = context.getPackageManager().getLaunchIntentForPackage("com.nwd.radio");
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(i);
            }
        } catch (Throwable ignored) {}
    }

    private void notifyUi() {
        if (listener != null) {
            String rds = active
                ? (remote != null ? "Тюнер подключён" : "Подключение к тюнеру…")
                : "Выключено";
            listener.onRadioState(active, bandIdx, freq, rds);
        }
    }

    private void callBoolArg(int code, boolean value) {
        IBinder r = remote;
        if (r == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            data.writeInt(value ? 1 : 0);
            r.transact(code, data, reply, 0);
            reply.readException();
        } catch (RemoteException e) {
            Log.w(TAG, "TX " + code + " err: " + e);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private void callByteArg(int code, byte value) {
        IBinder r = remote;
        if (r == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            data.writeByte(value);
            r.transact(code, data, reply, 0);
            reply.readException();
        } catch (RemoteException e) {
            Log.w(TAG, "TX " + code + " err: " + e);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private void callSetFrequency(int f, byte band, int area) {
        IBinder r = remote;
        if (r == null) return;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(SVC_DESC);
            data.writeInt(f);
            data.writeByte(band);
            data.writeInt(area);
            r.transact(TX_SET_FREQ, data, reply, 0);
            reply.readException();
            Log.d(TAG, "setCurrentFrequency(" + f + ", " + band + ", " + area + ") OK");
        } catch (RemoteException e) {
            Log.w(TAG, "setCurrentFrequency err: " + e);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }
}
