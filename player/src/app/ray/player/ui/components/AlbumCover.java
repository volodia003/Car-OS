package app.ray.player.ui.components;

import android.graphics.*;

public final class AlbumCover {
    private AlbumCover() {}

    public static Bitmap rounded(Bitmap src, int radiusPx, int targetW, int targetH) {
        if (src == null || targetW <= 0 || targetH <= 0) return src;
        try {
            Bitmap out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float scale = Math.max(targetW / (float) src.getWidth(), targetH / (float) src.getHeight());
            float dx = (targetW - src.getWidth() * scale) * 0.5f;
            float dy = (targetH - src.getHeight() * scale) * 0.5f;
            Matrix m = new Matrix();
            m.setScale(scale, scale);
            m.postTranslate(dx, dy);
            shader.setLocalMatrix(m);
            paint.setShader(shader);
            float r = radiusPx;
            canvas.drawRoundRect(new RectF(0, 0, targetW, targetH), r, r, paint);
            return out;
        } catch (Throwable ignored) {
            return src;
        }
    }

}
