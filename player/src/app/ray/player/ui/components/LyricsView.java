package app.ray.player.ui.components;

import app.ray.player.core.Style;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.LruCache;
import android.view.View;
import app.ray.player.data.LyricTimeline.Line;
import java.util.List;

/** Wrap each timed cue as a single block. Cache only the visible neighborhood. */
public final class LyricsView extends View {
    private final LruCache<Integer, StaticLayout> blocks = new LruCache<>(16);
    private final float dp, sp;
    private List<Line> lines;
    private int active, accent;
    private float shift;
    private long started;

    public LyricsView(Context context) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        sp = getResources().getDisplayMetrics().scaledDensity;
    }

    public void setAccent(int color) {
        accent = color;
        blocks.evictAll();
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        blocks.evictAll();
        shift = 0;
    }

    private StaticLayout block(int index) {
        StaticLayout cached = blocks.get(index);
        if (cached != null) return cached;
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        int width = Math.max(1, getWidth() - Math.round(24 * dp));
        String text = index < 0 ? "♪" : lines.get(index).display();
        StaticLayout layout;
        int size = 20+4*Style.FONT.value;
        do {
            paint.setTextSize(size * sp);
            layout = new StaticLayout(text, paint, width, Style.ALIGN.value==0 ? Layout.Alignment.ALIGN_NORMAL : Style.ALIGN.value==2 ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_CENTER, 1f+.06f*Style.GAP.value, 0, true);
            size -= 2;
        } while (layout.getHeight() > getHeight() * .75f && size >= 14);
        blocks.put(index, layout);
        return layout;
    }

    public void setLyrics(List<Line> next, int index, boolean instant) {
        if (lines != next) {
            lines = next;
            blocks.evictAll();
            instant = true;
        }
        shift = 0;
        if (Style.MOTION.on() && !instant && getWidth() > 0 && getHeight() > 0 && Math.abs(index - active) == 1) {
            shift = (index - active) * ((block(active).getHeight() + block(index).getHeight()) * .5f + (8+8*Style.GAP.value)*dp);
            started = SystemClock.uptimeMillis();
        }
        active = index;
        invalidate();
    }

    private int activeColor() {
        int style=Style.ACTIVE.value;
        return style==0?0xffffffff:style==1?accent:Style.color(style,accent);
    }

    private void drawBlock(Canvas canvas, StaticLayout block, float top, boolean current) {
        TextPaint paint = block.getPaint();
        paint.setColor(current ? activeColor() : 0xFFFFFFFF);
        paint.setAlpha(current ? 255 : Style.DIM.value*255/10);
        canvas.save();
        canvas.translate((getWidth() - block.getWidth()) * .5f, top);
        block.draw(canvas);
        canvas.restore();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (lines == null || lines.isEmpty() || active >= lines.size()) return;
        float remaining = Math.max(0, 1f - (SystemClock.uptimeMillis() - started) / 230f);
        StaticLayout current = block(active);
        float top = (getHeight() - current.getHeight()) * .5f + shift * remaining * remaining;
        float bottom = top + current.getHeight();
        drawBlock(canvas, current, top, true);
        for (int i = active - 1; i >= 0 && (Style.LINES.value==3 || active-i<=Style.LINES.value) && top > 0; i--) {
            StaticLayout previous = block(i);
            top -= previous.getHeight() + (8+8*Style.GAP.value)*dp;
            drawBlock(canvas, previous, top, false);
        }
        for (int i = active + 1; i < lines.size() && (Style.LINES.value==3 || i-active<=Style.LINES.value) && bottom < getHeight(); i++) {
            StaticLayout next = block(i);
            bottom += (8+8*Style.GAP.value)*dp;
            drawBlock(canvas, next, bottom, false);
            bottom += next.getHeight();
        }
        if (shift != 0 && remaining > 0) postInvalidateOnAnimation();
    }
}
