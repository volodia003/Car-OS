package app.ray.player.ui.layouts;
import app.ray.player.bridge.MacBridge;

import app.ray.player.NowPlayingController;
import app.ray.player.core.PlaybackClock;
import app.ray.player.ui.components.TrackProgress;
import app.ray.player.ui.components.TrackInfo;
import app.ray.player.ui.components.PlayerArt;
import app.ray.player.ui.components.Dashboard;
import app.ray.player.ui.components.Karaoke;
import app.ray.player.ui.components.ArtView;

import app.ray.player.ui.components.IconButton;
import app.ray.player.ui.components.LyricsView;
import app.ray.player.ui.components.TransportBar;

import app.ray.player.bridge.GocBridge;
import app.ray.player.core.Motion;
import app.ray.player.core.Theme;
import app.ray.player.core.ThemeTokens;
import app.ray.player.core.UiFactory;
import app.ray.player.data.MediaStore;

import app.ray.player.core.Style;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bluetooth playback, artwork, gestures and timed lyrics. */
public final class BluetoothLayout extends LinearLayout {
    public interface Callbacks {
        void openPhone();
        void openNavigation();
        void onConnection(boolean connected);
        void onAccent(int color);
        void onThemeChanged();
        void onKaraokeChanged();
    }

    private final Callbacks callbacks;
    private final UiFactory.SourceSelectListener sourceSelectListener;
    private final GocBridge goc;
    private final MediaStore mediaStore;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Theme theme;
    private boolean serviceConnected, a2dpConnected, isPlaying;
    private TextView reconnectBtn;
    private MediaStore.TrackMedia currentMedia;
    private int trackDurationSec;
    private long lyricOffsetMs;
    private boolean karaokeOpen;
    private NowPlayingController nowPlaying;
    private ImageView coverBgPrevView, coverBgView, coverArtView;
    private ValueAnimator accentAnim;
    private int lastAccentColor;
    private Bitmap lastArt;
    private int styleRevision=-1, backdropAccent;
    private boolean emptyScreen;

    public Bitmap previewCover(){return currentMedia==null ? null : currentMedia.cover;}

    public void toggleLyrics(){
        if(currentMedia==null || !currentMedia.hasLyrics()){
            app.ray.player.ui.components.PanelDialog.notifyUser(getContext(),"Текст пока недоступен");
            return;
        }
        setKaraokeOpen(!karaokeOpen);
    }

