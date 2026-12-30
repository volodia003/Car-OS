package app.ray.player.ui.components;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Vector record sleeve for USB files without artwork. */
public final class UsbArtwork extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Shader vinyl = new SweepGradient(112, 62,
        new int[]{0xff111117,0xff444451,0xff16161c,0xff09090c,0xff383842,0xff111117}, null);
    private int accent;
    private LinearGradient sleeve;

    public UsbArtwork(Context context) { super(context); }

    public void tint(int color) {
        accent = color;
        sleeve = new LinearGradient(0, 0, 110, 122, Color.WHITE, color, Shader.TileMode.CLAMP);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        int kind=app.ray.player.core.Style.EMPTY.value;
        if(kind!=0){
            PlayerArt.badge(c,getWidth(),getHeight(),kind==2,getContext());
            return;
        }
        float s = Math.min(getWidth()/176f, getHeight()/124f);
        c.save();
        c.translate((getWidth()-176*s)/2, (getHeight()-124*s)/2);
        c.scale(s,s);
        p.setShader(vinyl);
        c.drawCircle(112,62,60,p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(0x20ffffff);
        for (int r=24; r<=60; r+=4) c.drawCircle(112,62,r,p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(accent);
        c.drawCircle(112,62,20,p);
        p.setColor(0xff141418);
        c.drawCircle(112,62,4,p);
        rect.set(4,3,106,121);
        p.setShader(sleeve);
        c.drawRoundRect(rect,10,10,p);
        p.setShader(null);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(4);
        p.setColor(0xe5101016);
        for(int i=0;i<13;i++) {
            float h = 4 + (float)(Math.abs(Math.sin(i*1.35))*Math.sin(i*Math.PI/12)*30);
            c.drawLine(19+i*6,62-h,19+i*6,62+h,p);
        }
        c.restore();
    }
}
