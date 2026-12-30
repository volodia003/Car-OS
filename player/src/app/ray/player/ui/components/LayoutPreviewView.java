package app.ray.player.ui.components;

import app.ray.player.core.Theme;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Crisp Canvas miniature preview of each home screen layout (drawn in live theme colors).
 */
public final class LayoutPreviewView extends View {
    private final int layoutId;
    private int accent = 0xFF1456CC;
    private boolean selected;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public LayoutPreviewView(Context context, int layoutId) {
        super(context);
        this.layoutId = layoutId;
    }

    public void setStyle(int accent, boolean selected) {
        this.accent = accent;
        this.selected = selected;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float r = Math.min(w, h) * 0.10f;
        float pad = 6f;

        // Outer screen background
        rect.set(2, 2, w - 2, h - 2);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF000000);
        c.drawRoundRect(rect, r, r, paint);

        // Left rail mini
        float railW = w * 0.11f;
        rect.set(pad, pad, pad + railW, h - pad);
        paint.setColor(0xFF101218);
        c.drawRoundRect(rect, 5f, 5f, paint);

        // Accent volume bar inside mini rail
        float vW = railW * 0.34f;
        float vX = pad + (railW - vW) * 0.5f;
        rect.set(vX, h * 0.45f, vX + vW, h - pad - 14f);
        paint.setColor(accent);
        c.drawRoundRect(rect, 4f, 4f, paint);

        float cx = pad + railW + 7f;
        float cw = w - cx - pad;
        float topY = pad;
        float ctrlH = h * 0.24f;
        float cardH = h - pad * 2 - ctrlH - 7f;

        if (layoutId == Theme.LAYOUT_MINIMAL) {
            // Card with visualizer square on left + text lines
            rect.set(cx, topY, cx + cw, topY + cardH);
            paint.setColor(0xFF181A20);
            c.drawRoundRect(rect, 8f, 8f, paint);

            float sq = Math.min(cardH - 14f, cw * 0.34f);
            float sy = topY + (cardH - sq) * 0.5f;
            rect.set(cx + 8f, sy, cx + 8f + sq, sy + sq);
            paint.setColor(0xFF232630);
            c.drawRoundRect(rect, 6f, 6f, paint);
            paint.setColor(accent);
            c.drawCircle(cx + 8f + sq * 0.5f, sy + sq * 0.5f, sq * 0.28f, paint);

            float tx = cx + sq + 16f;
            float tw = cx + cw - tx - 10f;
            rect.set(tx, topY + cardH * 0.35f, tx + tw * 0.9f, topY + cardH * 0.35f + 7f);
            paint.setColor(0xFFFFFFFF);
            c.drawRoundRect(rect, 3f, 3f, paint);
            rect.set(tx, topY + cardH * 0.57f, tx + tw * 0.6f, topY + cardH * 0.57f + 5f);
            paint.setColor(0xFF8A93A0);
            c.drawRoundRect(rect, 3f, 3f, paint);

            drawMiniTransport(c, cx, topY + cardH + 7f, cw, ctrlH);
        } else if (layoutId == Theme.LAYOUT_DRIVER_FOCUS) {
            // Clean full-width text card (NO animated square!)
            rect.set(cx, topY, cx + cw, topY + cardH);
            paint.setColor(0xFF181A20);
            c.drawRoundRect(rect, 8f, 8f, paint);

            float tx = cx + 12f;
            float tw = cw - 24f;
            rect.set(tx, topY + cardH * 0.28f, tx + tw * 0.85f, topY + cardH * 0.28f + 10f);
            paint.setColor(0xFFFFFFFF);
            c.drawRoundRect(rect, 4f, 4f, paint);
            rect.set(tx, topY + cardH * 0.52f, tx + tw * 0.52f, topY + cardH * 0.52f + 6f);
            paint.setColor(0xFF8A93A0);
            c.drawRoundRect(rect, 3f, 3f, paint);

            // Subtle accent bar at bottom of card
            rect.set(tx, topY + cardH - 12f, tx + tw * 0.45f, topY + cardH - 8f);
            paint.setColor(accent);
            c.drawRoundRect(rect, 2f, 2f, paint);

            drawMiniTransport(c, cx, topY + cardH + 7f, cw, ctrlH);
        } else {
            // Split Dashboard: player left + info/tiles right
            float lw = cw * 0.56f;
            float rx = cx + lw + 6f;
            float rw = cx + cw - rx;

            // Left player card
            rect.set(cx, topY, cx + lw, topY + cardH);
            paint.setColor(0xFF181A20);
            c.drawRoundRect(rect, 8f, 8f, paint);
            rect.set(cx + 8f, topY + cardH * 0.32f, cx + lw - 10f, topY + cardH * 0.32f + 8f);
            paint.setColor(0xFFFFFFFF);
            c.drawRoundRect(rect, 3f, 3f, paint);
            rect.set(cx + 8f, topY + cardH * 0.56f, cx + lw * 0.65f, topY + cardH * 0.56f + 5f);
            paint.setColor(0xFF8A93A0);
            c.drawRoundRect(rect, 2f, 2f, paint);

            // Right top info card (time/date)
            float topRightH = cardH * 0.52f;
            rect.set(rx, topY, rx + rw, topY + topRightH);
            paint.setColor(0xFF181A20);
            c.drawRoundRect(rect, 7f, 7f, paint);
            rect.set(rx + 8f, topY + topRightH * 0.38f, rx + rw - 12f, topY + topRightH * 0.38f + 7f);
            paint.setColor(accent);
            c.drawRoundRect(rect, 3f, 3f, paint);

            // Right bottom 2 quick tiles
            float btY = topY + topRightH + 6f;
            float btH = cardH - topRightH - 6f;
            float halfW = (rw - 5f) * 0.5f;
            rect.set(rx, btY, rx + halfW, btY + btH);
            paint.setColor(0xFF232630);
            c.drawRoundRect(rect, 6f, 6f, paint);
            rect.set(rx + halfW + 5f, btY, rx + rw, btY + btH);
            c.drawRoundRect(rect, 6f, 6f, paint);

            drawMiniTransport(c, cx, topY + cardH + 7f, lw, ctrlH);
            rect.set(rx, topY + cardH + 7f, rx + rw, topY + cardH + 7f + ctrlH);
            paint.setColor(0xFF232630);
            c.drawRoundRect(rect, 6f, 6f, paint);
        }

        // Border highlight when selected
        rect.set(2, 2, w - 2, h - 2);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(selected ? 4f : 1.5f);
        paint.setColor(selected ? accent : 0x38FFFFFF);
        c.drawRoundRect(rect, r, r, paint);
    }

    private void drawMiniTransport(Canvas c, float x, float y, float w, float h) {
        float gap = 5f;
        float bw = (w - gap * 2f) / 3f;
        rect.set(x, y, x + bw, y + h);
        paint.setColor(0xFF232630);
        c.drawRoundRect(rect, 6f, 6f, paint);

        rect.set(x + bw + gap, y, x + bw * 2f + gap, y + h);
        paint.setColor(accent);
        c.drawRoundRect(rect, 6f, 6f, paint);

        rect.set(x + (bw + gap) * 2f, y, x + w, y + h);
        paint.setColor(0xFF232630);
        c.drawRoundRect(rect, 6f, 6f, paint);
    }
}
