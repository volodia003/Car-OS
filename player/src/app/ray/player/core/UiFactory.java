package app.ray.player.core;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Shared UI layout & component factory for Volodia OS.
 * Enforces the unified Home-screen visual tokens (R_BTN=16dp, R_CHIP=12dp, R_CARD=20dp).
 */
public final class UiFactory {
    private UiFactory() {}

    public static int dp(Context ctx, int value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()
        ));
    }

    public static GradientDrawable roundRect(Context ctx, int color, int radiusDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(ctx, radiusDp));
        if (strokeColor != 0) d.setStroke(Math.max(1, dp(ctx, 1)), strokeColor);
        return d;
    }

    public static TextView makeChip(Context ctx, String text, int bg, int fg) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, ThemeTokens.SP_CHIP);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(roundRect(ctx, bg, ThemeTokens.R_CHIP, Theme.STROKE_SUBTLE));
        tv.setPadding(dp(ctx, ThemeTokens.PAD), 0, dp(ctx, ThemeTokens.PAD), 0);
        return tv;
    }

    public static TextView makeControlButton(Context ctx, String text, int bg, int fg, int sp) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(roundRect(ctx, bg, ThemeTokens.R_BTN, 0));
        return tv;
    }

    public static LinearLayout.LayoutParams marginLp(int w, int h, int left, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.setMargins(left, 0, right, 0);
        return lp;
    }

    public static LinearLayout.LayoutParams marginTopBottom(int w, int h, int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.setMargins(0, top, 0, bottom);
        return lp;
    }

    public static View makeDivider(Context ctx) {
        View v = new View(ctx);
        v.setBackgroundColor(Theme.STROKE_SUBTLE);
        return v;
    }

    public interface SourceSelectListener {
        void onSourceSelected(int targetTab);
    }

    /** Unified [ BT | USB | FM ] segmented source switcher shared across all 3 playback modes. */
    public static LinearLayout makeSourcePill(Context ctx, Theme theme, int activeTab, final SourceSelectListener listener) {
        LinearLayout pill = new LinearLayout(ctx);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(roundRect(ctx, 0x7A0A0A0E, ThemeTokens.R_CHIP, Theme.STROKE_SUBTLE));
        pill.setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3));

        final String[] labels = {"BT", "USB", "FM"};
        final int[] tabs = {0, 7, 1};
        for (int i = 0; i < 3; i++) {
            final int tTab = tabs[i];
            boolean active = (tTab == activeTab);
            TextView sb = makeControlButton(
                ctx, labels[i],
                active ? theme.accent : 0x00000000,
                active ? theme.accentText : 0xCCFFFFFF,
                ThemeTokens.SP_META
            );
            sb.setBackground(active ? roundRect(ctx, theme.accent, ThemeTokens.R_VOL_INNER, 0) : null);
            sb.setPadding(dp(ctx, 6), 0, dp(ctx, 6), 0);
            sb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Motion.bounce(v);
                    if (listener != null) listener.onSourceSelected(tTab);
                }
            });
            pill.addView(sb, new LinearLayout.LayoutParams(dp(ctx, 56), dp(ctx, 48)));
        }
        return pill;
    }

    /** Tints a standard SeekBar progress track and thumb to the active theme accent (API 19+ safe). */
    public static void tintSeekBar(android.widget.SeekBar sb, int accentColor) {
        if (sb == null) return;
        try {
            if (sb.getProgressDrawable() != null) {
                sb.getProgressDrawable().setColorFilter(accentColor, android.graphics.PorterDuff.Mode.SRC_IN);
            }
            if (sb.getThumb() != null) {
                sb.getThumb().setColorFilter(accentColor, android.graphics.PorterDuff.Mode.SRC_IN);
            }
        } catch (Throwable ignored) {}
    }
}
