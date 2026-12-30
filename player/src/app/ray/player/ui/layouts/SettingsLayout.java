package app.ray.player.ui.layouts;

import app.ray.player.ui.components.MenuIcon;
import app.ray.player.core.Style;
import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import app.ray.player.core.Motion;
import app.ray.player.core.Theme;
import app.ray.player.core.ThemeTokens;
import app.ray.player.core.UiFactory;
import app.ray.player.data.MediaStore;
import app.ray.player.ui.layouts.BaseSubLayout;

import java.util.Locale;

/**
 * Master-detail Settings page. Sub-layouts extend BaseSubLayout so they share the exact
 * unified top-left "← Настройки" header, padding, and polymorphic applyTheme() hook.
 */
public class SettingsLayout extends FrameLayout {
    public interface Callbacks {
        void pickPhoto();
        void previewIntro();
        android.graphics.Bitmap previewCover();
        void onOpenEq();
        void onOpenWheel();
        void onOpenPhone();
        void onOpenVolumeLimit();
        void onThemeOrLayoutChanged(boolean themeChanged);
        void onOpenHomeChooser();
        void onOpenStockLauncher();
        void onOpenWifiSettings();
        void onOpenAndroidSettings();
    }

    public static final int SUB_NONE = -1;
    public static final int SUB_STYLE = 0;
    public static final int SUB_MEDIA = 1;
    public static final int SUB_SYSTEM = 2;
    public static final int SUB_SOUND = 3;

    private final MediaStore mediaStore;
    private final Callbacks callbacks;
    private Theme theme;

    private final LinearLayout mainList;
    private final BaseSubLayout[] subLayouts = new BaseSubLayout[4];
    private int activeSub = SUB_NONE;

    private static final MenuIcon.Kind[] ICONS = {MenuIcon.Kind.STYLE, MenuIcon.Kind.SOUND,
        MenuIcon.Kind.WHEEL, MenuIcon.Kind.MEDIA, MenuIcon.Kind.PHONE, MenuIcon.Kind.SYSTEM};
    private final TextView[] summaries = new TextView[ICONS.length];
    private int rowCount;
    private void refreshSummaries() {
        summaries[0].setText(Theme.LAYOUT_NAMES[theme.layoutId] + " · " + Theme.NAMES[theme.id]);
        summaries[3].setText(mediaStore != null && mediaStore.isAutoFetchEnabled()
            ? "Автозагрузка по Wi-Fi включена" : "Автозагрузка выключена");
    }
    public void setSoundSummary(boolean enabled, int limit) {
        summaries[1].setText((enabled ? "Эквалайзер включён" : "Эквалайзер выключен") + " · Лимит " + limit);
    }
    private TextView autoFetchBtn;
    private TextView mediaStatsView;

