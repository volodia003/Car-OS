package app.ray.player.ui.components;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import app.ray.player.core.Motion;
import app.ray.player.core.Theme;
import app.ray.player.core.ThemeTokens;
import app.ray.player.core.UiFactory;
import app.ray.player.data.AudioController;

/**
 * Compact side panel anchored next to the left rail for setting the maximum volume limit.
 * Opened via triple-tap on the Mute/Volume button so drivers get finer slider precision
 * and speaker protection.
 */
public final class VolumeLimitPanel extends LinearLayout {
    public interface Listener {
        void onLimitChanged(int newLimit);
        void onDismiss();
    }

    private final AudioController audioCtrl;
    private final Listener listener;
    private Theme theme;

    private final TextView valueView, done;
    private final SeekBar seekBar;
    private final TextView[] presetBtns = new TextView[4];
    private final int[] presetValues = {20, 25, 30, 40};

    public VolumeLimitPanel(Context context, AudioController audioCtrl, Theme theme, Listener listener) {
        super(context);
        this.audioCtrl = audioCtrl;
        this.theme = theme;
        this.listener = listener;

        setOrientation(VERTICAL);
        setBackgroundColor(0x00000000);
        int pad = UiFactory.dp(context, ThemeTokens.PAD);
        setPadding(pad, UiFactory.dp(context, 20), pad, pad);
        setClickable(true);

        TextView title = new TextView(context);
        title.setText("Лимит громкости");
        title.setTextColor(Theme.TEXT_MAIN);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        addView(title);

        TextView sub = new TextView(context);
        sub.setText("Шкала и свайп ограничены этим порогом");
        sub.setTextColor(Theme.TEXT_DIM);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sub.setPadding(0, UiFactory.dp(context, 2), 0, UiFactory.dp(context, 12));
        addView(sub);

        valueView = new TextView(context);
        valueView.setTextColor(Theme.TEXT_MAIN);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        valueView.setTypeface(Typeface.DEFAULT_BOLD);
        valueView.setGravity(Gravity.CENTER);
        valueView.setPadding(0, 0, 0, UiFactory.dp(context, 8));
        addView(valueView);

        final int hwMax = audioCtrl.getHwMaxVolume();
        presetValues[3] = hwMax;

        seekBar = new SeekBar(context);
        seekBar.setMax(Math.max(1, hwMax - 10));
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int limit = 10 + progress;
                updateValueText(limit, hwMax);
                if (fromUser) {
                    VolumeLimitPanel.this.audioCtrl.setVolumeLimit(limit);
                    updatePresetChips(limit);
                    if (VolumeLimitPanel.this.listener != null) {
                        VolumeLimitPanel.this.listener.onLimitChanged(limit);
                    }
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        LayoutParams sbLp = new LayoutParams(LayoutParams.MATCH_PARENT, UiFactory.dp(context, 48));
        sbLp.bottomMargin = UiFactory.dp(context, 12);
        addView(seekBar, sbLp);

        LinearLayout chipRow = new LinearLayout(context);
        chipRow.setOrientation(HORIZONTAL);
        for (int i = 0; i < 4; i++) {
            final int pv = Math.min(hwMax, presetValues[i]);
            String lbl = (i == 3) ? "Макс" : String.valueOf(pv);
            TextView chip = UiFactory.makeChip(context, lbl, Theme.BG_BTN, Theme.TEXT_MAIN);
            chip.setSingleLine(true);
            chip.setMaxLines(1);
            chip.setPadding(UiFactory.dp(context, 4), 0, UiFactory.dp(context, 4), 0);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            chip.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    Motion.bounce(v);
                    VolumeLimitPanel.this.audioCtrl.setVolumeLimit(pv);
                    refresh();
                    if (VolumeLimitPanel.this.listener != null) {
                        VolumeLimitPanel.this.listener.onLimitChanged(pv);
                    }
                }
            });
            presetBtns[i] = chip;
            LayoutParams cLp = new LayoutParams(0, UiFactory.dp(context, 48), (i == 3) ? 1.25f : 1f);
            if (i > 0) cLp.leftMargin = UiFactory.dp(context, 6);
            chipRow.addView(chip, cLp);
        }
        LayoutParams crLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        crLp.bottomMargin = UiFactory.dp(context, 12);
        addView(chipRow, crLp);

        addView(new View(context), new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        done = UiFactory.makeControlButton(context, "Готово", theme.accent, theme.accentText, 13);
        done.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                Motion.bounce(v);
                if (VolumeLimitPanel.this.listener != null) {
                    VolumeLimitPanel.this.listener.onDismiss();
                }
            }
        });
        addView(done, new LayoutParams(LayoutParams.MATCH_PARENT, UiFactory.dp(context, 48)));

        refresh();
    }

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        valueView.setTextColor(Theme.TEXT_MAIN);
        refresh();
    }

    public void refresh() {
        int hwMax = audioCtrl.getHwMaxVolume();
        int cur = audioCtrl.getVolumeLimit();
        seekBar.setMax(Math.max(1, hwMax - 10));
        seekBar.setProgress(Math.max(0, cur - 10));
        done.setBackground(UiFactory.roundRect(getContext(), theme.accent, Theme.R_BTN, 0));
        done.setTextColor(theme.accentText);
        UiFactory.tintSeekBar(seekBar, theme.accent);
        updateValueText(cur, hwMax);
        updatePresetChips(cur);
    }

    private void updateValueText(int limit, int hwMax) {
        valueView.setText("Макс: " + limit + " / " + hwMax);
    }

    private void updatePresetChips(int limit) {
        Context ctx = getContext();
        for (int i = 0; i < presetBtns.length; i++) {
            if (presetBtns[i] == null) continue;
            boolean sel = (limit == presetValues[i]);
            presetBtns[i].setBackground(UiFactory.roundRect(
                ctx, sel ? theme.accent : Theme.BG_BTN, ThemeTokens.R_CHIP, sel ? theme.accent : Theme.STROKE_SUBTLE
            ));
            presetBtns[i].setTextColor(sel ? theme.accentText : Theme.TEXT_MAIN);
        }
    }
}
