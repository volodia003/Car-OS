package app.ray.player.ui.components;

import app.ray.player.core.Theme;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Crisp vector circular call buttons (Answer / Hang up) for the redesigned incoming call screen.
 */
public final class CallButton extends View {
    public static final int ANSWER = 1;
    public static final int HANGUP = 2;

    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint press = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final int kind;

    public CallButton(Context context, int kind) {
        super(context);
        this.kind = kind;
        bg.setColor(kind == ANSWER ? Theme.CALL_GREEN : Theme.CALL_RED);
        fg.setColor(0xFFFFFFFF);
        fg.setStyle(Paint.Style.STROKE);
        fg.setStrokeWidth(5f);
        fg.setStrokeCap(Paint.Cap.ROUND);
        press.setColor(0x33FFFFFF);
        setClickable(true);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w * 0.5f, cy = h * 0.5f;
        float r = Math.min(w, h) * 0.48f;
        c.drawCircle(cx, cy, r, bg);
        if (isPressed()) c.drawCircle(cx, cy, r, press);

        float s = r * 0.48f;
        path.reset();
        if (kind == ANSWER) {
            // Clean handset curve rotated upwards
            rect.set(cx - s, cy - s * 0.65f, cx + s, cy + s * 0.95f);
            c.drawArc(rect, 210f, 120f, false, fg);
        } else {
            // Clean handset curve rotated downwards (hang up)
            rect.set(cx - s * 1.08f, cy - s * 0.25f, cx + s * 1.08f, cy + s * 1.35f);
            c.drawArc(rect, 205f, 130f, false, fg);
        }
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }
}
