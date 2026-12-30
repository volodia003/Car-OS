package app.ray.player.ui.components;

import app.ray.player.core.Style;
import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.ray.player.core.Theme;
import app.ray.player.core.UiFactory;

public final class TrackInfo extends LinearLayout {
    private final TextView titleView, artistView;

    public TrackInfo(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        titleView = new TextView(getContext());
        titleView.setText("Нет подключения");
        titleView.setTextColor(0xFFFFFFFF);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setShadowLayer(4f, 0f, 1f, 0xCC000000);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        titleView.setMarqueeRepeatLimit(-1);
        titleView.setSelected(true);
        titleView.setPadding(0, 0, 0, 0);
        addView(titleView);

        artistView = new TextView(getContext());
        artistView.setText("Подключи телефон по Bluetooth");
        artistView.setTextColor(0xB3FFFFFF); // Spotify/Yandex 70% white hierarchy
        artistView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        artistView.setShadowLayer(4f, 0f, 1f, 0xCC000000);
        artistView.setSingleLine(true);
        artistView.setEllipsize(TextUtils.TruncateAt.END);
        artistView.setPadding(0, UiFactory.dp(context, 2), 0, UiFactory.dp(context, 12));
        addView(artistView);
    }

    public void setTrack(String title, String artist) {
        titleView.setText(title);
        artistView.setText(artist);
    }

    public CharSequence artist() { return artistView.getText(); }

    public void applyLayout(int layout) {
        boolean driver = layout == Theme.LAYOUT_DRIVER_FOCUS;
        boolean split = layout == Theme.LAYOUT_SPLIT;
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, (driver ? 42 : split ? 30 : 32)+4*(Style.TITLE.value-1));
        artistView.setTextSize(TypedValue.COMPLEX_UNIT_SP, (driver ? 24 : split ? 19 : 20)+3*(Style.ARTIST.value-1));
        titleView.setTypeface(Style.type(),Typeface.BOLD);
        titleView.setSelected(Style.MARQUEE.on());
        titleView.setSingleLine(Style.MARQUEE.on() || (!driver && !split));
        if (!Style.MARQUEE.on() && (driver || split)) titleView.setMaxLines(2);
        titleView.setEllipsize(!Style.MARQUEE.on() ? TextUtils.TruncateAt.END : TextUtils.TruncateAt.MARQUEE);
    }
}
