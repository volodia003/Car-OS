package app.ray.player.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Crisp vector transport icons drawn via Canvas (works cleanly on Android 4.4 without Unicode glyphs).
 */
public final class IconButton extends View {
    public static final int ICON_PREV = 1;
    public static final int ICON_PLAY = 2;
    public static final int ICON_PAUSE = 3;
    public static final int ICON_NEXT = 4;
    public static final int ICON_MENU = 5;
    public static final int ICON_VOL_ON = 6;
    public static final int ICON_VOL_OFF = 7;
    public static final int ICON_SHUFFLE = 8;
    public static final int ICON_REPEAT = 9;
    public static final int ICON_REPEAT_ONE = 10;
    public static final int ICON_LEFT = 11;
    public static final int ICON_RIGHT = 12;
    public static final int ICON_DOUBLE_LEFT = 13;
    public static final int ICON_DOUBLE_RIGHT = 14;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    private int icon;
    private int bgColor;
    private int fgColor;
    private int borderColor;
    private float cornerRadius;

    public IconButton(Context context, int icon, int bgColor, int fgColor, float cornerRadiusPx) {
        super(context);
        this.icon = icon;
        this.bgColor = bgColor;
        this.fgColor = fgColor;
        this.cornerRadius = cornerRadiusPx;
        bgPaint.setColor(bgColor);
        fgPaint.setColor(fgColor);
        fgPaint.setStyle(Paint.Style.FILL);
        setClickable(true);
    }

    public void setIcon(int icon) {
        if (this.icon != icon) {
            this.icon = icon;
            invalidate();
        }
    }

    public void setRadius(float px) { cornerRadius=px; invalidate(); }

    public void setBgColor(int color) {
        if (this.bgColor != color) {
            this.bgColor = color;
            bgPaint.setColor(color);
            invalidate();
        }
    }

    public void setFgColor(int color) {
        if (this.fgColor != color) {
            this.fgColor = color;
            fgPaint.setColor(color);
            invalidate();
        }
    }

