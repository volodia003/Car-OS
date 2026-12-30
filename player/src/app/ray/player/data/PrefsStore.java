package app.ray.player.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Single centralized SharedPreferences store for the entire Volodia OS app.
 * No other class calls Context.getSharedPreferences() directly.
 */
public final class PrefsStore {
    private static final String PREF_THEME = "ray_theme";
    private static final String PREF_EQ = "ray_eq";
    private static final String PREF_MEDIA = "ray_media";
    private static final String PREF_AUTOPLAY = "ray_autoplay";
    private static final String PREF_RADIO = "ray_radio";
    private static final String PREF_SWC = "ray_swc";
    private static final String PREF_USB = "ray_usb";

    private final SharedPreferences themePrefs;
    private final SharedPreferences eqPrefs;
    private final SharedPreferences mediaPrefs;
    private final SharedPreferences autoPlayPrefs;
    private final SharedPreferences radioPrefs;
    private final SharedPreferences swcPrefs;
    private final SharedPreferences usbPrefs;

    public PrefsStore(Context context) {
        Context app = context.getApplicationContext();
        this.themePrefs = app.getSharedPreferences(PREF_THEME, Context.MODE_PRIVATE);
        this.eqPrefs = app.getSharedPreferences(PREF_EQ, Context.MODE_PRIVATE);
        this.mediaPrefs = app.getSharedPreferences(PREF_MEDIA, Context.MODE_PRIVATE);
        this.autoPlayPrefs = app.getSharedPreferences(PREF_AUTOPLAY, Context.MODE_PRIVATE);
        this.radioPrefs = app.getSharedPreferences(PREF_RADIO, Context.MODE_PRIVATE);
        this.swcPrefs = app.getSharedPreferences(PREF_SWC, Context.MODE_PRIVATE);
        this.usbPrefs = app.getSharedPreferences(PREF_USB, Context.MODE_PRIVATE);
    }

    // --- Theme & Layout ---
    public int getThemeId(int fallback) { return themePrefs.getInt("theme_id", fallback); }
    public void setThemeId(int id) { themePrefs.edit().putInt("theme_id", id).apply(); }
    public int getLayoutId(int fallback) { return themePrefs.getInt("layout_id", fallback); }
    public void setLayoutId(int layoutId) { themePrefs.edit().putInt("layout_id", layoutId).apply(); }
    public boolean isNightMode() { return themePrefs.getBoolean("night_mode", false); }
    public void setNightMode(boolean enabled) { themePrefs.edit().putBoolean("night_mode", enabled).apply(); }

    // --- Last Active Media Source (0=BT, 1=FM, 7=USB) ---
    public int getLastSourceTab() { return autoPlayPrefs.getInt("last_source_tab", 0); }
    public void setLastSourceTab(int tab) {
        if (tab == 0 || tab == 1 || tab == 7) {
            autoPlayPrefs.edit().putInt("last_source_tab", tab).apply();
        }
    }

    // --- EQ & Volume Limit ---
    public boolean isEqEnabled() { return eqPrefs.getBoolean("eq_on", true); }
    public void setEqEnabled(boolean enabled) { eqPrefs.edit().putBoolean("eq_on", enabled).apply(); }
    public int getVolumeLimit(int fallbackMax) {
        int val = eqPrefs.getInt("vol_limit", fallbackMax);
        return Math.max(10, Math.min(fallbackMax, val));
    }
    public void setVolumeLimit(int limit) { eqPrefs.edit().putInt("vol_limit", Math.max(10, limit)).apply(); }

    // --- Media Cache ---
    public boolean isAutoFetchEnabled() { return mediaPrefs.getBoolean("auto_fetch", false); }
    public void setAutoFetchEnabled(boolean enabled) { mediaPrefs.edit().putBoolean("auto_fetch", enabled).apply(); }

    // --- Auto-play ---
    public boolean isAutoPlayEnabled() { return autoPlayPrefs.getBoolean("enabled", true); }
    public void setAutoPlayEnabled(boolean enabled) { autoPlayPrefs.edit().putBoolean("enabled", enabled).apply(); }

    // --- Radio ---
    public int getRadioBand() { return radioPrefs.getInt("band", 0); }
    public int getRadioFreq() { return radioPrefs.getInt("freq", 10170); }
    public int getBandFrequency(int band, int fallback) {
        return radioPrefs.getInt("last_" + band, fallback);
    }
    public void setRadioState(int band, int freq) {
        radioPrefs.edit().putInt("band", band).putInt("freq", freq)
            .putInt("last_" + band, freq).apply();
    }
    public int getRadioPreset(int idx, int fallback) { return radioPrefs.getInt("p_" + idx, fallback); }
    public void setRadioPreset(int idx, int freq) { radioPrefs.edit().putInt("p_" + idx, freq).apply(); }
    public String getRadioPresetName(int idx) { return radioPrefs.getString("pn_" + idx, ""); }
    public void setRadioPresetName(int idx, String name) {
        radioPrefs.edit().putString("pn_" + idx, name == null ? "" : name.trim()).apply();
    }

    // --- SWC ---
    public int getSwcMapping(String keyId, int fallback) { return swcPrefs.getInt("map_" + keyId, fallback); }
    public void setSwcMapping(String keyId, int actionId) { swcPrefs.edit().putInt("map_" + keyId, actionId).apply(); }
    public void clearSwcMappings() { swcPrefs.edit().clear().apply(); }

    // --- USB Resume Memory ---
    public String getLastUsbPath() { return usbPrefs.getString("last_path", ""); }
    public int getLastUsbPosMs() { return usbPrefs.getInt("last_pos_ms", 0); }
    public void setLastUsbState(String path, int posMs) {
        usbPrefs.edit()
            .putString("last_path", path == null ? "" : path)
            .putInt("last_pos_ms", Math.max(0, posMs))
            .apply();
    }
}
