package app.ray.player.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * Lightweight animated Spotify/CarPlay-style disc + equalizer card (pure Canvas, zero bitmaps).
 */
public final class ArtView extends View {
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cardRect = new RectF();
    private final RectF barRect = new RectF();

    private int accent = 0xFFE03A3E;
    private boolean playing;
    private float phase;
    private int lastW, lastH;
    private int lastAccent;

    public ArtView(Context context) {
        super(context);
        cardPaint.setColor(0xFF1A2026);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(3f);
        barPaint.setColor(accent);
    }

    public void setAccent(int color) {
        if (this.accent != color) {
            this.accent = color;
            lastAccent = 0; // force shader rebuild
            invalidate();
        }
    }

    public void setPlaying(boolean playing) {
        if (this.playing != playing) {
            this.playing = playing;
            invalidate();
        }
    }

    public void tick(float dt) {
        if (!playing) return;
        phase += dt * 3.6f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int kind=app.ray.player.core.Style.EMPTY.value;
        if(kind!=0){
            PlayerArt.badge(c,getWidth(),getHeight(),kind==2,getContext());
            return;
        }
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float radius = Math.min(w, h) * 0.42f;

        if (w != lastW || h != lastH || lastAccent != accent) {
            lastW = w;
            lastH = h;
            lastAccent = accent;
            int rgb = accent & 0x00FFFFFF;
            glowPaint.setShader(new RadialGradient(
                cx, cy, radius * 1.45f,
                new int[]{(0x66 << 24) | rgb, (0x20 << 24) | rgb, 0x001A2026},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
            ));
        }

        cardRect.set(4f, 4f, w - 4f, h - 4f);
        c.drawRoundRect(cardRect, 24f, 24f, cardPaint);

        if (playing) {
            c.drawCircle(cx, cy, radius * (1.28f + 0.08f * (float) Math.sin(phase)), glowPaint);
        }

        int rgb = accent & 0x00FFFFFF;
        ringPaint.setColor(playing ? ((0x99 << 24) | rgb) : 0x33FFFFFF);
        c.drawCircle(cx, cy, radius * 0.88f, ringPaint);
        ringPaint.setColor(playing ? ((0x44 << 24) | rgb) : 0x1AFFFFFF);
        c.drawCircle(cx, cy, radius * 0.68f, ringPaint);

        // 5-bar equalizer in center
        int bars = 5;
        float bw = radius * 0.14f;
        float gap = radius * 0.09f;
        float totalW = bars * bw + (bars - 1) * gap;
        float startX = cx - totalW * 0.5f;
        float maxH = radius * 0.78f;

        barPaint.setColor(playing ? accent : 0xFF56626B);
        for (int i = 0; i < bars; i++) {
            float factor;
            if (playing) {
                factor = 0.28f + 0.68f * (0.5f + 0.5f * (float) Math.sin(phase * 1.15f + i * 1.05f));
            } else {
                factor = (i == 2) ? 0.42f : (i == 1 || i == 3) ? 0.28f : 0.18f;
            }
            float bh = maxH * factor;
            float left = startX + i * (bw + gap);
            float top = cy - bh * 0.5f;
            barRect.set(left, top, left + bw, top + bh);
            c.drawRoundRect(barRect, bw * 0.5f, bw * 0.5f, barPaint);
        }
    }
}
