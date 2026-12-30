package app.ray.player.core;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Single source of truth for ALL Volodia OS motion & transition animations.
 * Every page switch, sub-page switch, drawer slide, overlay, and track swap
 * uses these unified timing tokens and curves so the entire OS feels cohesive.
 */
public final class Motion {
    public static final DecelerateInterpolator EASE_OUT = new DecelerateInterpolator(2.2f);
    public static final OvershootInterpolator POP_OUT = new OvershootInterpolator(1.7f);

    // Unified page & shell transition tokens (identical everywhere)
    public static final int PAGE_MS = 280;
    public static final int PAGE_SHIFT_DP = 18;
    public static final int DRAWER_MS = 260;

    // Specialized media & feedback tokens (tuned for 800x480 Allwinner T3 GPU)
    public static final int KARAOKE_OPEN_MS = 380;
    public static final int KARAOKE_CLOSE_MS = 240;
    public static final int COVER_CROSSFADE_MS = 560;
    public static final int COVER_FADE_OUT_MS = 320;
    public static final int ART_FADE_IN_MS = 420;
    public static final int ART_FADE_OUT_MS = 260;
    public static final int ACCENT_MORPH_MS = 580;
    public static final int TRACK_HOLD_MS = 260;
    public static final int TRACK_SWAP_MS = 420;
    public static final int CONTROLS_ENTER_MS = 680;
    public static final int CONTROLS_ENTER_DELAY_MS = 90;
    public static final int INFO_ENTER_MS = 580;
    public static final int LYRIC_BOX_IN_MS = 480;
    public static final int LYRIC_BOX_OUT_MS = 180;
    public static final int LYRIC_TICK_MS = 180;
    public static final int LYRIC_NEXT_TICK_MS = 160;
    public static final int BOUNCE_MS = 240;
    public static final int BOUNCE_POP_MS = 320;
    public static final int MUTE_PULSE_MS = 240;

    public interface ColorListener {
        void onColor(int color);
    }

    private Motion() {}

    /**
     * Canonical page / sub-page enter transition used identically across
     * MainLayout tabs, SettingsLayout sub-layouts, EQ, Wheel, Phone, USB, Radio, and Apps.
     */
    public static int ms(int duration) {
        if (!Style.MOTION.on()) return 0;
        return Style.SPEED.value==0 ? duration/2 : Style.SPEED.value==2 ? duration*3/2 : duration;
    }

    public static void transitionLayoutIn(View v, boolean forward) {
        if (v == null) return;
        float shiftPx = UiFactory.dp(v.getContext(), PAGE_SHIFT_DP) * (forward ? 1f : -1f);
        v.animate().cancel();
        v.setVisibility(View.VISIBLE);
        v.setAlpha(0f);
        v.setTranslationX(shiftPx);
        v.animate().withLayer()
            .alpha(1f)
            .translationX(0f)
            .setDuration(ms(PAGE_MS))
            .setInterpolator(EASE_OUT)
            .start();
    }

    /** Unified slide-out drawer animation with backdrop fade. */
    public static void slideDrawer(final View drawer, final View backdrop, final boolean open, int widthPx) {
        if (drawer == null || backdrop == null) return;
        backdrop.animate().cancel();
        drawer.animate().cancel();
        if (open) {
            backdrop.setVisibility(View.VISIBLE);
            backdrop.setAlpha(0f);
            backdrop.animate().alpha(1f).setDuration(ms(DRAWER_MS)).setInterpolator(EASE_OUT).start();

            drawer.setVisibility(View.VISIBLE);
            drawer.setTranslationX(-widthPx);
            drawer.animate().withLayer().translationX(0f).setDuration(ms(DRAWER_MS)).setInterpolator(EASE_OUT).start();
        } else {
            backdrop.animate().alpha(0f).setDuration(ms(DRAWER_MS)).setInterpolator(EASE_OUT)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() { backdrop.setVisibility(View.GONE); }
                }).start();

