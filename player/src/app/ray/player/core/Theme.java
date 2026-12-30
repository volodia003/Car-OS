package app.ray.player.core;

import android.content.Context;
import app.ray.player.data.PrefsStore;
import android.graphics.Bitmap;
import android.graphics.Color;

/**
 * High-contrast saturated theme palette + unified UI design tokens
 * tuned for 2017 TN automotive displays (800x480).
 * Includes Theme Auto (extracts dominant saturated accent color from current album art).
 */
public final class Theme {
    public static final int THEME_FOCUS_RED = 0;
    public static final int THEME_UNIT_BLUE = 1;
    public static final int THEME_ICE_OEM = 2;
    public static final int THEME_SPOTIFY = 3;
    public static final int THEME_AUTO = 4;

    public static final int LAYOUT_MINIMAL = 0;      // Animated visualizer square / cover + text
    public static final int LAYOUT_DRIVER_FOCUS = 1; // No visualizer square, giant text
    public static final int LAYOUT_SPLIT = 2;        // Player + Time/Navi/Radio dashboard

    public static final String[] NAMES = {
        "Focus Red",
        "Unit Blue",
        "Ice OEM",
        "Spotify",
        "Auto", "Moondust Silver", "Ford ST", "Amber", "Свой цвет"
    };

    public static final String[] LAYOUT_NAMES = {
        "Классика",
        "Без квадрата",
        "Дашборд"
    };

    private static final int[] ACCENTS = {
        0xFFB80000, // Pure deep Focus II crimson (0 green, 0 blue — kills TN pink/coral washout!)
        0xFF0E47B8, // Deep electric blue matching left LEDs & keeping white icons crisp!
        0xFFFFFFFF, // Pure crisp white
        0xFF0FA846, // Rich Spotify green
        0xFF0FA846, 0xFFC6D1DA, 0xFFE0122D, 0xFFFFAD29, 0xFFDC3445 // Auto fallback when no cover is loaded (Spotify green)
    };

    private static final int[] ACCENT_SOFT_BG = {
        0xFF240000,
        0xFF081838,
        0xFF222226,
        0xFF072412,
        0xFF072412, 0xFF21282D, 0xFF330510, 0xFF332009, 0xFF310410 // Auto fallback soft bg (Spotify green)
    };

    private static final int[] ACCENT_ON_TEXT = {
        0xFFFFFFFF,
        0xFFFFFFFF,
        0xFF000000,
        0xFF000000,
        0xFF000000, 0xFF000000, 0xFFFFFFFF, 0xFF000000, 0xFFFFFFFF
    };

    // Unified spacing & corner radius design tokens (delegated to ThemeTokens)
    public static final int PAD = ThemeTokens.PAD;
    public static final int GAP = ThemeTokens.GAP;
    public static final int R_CARD = ThemeTokens.R_CARD;
    public static final int R_BTN = ThemeTokens.R_BTN;
    public static final int R_CHIP = ThemeTokens.R_CHIP;

    public static final int BG_ROOT = 0xFF000000;   // Pure black for max TN contrast
    public static final int BG_DOCK = 0xFF040406;   // Deep jet-black rail
    public static final int BG_CARD = 0xFF0A0A0C;   // Deep neutral card (eliminates TN purple washout)
    public static final int BG_BTN = 0xFF141418;    // High-contrast neutral button surface
    public static final int STROKE_SUBTLE = 0x2AFFFFFF;
    public static final int TEXT_MAIN = 0xFFFFFFFF;
    public static final int TEXT_DIM = 0xFF9EA4AD;
    public static final int CALL_GREEN = 0xFF00B848;
    public static final int CALL_RED = 0xFFB80000;

    public int id;
    public int layoutId;
    public int accent;
    public int accentSoftBg;
    public int accentText;

