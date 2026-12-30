package app.ray.player.core;

/**
 * Single source of truth for Volodia OS layout symmetry, radii, heights, and typography.
 * Mirrors the Home screen reference proportions across every page (800x480 @ 160dpi).
 */
public final class ThemeTokens {
    private ThemeTokens() {}

    // 4pt spacing grid
    public static final int PAD = 16;
    public static final int PAD_CARD = 20;
    public static final int GAP = 12;
    public static final int GAP_SM = 8;
    public static final int GAP_XS = 4;

    // Unified corner radii (concentric: outer 20 / 16 -> inner 12 / 9)
    public static final int R_CARD = 20;
    public static final int R_BTN = 16;
    public static final int R_CHIP = 12;
    public static final int R_VOL_INNER = 9;
    public static final int R_BAR = 4;

    // Standard interactive control dimensions (dp)
    public static final int RAIL_W = 84;
    public static final int BTN_H = 48;
    public static final int BTN_H_LG = 52;
    public static final int BTN_H_SM = 48;
    public static final int TRANSPORT_H = 104;
    public static final int DRAWER_W = 236;

    // Typography hierarchy (sp)
    public static final int SP_TITLE = 28;
    public static final int SP_ARTIST = 17;
    public static final int SP_LYRIC = 20;
    public static final int SP_LYRIC_NEXT = 15;
    public static final int SP_SECTION = 15;
    public static final int SP_BTN = 14;
    public static final int SP_CHIP = 14;
    public static final int SP_META = 14;
}