    public SettingsLayout(Context context, MediaStore mediaStore, Theme theme, Callbacks callbacks) {
        super(context);
        this.mediaStore = mediaStore;
        this.theme = theme;
        this.callbacks = callbacks;

        setBackgroundColor(Theme.BG_ROOT);
        int pad = UiFactory.dp(context, ThemeTokens.PAD);
        int gap = UiFactory.dp(context, ThemeTokens.GAP);

        // === MAIN LIST ===
        LinearLayout listWrap = new LinearLayout(context);
        listWrap.setOrientation(LinearLayout.VERTICAL);
        listWrap.setPadding(pad, pad, pad, pad);

        TextView header = new TextView(context);
        header.setText("Настройки");
        header.setTextColor(Theme.TEXT_MAIN);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setPadding(UiFactory.dp(context, 4), 0, 0, gap);
        listWrap.addView(header);

        LinearLayout listCard = new LinearLayout(context);
        listCard.setOrientation(LinearLayout.VERTICAL);
        listCard.setBackground(UiFactory.roundRect(context, Theme.BG_CARD, ThemeTokens.R_CARD, Theme.STROKE_SUBTLE));
        listCard.setPadding(UiFactory.dp(context, 16), UiFactory.dp(context, 4), UiFactory.dp(context, 16), UiFactory.dp(context, 4));

        addRow(listCard, "Внешний вид", "Макет главного экрана и цветовая тема", new OnClickListener() {
            @Override public void onClick(View v) { showSub(SUB_STYLE); }
        }, true);
        addRow(listCard, "Звук и эквалайзер", "Эквалайзер DSP и лимит громкости", new OnClickListener() {
            @Override public void onClick(View v) { showSub(SUB_SOUND); }
        }, true);
        addRow(listCard, "Кнопки руля", "Переназначение клавиш и штатное обучение", new OnClickListener() {
            @Override public void onClick(View v) { if (SettingsLayout.this.callbacks != null) SettingsLayout.this.callbacks.onOpenWheel(); }
        }, true);
        addRow(listCard, "Обложки и тексты", "Офлайн-библиотека и автодогрузка по Wi-Fi", new OnClickListener() {
            @Override public void onClick(View v) { showSub(SUB_MEDIA); }
        }, true);
        addRow(listCard, "Bluetooth и контакты", "Подключение устройств, поиск и записная книжка", new OnClickListener() {
            @Override public void onClick(View v) { if (SettingsLayout.this.callbacks != null) SettingsLayout.this.callbacks.onOpenPhone(); }
        }, true);
        addRow(listCard, "Система и лаунчер", "Главный экран, Wi-Fi и настройки Android", new OnClickListener() {
            @Override public void onClick(View v) { showSub(SUB_SYSTEM); }
        }, false);

        ScrollView mainScroll = new ScrollView(context);
        mainScroll.setVerticalScrollBarEnabled(true);
        mainScroll.setScrollbarFadingEnabled(false);
        mainScroll.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        mainScroll.addView(listCard, new ScrollView.LayoutParams(
            ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT
        ));
        listWrap.addView(mainScroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ));
        mainList = listWrap;
        addView(mainList, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // === SUB-PAGES (polymorphic BaseSubLayout children) ===
        Runnable backToList = new Runnable() {
            @Override public void run() { showSub(SUB_NONE); }
        };
        subLayouts[SUB_STYLE] = new AppearanceLayout(context,theme,backToList,callbacks);
        subLayouts[SUB_MEDIA] = buildMediaSub(context, backToList);
        subLayouts[SUB_SYSTEM] = buildSystemSub(context, backToList);
        subLayouts[SUB_SOUND] = buildSoundSub(context, backToList);

        for (BaseSubLayout sp : subLayouts) {
            sp.setVisibility(GONE);
            addView(sp, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }

        refreshMediaStats();
    }

    private BaseSubLayout buildMediaSub(final Context context, Runnable onBack) {
        return new BaseSubLayout(context, theme, "Обложки и тексты", onBack) {
            {
                LinearLayout mediaCard = new LinearLayout(context);
                mediaCard.setOrientation(VERTICAL);
                mediaCard.setBackground(UiFactory.roundRect(context, Theme.BG_CARD, ThemeTokens.R_CARD, Theme.STROKE_SUBTLE));
                mediaCard.setPadding(UiFactory.dp(context, 16), UiFactory.dp(context, 8), UiFactory.dp(context, 16), UiFactory.dp(context, 8));

                LinearLayout fetchRow = new LinearLayout(context);
                fetchRow.setOrientation(HORIZONTAL);
                fetchRow.setGravity(Gravity.CENTER_VERTICAL);
                fetchRow.setPadding(0, UiFactory.dp(context, 16), 0, UiFactory.dp(context, 16));

                LinearLayout fetchTx = new LinearLayout(context);
                fetchTx.setOrientation(VERTICAL);
                TextView ftTitle = new TextView(context);
                ftTitle.setText("Автодогрузка обложек (Wi-Fi)");
                ftTitle.setTextColor(Theme.TEXT_MAIN);
                ftTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                ftTitle.setTypeface(Typeface.DEFAULT_BOLD);
                fetchTx.addView(ftTitle);
                TextView ftSub = new TextView(context);
                ftSub.setText("Сохранять обложки и тексты для прослушивания без сети");
                ftSub.setTextColor(Theme.TEXT_DIM);
                ftSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                fetchTx.addView(ftSub);
                fetchRow.addView(fetchTx, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

                boolean af = mediaStore != null && mediaStore.isAutoFetchEnabled();
                autoFetchBtn = UiFactory.makeChip(
                    context, af ? "ВКЛ" : "ВЫКЛ",
                    af ? SettingsLayout.this.theme.accent : Theme.BG_BTN,
                    af ? SettingsLayout.this.theme.accentText : Theme.TEXT_DIM
                );
                fetchRow.addView(autoFetchBtn, new LayoutParams(UiFactory.dp(context, 74), UiFactory.dp(context, 48)));
                fetchRow.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (mediaStore == null) return;
                        boolean on = mediaStore.toggleAutoFetch();
                        updateAutoFetchChip(context, on);
                    }
                });
                mediaCard.addView(fetchRow);

                View mDiv = new View(context);
                mDiv.setBackgroundColor(Theme.STROKE_SUBTLE);
                mediaCard.addView(mDiv, new LayoutParams(LayoutParams.MATCH_PARENT, Math.max(1, UiFactory.dp(context, 1))));

                mediaStatsView = new TextView(context);
                mediaStatsView.setText("Обложки: … • Тексты (.lrc): … • Кэш: … МБ");
                mediaStatsView.setTextColor(Theme.TEXT_DIM);
                mediaStatsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                mediaStatsView.setPadding(0, UiFactory.dp(context, 14), 0, UiFactory.dp(context, 14));
                mediaCard.addView(mediaStatsView);

                addView(mediaCard);
            }

            @Override
            public void onOpen() {
                refreshMediaStats();
            }

            @Override
            public void applyTheme() {
                setBackgroundColor(Theme.BG_ROOT);
                if (mediaStore != null) {
                    updateAutoFetchChip(context, mediaStore.isAutoFetchEnabled());
                }
            }
        };
    }

    private BaseSubLayout buildSoundSub(final Context context, Runnable onBack) {
        return new BaseSubLayout(context, theme, "Звук и эквалайзер", onBack) {
            {
                LinearLayout soundCard = new LinearLayout(context);
                soundCard.setOrientation(VERTICAL);
                soundCard.setBackground(UiFactory.roundRect(context, Theme.BG_CARD, ThemeTokens.R_CARD, Theme.STROKE_SUBTLE));
                soundCard.setPadding(UiFactory.dp(context, 16), UiFactory.dp(context, 4), UiFactory.dp(context, 16), UiFactory.dp(context, 4));

                addRow(soundCard, "Эквалайзер DSP (10 полос)", "Готовые пресеты и свои настройки", new OnClickListener() {
                    @Override public void onClick(View v) { if (callbacks != null) callbacks.onOpenEq(); }
                }, true);
                addRow(soundCard, "Лимит громкости", "Максимальная громкость плеера", new OnClickListener() {
                    @Override public void onClick(View v) { if (callbacks != null) callbacks.onOpenVolumeLimit(); }
                }, false);

                addView(soundCard);
            }

            @Override
            public void applyTheme() {
                setBackgroundColor(Theme.BG_ROOT);
            }
        };
    }

    private BaseSubLayout buildSystemSub(final Context context, Runnable onBack) {
        return new BaseSubLayout(context, theme, "Система и лаунчер", onBack) {
            {
                LinearLayout sysCard = new LinearLayout(context);
                sysCard.setOrientation(VERTICAL);
                sysCard.setBackground(UiFactory.roundRect(context, Theme.BG_CARD, ThemeTokens.R_CARD, Theme.STROKE_SUBTLE));
                sysCard.setPadding(UiFactory.dp(context, 16), UiFactory.dp(context, 4), UiFactory.dp(context, 16), UiFactory.dp(context, 4));

                addRow(sysCard, "Сделать Volodia OS главным", "Открывать Volodia OS по кнопке Home", new OnClickListener() {
                    @Override public void onClick(View v) { if (callbacks != null) callbacks.onOpenHomeChooser(); }
                }, true);
                addRow(sysCard, "Обычный лаунчер", "Временно вернуться в стандартный рабочий стол", new OnClickListener() {
                    @Override public void onClick(View v) { if (callbacks != null) callbacks.onOpenStockLauncher(); }
                }, true);
                addRow(sysCard, "Wi-Fi", "Подключение к точке доступа телефона", new OnClickListener() {
                    @Override public void onClick(View v) { if (callbacks != null) callbacks.onOpenWifiSettings(); }
                }, true);
                addRow(sysCard, "Настройки Android", "Системные параметры магнитолы", new OnClickListener() {
                    @Override public void onClick(View v) { if (callbacks != null) callbacks.onOpenAndroidSettings(); }
                }, false);
                addView(sysCard);
            }

            @Override
            public void applyTheme() {
                setBackgroundColor(Theme.BG_ROOT);
            }
        };
    }

    private void addRow(LinearLayout parent, String title, String subtitle, OnClickListener onClick, boolean divider) {
        Context ctx = getContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UiFactory.dp(ctx, 9), 0, UiFactory.dp(ctx, 9));

        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(Theme.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(tv);

        TextView sv = new TextView(ctx);
        sv.setText(subtitle);
        sv.setTextColor(Theme.TEXT_DIM);
        sv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sv.setPadding(0, UiFactory.dp(ctx, 4), 0, 0);
        texts.addView(sv);
        if (rowCount < summaries.length) {
            TextView icon = new TextView(ctx);
            icon.setTextColor(Theme.TEXT_DIM);
            MenuIcon.attach(icon, ICONS[rowCount]);
            row.addView(icon, new LayoutParams(UiFactory.dp(ctx,40), LayoutParams.WRAP_CONTENT));
            summaries[rowCount++] = sv;
        }

        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = new TextView(ctx);
        chevron.setText("›");
        chevron.setTextColor(Theme.TEXT_DIM);
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        chevron.setPadding(UiFactory.dp(ctx, 12), 0, UiFactory.dp(ctx, 4), 0);
        row.addView(chevron);

        row.setOnClickListener(onClick);
        parent.addView(row);

        if (divider) {
            View sep = new View(ctx);
            sep.setBackgroundColor(0x1AFFFFFF);
            parent.addView(sep, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, UiFactory.dp(ctx, 1))
            ));
        }
    }

    private void updateAutoFetchChip(Context ctx, boolean on) {
        if (autoFetchBtn == null) return;
        autoFetchBtn.setText(on ? "ВКЛ" : "ВЫКЛ");
        autoFetchBtn.setBackground(UiFactory.roundRect(
            ctx, on ? theme.accent : Theme.BG_BTN, ThemeTokens.R_CHIP, on ? theme.accent : 0
        ));
        autoFetchBtn.setTextColor(on ? theme.accentText : Theme.TEXT_DIM);
    }

    public void showSub(int subIdx) {
        refreshSummaries();
        activeSub = subIdx;
        mainList.setVisibility(subIdx == SUB_NONE ? VISIBLE : GONE);
        if (subIdx == SUB_NONE) {
            Motion.transitionLayoutIn(mainList, false);
        }
        for (int i = 0; i < subLayouts.length; i++) {
            BaseSubLayout sp = subLayouts[i];
            if (sp == null) continue;
            if (i == subIdx) {
                sp.onOpen();
                Motion.transitionLayoutIn(sp, true);
            } else {
                sp.setVisibility(GONE);
            }
        }
    }

    public boolean hasOpenSub() {
        return activeSub != SUB_NONE;
    }

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        refreshSummaries();
        setBackgroundColor(Theme.BG_ROOT);
        for (BaseSubLayout sp : subLayouts) {
            if (sp != null) sp.applyTheme();
        }
    }

    public void refreshMediaStats() {
        if (mediaStore == null || mediaStatsView == null) return;
        mediaStore.getCacheStats(new MediaStore.StatsCallback() {
            @Override
            public void onStats(final int cov, final int lrc, final long totalBytes, final int idx) {
                post(new Runnable() {
                    @Override
                    public void run() {
                        double mb = totalBytes / (1024.0 * 1024.0);
                        String mbStr = String.format(Locale.US, "%.1f", mb);
                        mediaStatsView.setText("Обложки: " + cov + " • Тексты (.lrc): " + lrc + " • Кэш: " + mbStr + " МБ\nХранилище: /sdcard/RayMedia");
                    }
                });
            }
        });
    }
}