    private Theme(int id, int layoutId) {
        this.id = (id >= 0 && id < ACCENTS.length) ? id : THEME_FOCUS_RED;
        this.layoutId = (layoutId >= 0 && layoutId <= 2) ? layoutId : LAYOUT_MINIMAL;
        this.accent = ACCENTS[this.id];
        this.accentSoftBg = ACCENT_SOFT_BG[this.id];
        this.accentText = ACCENT_ON_TEXT[this.id];
        if (this.id == 8) paintAccent(Style.CUSTOM.value);
        if (this.id == THEME_AUTO) applyDynamicAccent(accent);
    }

    // Layouts retain this instance for the lifetime of the activity.
    public void reload(Context context) {
        Theme next = load(context);
        id = next.id;
        layoutId = next.layoutId;
        accent = next.accent;
        accentSoftBg = next.accentSoftBg;
        accentText = next.accentText;
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
    }

    public void applyDynamicAccent(int color) {
        if (this.id != THEME_AUTO) return;
        float[] tone = new float[3];
        Color.colorToHSV(color,tone);
        tone[1] *= Style.SAT.value / 10f;
        paintAccent(Color.HSVToColor(tone));
    }

    private void paintAccent(int color) {
        this.accent = color;
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[2] = Math.min(hsv[2], 0.22f);
        this.accentSoftBg = Color.HSVToColor(hsv);
        double lum = (0.2126 * linear(Color.red(color)) + 0.7152 * linear(Color.green(color)) + 0.0722 * linear(Color.blue(color)));
        this.accentText = lum > 0.179 ? 0xFF000000 : 0xFFFFFFFF;
    }

    public void resetDynamicFallback() {
        if (this.id != THEME_AUTO) return;
        applyDynamicAccent(ACCENTS[THEME_SPOTIFY]);
    }

    /** Fast 16x16 dominant saturated accent extractor (~0.1 ms, zero allocations). */
    public static int extractDominantAccent(Bitmap bmp) {
        if (bmp == null) return ACCENTS[THEME_SPOTIFY];
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 0 || h <= 0) return ACCENTS[THEME_FOCUS_RED];

        float[] hsv = new float[3];
        double rSum = 0, gSum = 0, bSum = 0, wSum = 0;
        for (int yi = 0; yi < 16; yi++) {
            int y = (int) ((yi + 0.5f) * h / 16f);
            for (int xi = 0; xi < 16; xi++) {
                int x = (int) ((xi + 0.5f) * w / 16f);
                int p = bmp.getPixel(x, y);
                Color.colorToHSV(p, hsv);
                // Prefer colorful, mid-bright pixels (ignore pure black/white backgrounds)
                if (hsv[2] < 0.18f || hsv[2] > 0.96f || hsv[1] < 0.20f) continue;
                double weight = hsv[1] * (0.4 + 0.6 * hsv[2]);
                rSum += Color.red(p) * weight;
                gSum += Color.green(p) * weight;
                bSum += Color.blue(p) * weight;
                wSum += weight;
            }
        }
        if (wSum < 0.5) return ACCENTS[THEME_FOCUS_RED];
        int avg = Color.rgb(
            (int) Math.min(255, rSum / wSum),
            (int) Math.min(255, gSum / wSum),
            (int) Math.min(255, bSum / wSum)
        );
        Color.colorToHSV(avg, hsv);
        hsv[1] = Math.max(0.55f, Math.min(0.95f, hsv[1] * 1.15f));
        hsv[2] = Math.max(0.58f, Math.min(0.84f, hsv[2]));
        return Color.HSVToColor(hsv);
    }

    public static Theme load(Context context) {
        int id = Style.night && Style.NIGHT_COLOR.on() ? Style.NIGHT_COLOR.value-1 : Style.THEME.value;
        return new Theme(id,Style.LAYOUT.value);
    }

    public static void save(Context context, int id) {
        Style.THEME.set(id);
    }

    public static void saveLayout(Context context, int layoutId) {
        Style.LAYOUT.set(layoutId);
    }
}