            drawer.animate().withLayer().translationX(-widthPx).setDuration(ms(DRAWER_MS)).setInterpolator(EASE_OUT)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() { drawer.setVisibility(View.GONE); }
                }).start();
        }
    }

    public static void fadeOut(View v, int durationMs, Runnable endAction) {
        if (v == null) return;
        v.animate().cancel();
        v.animate().alpha(0f)
            .setDuration(ms(durationMs))
            .setInterpolator(EASE_OUT)
            .withEndAction(endAction)
            .start();
    }

    public static void bounce(View v) {
        if (!Style.MOTION.on() || !Style.PRESS.on()) return;
        if (v == null) return;
        v.animate().cancel();
        v.setScaleX(0.90f);
        v.setScaleY(0.90f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(ms(BOUNCE_MS)).setInterpolator(POP_OUT).start();
    }

    public static void bouncePop(View v, float fromScale, int durationMs) {
        if (!Style.MOTION.on() || !Style.PRESS.on()) return;
        if (v == null) return;
        v.animate().cancel();
        v.setAlpha(1f);
        v.setScaleX(fromScale);
        v.setScaleY(fromScale);
        v.animate().scaleX(1f).scaleY(1f).setDuration(ms(durationMs)).setInterpolator(POP_OUT).start();
    }

    public static void slideInX(View v, float fromTxPx, int durationMs) {
        if (v == null) return;
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationX(fromTxPx);
        v.animate().withLayer().alpha(1f).translationX(0f).setDuration(ms(durationMs)).setInterpolator(EASE_OUT).start();
    }

    public static void slideInY(View v, float fromTyPx, int durationMs, int startDelayMs) {
        if (v == null) return;
        v.animate().cancel();
        v.setVisibility(View.VISIBLE);
        v.setAlpha(0f);
        v.setTranslationY(fromTyPx);
        v.animate().withLayer().alpha(1f).translationY(0f)
            .setStartDelay(ms(startDelayMs))
            .setDuration(ms(durationMs))
            .setInterpolator(EASE_OUT)
            .start();
    }

    public static void fadeOutY(View v, float toTyPx, int durationMs, Runnable endAction) {
        if (v == null) return;
        v.animate().cancel();
        v.animate().withLayer().alpha(0f).translationY(toTyPx)
            .setDuration(ms(durationMs))
            .setInterpolator(EASE_OUT)
            .withEndAction(endAction)
            .start();
    }

    public static void holdTrackSide(View v, float toTxPx) {
        if (!Style.MOTION.on() || !Style.SWAP.on()) return;
        if (v == null) return;
        v.animate().cancel();
        v.animate().withLayer()
            .translationX(toTxPx)
            .alpha(0.32f)
            .scaleX(0.94f)
            .scaleY(0.94f)
            .setDuration(ms(TRACK_HOLD_MS))
            .setInterpolator(EASE_OUT)
            .start();
    }

    public static void swapTrackIn(View v, float fromTxPx) {
        if (v == null) return;
        if (!Style.MOTION.on() || !Style.SWAP.on()) {
            v.animate().cancel(); v.setAlpha(1); v.setTranslationX(0); v.setScaleX(1); v.setScaleY(1);
            return;
        }
        v.animate().cancel();
        v.setAlpha(0f);
        v.setScaleX(0.96f);
        v.setScaleY(0.96f);
        v.setTranslationX(fromTxPx);
        v.animate().withLayer()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationX(0f)
            .setDuration(ms(TRACK_SWAP_MS))
            .setInterpolator(EASE_OUT)
            .start();
    }

    public static void animateLyricLine(TextView tv, String text, float fromTyPx, int durationMs) {
        if (tv == null) return;
        tv.animate().cancel();
        tv.setText(text);
        tv.setAlpha(0.55f);
        tv.setTranslationY(fromTyPx);
        tv.animate().withLayer().alpha(1f).translationY(0f).setDuration(ms(durationMs)).setInterpolator(EASE_OUT).start();
    }

    public static void crossfadeDualBg(final ImageView prev, ImageView curr, Drawable oldDrawable, Runnable onComplete) {
        if (prev != null && oldDrawable != null && curr.getVisibility() == View.VISIBLE) {
            prev.setImageDrawable(oldDrawable);
            prev.setAlpha(1f);
            prev.setVisibility(View.VISIBLE);
        }
        curr.setVisibility(View.VISIBLE);
        curr.setAlpha(0f);
        curr.animate().withLayer().alpha(1f)
            .setDuration(ms(COVER_CROSSFADE_MS))
            .setInterpolator(EASE_OUT)
            .withEndAction(onComplete)
            .start();
    }

    public static ValueAnimator morphColor(ValueAnimator existing, int fromColor, int toColor, final ColorListener listener) {
        if (existing != null) existing.cancel();
        ValueAnimator anim = ValueAnimator.ofObject(new ArgbEvaluator(), fromColor, toColor);
        anim.setDuration(ms(Style.COLOR_SPEED.value==3?1000:Style.COLOR_SPEED.value==2?580:220));
        anim.setInterpolator(EASE_OUT);
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                int c = ((Integer) animation.getAnimatedValue()).intValue();
                if (listener != null) listener.onColor(c);
            }
        });
        anim.start();
        return anim;
    }
}
