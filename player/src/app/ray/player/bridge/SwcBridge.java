package app.ray.player.bridge;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import app.ray.player.data.PrefsStore;
import android.os.Bundle;
import java.util.Set;

/**
 * Listens for NWD steering wheel key broadcasts (com.nwd.action.ACTION_KEY_VALUE / ACTION_OS_KEY_VALUE)
 * and dispatches custom user-mapped actions.
 */
public final class SwcBridge {
    public static final String ACTION_KEY = "com.nwd.action.ACTION_KEY_VALUE";
    public static final String ACTION_OS_KEY = "com.nwd.action.ACTION_OS_KEY_VALUE";

    public static final int ACT_NONE = 0;
    public static final int ACT_PLAY_PAUSE = 1;
    public static final int ACT_NEXT = 2;
    public static final int ACT_PREV = 3;
    public static final int ACT_MUTE = 4;
    public static final int ACT_VOL_UP = 5;
    public static final int ACT_VOL_DOWN = 6;
    public static final int ACT_OPEN_PLAYER = 7;
    public static final int ACT_OPEN_RADIO = 8;
    public static final int ACT_OPEN_NAVI = 9;
    public static final int ACT_ANSWER = 10;
    public static final int ACT_HANGUP = 11;

    public static final String[] ACTION_LABELS = {
        "По умолчанию (не менять)",
        "Воспроизведение / пауза",
        "Следующий трек / станция",
        "Предыдущий трек / станция",
        "Mute / Звук (BT)",
        "Громкость +",
        "Громкость −",
        "Открыть Ray Car OS",
        "Открыть Радио",
        "Открыть Навигатор",
        "Ответить на звонок",
        "Сбросить звонок"
    };

    public interface Listener {
        void onKeyObserved(String keyId, String detail);
        void onActionTriggered(int actionId);
    }

    private final Context context;
    private final PrefsStore prefs;
    private final Listener listener;
    private boolean registered;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            String action = intent.getAction();
            String code = extractKeyCode(intent);
            String keyId = (ACTION_OS_KEY.equals(action) ? "OS:" : "K:") + code;
            // Ignore invalid/unknown codes (e.g. K:254 = Home/non-SWC event on K2001)
            if (isIgnoredKey(keyId)) return;
            String detail = summarizeExtras(intent);
            listener.onKeyObserved(keyId, detail);

            int mapped = prefs.getSwcMapping(keyId, ACT_NONE);
            // The firmware may emit both K and OS notifications for the same native step.
            if ((mapped == ACT_VOL_UP || mapped == ACT_VOL_DOWN) &&
                ("K:14".equals(keyId) || "K:15".equals(keyId) ||
                 "OS:2".equals(keyId) || "OS:3".equals(keyId))) return;
            if (mapped == ACT_MUTE && ("K:2".equals(keyId) || "OS:1".equals(keyId))) return;
            if (mapped != ACT_NONE) {
                listener.onActionTriggered(mapped);
            }
        }
    };

    public static boolean isIgnoredKey(String keyId) {
        return keyId == null
            || "K:254".equals(keyId)
            || "K:255".equals(keyId)
            || "OS:254".equals(keyId)
            || "OS:255".equals(keyId)
            || keyId.endsWith(":none")
            || keyId.endsWith(":empty");
    }

    public SwcBridge(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.prefs = new PrefsStore(this.context);
        this.listener = listener;
    }

    public void start() {
        if (registered) return;
        IntentFilter f = new IntentFilter();
        f.addAction(ACTION_KEY);
        f.addAction(ACTION_OS_KEY);
        context.registerReceiver(receiver, f);
        registered = true;
    }

    public void stop() {
        if (!registered) return;
        try { context.unregisterReceiver(receiver); } catch (IllegalArgumentException ignored) {}
        registered = false;
    }

    public int getMapping(String keyId) {
        return prefs.getSwcMapping(keyId, ACT_NONE);
    }

    public void setMapping(String keyId, int actionId) {
        prefs.setSwcMapping(keyId, actionId);
    }

    public void clearAllMappings() {
        prefs.clearSwcMappings();
    }

    public static String describeKey(String keyId) {
        if (keyId == null) return "—";
        if (keyId.startsWith("K:")) {
            try {
                int c = Integer.parseInt(keyId.substring(2));
                switch (c) {
                    case 0: return "POWER";
                    case 1: return "TONE";
                    case 2: return "MUTE";
                    case 4: return "RADIO";
                    case 5: return "NEXT";
                    case 6: return "PREVIOUS";
                    case 7: return "PLAY";
                    case 9: return "MENU";
                    case 10: return "PHONE";
                    case 11: return "NAVI";
                    case 13: return "LOUD";
                    case 14: return "VOL_UP";
                    case 15: return "VOL_DOWN";
                    case 21: return "ACCEPT_CALL";
                    case 22: return "CANCEL_CALL";
                    case 23: return "MODE";
                    case 30: return "EQ";
                    case 31: return "STOP";
                    case 99: return "BT_MUSIC";
                }
            } catch (NumberFormatException ignored) {}
        } else if (keyId.startsWith("OS:")) {
            try {
                int c = Integer.parseInt(keyId.substring(3));
                switch (c) {
                    case 0: return "OS_POWER";
                    case 1: return "OS_MUTE";
                    case 2: return "OS_VOL_UP";
                    case 3: return "OS_VOL_DOWN";
                    case 4: return "OS_PREV";
                    case 5: return "OS_NEXT";
                    case 8: return "OS_ALLAPP";
                    case 9: return "OS_SETTING";
                }
            } catch (NumberFormatException ignored) {}
        }
        return keyId;
    }

    private static String extractKeyCode(Intent intent) {
        if (intent.hasExtra("extra_key_value")) {
            byte b = intent.getByteExtra("extra_key_value", (byte) -1);
            if (b != (byte) -1) return String.valueOf(b & 0xFF);
            int iv = intent.getIntExtra("extra_key_value", -1);
            if (iv != -1) return String.valueOf(iv);
        }
        Bundle b = intent.getExtras();
        if (b == null) return "none";
        for (String k : new String[]{"key_value", "keyValue", "keycode", "value", "code", "extra_os_key_value"}) {
            if (b.containsKey(k)) {
                Object v = b.get(k);
                if (v instanceof Byte) return String.valueOf(((Byte) v) & 0xFF);
                return String.valueOf(v);
            }
        }
        Set<String> keys = b.keySet();
        if (!keys.isEmpty()) {
            String first = keys.iterator().next();
            return first + "=" + String.valueOf(b.get(first));
        }
        return "empty";
    }

    private static String summarizeExtras(Intent intent) {
        Bundle b = intent.getExtras();
        if (b == null || b.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String k : b.keySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(k).append("=").append(String.valueOf(b.get(k)));
        }
        return sb.toString();
    }
}
