package app.ray.player.ui.layouts;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.ray.player.core.Theme;
import app.ray.player.core.ThemeTokens;
import app.ray.player.core.UiFactory;

/**
 * Abstract base class for all secondary Volodia OS layouts (EQ, Wheel, Bluetooth, Settings sub-layouts).
 * Guarantees identical outer padding, top-left "← Настройки" back button, title typography,
 * and polymorphic applyTheme() / onOpen() lifecycle hooks.
 */
public abstract class BaseSubLayout extends LinearLayout {
    protected final Theme theme;
    protected final LinearLayout headerRow;
    protected final TextView backBtn;
    protected final TextView titleView;

    protected BaseSubLayout(Context context, Theme theme, String title, final Runnable onBack) {
        super(context);
        this.theme = theme;
        setOrientation(VERTICAL);
        setBackgroundColor(Theme.BG_ROOT);
        int pad = UiFactory.dp(context, ThemeTokens.PAD);
        setPadding(pad, pad, pad, pad);

        headerRow = new LinearLayout(context);
        headerRow.setOrientation(HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, 0, 0, UiFactory.dp(context, ThemeTokens.GAP));

        backBtn = UiFactory.makeChip(context, "← Настройки", Theme.BG_BTN, Theme.TEXT_MAIN);
        backBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                onBeforeBack();
                if (onBack != null) onBack.run();
            }
        });
        headerRow.addView(backBtn, UiFactory.marginLp(
            LayoutParams.WRAP_CONTENT, UiFactory.dp(context, 48), 0, UiFactory.dp(context, ThemeTokens.GAP)
        ));

        titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextColor(Theme.TEXT_MAIN);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        headerRow.addView(titleView, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        addView(headerRow);
    }

    /** Appends an optional action chip/label on the right side of the unified header. */
    protected void addHeaderRight(View view, LayoutParams lp) {
        headerRow.addView(view, lp);
    }

    /** Optional hook invoked right before navigating back to Settings (e.g. stop BT scan). */
    public void navigateBack() { backBtn.performClick(); }
    public void setReturnLabel(String label) { backBtn.setText("← " + label); }

    protected void onBeforeBack() {}

    /** Optional lifecycle hook invoked when the page becomes the active child of contentHost. */
    public void onOpen() {}

    /** Polymorphic theme refresh called across all active/cached sub-layouts. */
    public abstract void applyTheme();
}
