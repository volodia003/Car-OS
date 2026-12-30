package app.ray.player.ui.components;

import app.ray.player.core.Theme;

import app.ray.player.core.ThemeTokens;
import app.ray.player.core.Style;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/**
 * Full-height touch-friendly vertical volume indicator/slider for the left rail
 * with smooth 60fps fill interpolation and subtle active-bar pulse animation.
 */
public final class VolumeBar extends View {
    public interface OnVolumeChangeListener {
        void onVolumeChanged(int volume);
    }

    public interface OnTripleTapListener {
        void onTripleTap();
    }

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private final Paint digits=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int max = 15;
    private int current = 10;
    private boolean muted;
    private int accent = 0xFFE03A3E;
    private float displayRatio = 10f / 15f;
    private float targetRatio = 10f / 15f;
    private float activeGlow = 0f; // 0..1 expands bar slightly & highlights label on change
    private long lastFrameMs;
    private float dragStartY;
    private int dragStartVol;
    private boolean dragging;
    private int tapCount;
    private long lastTapMs;
    private OnVolumeChangeListener listener;
    private OnTripleTapListener tripleTapListener;

    public VolumeBar(Context context) {
        super(context);
        bgPaint.setColor(0xFF151B20);
        trackPaint.setColor(0xFF222A33);
        fillPaint.setColor(accent);
    }

    public void setOnVolumeChangeListener(OnVolumeChangeListener l) {
        this.listener = l;
    }

    public void setOnTripleTapListener(OnTripleTapListener l) {
        this.tripleTapListener = l;
    }

    public void setAccent(int color) {
        this.accent = Style.color(Style.BAR.value,color);
        invalidate();
    }

    public void setState(int current, int max, boolean muted) {
        // Preserve the finger position until release even if an old status arrives.
        if (dragging && this.max == max && !muted) return;
        int nextCur = Math.max(0, Math.min(max, current));
        int nextMax = Math.max(1, max);
        boolean changed = (nextCur != this.current || this.muted != muted || this.max != nextMax);
        this.current = nextCur;
        this.max = nextMax;
        this.muted = muted;
        this.targetRatio = muted ? 0f : (this.current / (float) this.max);
        if (dragging) {
            this.displayRatio = this.targetRatio;
        }
        if (changed) {
            this.activeGlow = 1f;
            this.lastFrameMs = SystemClock.uptimeMillis();
        }
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        float d = getResources().getDisplayMetrics().density;
        float pad = 10f * d;
        float top = pad;
        float bot = Math.max(top + 1f, getHeight() - pad);
        if (a == MotionEvent.ACTION_DOWN) {
            // Automotive safety: ignore blind taps — require intentional relative drag!
            dragStartY = e.getY();
            dragStartVol = current;
            dragging = false;
            return true;
        } else if (a == MotionEvent.ACTION_MOVE) {
            float dy = dragStartY - e.getY();
            if (!dragging && Math.abs(dy) < 10f * d) return true;
            dragging = true;
            activeGlow = 1f;
            lastFrameMs = SystemClock.uptimeMillis();
            float range = Math.max(40f * d, bot - top);
            int delta = Math.round((dy / range) * max);
            int next = Math.max(0, Math.min(max, dragStartVol + delta));
            if (next != current || muted) {
                current = next;
                muted = false;
                targetRatio = current / (float) max;
                displayRatio = targetRatio;
                invalidate();
                if (listener != null) listener.onVolumeChanged(current);
            }
            return true;
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (a == MotionEvent.ACTION_UP && !dragging && tripleTapListener != null) {
                long now = SystemClock.uptimeMillis();
                if (now - lastTapMs < 850) {
                    tapCount++;
                } else {
                    tapCount = 1;
                }
                lastTapMs = now;
                if (tapCount >= 3) {
                    tapCount = 0;
                    tripleTapListener.onTripleTap();
                }
            }
            dragging = false;
            lastFrameMs = SystemClock.uptimeMillis();
            invalidate();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        long now = SystemClock.uptimeMillis();
        float dt = lastFrameMs == 0 ? 0.016f : Math.min(0.05f, Math.max(0.004f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;

        if(!Style.MOTION.on()){displayRatio=targetRatio;activeGlow=0;}
        boolean animating = false;
        float diff = targetRatio - displayRatio;
        if (Math.abs(diff) > 0.003f) {
            float factor = 1f - (float) Math.exp(-18f * dt);
            displayRatio += diff * factor;
            animating = true;
        } else {
            displayRatio = targetRatio;
        }

        if (!dragging && activeGlow > 0.01f) {
            activeGlow = Math.max(0f, activeGlow - dt * 2.8f);
            animating = true;
        } else if (!dragging) {
            activeGlow = 0f;
        }

        float d = getResources().getDisplayMetrics().density;
        float r = ThemeTokens.R_BTN * d; // Unified ThemeTokens.R_BTN = 16dp matching Menu & Mute buttons!
        rect.set(0f, 0f, w, h);
        c.drawRoundRect(rect, r, r, bgPaint);

        // Equal inset on top, bottom, left, and right -> wide, balanced pill slider
        float pad = 10f * d;
        float innerLeft = pad;
        float innerRight = w - pad;
        float top = pad;
        float bot = h - pad;
        if (bot <= top + 8f || innerRight <= innerLeft + 8f) return;

        float innerR = ThemeTokens.R_VOL_INNER * d; // Concentric inside 16dp outer container
        float glowBoost = 2f * d * activeGlow;
        rect.set(
            Math.max(4f * d, innerLeft - glowBoost),
            Math.max(4f * d, top - glowBoost),
            Math.min(w - 4f * d, innerRight + glowBoost),
            Math.min(h - 4f * d, bot + glowBoost)
        );
        c.drawRoundRect(rect, innerR, innerR, trackPaint);

        float ratio = Math.max(0f, Math.min(1f, displayRatio));
        if (ratio > 0.002f) {
            float fillH = (bot - top) * ratio;
            float fillTop = bot - fillH;
            fillPaint.setColor(muted ? 0xFF56626B : accent);
            rect.set(
                Math.max(4f * d, innerLeft - glowBoost),
                fillTop,
                Math.min(w - 4f * d, innerRight + glowBoost),
                Math.min(h - 4f * d, bot + glowBoost)
            );
            c.drawRoundRect(rect, Math.min(innerR, fillH * 0.5f), Math.min(innerR, fillH * 0.5f), fillPaint);
        }

        if (Style.DIGITS.on()) {
            Paint text = digits;
            text.setTextSize(19*d);
            text.setTypeface(Style.type());
            text.setTextAlign(Paint.Align.CENTER);
            text.setColor(0xDB000000);
            c.drawCircle(w/2f,h/2f,18*d,text);
            text.setColor(0xffffffff);
            c.drawText(String.valueOf(current),w/2f,h/2f-(text.ascent()+text.descent())/2,text);
        }
        if (animating) {
            postInvalidateOnAnimation();
        }
    }
}
