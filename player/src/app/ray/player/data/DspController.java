package app.ray.player.data;

import android.content.Context;
import android.provider.Settings;
import app.ray.player.bridge.KernelBridge;

/**
 * Hardware 10-band MCU DSP equalizer controller.
 * Owns DSP frequency keys, preset curves, and persistent enabled state via PrefsStore.
 */
public final class DspController {
    // Exact NWD MCU hardware keys verified from settings.db + live UART log
    private static final String[] MCU_DSP_KEYS = {
        "dsp_eq_32hz", "dsp_eq_64hz", "dsp_eq_125hz", "dsp_eq_250hz", "dsp_eq_500hz",
        "dsp_eq_1khz", "dsp_eq_2Khz", "dsp_eq_4Khz", "dsp_eq_8Khz", "dsp_eq_16Khz"
    };

    public static final String[] PRESET_NAMES = { "Ровный", "Бас", "Рок", "Поп", "Вокал", "Джаз" };

    // Real 10-band hardware DSP values (0..6, center=3)
    private static final int[][] PRESETS_10 = {
        {3, 3, 3, 3, 3, 3, 3, 3, 3, 3},
        {6, 5, 4, 3, 3, 3, 3, 3, 4, 4},
        {5, 4, 3, 2, 2, 3, 4, 5, 5, 5},
        {2, 3, 4, 5, 4, 3, 3, 4, 4, 3},
        {2, 2, 3, 4, 5, 5, 4, 3, 2, 2},
        {4, 4, 3, 3, 2, 3, 4, 4, 4, 3}
    };

    private final Context context;
    private final KernelBridge kernel;
    private final PrefsStore prefs;
    private boolean enabled;

    public DspController(Context context, KernelBridge kernel, PrefsStore prefs) {
        this.context = context.getApplicationContext();
        this.kernel = kernel;
        this.prefs = prefs;
        this.enabled = prefs.isEqEnabled();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean toggleEnabled() {
        enabled = !enabled;
        prefs.setEqEnabled(enabled);
        return enabled;
    }

    public int readBand(int band) {
        if (band < 0 || band >= MCU_DSP_KEYS.length) return 3;
        try {
            return Settings.System.getInt(context.getContentResolver(), MCU_DSP_KEYS[band], 3);
        } catch (Throwable ignored) {
            return 3;
        }
    }

    public int[] getPresetValues(int presetIdx) {
        int safe = Math.max(0, Math.min(PRESETS_10.length - 1, presetIdx));
        return PRESETS_10[safe];
    }

    public void applyPreset(int presetIdx) {
        int[] vals = getPresetValues(presetIdx);
        for (int i = 0; i < vals.length; i++) {
            kernel.setDspEqBand(i, vals[i]);
        }
    }
}
