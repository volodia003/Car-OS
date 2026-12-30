package app.ray.player.ui.components;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import app.ray.player.core.Theme;
import app.ray.player.core.ThemeTokens;
import app.ray.player.core.UiFactory;

/**
 * Reusable rounded card shell shared across all playback modes (BT / USB / FM).
 * Guarantees identical corner radius, border, and exact top-right [BT | USB | FM] pill placement.
 */
public final class MediaCardShell extends FrameLayout {
    private final Theme theme;
    private final int activeTab;
    private final UiFactory.SourceSelectListener listener;
    private LinearLayout sourcePill;

    public MediaCardShell(Context context, Theme theme, int activeTab, UiFactory.SourceSelectListener listener) {
        super(context);
        this.theme = theme;
        this.activeTab = activeTab;
        this.listener = listener;
        setBackground(UiFactory.roundRect(context, Theme.BG_CARD, ThemeTokens.R_CARD, Theme.STROKE_SUBTLE));
    }

    /** Adds the main content layer underneath the unified source switcher pill. */
    public void setContent(View content) {
        removeAllViews();
        addView(content, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        mountPill();
    }

    /** Rebuilds the [BT | USB | FM] pill cleanly when the theme accent changes. */
    public void refreshTheme() {
        if (sourcePill != null) removeView(sourcePill);
        mountPill();
    }

    private void mountPill() {
        sourcePill = UiFactory.makeSourcePill(getContext(), theme, activeTab, listener);
        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
        int g = UiFactory.dp(getContext(), ThemeTokens.GAP);
        lp.setMargins(0, g, g, 0);
        addView(sourcePill, lp);
    }
}
