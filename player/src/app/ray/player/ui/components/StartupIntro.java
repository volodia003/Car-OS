package app.ray.player.ui.components;

import app.ray.player.core.Style;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import app.ray.player.R;
import java.io.IOException;

/** Silent, skippable cold-start animation, independent of the USB audio player. */
public final class StartupIntro extends FrameLayout implements TextureView.SurfaceTextureListener {
    private final TextureView video;
    private final Runnable timeout = this::dismiss;
    private MediaPlayer player;
    private boolean closed;

    private final int length=3200+1600*Style.LENGTH.value;
    private final boolean moving=Style.MOTION.on() && Style.INTRO.value==1;
    public StartupIntro(Context context) {
        super(context);
        setBackgroundColor(Color.BLACK);
        video = new TextureView(context);
        if(moving){
            video.setSurfaceTextureListener(this);
            addView(video,new LayoutParams(-1,-1,Gravity.CENTER));
        }else if(Style.INTRO.value==3){
            android.widget.TextView brand=new android.widget.TextView(context);
            brand.setText("Ford   PERFORMANCE");
            brand.setTypeface(android.graphics.Typeface.create("sans-serif-condensed",3));
            brand.setTextSize(40);
            brand.setTextColor(Color.WHITE);
            brand.setGravity(Gravity.CENTER);
            addView(brand,new LayoutParams(-1,-1));
        }else{
            android.widget.ImageView still=new android.widget.ImageView(context);
            still.setImageResource(Style.LIGHTS.on()?R.drawable.still_on:R.drawable.still_off);
            still.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            addView(still,new LayoutParams(-1,-1));
        }
        if(Style.BADGE.on()){
            android.view.View badge=new android.view.View(context){
                protected void onDraw(android.graphics.Canvas c){PlayerArt.badge(c,getWidth(),getHeight(),false,getContext());}
            };
            LayoutParams params=new LayoutParams(96,60,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            params.bottomMargin=12;
            addView(badge,params);
        }
        setContentDescription("Пропустить заставку");
        setOnClickListener(v -> dismiss());
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        postDelayed(timeout,moving?length+1400:length);
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        int width = Math.min(w, h*5/3);
        if(moving)video.setLayoutParams(new LayoutParams(width,width*3/5,Gravity.CENTER));
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture,int width,int height) {
        if (closed || player != null) return;
        int clip=Style.LIGHTS.on()?
            (length==3200?R.raw.startup_on_fast:length==6400?R.raw.startup_on_slow:R.raw.startup):
            (length==3200?R.raw.startup_off_fast:length==6400?R.raw.startup_off_slow:R.raw.startup_off);
        try (AssetFileDescriptor file = getResources().openRawResourceFd(clip)) {
            player = new MediaPlayer();
            Surface surface = new Surface(texture);
            try { player.setSurface(surface); } finally { surface.release(); }
            player.setDataSource(file.getFileDescriptor(),file.getStartOffset(),file.getLength());
            player.setOnPreparedListener(mp -> {
                if (closed || mp != player) return;
                try { mp.start(); } catch (IllegalStateException e) { dismiss(); }
            });
            player.setOnErrorListener((mp,what,extra) -> { dismiss(); return true; });
            player.setOnCompletionListener(mp -> {
                if (!closed) animate().alpha(0f).setDuration(320).withEndAction(this::dismiss).start();
            });
            player.prepareAsync();
        } catch (IOException | RuntimeException e) {
            post(timeout);
        }
    }

    public void dismiss() {
        if (closed) return;
        release();
        if (getParent() instanceof ViewGroup) ((ViewGroup)getParent()).removeView(this);
    }

    private void release() {
        closed = true;
        removeCallbacks(timeout);
        animate().cancel();
        if (player != null) {
            player.release();
            player = null;
        }
    }

    @Override protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t) {
        if (!closed) post(timeout);
        return true;
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h) {}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture t) {}
}
