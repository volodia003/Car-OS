package app.ray.player.ui.components;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;
import app.ray.player.core.Theme;
import app.ray.player.core.UiFactory;
import static android.view.ViewGroup.LayoutParams.*;

public final class PanelDialog {
    private static java.lang.ref.WeakReference<Dialog> visible = new java.lang.ref.WeakReference<>(null);

    public static void track(Dialog dialog){visible=new java.lang.ref.WeakReference<>(dialog);}

    public static void dismissForCall() {
        Dialog open = visible.get();
        if (open != null && open.isShowing()) open.dismiss();
    }

    private final Context ctx;
    private final Theme theme;
    private final Dialog dialog;
    private final LinearLayout panel, body, actions;
    private TextView positive;

    public PanelDialog(Context ctx, Theme theme) {
        this.ctx = ctx;
        this.theme = theme;
        dialog = new Dialog(ctx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16),dp(12),dp(16),dp(12));
        panel.setBackground(UiFactory.roundRect(ctx,Theme.BG_CARD,Theme.R_CARD,Theme.STROKE_SUBTLE));
        body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(body);
        panel.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT,1));
        actions = new LinearLayout(ctx);
        actions.setPadding(0,dp(8),0,0);
        panel.addView(actions);
    }

    private int dp(int n) { return UiFactory.dp(ctx,n); }
    private TextView label(String s,int size) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextColor(Theme.TEXT_MAIN);
        t.setTextSize(size);
        t.setPadding(0,dp(4),0,dp(10));
        return t;
    }

    public PanelDialog setTitle(String s) {
        panel.addView(label(s,20),0);
        return this;
    }
    public PanelDialog setMessage(String s) { return setView(label(s,16)); }
    public PanelDialog setView(View v) {
        styleInput(v);
        body.addView(v);
        return this;
    }
    private void styleInput(View v) {
        if (v instanceof EditText) {
            EditText field = (EditText)v;
            field.setTextColor(Theme.TEXT_MAIN);
            field.setHintTextColor(Theme.TEXT_DIM);
            field.setMinHeight(dp(48));
            field.setBackground(UiFactory.roundRect(ctx,Theme.BG_BTN,Theme.R_CHIP,Theme.STROKE_SUBTLE));
            field.setPadding(dp(12),0,dp(12),0);
        } else if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i=0;i<group.getChildCount();i++) styleInput(group.getChildAt(i));
        }
    }

    private TextView button(String s,boolean primary,int which,DialogInterface.OnClickListener listener) {
        TextView b = UiFactory.makeControlButton(ctx,s,primary ? theme.accent : Theme.BG_BTN,
            primary ? theme.accentText : Theme.TEXT_MAIN,15);
        b.setOnClickListener(v -> {
            dialog.dismiss();
            if (listener != null) listener.onClick(dialog,which);
        });
        return b;
    }
    public PanelDialog setItems(String[] items,DialogInterface.OnClickListener listener) {
        for (int i=0;i<items.length;i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH_PARENT,dp(48));
            lp.bottomMargin = dp(4);
            body.addView(button(items[i],false,i,listener),lp);
        }
        return setNegativeButton("Отмена",null);
    }
    public PanelDialog setNegativeButton(String s,DialogInterface.OnClickListener listener) {
        actions.addView(button(s,false,DialogInterface.BUTTON_NEGATIVE,listener),new LinearLayout.LayoutParams(0,dp(48),1));
        return this;
    }
    public PanelDialog setPositiveButton(String s,DialogInterface.OnClickListener listener) {
        positive = button(s,true,DialogInterface.BUTTON_POSITIVE,listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,dp(48),1);
        if (actions.getChildCount()>0) lp.leftMargin = dp(8);
        actions.addView(positive,lp);
        return this;
    }
    public void dismiss() { dialog.dismiss(); }
    public TextView positiveButton() { return positive; }
    public PanelDialog show() {
        dialog.setContentView(panel);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        window.setLayout(Math.min(dp(456),ctx.getResources().getDisplayMetrics().widthPixels-dp(32)),WRAP_CONTENT);
        dialog.show();
        track(dialog);
        return this;
    }

    public static void notifyUser(Context ctx,String message) {
        TextView notice = UiFactory.makeChip(ctx,message,0xFF29292E,Theme.TEXT_MAIN);
        Toast toast = new Toast(ctx);
        toast.setView(notice);
        notice.setMinHeight(UiFactory.dp(ctx,48));
        toast.setDuration(Toast.LENGTH_SHORT);
        toast.show();
    }
}
