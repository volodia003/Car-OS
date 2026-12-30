package app.ray.player.ui.layouts;

import app.ray.player.ui.components.PanelDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.ray.player.bridge.RadioBridge;
import app.ray.player.core.RadioBand;
import app.ray.player.core.Theme;
import app.ray.player.core.UiFactory;
import app.ray.player.ui.components.IconButton;
import app.ray.player.ui.components.MediaCardShell;
import app.ray.player.ui.components.RadioScaleView;

public final class RadioLayout extends LinearLayout {
    private final RadioBridge radio;
    private final MediaCardShell shell;
    private final RadioScaleView scale;
    private final TextView frequency, unit, station, status, save;
    private final TextView[] bands = new TextView[3];
    private final LinearLayout[] slots = new LinearLayout[6];
    private final TextView[] values = new TextView[6], names = new TextView[6];
    private final int[] memory = new int[6];
    private Theme theme;
    private boolean saving;

    public RadioLayout(Context context, RadioBridge radio, Theme theme, UiFactory.SourceSelectListener source) {
        super(context);
        this.radio = radio;
        this.theme = theme;
        setOrientation(VERTICAL);
        setBackgroundColor(Theme.BG_ROOT);
        int pad = dp(Theme.PAD);
        setPadding(pad,pad,pad,pad);
        shell = new MediaCardShell(context, theme, 1, source);
        LinearLayout card = box(VERTICAL);
        card.setPadding(dp(12),dp(10),dp(12),dp(12));
        LinearLayout header = box(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        for (int i=0; i<bands.length; i++) {
            final int index = i;
            bands[i] = label(RadioBridge.BANDS[i],16,true);
            bands[i].setOnClickListener(v -> {
                saving = false;
                radio.selectBand(index);
                updateUi();
            });
            LayoutParams lp = new LayoutParams(dp(80),dp(48));
            lp.rightMargin = dp(6);
            header.addView(bands[i],lp);
        }
        save = label("",15,true);
        save.setOnClickListener(v -> { saving = !saving; updateUi(); });
        header.addView(save,new LayoutParams(dp(135),dp(48)));
        card.addView(header,new LayoutParams(-1,dp(48)));

        LinearLayout tuning = box(HORIZONTAL);
        tuning.setGravity(Gravity.CENTER_VERTICAL);
        addArrow(tuning, -1, true);
        addArrow(tuning, -1, false);
        LinearLayout dial = box(VERTICAL);
        dial.setGravity(Gravity.CENTER);
        dial.setOnClickListener(v -> enterFrequency());
        dial.setContentDescription("Ввести частоту");
        LinearLayout readout = box(HORIZONTAL);
        readout.setGravity(Gravity.CENTER);
        frequency = label("",64,true);
        frequency.setIncludeFontPadding(false);
        unit = label("",16,true);
        unit.setPadding(dp(6),dp(23),0,0);
        readout.addView(frequency);
        readout.addView(unit);
        dial.addView(readout,new LayoutParams(-1,-2));
        station = label("",16,false);
        dial.addView(station,new LayoutParams(-1,dp(24)));
        tuning.addView(dial,new LayoutParams(0,-1,1));
        addArrow(tuning, 1, false);
        addArrow(tuning, 1, true);
        card.addView(tuning,new LayoutParams(-1,0,1));

        scale = new RadioScaleView(context);
        scale.setContentDescription("Шкала настройки частоты");
        scale.setOnTuneListener(new RadioScaleView.OnTuneListener() {
            public void onPreview(int value) { display(value); }
            public void onFreqChanged(int value) { saving = false; radio.setFreq(value); }
        });
        card.addView(scale,new LayoutParams(-1,dp(76)));

        LinearLayout info = box(HORIZONTAL);
        info.setGravity(Gravity.CENTER_VERTICAL);
        TextView caption = label("Станции",17,true);
        caption.setGravity(Gravity.CENTER_VERTICAL);
        info.addView(caption,new LayoutParams(0,-1,1));
        status = label("",14,false);
        info.addView(status,new LayoutParams(-2,-2));
        card.addView(info,new LayoutParams(-1,dp(38)));
        for (int row=0; row<2; row++) {
            LinearLayout pair = box(HORIZONTAL);
            for (int col=0; col<3; col++) {
                final int i = row*3+col;
                LinearLayout slot = box(VERTICAL);
                slots[i] = slot;
                slot.setGravity(Gravity.CENTER);
                slot.setPadding(dp(6),0,dp(6),0);
                values[i] = label("",23,true);
                names[i] = label("",14,false);
                slot.addView(values[i],new LayoutParams(-1,-2));
                slot.addView(names[i],new LayoutParams(-1,-2));
                slot.setOnClickListener(v -> {
                    if (saving) confirmSave(i);
                    else radio.selectPreset(i);
                });
                slot.setOnLongClickListener(v -> { editSlot(i); return true; });
                LayoutParams cell = new LayoutParams(0,-1,1);
                if (col > 0) cell.leftMargin = dp(8);
                pair.addView(slot,cell);
            }
            LayoutParams rowParams = new LayoutParams(-1,dp(65));
            if (row > 0) rowParams.topMargin = dp(8);
            card.addView(pair,rowParams);
        }
        shell.setContent(card);
        addView(shell,new LayoutParams(-1,-1));
        updateUi();
    }

    private void addArrow(LinearLayout row, int direction, boolean preset) {
        boolean right = direction > 0;
        int icon = preset ? (right ? IconButton.ICON_DOUBLE_RIGHT : IconButton.ICON_DOUBLE_LEFT)
            : (right ? IconButton.ICON_RIGHT : IconButton.ICON_LEFT);
        IconButton button = new IconButton(getContext(),icon,Theme.BG_BTN,Theme.TEXT_MAIN,dp(16));
        button.setBorderColor(Theme.STROKE_SUBTLE);
        button.setContentDescription(preset ?
            (right ? "Следующая станция" : "Предыдущая станция") :
            (right ? "Увеличить частоту" : "Уменьшить частоту"));
        button.setOnClickListener(v -> {
            saving = false;
            if (preset) radio.nextPreset(direction);
            else radio.step(direction);
        });
        LayoutParams lp = new LayoutParams(dp(76),dp(72));
        if (!preset) lp.setMargins(dp(10),0,dp(10),0);
        row.addView(button,lp);
    }

    private int dp(int value) { return UiFactory.dp(getContext(),value); }

    private LinearLayout box(int orientation) {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(orientation);
        return box;
    }

    private TextView label(String text,int size,boolean bold) {
        TextView v = new TextView(getContext());
        v.setText(text);
        v.setGravity(Gravity.CENTER);
        v.setTextSize(size);
        v.setSingleLine();
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setTextColor(bold ? Theme.TEXT_MAIN : Theme.TEXT_DIM);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        saving = false;
        applyTheme(theme);
    }

    public void applyTheme(Theme value) {
        theme = value;
        shell.refreshTheme();
        updateUi();
    }

    private void display(int value) {
        frequency.setText(radio.formatFreq(value));
        String text = "Ввести частоту";
        for (int i=0; i<memory.length; i++) {
            if (memory[i] == value && !radio.getPresetName(i).isEmpty()) {
                text = radio.getPresetName(i);
                break;
            }
        }
        station.setText(saving ? "Выбери станцию ниже" : text);
    }

    public void updateUi() {
        int band = radio.getBandIdx();
        boolean active = radio.isActive();
        for (int i=0; i<bands.length; i++) {
            bands[i].setSelected(i == band);
            bands[i].setTextColor(i == band ? theme.accentText : Theme.TEXT_MAIN);
            bands[i].setBackground(UiFactory.roundRect(getContext(),i == band ? theme.accent : Theme.BG_BTN,12,0));
        }
        String hardware = android.os.Build.HARDWARE;
        boolean emulator = "ranchu".equals(hardware) || "goldfish".equals(hardware);
        status.setText(radio.isHardwareConnected() ?
            "Тюнер подключён" : emulator ? "Демо без эфира" : "Нет связи с тюнером");
        frequency.setTextColor(active ? Theme.TEXT_MAIN : Theme.TEXT_DIM);
        unit.setText(band == 2 ? "кГц" : "МГц");
        save.setText(saving ? "Отмена" : "Сохранить");
        save.setBackground(UiFactory.roundRect(getContext(),saving ? theme.accentSoftBg : Theme.BG_BTN,12,
            saving ? theme.accent : Theme.STROKE_SUBTLE));
        for (int i=0; i<memory.length; i++) {
            memory[i] = radio.getPreset(i);
            String name = radio.getPresetName(i);
            boolean selected = active && memory[i] == radio.getFreq();
            values[i].setText(radio.formatFreq(memory[i]));
            names[i].setText(name.isEmpty() ? "Канал " + (i+1) : name);
            values[i].setTextColor(selected ? theme.accentText : Theme.TEXT_MAIN);
            names[i].setTextColor(selected ? theme.accentText : Theme.TEXT_DIM);
            slots[i].setSelected(selected);
            slots[i].setBackground(UiFactory.roundRect(getContext(),selected ? theme.accent : Theme.BG_BTN,
                12, selected || saving ? theme.accent : Theme.STROKE_SUBTLE));
        }
        display(radio.getFreq());
        scale.setState(band,radio.getFreq(),memory,theme.accent);
    }

    public boolean cancelSave() {
        if (!saving) return false;
        saving = false;
        updateUi();
        return true;
    }

    private void enterFrequency() {
        int band = radio.getBandIdx();
        EditText input = new EditText(getContext());
        input.setSingleLine();
        input.setKeyListener(android.text.method.DigitsKeyListener.getInstance(
            band == 2 ? "0123456789" : "0123456789.,"));
        input.setRawInputType(InputType.TYPE_CLASS_NUMBER | (band == 2 ? 0 : InputType.TYPE_NUMBER_FLAG_DECIMAL));
        input.setText(radio.formatFreq(radio.getFreq()));
        input.selectAll();
        String range = band == 2 ? "531–1620 кГц, шаг 9" : "87,5–108,0 МГц";
        PanelDialog dialog = new PanelDialog(getContext(), theme).setTitle(range).setView(input)
            .setNegativeButton("Отмена",null).setPositiveButton("Настроить",null).show();
        dialog.positiveButton().setOnClickListener(v -> {
            int value = RadioBand.parse(band,input.getText().toString());
            if (value < 0) { input.setError(range); return; }
            saving = false;
            radio.setFreq(value);
            dialog.dismiss();
        });
    }

    private void confirmSave(int i) {
        int target = radio.getFreq();
        new PanelDialog(getContext(), theme).setTitle("Канал " + (i+1) + " · " + RadioBridge.BANDS[radio.getBandIdx()])
            .setMessage("Заменить " + radio.formatFreq(memory[i]) + " на " + radio.formatFreq(target) + " " + unit.getText() + "?")
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w) -> {
                saving = false;
                if (radio.getFreq() != target) { updateUi(); return; }
                radio.savePreset(i);
                PanelDialog.notifyUser(getContext(), "Станция сохранена");
            }).show();
    }

    private void editSlot(int i) {
        new PanelDialog(getContext(), theme).setTitle("Канал " + (i+1))
            .setItems(new String[]{"Сохранить текущую частоту", "Название станции"},(d,w) -> {
                if (w == 0) { confirmSave(i); return; }
                EditText name = new EditText(getContext());
                name.setSingleLine();
                name.setText(radio.getPresetName(i));
                name.setHint("Название станции");
                new PanelDialog(getContext(), theme).setTitle(radio.formatFreq(memory[i]) + " " + unit.getText())
                    .setView(name).setNegativeButton("Отмена",null)
                    .setPositiveButton("Сохранить",(dialog,which) -> {
                        saving = false;
                        radio.setPresetName(i,name.getText().toString());
                    }).show();
            }).show();
    }
}
