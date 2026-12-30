package app.ray.player;

import android.content.Context;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.ray.player.bridge.CallSession;
import app.ray.player.bridge.GocBridge;
import app.ray.player.core.Theme;
import app.ray.player.core.UiFactory;
import static android.view.ViewGroup.LayoutParams.*;

final class CallController {
    private final Context context;
    private final GocBridge goc;
    private final LinearLayout panel;
    private final TextView label, caller, number, audio, answer, hang;
    private int state, channel = -1;
    private long started;
    private Theme theme;
    private final Runnable tick = new Runnable() {
        public void run() {
            if (state != CallSession.ONLINE) return;
            long seconds = (SystemClock.elapsedRealtime()-started)/1000;
            label.setText(String.format(java.util.Locale.ROOT,"Разговор  ·  %02d:%02d",seconds/60,seconds%60));
            label.postDelayed(this,1000);
        }
    };

    CallController(Context ctx,GocBridge goc,Theme theme) {
        this.context=ctx;
        this.goc=goc;
        this.theme=theme;
        panel=new LinearLayout(ctx);
        panel.setBackgroundColor(0xFA090A0D);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(36),0,dp(36),0);
        panel.setClickable(true);
        label=text(20,Theme.TEXT_DIM);
        caller=text(36,Theme.TEXT_MAIN);
        caller.setTypeface(Typeface.DEFAULT_BOLD);
        number=text(21,Theme.TEXT_DIM);
        panel.addView(label,MATCH_PARENT,dp(48));
        panel.addView(caller,MATCH_PARENT,dp(68));
        panel.addView(number,MATCH_PARENT,dp(42));
        LinearLayout row=new LinearLayout(ctx);
        row.setGravity(Gravity.CENTER);
        answer=action("Ответить",Theme.CALL_GREEN,0xFF001708);
        hang=action("Отклонить",Theme.CALL_RED,Theme.TEXT_MAIN);
        audio=action("Переключить звук",Theme.BG_BTN,Theme.TEXT_MAIN);
        answer.setOnClickListener(v -> goc.answerCall());
        hang.setOnClickListener(v -> goc.hangUp());
        audio.setOnClickListener(v -> goc.changeSoundChannel());
        row.addView(answer,dp(252),dp(80));
        row.addView(audio,dp(252),dp(80));
        row.addView(hang,UiFactory.marginLp(dp(252),dp(80),dp(32),0));
        row.setPadding(0,dp(34),0,0);
        panel.addView(row,MATCH_PARENT,WRAP_CONTENT);
        panel.setVisibility(View.GONE);
    }

    private int dp(int value) { return UiFactory.dp(context,value); }
    private TextView text(int size,int color) {
        TextView v=new TextView(context);
        v.setTextColor(color);
        v.setTextSize(size);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }
    private TextView action(String title,int bg,int color) {
        return UiFactory.makeControlButton(context,title,bg,color,20);
    }
    View view() { return panel; }
    boolean active() { return state!=0; }
    void applyTheme(Theme value) { theme=value; setChannel(channel); }
    void setChannel(int value) {
        channel=value;
        audio.setText(value<0 ? "Переключить звук" : value==1 ? "Звук · Телефон" : "Звук · Авто");
        audio.setBackground(UiFactory.roundRect(context,Theme.BG_BTN,Theme.R_BTN,theme.accent));
    }

    void update(int next,String identity,long since) {
        state=next;
        label.removeCallbacks(tick);
        if (!active()) {
            panel.setVisibility(View.GONE);
            caller.setText("");
            number.setText("");
            setChannel(-1);
            return;
        }
        String[] parts=(identity==null ? "" : identity.trim()).split(" • ",2);
        caller.setText(parts[0].isEmpty() ? "Неизвестный номер" : parts[0]);
        number.setText(parts.length>1 ? parts[1] : "");
        boolean ringing=next==CallSession.RINGING;
        answer.setVisibility(ringing ? View.VISIBLE : View.GONE);
        hang.setText(ringing ? "Отклонить" : "Завершить");
        audio.setVisibility(next==CallSession.ONLINE ? View.VISIBLE : View.GONE);
        panel.setVisibility(View.VISIBLE);
        if (next==CallSession.ONLINE) {
            started=since;
            tick.run();
        } else label.setText(ringing ? "Входящий вызов" : "Исходящий вызов");
    }
}
