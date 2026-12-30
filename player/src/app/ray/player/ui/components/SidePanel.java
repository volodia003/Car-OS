package app.ray.player.ui.components;

import app.ray.player.core.Style;
import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import app.ray.player.core.Motion;
import app.ray.player.core.UiFactory;

/**
 * Single reusable slide-out sidebar shell used for both:
 * - Navigation Drawer (Музыка / Приложения / Настройки / Ночной режим)
 * - Volume Limiter Panel (Лимит громкости)
 *
 * Guarantees only one sidebar mode is ever open at a time (zero overlap)
 * and reuses the exact same Motion.slideDrawer() transition & backdrop.
 */
public final class SidePanel extends FrameLayout {
    public static final int MODE_NONE = 0;
    public static final int MODE_NAV = 1;
    public static final int MODE_VOLUME_LIMIT = 2;

    private final View backdrop;
    private final int widthPx;
    private int activeMode = MODE_NONE;
    private boolean open;

    public SidePanel(Context context, View backdrop, int widthDp) {
        super(context);
        this.backdrop = backdrop;
        this.widthPx = UiFactory.dp(context, widthDp);
        setBackgroundColor(0xFF12161B);
        setClickable(true);
        setVisibility(GONE);
    }

    public boolean isOpen() {
        return open;
    }

    public int getActiveMode() {
        return open ? activeMode : MODE_NONE;
    }

    public int getPanelWidthPx() {
        return widthPx;
    }

    public void show(int mode, View content) {
        if (content == null) return;
        boolean wasOpen = open;
        boolean modeChanged = (activeMode != mode);
        activeMode = mode;

        if (getChildCount() != 1 || getChildAt(0) != content) {
            removeAllViews();
            addView(content, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }

        if (!wasOpen) {
            open = true;
            Motion.slideDrawer(this, backdrop, true, Style.RIGHT.on() ? -widthPx : widthPx);
        } else if (modeChanged) {
            Motion.transitionLayoutIn(content, true);
        }
    }

    public void close() {
        if (!open) return;
        open = false;
        activeMode = MODE_NONE;
        Motion.slideDrawer(this, backdrop, false, Style.RIGHT.on() ? -widthPx : widthPx);
    }
}
