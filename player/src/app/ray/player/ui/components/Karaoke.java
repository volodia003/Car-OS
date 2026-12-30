package app.ray.player.ui.components;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.ray.player.core.Theme;
import app.ray.player.core.UiFactory;

public final class Karaoke extends LinearLayout {
    public interface OffsetListener { void change(long delta); }
    private final TextView karaokeTitleView, karaokeArtistView, lrcOffsetBadge;
    private final LyricsView lyricsView;

    public LyricsView lyrics() { return lyricsView; }

    public void setTrack(String title, CharSequence artist, boolean timingMismatch) {
        karaokeTitleView.setText(title);
        karaokeArtistView.setText(timingMismatch ? "Возможно, другая версия трека" : artist);
        karaokeArtistView.setTextColor(timingMismatch ? 0xFFFFC46B : 0xB3FFFFFF);
    }

    public void setOffset(long ms, int accent) {
        String value = ms % 1000 == 0 ? Long.toString(ms / 1000)
            : String.format(java.util.Locale.US, "%.1f", ms / 1000.0);
        lrcOffsetBadge.setText((ms > 0 ? "+" : "") + value + "с");
        lrcOffsetBadge.setTextColor(ms == 0 ? Theme.TEXT_DIM : Theme.TEXT_MAIN);
    }

    public Karaoke(Context context, Theme theme, OffsetListener offset, Runnable close) {
        super(context);
        setOrientation(LinearLayout.VERTICAL);
        setBackground(UiFactory.roundRect(context, 0xFF050507, Theme.R_CARD, 0));
        setPadding(dp(24), dp(16), dp(24), dp(16));
        setClickable(true);
        setVisibility(View.GONE);

        LinearLayout kTop = new LinearLayout(getContext());
        kTop.setOrientation(LinearLayout.HORIZONTAL);
        kTop.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout kTrackCol = new LinearLayout(getContext());
        kTrackCol.setOrientation(LinearLayout.VERTICAL);
        karaokeTitleView = new TextView(getContext());
        karaokeTitleView.setText("");
        karaokeTitleView.setTextColor(0xFFFFFFFF);
        karaokeTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        karaokeTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        karaokeTitleView.setSingleLine(true);
        karaokeTitleView.setEllipsize(TextUtils.TruncateAt.END);
        kTrackCol.addView(karaokeTitleView);

        karaokeArtistView = new TextView(getContext());
        karaokeArtistView.setText("");
        karaokeArtistView.setTextColor(0xB3FFFFFF);
        karaokeArtistView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        karaokeArtistView.setSingleLine(true);
        karaokeArtistView.setEllipsize(TextUtils.TruncateAt.END);
        kTrackCol.addView(karaokeArtistView);
        kTop.addView(kTrackCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        // Large tactile segmented timing sync pill matching Home screen radius (16dp)
        LinearLayout syncPill = new LinearLayout(getContext());
        syncPill.setOrientation(LinearLayout.HORIZONTAL);
        syncPill.setGravity(Gravity.CENTER_VERTICAL);
        syncPill.setBackground(UiFactory.roundRect(context, Theme.BG_BTN, Theme.R_BTN, Theme.STROKE_SUBTLE));
        syncPill.setPadding(dp(4), dp(4), dp(4), dp(4));

        TextView m5 = UiFactory.makeControlButton(context, "−0,5", 0x00000000, Theme.TEXT_MAIN, 16);
        m5.setPadding(dp(16), 0, dp(16), 0);
        m5.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { offset.change(-500L); }
        });
        m5.setContentDescription("Минус полсекунды, удержание — минус пять секунд");
        m5.setOnLongClickListener(v -> { offset.change(-5000L); return true; });
        syncPill.addView(m5, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)));

        lrcOffsetBadge = UiFactory.makeControlButton(context, "0с", 0x22FFFFFF, Theme.TEXT_MAIN, 14);
        lrcOffsetBadge.setBackground(UiFactory.roundRect(context, 0x22FFFFFF, 12, 0));
        lrcOffsetBadge.setPadding(dp(14), 0, dp(14), 0);
        lrcOffsetBadge.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { offset.change(0L); }
        });
        syncPill.addView(lrcOffsetBadge, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)));

        TextView p5 = UiFactory.makeControlButton(context, "+0,5", 0x00000000, Theme.TEXT_MAIN, 16);
        p5.setPadding(dp(16), 0, dp(16), 0);
        p5.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { offset.change(+500L); }
        });
        p5.setContentDescription("Плюс полсекунды, удержание — плюс пять секунд");
        p5.setOnLongClickListener(v -> { offset.change(+5000L); return true; });
        syncPill.addView(p5, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)));

        kTop.addView(syncPill, UiFactory.marginLp(LinearLayout.LayoutParams.WRAP_CONTENT, dp(56), 0, dp(12)));

        TextView kClose = UiFactory.makeControlButton(context, "×", Theme.BG_BTN, Theme.TEXT_MAIN, 18);
        kClose.setBackground(UiFactory.roundRect(context, Theme.BG_BTN, Theme.R_BTN, Theme.STROKE_SUBTLE));
        kClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { close.run(); }
        });
        kTop.addView(kClose, new LinearLayout.LayoutParams(dp(56), dp(56)));
        addView(kTop, UiFactory.marginTopBottom(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(8)));

        lyricsView = new LyricsView(getContext());
        lyricsView.setAccent(theme.accent);
        addView(lyricsView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ));

    }

    private int dp(int value) { return UiFactory.dp(getContext(), value); }
}
