package app.ray.player.ui.components;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.ray.player.core.Motion;
import app.ray.player.core.Theme;
import app.ray.player.core.UiFactory;

public final class Dashboard extends LinearLayout {
    private final TextView dashClockView, dashDateView;

    public void setAccent(int color) { dashClockView.setTextColor(color); dashClockView.setTypeface(app.ray.player.core.Style.type()); }

    public void updateClock(String time, String date) {
        dashClockView.setText(time);
        dashDateView.setText(date);
    }

    public Dashboard(Context context, Theme theme, Runnable navigate, Runnable radio) {
        super(context);
        setOrientation(LinearLayout.VERTICAL);
        setVisibility(View.GONE);

        LinearLayout timeCard = new LinearLayout(getContext());
        timeCard.setOrientation(LinearLayout.VERTICAL);
        timeCard.setGravity(Gravity.CENTER_VERTICAL);
        timeCard.setBackground(UiFactory.roundRect(context, Theme.BG_CARD, Theme.R_CARD, Theme.STROKE_SUBTLE));
        timeCard.setPadding(dp(Theme.PAD), dp(Theme.PAD), dp(Theme.PAD), dp(Theme.PAD));

        dashClockView = new TextView(getContext());
        dashClockView.setTextColor(theme.accent);
        dashClockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 44);
        dashClockView.setTypeface(Typeface.DEFAULT_BOLD);
        timeCard.addView(dashClockView);

        dashDateView = new TextView(getContext());
        dashDateView.setTextColor(Theme.TEXT_DIM);
        dashDateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        timeCard.addView(dashDateView);

        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        );
        tcLp.bottomMargin = dp(Theme.GAP);
        addView(timeCard, tcLp);

        LinearLayout quickRow = new LinearLayout(getContext());
        quickRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView dashNaviBtn = UiFactory.makeControlButton(context, "Навигатор", Theme.BG_BTN, Theme.TEXT_MAIN, 14);
        dashNaviBtn.setBackground(UiFactory.roundRect(context, Theme.BG_BTN, Theme.R_BTN, Theme.STROKE_SUBTLE));
        dashNaviBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { Motion.bounce(v); navigate.run(); }
        });
        LinearLayout.LayoutParams nLp = UiFactory.marginLp(0, dp(88), 0, dp(Theme.GAP));
        nLp.weight = 1f;
        quickRow.addView(dashNaviBtn, nLp);

        TextView dashRadioBtn = UiFactory.makeControlButton(context, "Радио FM", Theme.BG_BTN, Theme.TEXT_MAIN, 14);
        dashRadioBtn.setBackground(UiFactory.roundRect(context, Theme.BG_BTN, Theme.R_BTN, Theme.STROKE_SUBTLE));
        dashRadioBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { Motion.bounce(v); radio.run(); }
        });
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, dp(88), 1f);
        quickRow.addView(dashRadioBtn, rLp);

        addView(quickRow, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ));

    }

    private int dp(int value) { return UiFactory.dp(getContext(), value); }
}
