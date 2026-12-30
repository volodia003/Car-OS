package app.ray.player.ui.layouts;

import app.ray.player.ui.components.PanelDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.ray.player.bridge.SwcBridge;
import app.ray.player.core.Theme;
import app.ray.player.core.ThemeTokens;
import app.ray.player.core.UiFactory;
import app.ray.player.ui.layouts.BaseSubLayout;

/**
 * Self-contained Steering Wheel Controls learning & remapping page (ui/layouts/wheel/).
 */
public final class WheelLayout extends BaseSubLayout {
    public interface Callbacks {
        void onBackToSettings();
        void onAssignRequested();
        void onOpenCarSettings();
    }

    private final SwcBridge swc;
    private final TextView tagView, lastKeyView, detailView, currentMapView, assignBtn;

    public WheelLayout(final Context context, final SwcBridge swc, Theme theme, final Callbacks cb) {
        super(context, theme, "Кнопки руля", new Runnable() {
            @Override
            public void run() { if (cb != null) cb.onBackToSettings(); }
        });
        this.swc = swc;

        LinearLayout swcCard = new LinearLayout(context);
        swcCard.setOrientation(VERTICAL);
        swcCard.setBackground(UiFactory.roundRect(context, Theme.BG_CARD, ThemeTokens.R_CARD, Theme.STROKE_SUBTLE));
        swcCard.setPadding(UiFactory.dp(context, 20), UiFactory.dp(context, 16), UiFactory.dp(context, 20), UiFactory.dp(context, 16));

        tagView = new TextView(context);
        tagView.setText("ПЕРЕНАЗНАЧЕНИЕ КНОПОК РУЛЯ");
        tagView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tagView.setTypeface(Typeface.DEFAULT_BOLD);
        tagView.setTextColor(Theme.TEXT_DIM);
        swcCard.addView(tagView);

        lastKeyView = new TextView(context);
        lastKeyView.setText("Нажми любую кнопку на руле…");
        lastKeyView.setTextColor(Theme.TEXT_MAIN);
        lastKeyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        lastKeyView.setTypeface(Typeface.DEFAULT_BOLD);
        lastKeyView.setPadding(0, UiFactory.dp(context, 12), 0, UiFactory.dp(context, 4));
        swcCard.addView(lastKeyView);

        detailView = new TextView(context);
        detailView.setText("Любую лишнюю кнопку (например, Mute) можно переназначить на Play / Pause.");
        detailView.setTextColor(Theme.TEXT_DIM);
        detailView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        swcCard.addView(detailView);

        currentMapView = new TextView(context);
        currentMapView.setText("Текущая команда: —");
        currentMapView.setTextColor(Theme.TEXT_MAIN);
        currentMapView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        currentMapView.setPadding(0, UiFactory.dp(context, 12), 0, UiFactory.dp(context, 16));
        swcCard.addView(currentMapView);

        LinearLayout swcBtns = new LinearLayout(context);
        swcBtns.setOrientation(HORIZONTAL);

        assignBtn = UiFactory.makeControlButton(context, "Назначить команду", theme.accent, theme.accentText, 15);
        assignBtn.setEnabled(false);
        assignBtn.setAlpha(.5f);
        assignBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) { if (cb != null) cb.onAssignRequested(); }
        });
        LayoutParams assignLp = UiFactory.marginLp(0, UiFactory.dp(context, 54), 0, UiFactory.dp(context, ThemeTokens.GAP));
        assignLp.weight = 1f;
        swcBtns.addView(assignBtn, assignLp);

        TextView resetBtn = UiFactory.makeControlButton(context, "Сбросить всё", Theme.BG_BTN, Theme.TEXT_MAIN, 14);
        resetBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                new PanelDialog(context, theme).setTitle("Сбросить назначения кнопок?")
                    .setMessage("Все команды на руле вернутся к исходным значениям.")
                    .setNegativeButton("Отмена", null).setPositiveButton("Сбросить", (d,w) -> {
                        WheelLayout.this.swc.clearAllMappings();
                        updateMapping(null);
                    }).show();
            }
        });
        swcBtns.addView(resetBtn, new LayoutParams(UiFactory.dp(context, 160), UiFactory.dp(context, 54)));
        swcCard.addView(swcBtns);
        addView(swcCard);

        LinearLayout studyRow = new LinearLayout(context);
        studyRow.setOrientation(HORIZONTAL);
        studyRow.setPadding(0, UiFactory.dp(context, 16), 0, 0);

        addTile(studyRow, "Штатное обучение руля", new OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent i = new Intent();
                    i.setClassName("com.nwd.factory.setting", "com.nwd.factory.setting.PanelStudyActivity");
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(i);
                } catch (Throwable t) {
                    if (cb != null) cb.onOpenCarSettings();
                }
            }
        });
        addTile(studyRow, "Настройки авто", new OnClickListener() {
            @Override
            public void onClick(View v) { if (cb != null) cb.onOpenCarSettings(); }
        });
        addView(studyRow, new LayoutParams(LayoutParams.MATCH_PARENT, UiFactory.dp(context, 68)));
    }

    private void addTile(LinearLayout row, String label, OnClickListener listener) {
        TextView btn = UiFactory.makeControlButton(getContext(), label, Theme.BG_CARD, Theme.TEXT_MAIN, 14);
        btn.setBackground(UiFactory.roundRect(getContext(), Theme.BG_CARD, ThemeTokens.R_BTN, Theme.STROKE_SUBTLE));
        btn.setOnClickListener(listener);
        LayoutParams lp = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(row.getChildCount() == 0 ? 0 : UiFactory.dp(getContext(), 8), 0, row.getChildCount() == 0 ? UiFactory.dp(getContext(), 8) : 0, 0);
        row.addView(btn, lp);
    }

    public void showKey(String keyId, String detail) {
        assignBtn.setEnabled(true);
        assignBtn.setAlpha(1f);
        String human = SwcBridge.describeKey(keyId);
        lastKeyView.setText(human.equals(keyId) ? ("Код кнопки: " + keyId) : (human + " (" + keyId + ")"));
        detailView.setText(detail != null && detail.length() > 0 ? detail : "NWD broadcast");
        updateMapping(keyId);
    }

    public void updateMapping(String lastKey) {
        if (lastKey == null || lastKey.length() == 0) {
            currentMapView.setText("Текущая команда: —");
        } else {
            int act = swc.getMapping(lastKey);
            currentMapView.setText("Текущая команда: " + SwcBridge.ACTION_LABELS[act]);
        }
    }

    @Override
    public void applyTheme() {
        tagView.setTextColor(Theme.TEXT_DIM);
        assignBtn.setBackground(UiFactory.roundRect(getContext(), theme.accent, ThemeTokens.R_BTN, 0));
        assignBtn.setTextColor(theme.accentText);
    }
}
