package app.ray.player.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * Sleek vertical equalizer slider with glowing emerald level bar (touch-friendly for 800x480).
 */
public final class EqSlider extends View {
    public interface OnChangeListener {
        void onChanged(float value); // -1.0 .. +1.0
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint midLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int accent = 0xFFE03A3E;
    private float value; // -1..+1
    private OnChangeListener listener;

    public EqSlider(Context context) {
        super(context);
        track.setColor(0xFF212830);
        fill.setColor(accent);
        thumb.setColor(0xFFF2F5F7);
        midLine.setColor(0x44FFFFFF);
        midLine.setStrokeWidth(2f);
    }

    public void setAccent(int color) {
        this.accent = color;
        fill.setColor(color);
        invalidate();
    }

    public void setOnChangeListener(OnChangeListener listener) {
        this.listener = listener;
    }

    public void setValue(float v) {
        float clamped = Math.max(-1f, Math.min(1f, v));
        if (Math.abs(clamped - value) > 0.005f) {
            value = clamped;
            invalidate();
        }
    }

    public float thumbY() {
        return getHeight() * .5f - value * (getHeight() * .5f - 22f);
    }

    public float getValue() {
        return value;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_UP) {
            getParent().requestDisallowInterceptTouchEvent(true);
            float pad = 22f;
            float h = Math.max(1f, getHeight() - pad * 2f);
            float norm = 1f - Math.max(0f, Math.min(1f, (e.getY() - pad) / h));
            float next = (Math.round(norm * 6f) - 3) / 3f;
            if (next == value) return true;
            value = next;
            invalidate();
            if (listener != null) listener.onChanged(value);
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w * 0.5f;
        float pad = 22f;
        float top = pad;
        float bot = h - pad;
        float mid = (top + bot) * 0.5f;
        float tw = 12f;

        // Zero center guide line
        c.drawLine(cx - 22f, mid, cx + 22f, mid, midLine);

        // Background track
        rect.set(cx - tw * 0.5f, top, cx + tw * 0.5f, bot);
        c.drawRoundRect(rect, tw * 0.5f, tw * 0.5f, track);

        // Active emerald bar from center to value
        float yVal = thumbY();
        rect.set(cx - tw * 0.5f, Math.min(mid, yVal), cx + tw * 0.5f, Math.max(mid, yVal));
        c.drawRoundRect(rect, tw * 0.5f, tw * 0.5f, fill);

        // Crisp thumb knob
        c.drawCircle(cx, yVal, 15f, thumb);
        fill.setColor(accent);
        c.drawCircle(cx, yVal, 6f, fill);
    }
}
