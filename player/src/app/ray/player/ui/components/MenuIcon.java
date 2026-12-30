package app.ray.player.ui.components;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.widget.TextView;
import app.ray.player.core.UiFactory;

public final class MenuIcon extends Drawable {
    public enum Kind { MUSIC, APPS, SETTINGS, SOUND, STYLE, WHEEL, MEDIA, PHONE, SYSTEM, NIGHT }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Kind kind;

    public static void attach(TextView view, Kind kind) {
        MenuIcon icon = new MenuIcon(kind, view.getCurrentTextColor());
        int size = UiFactory.dp(view.getContext(), 24);
        icon.setBounds(0,0,size,size);
        view.setCompoundDrawables(icon,null,null,null);
        view.setCompoundDrawablePadding(UiFactory.dp(view.getContext(),12));
    }
    private MenuIcon(Kind kind, int color) {
        this.kind = kind;
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.8f);
        p.setStrokeCap(Paint.Cap.ROUND);
    }
    @Override public void draw(Canvas c) {
        c.save();
        c.translate(getBounds().left,getBounds().top);
        c.scale(getBounds().width()/24f,getBounds().height()/24f);
        switch (kind) {
            case MUSIC:
                c.drawCircle(6,17,3,p); c.drawCircle(17,15,3,p);
                c.drawLines(new float[]{9,17,9,6,9,6,20,3,20,3,20,15},p); break;
            case APPS:
                for(int x=3;x<20;x+=10) for(int y=3;y<20;y+=10) c.drawRect(x,y,x+7,y+7,p);
                break;
            case SETTINGS:
                c.drawCircle(12,12,7,p); c.drawCircle(12,12,3,p);
                for(int i=0;i<8;i++){c.drawLine(12,2,12,5,p); c.rotate(45,12,12);}
                break;
            case SOUND:
                for(int i=0;i<5;i++){int h=i==2?9:i%2==1?6:3; c.drawLine(4+i*4,12-h,4+i*4,12+h,p);}
                break;
            case STYLE:
                c.drawCircle(12,12,9,p);
                p.setStyle(Paint.Style.FILL); c.drawArc(new RectF(3,3,21,21),90,180,true,p); p.setStyle(Paint.Style.STROKE);
                break;
            case WHEEL:
                c.drawCircle(12,12,10,p); c.drawCircle(12,12,3,p);
                c.drawLines(new float[]{2,10,9,12,15,12,22,10,12,15,12,22},p); break;
            case MEDIA:
                c.drawRect(3,4,21,20,p); c.drawCircle(8,9,1,p);
                c.drawLines(new float[]{3,18,9,13,9,13,12,16,12,16,17,10,17,10,21,14},p); break;
            case PHONE:
                c.drawRoundRect(new RectF(6,2,18,22),2,2,p); c.drawLine(11,19,13,19,p); break;
            case SYSTEM:
                c.drawRect(2,4,22,17,p); c.drawLine(8,21,16,21,p); c.drawLine(12,17,12,21,p); break;
            case NIGHT:
                Path moon = new Path(); moon.moveTo(10,3); moon.cubicTo(6,12,14,18,21,15);
                moon.cubicTo(14,29,-7,11,10,3); c.drawPath(moon,p); break;
        }
        c.restore();
    }
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    @Override public void setAlpha(int a){p.setAlpha(a); invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f); invalidateSelf();}
}
