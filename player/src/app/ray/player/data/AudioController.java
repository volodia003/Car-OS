package app.ray.player.data;
import app.ray.player.bridge.MacBridge;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import app.ray.player.bridge.GocBridge;
import app.ray.player.bridge.KernelBridge;

/**
 * Hardware MCU volume & mute controller.
 * Keeps cached volume, max volume, and mute state synchronized with Settings.System
 * and sends single-frame UART commands via KernelBridge.
 */
public final class AudioController {
    private final Context context;
    private final KernelBridge kernel;
    private final GocBridge goc;
    private final PrefsStore prefs;
    private int cachedVolume = 14;
    private final VolumeState volumeState = new VolumeState();

    public void hardwareKey() {
        volumeState.cancel();
        kernel.cancelPendingVolume();
    }
    private int cachedMaxVolume = 40;
    private boolean muted;

    public AudioController(Context context, KernelBridge kernel, GocBridge goc, PrefsStore prefs) {
        this.context = context.getApplicationContext();
        this.kernel = kernel;
        this.goc = goc;
        this.prefs = prefs;
    }

    public boolean isMuted() {
        return muted;
    }

    public void setMutedState(boolean muted) {
        this.muted = muted;
    }

    public int getVolume() {
        if (MacBridge.active()) {
            return cachedVolume = volumeState.observe(MacBridge.volume, android.os.SystemClock.elapsedRealtime());
        }
        try {
            int v = Settings.System.getInt(context.getContentResolver(), "mcu_system_volume", -1);
            if (v >= 0) cachedVolume = volumeState.observe(v, android.os.SystemClock.elapsedRealtime());
        } catch (Throwable ignored) {}
        return cachedVolume;
    }

    public int getHwMaxVolume() {
        if (MacBridge.active()) return 40;
        try {
            int m = Settings.System.getInt(context.getContentResolver(), "mcu_max_volume", 40);
            if (m > 0) cachedMaxVolume = m;
        } catch (Throwable ignored) {}
        return cachedMaxVolume;
    }

    public int getMaxVolume() {
        int hw = getHwMaxVolume();
        if (prefs == null) return hw;
        return Math.max(10, Math.min(hw, prefs.getVolumeLimit(hw)));
    }

    public int getVolumeLimit() {
        return getMaxVolume();
    }

    public void setVolumeLimit(int limit) {
        int hw = getHwMaxVolume();
        int clamped = Math.max(10, Math.min(hw, limit));
        if (prefs != null) prefs.setVolumeLimit(clamped);
        if (cachedVolume > clamped) {
            setVolume(clamped);
        }
    }

    public int setVolume(int volume) {
        int max = getMaxVolume();
        int target = Math.max(0, Math.min(max, volume));
        volumeState.request(target, android.os.SystemClock.elapsedRealtime());
        cachedVolume = target;
        if (MacBridge.send("volume " + target)) {
            if (muted) {
                muted = MacBridge.muted = false;
                MacBridge.send("unmute");
            }
            return target;
        }
        if (muted) {
            muted = false;
            goc.setMuted(false);
        }
        kernel.setSystemVolumeDirect(target);
        return target;
    }

    public int adjustVolume(int delta) {
        return setVolume(getVolume() + delta);
    }

    public boolean toggleMute() {
        muted = !muted;
        if (MacBridge.send(muted ? "mute" : "unmute")) MacBridge.muted = muted;
        else kernel.sendMuteToggle();
        return muted;
    }

    public boolean readMuteFromDb() {
        if (MacBridge.active()) return MacBridge.muted;
        try {
            return Settings.System.getInt(context.getContentResolver(), "mcu_mute_state", 0) != 0;
        } catch (Throwable ignored) {
            return muted;
        }
    }

    public boolean syncMuteFromDb() {
        boolean m = readMuteFromDb();
        boolean changed = (m != muted);
        muted = m;
        return changed;
    }

    public boolean readMuteFromIntent(Intent intent) {
        if (intent != null && intent.hasExtra("extra_mute_state")) {
            byte b = intent.getByteExtra("extra_mute_state", (byte) -1);
            if (b != (byte) -1) return b != 0;
            int iv = intent.getIntExtra("extra_mute_state", -1);
            if (iv != -1) return iv != 0;
            return intent.getBooleanExtra("extra_mute_state", false);
        }
        return readMuteFromDb();
    }
}
