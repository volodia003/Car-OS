package app.ray.player.ui.components;

import app.ray.player.core.Style;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import app.ray.player.core.Motion;
import app.ray.player.core.Theme;
import app.ray.player.core.ThemeTokens;
import app.ray.player.core.UiFactory;
import java.util.HashMap;
import java.util.Map;

/**
 * Unified bottom transport bar shared across BT Music, USB Music, and FM Radio.
 * Guarantees pixel-identical height (ThemeTokens.TRANSPORT_H = 104dp), spacing (GAP = 12dp),
 * corner radius (R_BTN = 16dp), vector IconButton style, bounce feedback, and theming.
 *
 * Each media source declares its own Slot list (polymorphic action contract):
 * - BT:  [PREV, PLAY_PAUSE*, NEXT]
 * - USB: [SHUFFLE, PREV, PLAY_PAUSE*, NEXT, REPEAT]
 * - FM:  [SEEK_PREV, STEP_DOWN, STEP_UP, SEEK_NEXT]
 */
public final class TransportBar extends LinearLayout {
    public static final class Slot {
        public final int id;
        public final int icon;
        public final float weight;
        public final boolean accentPrimary;

        public Slot(int id, int icon, float weight, boolean accentPrimary) {
            this.id = id;
            this.icon = icon;
            this.weight = weight;
            this.accentPrimary = accentPrimary;
        }
    }

    public interface Listener {
        void onSlotClick(int slotId, IconButton button);
    }

    private final Map<Integer, IconButton> buttons = new HashMap<Integer, IconButton>();
    private final Map<Integer, Slot> slotDefs = new HashMap<Integer, Slot>();
    private final Map<Integer, Boolean> activeStates = new HashMap<Integer, Boolean>();
    private Theme theme;
    private Listener listener;

    public TransportBar(Context context, Theme theme, Slot[] slots) {
        super(context);
        this.theme = theme;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        int gap = UiFactory.dp(context, ThemeTokens.GAP);
        int height = UiFactory.dp(context, ThemeTokens.TRANSPORT_H);
        float radius = UiFactory.dp(context, ThemeTokens.R_BTN);
        setPadding(0, gap, 0, 0);

        for (int i = 0; i < slots.length; i++) {
            final Slot s = slots[i];
            int bg = s.accentPrimary ? theme.accent : Theme.BG_BTN;
            int fg = s.accentPrimary ? theme.accentText : Theme.TEXT_MAIN;
            final IconButton btn = new IconButton(context, s.icon, bg, fg, radius);
            btn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!s.accentPrimary) Motion.bounce(v);
                    if (listener != null) listener.onSlotClick(s.id, btn);
                }
            });
            LayoutParams lp = new LayoutParams(0, height, s.weight);
            if (i < slots.length - 1) lp.rightMargin = gap;
            addView(btn, lp);
            buttons.put(Integer.valueOf(s.id), btn);
            slotDefs.put(Integer.valueOf(s.id), s);
            activeStates.put(Integer.valueOf(s.id), Boolean.FALSE);
        }
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public IconButton getButton(int slotId) {
        return buttons.get(Integer.valueOf(slotId));
    }

    public void setSlotIcon(int slotId, int icon) {
        IconButton btn = buttons.get(Integer.valueOf(slotId));
        if (btn != null) btn.setIcon(icon);
    }

    public void setSlotActive(int slotId, boolean active) {
        activeStates.put(Integer.valueOf(slotId), Boolean.valueOf(active));
        styleButton(slotId);
    }

    public void applyTheme(Theme newTheme) {
        this.theme = newTheme;
        for (Integer id : buttons.keySet()) {
            styleButton(id.intValue());
        }
    }

    private void styleButton(int slotId) {
        IconButton btn = buttons.get(Integer.valueOf(slotId));
        Slot s = slotDefs.get(Integer.valueOf(slotId));
        if (btn == null || s == null) return;
        btn.setRadius(app.ray.player.core.UiFactory.dp(getContext(),Style.BUTTON.value==1?52:Style.BUTTON.value==2?4:Theme.R_BTN));
        if (s.accentPrimary) {
            btn.setBgColor(theme.accent);
            btn.setFgColor(theme.accentText);
            btn.setBorderColor(0);
        } else {
            Boolean active = activeStates.get(Integer.valueOf(slotId));
            boolean on = active != null && active.booleanValue();
            btn.setBgColor(on ? theme.accentSoftBg : Theme.BG_BTN);
            btn.setFgColor(on ? theme.accent : Theme.TEXT_MAIN);
            btn.setBorderColor(on ? theme.accent : Theme.STROKE_SUBTLE);
        }
    }
}
