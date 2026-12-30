package app.ray.player.ui.components;

import app.ray.player.core.Style;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import app.ray.player.core.Theme;
import app.ray.player.core.UiFactory;

public final class TrackProgress extends LinearLayout {
    private final FrameLayout track;
    private final View fill;
    private final TextView time;
    private int lastSecond = -1, lastDuration = -1, lastWidth = -1;

    public TrackProgress(Context context, int accent) {
        super(context);
        setGravity(Gravity.CENTER_VERTICAL);
        track = new FrameLayout(context);
        track.setBackground(UiFactory.roundRect(context, 0xFF2B2F3A, 4, 0));
        fill = new View(context);
        setAccent(accent);
        track.addView(fill, new FrameLayout.LayoutParams(0, LayoutParams.MATCH_PARENT));
        addView(track, new LayoutParams(0, UiFactory.dp(context, 4), 1f));
        time = new TextView(context);
        time.setTextColor(Theme.TEXT_DIM);
        time.setTextSize(12);
        time.setPadding(UiFactory.dp(context, 12), 0, 0, 0);
        addView(time);
        showTime(0, 0);
    }

    public void setAccent(int color) {
        if (track.getLayoutParams()!=null) {
            track.getLayoutParams().height=UiFactory.dp(getContext(),Style.thickness());
            track.requestLayout();
            time.setTypeface(Style.type());
            lastWidth=-1;
            showTime(Math.max(0,lastSecond),Math.max(0,lastDuration));
        }
        fill.setBackground(UiFactory.roundRect(getContext(), color, 4, 0));
    }

    public void showTime(int seconds, int duration) {
        if (duration > 0) seconds = Math.min(seconds, duration);
        int width = track.getWidth();
        if (seconds == lastSecond && duration == lastDuration && width == lastWidth) return;
        lastSecond = seconds;
        lastDuration = duration;
        lastWidth = width;
        time.setText(format(seconds) + (duration > 0 ? (Style.LEFT.on() ? " / −"+format(duration-seconds) : " / "+format(duration)) : ""));
        int target = duration > 0 ? (int) (width * (long) Math.min(seconds, duration) / duration) : 0;
        if (fill.getLayoutParams().width != target) {
            fill.getLayoutParams().width = target;
            fill.requestLayout();
        }
    }

    private static String format(int seconds) {
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }
}
