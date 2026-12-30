package app.ray.player.ui.components;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import app.ray.player.R;
import app.ray.player.core.Style;

/** Small, pre-rendered surfaces for the T3. No blur work during playback. */
public final class PlayerArt {
    private static Bitmap car, photo, silhouette;
    private static Bitmap silhouette(Context ctx){
        if(silhouette!=null)return silhouette;
        Bitmap source=car(ctx);
        int w=source.getWidth(),h=source.getHeight();
        int[] pixels=new int[w*h];
        source.getPixels(pixels,0,w,0,0,w,h);
        for(int x=0;x<w;x++){
            int top=h,bottom=-1;
            for(int y=0;y<h;y++){
                int color=pixels[y*w+x];
                if(Color.red(color)+Color.green(color)+Color.blue(color)>86){
                    top=Math.min(y,top);bottom=y;
                }
            }
            for(int y=0;y<h;y++){
                boolean edge=y-top<3 || bottom-y<2;
                pixels[y*w+x]=bottom-top<6 || y<top || y>bottom ? 0 :
                    edge?0xffafb8c5:0xff343b45;
            }
        }
        silhouette=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        return silhouette;
    }
    private static String path="";
    private static final Paint filter=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    public static Bitmap car(Context c){
        if(car==null) car=BitmapFactory.decodeResource(c.getResources(),R.drawable.focus_splash);
        return car;
    }
    public static Bitmap custom(){
        if(!path.equals(Style.picture())){
            path=Style.picture();
            photo=path.isEmpty()?null:BitmapFactory.decodeFile(path);
        }
        return photo;
    }
    public static void fit(Canvas c,Bitmap src,int w,int h){
        if(src==null)return;
        float scale=Math.max(w/(float)src.getWidth(),h/(float)src.getHeight());
        float dx=(w-src.getWidth()*scale)/2,dy=(h-src.getHeight()*scale)/2;
        c.drawBitmap(src,null,new RectF(dx,dy,w-dx,h-dy),filter);
    }
    public static Bitmap background(Context ctx,Bitmap cover,int accent,int w,int h,boolean karaoke){
        int kind=karaoke?1:Style.BG.value;
        Bitmap source=kind==1?cover:kind==3?car(ctx):kind==4?custom():null;
        Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(result);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        canvas.drawColor(Color.BLACK);
        if(kind==2){
            paint.setShader(new LinearGradient(0,0,w,h,accent,0xff121622,Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,w,h,paint);
            paint.setShader(null);
        }
        if(source!=null){
            if(Style.BLUR.on()){
                // Repeated low-pass passes, independent of source resolution.
                int target=Math.max(6,w/(1+Style.BLUR.value*4));
                int cols=w, rows=h;
                Bitmap small=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                fit(new Canvas(small),source,w,h);
                while(cols>target){
                    cols=Math.max(target,cols/2);
                    rows=Math.max(3,cols*h/w);
                    Bitmap next=Bitmap.createScaledBitmap(small,cols,rows,true);
                    if(next!=small)small.recycle();
                    small=next;
                }
                fit(canvas,small,w,h);
                small.recycle();
            }else fit(canvas,source,w,h);
        }
        if(Style.TEXTURE.on()){
            if(Style.TEXTURE.value==1){
                paint.setColor(0x20ffffff);
                for(int y=0;y<h;y+=6)for(int x=y%12;x<w;x+=12)canvas.drawRect(x,y,x+6,y+5,paint);
            }else{
                java.util.Random rng=new java.util.Random(37);
                for(int y=0;y<h;y++){
                    paint.setColor(Color.argb(10+rng.nextInt(29),205,213,225));
                    canvas.drawLine(0,y,w,y,paint);
                }
            }
        }
        int dim=Style.SHADE.value*255/10;
        if(karaoke)dim=Math.max(160,dim);
        canvas.drawColor(dim<<24);
        return result;
    }
    public static Bitmap artwork(Bitmap source,int size,int radius){
        Bitmap cover=AlbumCover.rounded(source,radius,size,size);
        if(!Style.REFLECT.on())return cover;
        Bitmap out=Bitmap.createBitmap(size,size+size/5,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(out);
        c.drawBitmap(cover,0,0,null);
        c.save();c.translate(0,size*2+4);c.scale(1,-1);c.drawBitmap(cover,0,0,null);c.restore();
        Paint fade=new Paint();
        fade.setShader(new LinearGradient(0,size,0,out.getHeight(),0x55ffffff,0,Shader.TileMode.CLAMP));
        fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        c.drawRect(0,size,size,out.getHeight(),fade);
        return out;
    }
    public static void badge(Canvas c,int w,int h,boolean silhouette,Context context){
        if(silhouette){
            Bitmap bmp=silhouette(context);
            float scale=Math.min(1.2f*w/bmp.getWidth(),h/(float)bmp.getHeight());
            float x=(w-scale*bmp.getWidth())/2,y=(h-scale*bmp.getHeight())/2;
            Paint p=new Paint(Paint.FILTER_BITMAP_FLAG);
            p.setAlpha(208);
            c.drawBitmap(bmp,null,new RectF(x,y,w-x,h-y),p);
            return;
        }
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif-black",Typeface.BOLD_ITALIC));
        p.setTextAlign(Paint.Align.CENTER);p.setTextSize(Math.min(w*.53f,h*.77f));
        float y=h*.5f-(p.ascent()+p.descent())*.5f;
        p.setColor(0xffffffff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w*.022f);
        c.drawText("ST",w*.46f,y,p);
        p.setStyle(Paint.Style.FILL);p.setColor(0xffe01428);
        c.drawText("ST",w*.46f,y,p);
    }
}