    public void setBorderColor(int color) {
        if (this.borderColor != color) {
            this.borderColor = color;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        rect.set(0f, 0f, w, h);
        c.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint);

        if (borderColor != 0) {
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density));
            strokePaint.setColor(borderColor);
            c.drawRoundRect(new RectF(1f, 1f, w - 1f, h - 1f), cornerRadius, cornerRadius, strokePaint);
        }

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float s = Math.min(w, h) * 0.24f;

        if (isPressed()) {
            Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
            dim.setColor(0x33FFFFFF);
            c.drawRoundRect(rect, cornerRadius, cornerRadius, dim);
        }

        switch (icon) {
            case ICON_PLAY: {
                float ox = s * 0.14f;
                path.reset();
                path.moveTo(cx - s * 0.72f + ox, cy - s * 0.96f);
                path.lineTo(cx + s * 0.96f + ox, cy);
                path.lineTo(cx - s * 0.72f + ox, cy + s * 0.96f);
                path.close();
                c.drawPath(path, fgPaint);
                break;
            }
            case ICON_PAUSE: {
                float bw = s * 0.42f;
                float gap = s * 0.30f;
                float hh = s * 0.88f;
                c.drawRoundRect(new RectF(cx - gap * 0.5f - bw, cy - hh, cx - gap * 0.5f, cy + hh), 4f, 4f, fgPaint);
                c.drawRoundRect(new RectF(cx + gap * 0.5f, cy - hh, cx + gap * 0.5f + bw, cy + hh), 4f, 4f, fgPaint);
                break;
            }
            case ICON_PREV: {
                float barW = s * 0.24f;
                float hh = s * 0.72f;
                c.drawRoundRect(new RectF(cx - s * 0.88f, cy - hh, cx - s * 0.88f + barW, cy + hh), 3f, 3f, fgPaint);
                path.reset();
                path.moveTo(cx - s * 0.52f, cy);
                path.lineTo(cx + s * 0.42f, cy - hh);
                path.lineTo(cx + s * 0.42f, cy + hh);
                path.close();
                c.drawPath(path, fgPaint);
                path.reset();
                path.moveTo(cx + s * 0.24f, cy);
                path.lineTo(cx + s * 1.06f, cy - hh);
                path.lineTo(cx + s * 1.06f, cy + hh);
                path.close();
                c.drawPath(path, fgPaint);
                break;
            }
            case ICON_NEXT: {
                float barW = s * 0.24f;
                float hh = s * 0.72f;
                c.drawRoundRect(new RectF(cx + s * 0.88f - barW, cy - hh, cx + s * 0.88f, cy + hh), 3f, 3f, fgPaint);
                path.reset();
                path.moveTo(cx + s * 0.52f, cy);
                path.lineTo(cx - s * 0.42f, cy - hh);
                path.lineTo(cx - s * 0.42f, cy + hh);
                path.close();
                c.drawPath(path, fgPaint);
                path.reset();
                path.moveTo(cx - s * 0.24f, cy);
                path.lineTo(cx - s * 1.06f, cy - hh);
                path.lineTo(cx - s * 1.06f, cy + hh);
                path.close();
                c.drawPath(path, fgPaint);
                break;
            }
            case ICON_MENU: {
                float hw = s * 0.92f;
                float bh = s * 0.20f;
                float dy = s * 0.58f;
                c.drawRoundRect(new RectF(cx - hw, cy - dy - bh * 0.5f, cx + hw, cy - dy + bh * 0.5f), bh, bh, fgPaint);
                c.drawRoundRect(new RectF(cx - hw, cy - bh * 0.5f, cx + hw, cy + bh * 0.5f), bh, bh, fgPaint);
                c.drawRoundRect(new RectF(cx - hw, cy + dy - bh * 0.5f, cx + hw, cy + dy + bh * 0.5f), bh, bh, fgPaint);
                break;
            }
            case ICON_VOL_ON:
            case ICON_VOL_OFF: {
                // Speaker body
                float ox = -s * 0.22f;
                path.reset();
                path.moveTo(cx - s * 0.72f + ox, cy - s * 0.34f);
                path.lineTo(cx - s * 0.30f + ox, cy - s * 0.34f);
                path.lineTo(cx + s * 0.18f + ox, cy - s * 0.78f);
                path.lineTo(cx + s * 0.18f + ox, cy + s * 0.78f);
                path.lineTo(cx - s * 0.30f + ox, cy + s * 0.34f);
                path.lineTo(cx - s * 0.72f + ox, cy + s * 0.34f);
                path.close();
                c.drawPath(path, fgPaint);

                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeCap(Paint.Cap.ROUND);
                strokePaint.setStrokeWidth(Math.max(2f, s * 0.18f));
                strokePaint.setColor(fgColor);
                if (icon == ICON_VOL_ON) {
                    float r1 = s * 0.42f;
                    float r2 = s * 0.78f;
                    float wx = cx + s * 0.14f + ox;
                    c.drawArc(new RectF(wx - r1, cy - r1, wx + r1, cy + r1), -42f, 84f, false, strokePaint);
                    c.drawArc(new RectF(wx - r2, cy - r2, wx + r2, cy + r2), -42f, 84f, false, strokePaint);
                } else {
                    float x1 = cx + s * 0.42f + ox;
                    float x2 = cx + s * 1.02f + ox;
                    c.drawLine(x1, cy - s * 0.32f, x2, cy + s * 0.32f, strokePaint);
                    c.drawLine(x2, cy - s * 0.32f, x1, cy + s * 0.32f, strokePaint);
                }
                break;
            }
            case ICON_SHUFFLE: {
                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeCap(Paint.Cap.ROUND);
                strokePaint.setStrokeJoin(Paint.Join.ROUND);
                strokePaint.setStrokeWidth(Math.max(2f, s * 0.18f));
                strokePaint.setColor(fgColor);
                float lx = cx - s * 0.88f;
                float rx = cx + s * 0.88f;
                float ty = cy - s * 0.46f;
                float by = cy + s * 0.46f;
                // Crossing paths
                path.reset();
                path.moveTo(lx, ty);
                path.lineTo(cx - s * 0.35f, ty);
                path.lineTo(cx + s * 0.35f, by);
                path.lineTo(rx, by);
                c.drawPath(path, strokePaint);
                path.reset();
                path.moveTo(lx, by);
                path.lineTo(cx - s * 0.35f, by);
                path.lineTo(cx + s * 0.35f, ty);
                path.lineTo(rx, ty);
                c.drawPath(path, strokePaint);
                // Arrowheads
                float ah = s * 0.24f;
                c.drawLine(rx - ah, ty - ah, rx, ty, strokePaint);
                c.drawLine(rx - ah, ty + ah, rx, ty, strokePaint);
                c.drawLine(rx - ah, by - ah, rx, by, strokePaint);
                c.drawLine(rx - ah, by + ah, rx, by, strokePaint);
                break;
            }
            case ICON_REPEAT:
            case ICON_REPEAT_ONE: {
                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeCap(Paint.Cap.ROUND);
                strokePaint.setStrokeJoin(Paint.Join.ROUND);
                strokePaint.setStrokeWidth(Math.max(2f, s * 0.18f));
                strokePaint.setColor(fgColor);
                float lx = cx - s * 0.78f;
                float rx = cx + s * 0.78f;
                float ty = cy - s * 0.42f;
                float by = cy + s * 0.42f;
                float ah = s * 0.24f;
                // Top arrow (left -> right)
                path.reset();
                path.moveTo(lx, cy - s * 0.06f);
                path.lineTo(lx, ty);
                path.lineTo(rx, ty);
                c.drawPath(path, strokePaint);
                c.drawLine(rx - ah, ty - ah, rx, ty, strokePaint);
                c.drawLine(rx - ah, ty + ah, rx, ty, strokePaint);
                // Bottom arrow (right -> left)
                path.reset();
                path.moveTo(rx, cy + s * 0.06f);
                path.lineTo(rx, by);
                path.lineTo(lx, by);
                c.drawPath(path, strokePaint);
                c.drawLine(lx + ah, by - ah, lx, by, strokePaint);
                c.drawLine(lx + ah, by + ah, lx, by, strokePaint);
                if (icon == ICON_REPEAT_ONE) {
                    Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
                    txt.setColor(fgColor);
                    txt.setTextAlign(Paint.Align.CENTER);
                    txt.setFakeBoldText(true);
                    txt.setTextSize(s * 0.76f);
                    Paint.FontMetrics fm = txt.getFontMetrics();
                    c.drawText("1", cx, cy - (fm.ascent + fm.descent) * 0.5f, txt);
                }
                break;
            }
            case ICON_LEFT:
            case ICON_RIGHT:
            case ICON_DOUBLE_LEFT:
            case ICON_DOUBLE_RIGHT: {
                boolean paired = icon == ICON_DOUBLE_LEFT || icon == ICON_DOUBLE_RIGHT;
                int dir = icon == ICON_RIGHT || icon == ICON_DOUBLE_RIGHT ? 1 : -1;
                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeCap(Paint.Cap.ROUND);
                strokePaint.setStrokeJoin(Paint.Join.ROUND);
                strokePaint.setStrokeWidth(Math.max(2f, s * .21f));
                strokePaint.setColor(fgColor);
                path.reset();
                for (int i = 0; i < (paired ? 2 : 1); i++) {
                    float x = cx + (paired ? (i - .5f) * s * .78f : 0f);
                    path.moveTo(x - dir*s*.25f, cy - s*.54f);
                    path.lineTo(x + dir*s*.28f, cy);
                    path.lineTo(x - dir*s*.25f, cy + s*.54f);
                }
                c.drawPath(path,strokePaint);
                break;
            }
        }
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }
}
