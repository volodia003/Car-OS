package app.ray.player.ui.layouts;

import app.ray.player.ui.components.PanelDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.ray.player.bridge.KernelBridge;
import app.ray.player.core.Theme;
import app.ray.player.core.ThemeTokens;
import app.ray.player.core.UiFactory;
import app.ray.player.ui.layouts.BaseSubLayout;
import app.ray.player.ui.components.EqSlider;

/**
 * Self-contained 10-band hardware DSP Equalizer page (ui/layouts/eq/).
 * Talks directly to the MCU DSP via KernelBridge.setDspEqBand(band, 0..6).
 */
public final class EqLayout extends BaseSubLayout {
    private static final String[] EQ_LABELS_10 = {"32", "64", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"};

    public interface Callbacks {
        void onBackToSettings();
        void onToggleEnabled();
        int[] presetValues(int index);
        void onPresetSelected(int presetIdx);
        void onOpenStockDsp();
        int readHwBand(int band);
        boolean isEqEnabled();
    }

    private final KernelBridge kernel;
    private final Callbacks cb;
    private final TextView toggleBtn, status;
    private final TextView[] chips, saved = new TextView[2];
    private final Curve card;
    private final android.content.SharedPreferences prefs;
    private final EqSlider[] sliders = new EqSlider[10];
    private final TextView[] dbLabels = new TextView[10];

    public EqLayout(Context context, KernelBridge kernel, Theme theme, String[] presetNames, final Callbacks cb) {
        super(context, theme, "DSP (10 полос)", new Runnable() {
            @Override
            public void run() { if (cb != null) cb.onBackToSettings(); }
        });
        this.kernel = kernel;
        this.cb = cb;
        chips = new TextView[presetNames.length];
        prefs = context.getSharedPreferences("eq_slots",0);

        toggleBtn = UiFactory.makeChip(context, cb != null && cb.isEqEnabled() ? "EQ: ВКЛ" : "EQ: ВЫКЛ", Theme.BG_BTN, Theme.TEXT_MAIN);
        toggleBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (EqLayout.this.cb != null) EqLayout.this.cb.onToggleEnabled();
                updateToggleUi();
            }
        });
        addHeaderRight(toggleBtn, UiFactory.marginLp(LayoutParams.WRAP_CONTENT, UiFactory.dp(context, 48), 0, UiFactory.dp(context, ThemeTokens.GAP_SM)));

        TextView hwBtn = UiFactory.makeChip(context, "Штат. DSP", Theme.BG_BTN, Theme.TEXT_MAIN);
        hwBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) { if (EqLayout.this.cb != null) EqLayout.this.cb.onOpenStockDsp(); }
        });
        addHeaderRight(hwBtn, new LayoutParams(LayoutParams.WRAP_CONTENT, UiFactory.dp(context, 48)));

        LinearLayout presets = new LinearLayout(context);
        presets.setOrientation(HORIZONTAL);
        presets.setPadding(0, 0, 0, UiFactory.dp(context, ThemeTokens.GAP));
        for (int i = 0; i < presetNames.length; i++) {
            final int p = i;
            TextView chip = UiFactory.makeControlButton(context, presetNames[i], Theme.BG_CARD, Theme.TEXT_MAIN, ThemeTokens.SP_CHIP);
            chips[i] = chip;
            chip.setBackground(UiFactory.roundRect(context, Theme.BG_CARD, ThemeTokens.R_CHIP, Theme.STROKE_SUBTLE));
            chip.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) { if (EqLayout.this.cb != null) EqLayout.this.cb.onPresetSelected(p); updateSelection(); }
            });
            LayoutParams lp = new LayoutParams(0, UiFactory.dp(context, ThemeTokens.BTN_H_SM), 1f);
            lp.setMargins(i == 0 ? 0 : UiFactory.dp(context, 4), 0, i == presetNames.length - 1 ? 0 : UiFactory.dp(context, 4), 0);
            presets.addView(chip, lp);
        }
        addView(presets);

        card = new Curve(context);
        card.setOrientation(HORIZONTAL);
        card.setBackground(UiFactory.roundRect(context, Theme.BG_CARD, ThemeTokens.R_CARD, Theme.STROKE_SUBTLE));
        card.setPadding(UiFactory.dp(context, 8), UiFactory.dp(context, 16), UiFactory.dp(context, 8), UiFactory.dp(context, 16));

        for (int i = 0; i < 10; i++) {
            final int band = i;
            LinearLayout col = new LinearLayout(context);
            col.setOrientation(VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);

            TextView db = new TextView(context);
            db.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            db.setTypeface(Typeface.DEFAULT_BOLD);
            db.setGravity(Gravity.CENTER);
            dbLabels[i] = db;
            col.addView(db);

            EqSlider slider = new EqSlider(context);
            int cur = cb != null ? cb.readHwBand(i) : 3;
            float norm = (cur - 3) / 3f;
            slider.setValue(norm);
            updateDbLabel(i, norm);
            slider.setOnChangeListener(new EqSlider.OnChangeListener() {
                @Override
                public void onChanged(float value) {
                    int hw = Math.max(0, Math.min(6, Math.round(((value + 1f) * 0.5f) * 6f)));
                    updateDbLabel(band, (hw - 3) / 3f);
                    updateSelection();
                    if (EqLayout.this.kernel != null) EqLayout.this.kernel.setDspEqBand(band, hw);
                }
            });
            sliders[i] = slider;
            col.addView(slider, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

            TextView freq = new TextView(context);
            freq.setText(EQ_LABELS_10[i]);
            freq.setTextColor(Theme.TEXT_DIM);
            freq.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            freq.setGravity(Gravity.CENTER);
            col.addView(freq);

            card.addView(col, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
        }
        addView(card, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout footer = new LinearLayout(context);
        footer.setPadding(0,UiFactory.dp(context,8),0,0);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        status = new TextView(context);
        status.setTextColor(Theme.TEXT_DIM);
        status.setTextSize(14);
        footer.addView(status,new LayoutParams(0,LayoutParams.WRAP_CONTENT,1));
        for (int i=0;i<2;i++) {
            final int slot = i;
            TextView button = UiFactory.makeChip(context,"Мой " + (i+1),Theme.BG_BTN,Theme.TEXT_MAIN);
            saved[i] = button;
            button.setOnClickListener(v -> loadSlot(slot));
            button.setOnLongClickListener(v -> {
                prefs.edit().putString("slot"+slot,encode(levels())).apply();
                PanelDialog.notifyUser(context,"Настройка сохранена · Мой " + (slot+1));
                updateSelection();
                return true;
            });
            LayoutParams lp = new LayoutParams(UiFactory.dp(context,98),UiFactory.dp(context,48));
            lp.leftMargin = UiFactory.dp(context,8);
            footer.addView(button,lp);
        }
        addView(footer);
        updateSelection();
    }

    private int[] levels() {
        int[] values = new int[sliders.length];
        for (int i=0;i<values.length;i++) values[i] = Math.round(sliders[i].getValue()*3)+3;
        return values;
    }

    private static String encode(int[] values) {
        StringBuilder text = new StringBuilder();
        for (int value : values) text.append(value);
        return text.toString();
    }

    private void loadSlot(int slot) {
        String value = prefs.getString("slot"+slot,"");
        if (!value.matches("[0-6]{10}")) {
            PanelDialog.notifyUser(getContext(),"Чтобы сохранить настройку, удерживайте кнопку");
            return;
        }
        for (int i=0;i<sliders.length;i++) {
            int level = value.charAt(i)-'0';
            float norm = (level-3)/3f;
            sliders[i].setValue(norm);
            updateDbLabel(i,norm);
            kernel.setDspEqBand(i,level);
        }
        updateSelection();
    }

    private void highlight(TextView button,boolean active) {
        button.setTextColor(active ? theme.accentText : Theme.TEXT_MAIN);
        button.setBackground(UiFactory.roundRect(getContext(),active ? theme.accent : Theme.BG_BTN,
            Theme.R_CHIP,active ? 0 : Theme.STROKE_SUBTLE));
    }

    private void updateSelection() {
        int[] values = levels();
        String label = "Своя настройка";
        for (int i=0;i<chips.length;i++) {
            boolean active = cb != null && java.util.Arrays.equals(values,cb.presetValues(i));
            highlight(chips[i],active);
            if (active) label = chips[i].getText().toString();
        }
        String encoded = encode(values);
        for (int i=0;i<saved.length;i++) {
            boolean active = encoded.equals(prefs.getString("slot"+i,""));
            highlight(saved[i],active);
        }
        status.setText(label + " · Удерживайте «Мой» для записи");
        card.invalidate();
    }

    private final class Curve extends LinearLayout {
        private final android.graphics.Paint pen = new android.graphics.Paint(1);
        private final android.graphics.Path path = new android.graphics.Path();
        Curve(Context ctx) {
            super(ctx);
            pen.setStyle(android.graphics.Paint.Style.STROKE);
            pen.setStrokeWidth(UiFactory.dp(ctx,3));
        }
        @Override protected void dispatchDraw(android.graphics.Canvas canvas) {
            path.reset();
            float lastX=0,lastY=0;
            for (int i=0;i<sliders.length;i++) {
                View column = getChildAt(i);
                float x = column.getLeft()+column.getWidth()*.5f;
                float y = column.getTop()+sliders[i].getTop()+sliders[i].thumbY();
                float mid = (lastX+x)*.5f;
                if (i==0) path.moveTo(x,y);
                else path.cubicTo(mid,lastY,mid,y,x,y);
                lastX=x;
                lastY=y;
            }
            pen.setColor(theme.accent);
            pen.setAlpha(175);
            canvas.drawPath(path,pen);
            super.dispatchDraw(canvas);
        }
    }

    public EqSlider[] getSliders() {
        return sliders;
    }

    public void updateDbLabel(int band, float norm) {
        if (band < 0 || band >= dbLabels.length || dbLabels[band] == null) return;
        int hw = Math.max(0, Math.min(6, Math.round(((norm + 1f) * 0.5f) * 6f)));
        int d = hw - 3;
        dbLabels[band].setText((d > 0 ? "+" : "") + d);
        dbLabels[band].setTextColor(d == 0 ? Theme.TEXT_DIM : Theme.TEXT_MAIN);
    }

    public void updateToggleUi() {
        boolean on = cb != null && cb.isEqEnabled();
        toggleBtn.setText(on ? "EQ: ВКЛ" : "EQ: ВЫКЛ");
        toggleBtn.setBackground(UiFactory.roundRect(getContext(), on ? theme.accent : Theme.BG_BTN, ThemeTokens.R_CHIP, on ? theme.accent : 0));
        toggleBtn.setTextColor(on ? theme.accentText : Theme.TEXT_DIM);
    }

    @Override
    public void applyTheme() {
        updateToggleUi();
        updateSelection();
        for (int i = 0; i < sliders.length; i++) {
            if (sliders[i] != null) {
                sliders[i].setAccent(theme.accent);
                updateDbLabel(i, sliders[i].getValue());
            }
        }
    }
}
