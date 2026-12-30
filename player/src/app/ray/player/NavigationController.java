package app.ray.player;

import android.view.View;
import android.widget.FrameLayout;
import app.ray.player.core.Motion;

final class NavigationController {
    private final FrameLayout contentHost;
    private final View[] layouts;
    private final MediaSourceController sources;

    NavigationController(FrameLayout host, View[] layouts, MediaSourceController sources) {
        contentHost = host;
        this.layouts = layouts;
        this.sources = sources;
    }

    void show(int idx, boolean changed, boolean btPlaying) {
        sources.select(idx, btPlaying);
        if (contentHost != null) {
            View target = layouts[idx];
            if (contentHost.getChildCount() != 1 || contentHost.getChildAt(0) != target) {
                contentHost.removeAllViews();
                contentHost.addView(target, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ));
            }
            if (changed) {
                Motion.transitionLayoutIn(target, true);
            } else {
                target.setVisibility(View.VISIBLE);
                target.setAlpha(1f);
                target.setTranslationX(0f);
            }
        }
    }
}