    private void updateArtwork(){
        Bitmap cover=previewCover();
        boolean empty=currentTitle.isEmpty() && Style.SILHOUETTE.on();
        if(styleRevision==Style.version && lastArt==cover && empty==emptyScreen &&
            (Style.BG.value!=2 || theme.accent==backdropAccent))return;
        boolean fade=lastArt!=cover && Style.MOTION.on() && Style.SWAP.on() && isShown();
        lastArt=cover;
        emptyScreen=empty;
        styleRevision=Style.version;
        backdropAccent=theme.accent;
        int size=dp(Style.size());
        artHolder.getLayoutParams().width=size;
        artHolder.getLayoutParams().height=Style.REFLECT.on() && cover!=null ? size+size/5:size;
        artHolder.requestLayout();
        artView.invalidate();
        artView.setVisibility(cover==null && !empty ? VISIBLE:GONE);
        coverArtView.animate().cancel();
        coverArtView.setVisibility(cover==null ? GONE:VISIBLE);
        coverArtView.setImageBitmap(cover==null?null:PlayerArt.artwork(cover,size,dp(Style.radius())));
        coverArtView.setAlpha(fade?0f:1f);
        if(fade)coverArtView.animate().alpha(1).setDuration(Motion.ms(380)).start();
        coverBgPrevView.animate().cancel();
        coverBgPrevView.setImageDrawable(fade?coverBgView.getDrawable():null);
        coverBgPrevView.setVisibility(fade?VISIBLE:GONE);
        coverBgView.animate().cancel();
        Bitmap bg=PlayerArt.background(getContext(),cover,theme.accent,342,166,false);
        if(empty){
            Canvas carCanvas=new Canvas(bg);
            PlayerArt.badge(carCanvas,342,166,true,getContext());
            carCanvas.drawColor(0x66000000);
        }
        coverBgView.setImageBitmap(bg);
        coverBgView.setVisibility(VISIBLE);
        coverBgView.setAlpha(fade?0f:1f);
        if(fade)coverBgView.animate().alpha(1).setDuration(Motion.ms(480)).withEndAction(()->{
            coverBgPrevView.setVisibility(GONE);
            coverBgPrevView.setImageDrawable(null);
        }).start();
        if(Style.LRC_BG.on() && cover!=null){
            Bitmap lyrics=PlayerArt.background(getContext(),cover,theme.accent,342,220,true);
            karaokeOverlay.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(),lyrics));
        }else karaokeOverlay.setBackground(roundRect(0xff050507,Theme.R_CARD,0));
        drift(0);
    }

    private void drift(int tick){
        float amount=Style.MOTION.on() && Style.DRIFT.on() ? .045f*(1+(float)Math.sin(tick*.028)):0;
        coverBgView.setScaleX(1+amount);
        coverBgView.setScaleY(1+amount);
    }

    private FrameLayout artHolder;
    private Karaoke karaokeOverlay;
    private LinearLayout lyricCardBox;
    private TransportBar musicControlsRow;
    private View lyricAccentBar;
    private LyricsView lyricsView;
    private TextView lyricMiniView, lyricMiniNextView, karaokeToggleBtn;
    private LinearLayout musicSourcePill;
    private Boolean lastA2dpConnectedUi;
    // Now Playing
    private ArtView artView;
    private TrackProgress progress;
    private final PlaybackClock clock;
    private String trackKey = "";
    private long requestGeneration;
    private float swipeStartX;
    private boolean swipingCard;
    private LinearLayout musicCard, musicTopRow;
    private Dashboard dashSideCol;
    private TrackInfo trackInfoBox;
    private IconButton prevBtn, playPauseBtn, nextBtn;


    private String currentTitle = "";
    // Async Promise state waiting for real Bluetooth device response before animating
    private int pendingTrackDir; // -1 = prev, +1 = next, 0 = none
    private boolean waitingPlayState;
    private final Runnable pendingTrackTimeout = new Runnable() {
        @Override
        public void run() {
            if (pendingTrackDir != 0) {
                goc.inquiryMusicInfo();
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (pendingTrackDir != 0) {
                            pendingTrackDir = 0;
                            if (trackInfoBox != null) {
                                trackInfoBox.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Motion.ms(200)).start();
                            }
                        }
                    }
                }, 420);
            }
        }
    };
    private final Runnable pendingPlayTimeout = new Runnable() {
        @Override
        public void run() {
            if (waitingPlayState) {
                waitingPlayState = false;
                goc.pollConnectionState();
                if (playPauseBtn != null) {
                    playPauseBtn.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Motion.ms(220)).start();
                }
            }
        }
    };

    public BluetoothLayout(Context context, Theme theme, GocBridge goc, PlaybackClock clock, MediaStore mediaStore,
                           UiFactory.SourceSelectListener sourceSelectListener, Callbacks callbacks) {
        super(context);
        this.theme = theme;
        this.goc = goc;
        this.clock = clock;
        this.mediaStore = mediaStore;
        this.sourceSelectListener = sourceSelectListener;
        this.callbacks = callbacks;
        buildContent();
        nowPlaying = new NowPlayingController(lyricMiniView, lyricMiniNextView, lyricsView);
    }

    public boolean isPlaying() { return isPlaying; }

    private volatile boolean released;

    public void release() {
        released = true;
        handler.removeCallbacksAndMessages(null);
        if (accentAnim != null) accentAnim.cancel();
    }

    public void updateClock(String time, String date) {
        dashSideCol.updateClock(time, date);
    }

    public void tick(int animTick) {
        if (!isShown()) return;
        if(Style.DRIFT.on() && Style.MOTION.on())drift(animTick);
        if (Style.MOTION.on() && !Style.EMPTY.on() && artView.isShown()) artView.tick(0.08f);
        renderPosition();
    }

    private void renderPosition() {
        long ms = clock.positionMs();
        int duration = MacBridge.active() ? MacBridge.duration : trackDurationSec;

        progress.showTime((int) (ms / 1000), duration);
        nowPlaying.lyrics(currentMedia, ms, lyricOffsetMs, karaokeOpen);
    }

    public void transport(int dir) {
        Motion.bounce(dir == 0 ? playPauseBtn : dir > 0 ? nextBtn : prevBtn);
        if (dir == 0) requestPlayPause();
        else requestTrackChange(dir);
    }

    private void buildContent() {
        setOrientation(LinearLayout.VERTICAL);
        setPadding(dp(Theme.PAD), dp(Theme.PAD), dp(Theme.PAD), dp(Theme.PAD));

        musicTopRow = new LinearLayout(getContext());
        musicTopRow.setOrientation(LinearLayout.HORIZONTAL);

        addTrackCard();
        addDashboard();
        addView(musicTopRow, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        addTransport();
    }

    private void addTrackCard() {
        FrameLayout cardFrame = new FrameLayout(getContext());
        if(android.os.Build.VERSION.SDK_INT>=21)cardFrame.setClipToOutline(true);
        cardFrame.setBackground(roundRect(Theme.BG_CARD, Theme.R_CARD, Theme.STROKE_SUBTLE));

        // Dual-layer background for true zero-flash crossfade between covers
        coverBgPrevView = new ImageView(getContext());
        coverBgPrevView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverBgPrevView.setVisibility(View.GONE);
        cardFrame.addView(coverBgPrevView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));

        coverBgView = new ImageView(getContext());
        coverBgView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverBgView.setVisibility(View.GONE);
        cardFrame.addView(coverBgView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));

        musicCard = new LinearLayout(getContext());
        musicCard.setOrientation(LinearLayout.HORIZONTAL);
        musicCard.setPadding(dp(Theme.PAD + 4), dp(Theme.PAD + 4), dp(Theme.PAD + 4), dp(Theme.PAD + 4));
        musicCard.setGravity(Gravity.CENTER_VERTICAL);

        artHolder = new FrameLayout(getContext());
        artView = new ArtView(getContext());
        artHolder.addView(artView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));
        coverArtView = new ImageView(getContext());
        coverArtView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverArtView.setVisibility(View.GONE);
        artHolder.addView(coverArtView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(dp(200), dp(200));
        artLp.setMargins(0, 0, dp(Theme.PAD + 6), 0);
        musicCard.addView(artHolder, artLp);

        trackInfoBox = new TrackInfo(getContext());

        // Live elapsed track progress bar (resets on track change, pauses with Play/Pause)
        progress = new TrackProgress(getContext(), theme.accent);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        prLp.setMargins(0, dp(4), 0, dp(8));
        trackInfoBox.addView(progress, prLp);

        // Apple Music / Spotify-style synced lyric pill — tap directly to open Karaoke (NO button!)
        lyricCardBox = new LinearLayout(getContext());
        lyricCardBox.setOrientation(LinearLayout.HORIZONTAL);
        lyricCardBox.setGravity(Gravity.CENTER_VERTICAL);
        lyricCardBox.setBackground(null);
        lyricCardBox.setPadding(0, dp(8), dp(8), dp(8));
        lyricCardBox.setVisibility(View.GONE);
        lyricCardBox.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setKaraokeOpen(!karaokeOpen);
            }
        });

        lyricAccentBar = new View(getContext());
        lyricAccentBar.setBackground(roundRect(theme.accent, 4, 0));
        LinearLayout.LayoutParams laLp = new LinearLayout.LayoutParams(dp(4), dp(44));
        laLp.rightMargin = dp(12);
        lyricCardBox.addView(lyricAccentBar, laLp);

        LinearLayout lyricTexts = new LinearLayout(getContext());
        lyricTexts.setOrientation(LinearLayout.VERTICAL);

        lyricMiniView = new TextView(getContext());
        lyricMiniView.setTextColor(0xFFFFFFFF);
        lyricMiniView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        lyricMiniView.setTypeface(Typeface.DEFAULT_BOLD);
        lyricMiniView.setShadowLayer(4f, 0f, 1f, 0xDD000000);
        lyricMiniView.setMaxLines(2);
        lyricMiniView.setEllipsize(TextUtils.TruncateAt.END);
        lyricTexts.addView(lyricMiniView);

        lyricMiniNextView = new TextView(getContext());
        lyricMiniNextView.setTextColor(0x99FFFFFF);
        lyricMiniNextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        lyricMiniNextView.setSingleLine(true);
        lyricMiniNextView.setEllipsize(TextUtils.TruncateAt.END);
        lyricTexts.addView(lyricMiniNextView);

        lyricCardBox.addView(lyricTexts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams lcLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lcLp.topMargin = dp(12);
        trackInfoBox.addView(lyricCardBox, lcLp);

        // Orange connect pill inside card (shown cleanly only when disconnected!)
        reconnectBtn = makeControlButton("Подключить телефон", 0xFFFF8F00, 0xFF000000, 15);
        reconnectBtn.setBackground(roundRect(0xFFFF8F00, Theme.R_BTN, 0));
        reconnectBtn.setPadding(dp(20), 0, dp(20), 0);
        reconnectBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bounce(v);
                if (a2dpConnected) {
                    requestPlayPause();
                } else {

                    callbacks.openPhone();
                }
            }
        });
        trackInfoBox.addView(reconnectBtn, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)
        ));

        musicCard.addView(trackInfoBox, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        // Swipe left = Next track, swipe right = Previous track (album art stays anchored!)
        musicCard.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                if (!a2dpConnected) return false;
                if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                    swipeStartX = ev.getX();
                    swipingCard = false;
                    return true;
                } else if (ev.getAction() == MotionEvent.ACTION_MOVE) {
                    float dx = ev.getX() - swipeStartX;
                    if (Math.abs(dx) > dp(12)) swipingCard = true;
                    if (swipingCard && Style.SWAP.on() && Style.MOTION.on() && trackInfoBox != null) {
                        float maxX = dp(96);
                        float clamped = Math.max(-maxX, Math.min(maxX, dx * 0.85f));
                        trackInfoBox.animate().cancel();
                        trackInfoBox.setTranslationX(clamped);
                        float a = Math.max(0.32f, 1f - Math.abs(clamped) / (maxX * 1.45f));
                        trackInfoBox.setAlpha(a);
                    }
                    return true;
                } else if (ev.getAction() == MotionEvent.ACTION_UP || ev.getAction() == MotionEvent.ACTION_CANCEL) {
                    float dx = ev.getX() - swipeStartX;
                    if (swipingCard && dx < -dp(58)) {
                                requestTrackChange(1);
                    } else if (swipingCard && dx > dp(58)) {
                                requestTrackChange(-1);
                    } else if (trackInfoBox != null) {
                        trackInfoBox.animate().withLayer().translationX(0f).alpha(1f).setDuration(Motion.ms(220)).setInterpolator(Motion.EASE_OUT).start();
                    }
                    swipingCard = false;
                    return true;
                }
                return false;
            }
        });

        cardFrame.addView(musicCard, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // Unified [ BT | USB | FM ] source switcher pill in top-right of main card
        musicSourcePill = UiFactory.makeSourcePill(getContext(), theme, 0, sourceSelectListener);
        FrameLayout.LayoutParams spLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.RIGHT
        );
        spLp.setMargins(0, dp(ThemeTokens.GAP), dp(ThemeTokens.GAP), 0);
        cardFrame.addView(musicSourcePill, spLp);

        addKaraoke(cardFrame);
        musicTopRow.addView(cardFrame, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
    }

    private void addKaraoke(FrameLayout cardFrame) {
        karaokeOverlay = new Karaoke(getContext(), theme, delta -> {
            lyricOffsetMs = delta == 0 ? 0 : lyricOffsetMs + delta;
            if (!trackKey.isEmpty()) {
                android.content.SharedPreferences.Editor edit = getContext()
                    .getSharedPreferences("lyrics_offsets", Context.MODE_PRIVATE).edit();
                if (lyricOffsetMs == 0) edit.remove(trackKey);
                else edit.putLong(trackKey, lyricOffsetMs);
                edit.apply();
            }
            updateOffsetBadge();
            renderPosition();
        }, () -> setKaraokeOpen(false));
        lyricsView = karaokeOverlay.lyrics();
        cardFrame.addView(karaokeOverlay, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    private void addDashboard() {
        dashSideCol = new Dashboard(getContext(), theme, callbacks::openNavigation,
                () -> sourceSelectListener.onSourceSelected(1));
        LayoutParams params = new LayoutParams(dp(230), LayoutParams.MATCH_PARENT);
        params.leftMargin = dp(Theme.GAP);
        musicTopRow.addView(dashSideCol, params);
    }

    private void addTransport() {
        // Unified bottom TransportBar matching USB & FM pixel-for-pixel
        musicControlsRow = new TransportBar(getContext(), theme, new TransportBar.Slot[]{
            new TransportBar.Slot(1, IconButton.ICON_PREV, 1.0f, false),
            new TransportBar.Slot(2, IconButton.ICON_PLAY, 1.1f, true),
            new TransportBar.Slot(3, IconButton.ICON_NEXT, 1.0f, false)
        });
        prevBtn = musicControlsRow.getButton(1);
        playPauseBtn = musicControlsRow.getButton(2);
        nextBtn = musicControlsRow.getButton(3);
        musicControlsRow.setListener(new TransportBar.Listener() {
            @Override
            public void onSlotClick(int slotId, IconButton button) {
                if (slotId == 1) requestTrackChange(-1);
                else if (slotId == 2) requestPlayPause();
                else if (slotId == 3) requestTrackChange(1);
            }
        });
        addView(musicControlsRow, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ));
    }

    private void applyHomeLayout() {
        if (artView == null || dashSideCol == null) return;
        int lid = theme.layoutId;
        trackInfoBox.applyLayout(lid);
        boolean split = lid == Theme.LAYOUT_SPLIT;
        if (artHolder != null) artHolder.setVisibility(split || lid == Theme.LAYOUT_DRIVER_FOCUS ? GONE : VISIBLE);
        dashSideCol.setVisibility(split ? VISIBLE : GONE);
    }

    /** Sends Prev/Next, settles card neatly in center while awaiting real phone response. */
    private void requestTrackChange(int dir) {
        pendingTrackDir = dir;
        handler.removeCallbacks(pendingTrackTimeout);
        handler.postDelayed(pendingTrackTimeout, 3500);
        Motion.holdTrackSide(trackInfoBox, dir > 0 ? -dp(96) : dp(96));
        if (dir < 0) goc.prev();
        else goc.next();
        scheduleMusicInfo();
    }

    /** Sends Play/Pause and waits for ACTION_BT_MUSIC_PLAY/PAUSE before popping to the new icon. */
    private void requestPlayPause() {
        waitingPlayState = true;
        handler.removeCallbacks(pendingPlayTimeout);
        handler.postDelayed(pendingPlayTimeout, 1100);
        playPauseBtn.animate().cancel();
        if(Style.MOTION.on() && Style.PRESS.on())playPauseBtn.animate().alpha(0.60f).scaleX(0.90f).scaleY(0.90f).setDuration(Motion.ms(120)).start();
        goc.playPauseAwaitResponse();
    }

    private void bounce(View v) {
        Motion.bounce(v);
    }

    private void bouncePlayButton() {
        Motion.bouncePop(playPauseBtn, 0.78f, Motion.BOUNCE_POP_MS);
    }

    private void animateTrackSwap(float shiftDp) {
        Motion.swapTrackIn(trackInfoBox, dp(shiftDp < 0 ? -96 : 96));
    }

    private void animateAccentColor(int fromColor, final int toColor) {
        if (accentAnim != null) accentAnim.cancel();
        lastAccentColor = toColor;
        if (!Style.MOTION.on() || !Style.COLOR_SPEED.on() || fromColor == toColor) {
            callbacks.onThemeChanged();
            return;
        }
        accentAnim = Motion.morphColor(accentAnim, fromColor, toColor, new Motion.ColorListener() {
            @Override
            public void onColor(int c) {
                callbacks.onAccent(c);
                artView.setAccent(c);
                playPauseBtn.setBgColor(c);
                progress.setAccent(c);
                if (lyricAccentBar != null) lyricAccentBar.setBackground(roundRect(c, 4, 0));
                if (lyricsView != null) lyricsView.setAccent(c);
            }
        });
        accentAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (!cancelled) callbacks.onThemeChanged();
            }
        });
    }

    public void useCoverAccent(Theme theme) {
        if (accentAnim != null) accentAnim.cancel();
        if (theme.id == Theme.THEME_AUTO && currentMedia != null && currentMedia.cover != null)
            theme.applyDynamicAccent(Theme.extractDominantAccent(currentMedia.cover));
    }

    public void applyTheme(Theme theme) {
        this.theme = theme;
        lastAccentColor = theme.accent;
        artView.setAccent(theme.accent);
        if (lyricAccentBar != null) lyricAccentBar.setBackground(roundRect(theme.accent, 4, 0));
        if (lyricsView != null) lyricsView.setAccent(theme.accent);
        progress.setAccent(theme.accent);
        dashSideCol.setAccent(theme.accent);
        updateSourcePillUi();
        if (musicControlsRow != null) musicControlsRow.applyTheme(theme);
        playPauseBtn.setBgColor(theme.accent);
        playPauseBtn.setFgColor(theme.accentText);
        applyHomeLayout();
        updateArtwork();
        nowPlaying.resetLyrics();
        if(!Style.NEXT.on())lyricMiniNextView.setVisibility(GONE);
        renderPosition();
        refreshStatus();
    }

    private TextView makeControlButton(String text, int bg, int fg, int sp) {
        return UiFactory.makeControlButton(getContext(), text, bg, fg, sp);
    }

    private LinearLayout.LayoutParams marginLp(int w, int h, int left, int right) {
        return UiFactory.marginLp(w, h, left, right);
    }

    private LinearLayout.LayoutParams marginTopBottom(int w, int h, int top, int bottom) {
        return UiFactory.marginTopBottom(w, h, top, bottom);
    }

    private GradientDrawable roundRect(int color, int radiusDp, int strokeColor) {
        return UiFactory.roundRect(getContext(), color, radiusDp, strokeColor);
    }

    private void scheduleMusicInfo() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() { goc.inquiryMusicInfo(); }
        }, 420);
    }

    private void updateOffsetBadge() {
        karaokeOverlay.setOffset(lyricOffsetMs, theme.accent);
    }

    public boolean closeKaraoke() {
        if (!karaokeOpen) return false;
        setKaraokeOpen(false);
        return true;
    }

    private void setKaraokeOpen(boolean open) {
        karaokeOpen = open && currentMedia != null && currentMedia.hasLyrics();
        nowPlaying.resetLyrics();
        if (musicControlsRow != null) {
            musicControlsRow.setVisibility((karaokeOpen || !a2dpConnected) ? View.GONE : View.VISIBLE);
        }
        if (karaokeOverlay != null) {
            karaokeOverlay.animate().cancel();
            if (karaokeOpen) {
                karaokeOverlay.setVisibility(View.VISIBLE);
                karaokeOverlay.setAlpha(0f);
                karaokeOverlay.setTranslationY(dp(14));
                karaokeOverlay.animate().withLayer().alpha(1f).translationY(0f).setDuration(Motion.ms(420)).setInterpolator(Motion.EASE_OUT).start();
            } else if (karaokeOverlay.getVisibility() == View.VISIBLE) {
                karaokeOverlay.animate().withLayer().alpha(0f).translationY(dp(10)).setDuration(Motion.ms(260)).setInterpolator(Motion.EASE_OUT).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (!karaokeOpen) {
                            karaokeOverlay.setVisibility(View.GONE);
                            karaokeOverlay.setTranslationY(0f);
                        }
                    }
                }).start();
            } else {
                karaokeOverlay.setVisibility(View.GONE);
            }
        }
        callbacks.onKaraokeChanged();
        updateKaraokeTitle();
        updateOffsetBadge();
        renderPosition();
    }

    private void updateKaraokeTitle() {
        int duration = MacBridge.active() && MacBridge.duration > 0 ? MacBridge.duration : trackDurationSec;
        long lastWords = 0;
        if (currentMedia != null) {
            for (int i = currentMedia.lyrics.size() - 1; i >= 0; i--) {
                app.ray.player.data.LyricTimeline.Line line = currentMedia.lyrics.get(i);
                if (!line.text.isEmpty()) { lastWords = line.timeMs; break; }
            }
        }
        karaokeOverlay.setTrack(currentTitle, trackInfoBox.artist(),
            duration > 0 && lastWords > duration * 1000L + 5000L);
    }

    private void applyTrackMedia(MediaStore.TrackMedia media) {
        currentMedia = media;
        lyricOffsetMs = trackKey.isEmpty() ? 0 : getContext()
            .getSharedPreferences("lyrics_offsets", Context.MODE_PRIVATE).getLong(trackKey, 0);
        updateOffsetBadge();
        nowPlaying.resetLyrics();
        trackDurationSec = (media != null && media.durationSec > 0) ? media.durationSec : 0;

        if (karaokeOpen) updateKaraokeTitle();
        boolean hasCover = media != null && media.cover != null;
        updateArtwork();
        if (hasCover) {
            if (theme.id == Theme.THEME_AUTO) {
                int oldAcc = lastAccentColor != 0 ? lastAccentColor : theme.accent;
                theme.applyDynamicAccent(Theme.extractDominantAccent(media.cover));
                animateAccentColor(oldAcc, theme.accent);
            }
        } else if (theme.id == Theme.THEME_AUTO) {
            int oldAcc = lastAccentColor != 0 ? lastAccentColor : theme.accent;
            theme.resetDynamicFallback();
            animateAccentColor(oldAcc, theme.accent);
        }
        boolean hasLrc = media != null && media.hasLyrics();
        if (lyricCardBox != null) {
            boolean wasVis = lyricCardBox.getVisibility() == View.VISIBLE;
            lyricCardBox.animate().cancel();
            if (hasLrc) {
                if (!wasVis) {
                    lyricCardBox.setVisibility(View.VISIBLE);
                    lyricCardBox.setAlpha(0f);
                    lyricCardBox.setTranslationY(dp(12));
                    lyricCardBox.animate().withLayer().alpha(1f).translationY(0f).setDuration(Motion.ms(480)).setInterpolator(Motion.EASE_OUT).start();
                } else {
                    lyricCardBox.setAlpha(1f);
                    lyricCardBox.setTranslationY(0f);
                }
            } else if (wasVis) {
                lyricCardBox.animate().alpha(0f).setDuration(Motion.ms(180)).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (currentMedia == null || !currentMedia.hasLyrics()) {
                            lyricCardBox.setVisibility(View.GONE);
                        }
                    }
                }).start();
            }
        }
        if (!hasLrc && karaokeOpen) setKaraokeOpen(false);
        renderPosition();
    }

    private void updateSourcePillUi() {
        if (musicSourcePill != null && musicSourcePill.getParent() instanceof FrameLayout) {
            FrameLayout p = (FrameLayout) musicSourcePill.getParent();
            int idx = p.indexOfChild(musicSourcePill);
            if (idx >= 0) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) musicSourcePill.getLayoutParams();
                p.removeViewAt(idx);
                musicSourcePill = UiFactory.makeSourcePill(getContext(), theme, 0, sourceSelectListener);
                p.addView(musicSourcePill, idx, lp);
            }
        }
    }

    private void refreshStatus() {
        playPauseBtn.setIcon(isPlaying ? IconButton.ICON_PAUSE : IconButton.ICON_PLAY);
        artView.setPlaying(isPlaying);
        callbacks.onConnection(a2dpConnected);
        boolean hasTrack = currentTitle.length() > 0;
        if(emptyScreen!=(!hasTrack && Style.SILHOUETTE.on()))updateArtwork();
        if (progress != null) {
            progress.setVisibility(hasTrack ? View.VISIBLE : View.GONE);
        }
        if (reconnectBtn != null) {
            if (!a2dpConnected) {
                reconnectBtn.setText("Подключить телефон");
                reconnectBtn.setBackground(roundRect(0xFFFF8F00, Theme.R_BTN, 0));
                reconnectBtn.setTextColor(0xFF000000);
                reconnectBtn.setVisibility(View.VISIBLE);
            } else {
                // Connected & idle (or playing) — keep card ultra-clean, NO extra button!
                reconnectBtn.setVisibility(View.GONE);
            }
        }
        if (musicControlsRow != null && !karaokeOpen) {
            boolean wasConn = (lastA2dpConnectedUi != null && lastA2dpConnectedUi.booleanValue());
            if (!a2dpConnected) {
                musicControlsRow.animate().cancel();
                musicControlsRow.setVisibility(View.GONE);
            } else if (!wasConn) {
                Motion.slideInY(musicControlsRow, dp(24), Motion.CONTROLS_ENTER_MS, Motion.CONTROLS_ENTER_DELAY_MS);
                Motion.slideInY(trackInfoBox, dp(14), Motion.INFO_ENTER_MS, 0);
            } else {
                musicControlsRow.setVisibility(View.VISIBLE);
            }
        }
        lastA2dpConnectedUi = Boolean.valueOf(a2dpConnected);
        if (!a2dpConnected && !hasTrack) {
            trackInfoBox.setTrack("Нет подключения", "Подключи телефон по Bluetooth");
        } else if (a2dpConnected && !hasTrack) {
            trackInfoBox.setTrack("Телефон подключён", "Нажми Play или включи трек на телефоне");
        }
    }

    private int dp(int value) {
        return UiFactory.dp(getContext(), value);
    }

    public void onServiceState(final boolean connected) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() { serviceConnected = connected; refreshStatus(); }
        });
    }

    public void onA2dpState(final boolean connected) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (a2dpConnected && !connected) {
                    // Phone disconnected — clear stale track immediately!
                    currentTitle = "";
                    isPlaying = false;
                    trackKey = "";
                    requestGeneration++;
                    pendingTrackDir = 0;
                    handler.removeCallbacks(pendingTrackTimeout);
                    applyTrackMedia(null);
                    trackInfoBox.setTrack("Нет активного трека", "Подключи телефон по Bluetooth");
                }
                a2dpConnected = connected;
                refreshStatus();
            }
        });
    }

    public void onMusicInfo(final String title, final String artist) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                String t = title == null ? "" : title.trim();
                String a = artist == null ? "" : artist.trim();
                if (t.length() > 0) {
                    String key = PlaybackClock.key(a, t);
                    boolean changed = !key.equals(trackKey);
                    int dir = pendingTrackDir;
                    if (changed) {
                        handler.removeCallbacks(pendingTrackTimeout);
                        pendingTrackDir = 0;
                    }
                    if (!changed && dir != 0) {
                        // Keep track card held to the side until the genuinely NEW track arrives!
                        a2dpConnected = true;
                        refreshStatus();
                        return;
                    }
                    currentTitle = t;
                    trackInfoBox.setTrack(t, a);
                    if (changed) {
                        trackKey = key;
                        final long generation = ++requestGeneration;
                        currentMedia = null;
                        trackDurationSec = 0;
                        lyricCardBox.setVisibility(GONE);
                        if (karaokeOpen) setKaraokeOpen(false);
                        renderPosition();
                        // Keep previous cover/accent visible for direct smooth crossfade when lookup returns (<15ms cached!)
                        animateTrackSwap(dir < 0 ? -96f : 96f);
                        if (mediaStore != null) {

                            mediaStore.lookup(a, t, new MediaStore.Callback() {
                                @Override
                                public void onMediaReady(String ar, String ti, final MediaStore.TrackMedia m) {
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (generation != requestGeneration || !key.equals(trackKey)) return;
                                            applyTrackMedia(m);
                                        }
                                    });
                                }
                            });
                        }
                    } else if (dir != 0 && trackInfoBox != null) {
                        trackInfoBox.animate().translationX(0f).alpha(1f).scaleX(1f).scaleY(1f).setDuration(Motion.ms(220)).setInterpolator(Motion.EASE_OUT).start();
                    }
                    a2dpConnected = true;
                }
                refreshStatus();
            }
        });
    }

    public void onPlaybackState(final boolean playing) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                boolean wasWaiting = waitingPlayState;

                if (wasWaiting) {
                    waitingPlayState = false;
                    handler.removeCallbacks(pendingPlayTimeout);
                }
                isPlaying = playing;
                if (playing) a2dpConnected = true;
                refreshStatus();
                if (wasWaiting) {
                    bouncePlayButton();
                }
            }
        });
    }

    private void runOnUiThread(Runnable action) {
        if (released) return;
        if (Looper.myLooper() == Looper.getMainLooper()) action.run();
        else handler.post(() -> { if (!released) action.run(); });
    }
}
