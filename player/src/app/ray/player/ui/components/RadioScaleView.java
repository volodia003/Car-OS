package app.ray.player.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import app.ray.player.core.RadioBand;

/**
 * Interactive horizontal automotive FM/AM tuning scale (Ford SYNC / MBUX / CarPlay inspired).
 * Draws major/minor frequency ticks, labels, preset dots, and a centered glowing accent needle.
 * Supports smooth horizontal touch scrubbing snapped to 0.1 MHz (FM) or 9 kHz (AM).
 */
public final class RadioScaleView extends View {
    public interface OnTuneListener {
        void onPreview(int freq);
        void onFreqChanged(int freq);
    }

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint majorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint minorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint needlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int bandIdx = 0; // 0/1 = FM (8750..10800), 2 = AM (531..1620)
    private int freq = 10170;
    private int[] presets = new int[0];
    private int accent = 0xFFE03A3E;
    private OnTuneListener listener;

    private float dragStartX;
    private int dragStartFreq;
    private boolean dragging;

    public RadioScaleView(Context context) {
        super(context);
        float d = context.getResources().getDisplayMetrics().density;
        bgPaint.setColor(0xFF0E1216);
        majorPaint.setColor(0x99FFFFFF);
        majorPaint.setStrokeWidth(Math.max(1.5f, 1.5f * d));
        minorPaint.setColor(0x38FFFFFF);
        minorPaint.setStrokeWidth(Math.max(1f, d));
        textPaint.setColor(0x99FFFFFF);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(14f * d);
        needlePaint.setStrokeWidth(Math.max(2.5f, 2.5f * d));
        needlePaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setStyle(Paint.Style.FILL);
        dotPaint.setStyle(Paint.Style.FILL);
    }

    public void setOnTuneListener(OnTuneListener listener) {
        this.listener = listener;
    }

    public void setState(int bandIdx, int freq, int[] presets, int accent) {
        this.bandIdx = bandIdx;
        this.freq = freq;
        this.presets = presets != null ? presets : new int[0];
        this.accent = accent;
        invalidate();
    }

    private int spanVisible() { return bandIdx == 2 ? 270 : 400; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float width = Math.max(1, getWidth());
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            dragStartX = x;
            dragStartFreq = freq;
            dragging = false;
        } else if (action == MotionEvent.ACTION_CANCEL) {
            freq = dragStartFreq;
            if (listener != null) listener.onPreview(freq);
            invalidate();
        } else if (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
            if (Math.abs(x - dragStartX) > 6 * getResources().getDisplayMetrics().density) dragging = true;
            if (!dragging && action == MotionEvent.ACTION_MOVE) return true;
            float dx = dragging ? dragStartX - x : x - width / 2;
            freq = RadioBand.snap(bandIdx, dragStartFreq + Math.round(dx * spanVisible() / width));
            invalidate();
            if (listener != null) {
                if (action == MotionEvent.ACTION_UP) listener.onFreqChanged(freq);
                else listener.onPreview(freq);
            }
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float r = 14f * d;
        rect.set(0f, 0f, w, h);
        c.drawRoundRect(rect, r, r, bgPaint);

        c.save();
        c.clipRect(4f * d, 0f, w - 4f * d, h);

        float cx = w * 0.5f;
        float pxPerUnit = w / (float) spanVisible();
        float tickBaseY = h * 0.62f;
        int minF = RadioBand.min(bandIdx);
        int maxF = RadioBand.max(bandIdx);
        int step = RadioBand.step(bandIdx);
        int majorStep = bandIdx == 2 ? 90 : 100; // FM major tick every 1.0 MHz

        int startF = Math.max(minF, ((freq - spanVisible()) / step) * step);
        int endF = Math.min(maxF, ((freq + spanVisible()) / step) * step);

        for (int f = startF; f <= endF; f += step) {
            float x = cx + (f - freq) * pxPerUnit;
            if (x < -30f || x > w + 30f) continue;

            boolean isMajor = f % majorStep == 0;
            float distNorm = Math.min(1f, Math.abs(x - cx) / (w * 0.52f));
            int alpha = Math.round((1f - distNorm * 0.72f) * 255f);

            if (isMajor) {
                majorPaint.setAlpha(Math.round(alpha * 0.75f));
                c.drawLine(x, tickBaseY - 22f * d, x, tickBaseY, majorPaint);
                textPaint.setAlpha(Math.round(alpha * 0.72f));
                String lbl = bandIdx == 2 ? String.valueOf(f) : String.valueOf(f / 100);
                c.drawText(lbl, x, tickBaseY + 18f * d, textPaint);
            } else {
                minorPaint.setAlpha(Math.round(alpha * 0.35f));
                c.drawLine(x, tickBaseY - 11f * d, x, tickBaseY, minorPaint);
            }
        }

        // Preset station dots along the upper band
        dotPaint.setColor(accent);
        for (int pf : presets) {
            if (pf < minF || pf > maxF) continue;
            float x = cx + (pf - freq) * pxPerUnit;
            if (x < 8f || x > w - 8f) continue;
            boolean activeDot = (pf == freq);
            dotPaint.setAlpha(activeDot ? 255 : 150);
            c.drawCircle(x, tickBaseY - 30f * d, (activeDot ? 4f : 2.8f) * d, dotPaint);
        }

        c.restore();

        // Centered glowing accent needle
        glowPaint.setColor((accent & 0x00FFFFFF) | 0x2E000000);
        rect.set(cx - 5f * d, 8f * d, cx + 5f * d, tickBaseY + 3f*d);
        c.drawRoundRect(rect, 5f * d, 5f * d, glowPaint);

        needlePaint.setColor(accent);
        c.drawLine(cx, 10f * d, cx, tickBaseY + 2f*d, needlePaint);
    }
}
