package app.ray.player.bridge;

import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import org.json.JSONObject;
import java.io.*;
import java.util.ArrayDeque;

/** Only the Android emulator accepts a local connection from adbd. */
public final class MacBridge {
    public interface Listener { void update(JSONObject state); }
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ArrayDeque<String> pending = new ArrayDeque<>();
    private static volatile boolean online;
    public static int volume, duration;
    public static boolean muted;
    private volatile LocalServerSocket server;
    private volatile LocalSocket client;
    private volatile boolean closed;

    public static boolean active() { return online; }

    public static synchronized boolean send(String action) {
        if (!online) return false;
        if (action.startsWith("volume ") && !pending.isEmpty() && pending.peekLast().startsWith("volume ")) pending.removeLast();
        if (pending.size() < 32) pending.add(action);
        return true;
    }

    private static synchronized String drain() {
        StringBuilder out = new StringBuilder();
        while (!pending.isEmpty()) out.append(pending.remove()).append('\n');
        return out.append(".\n").toString();
    }

    public void start(Listener listener) {
        if (!"ranchu".equals(Build.HARDWARE) && !"goldfish".equals(Build.HARDWARE)) return;
        new Thread(() -> {
            try {
                server = new LocalServerSocket("ray.mac.media");
                while (!closed) {
                    try (LocalSocket socket = server.accept()) {
                        client = socket;
                        int uid = socket.getPeerCredentials().getUid();
                        if (uid != 0 && uid != 2000) continue;
                        socket.setSoTimeout(8000);
                        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
                        String line;
                        while (!closed && (line = in.readLine()) != null) {
                            JSONObject state = new JSONObject(line);
                            String commands = drain();
                            main.post(() -> {
                                if (closed) return;
                                online = true;
                                // The snapshot predates commands sent in this same exchange.
                                if (!commands.contains("volume ")) volume = state.optInt("volume");
                                if (!commands.contains("mute")) muted = state.optBoolean("muted");
                                duration = state.optInt("duration");
                                listener.update(state);
                            });
                            socket.getOutputStream().write(commands.getBytes("UTF-8"));
                        }
                    } catch (Exception e) {
                        if (!closed) Log.w("RayMac", "Session ended", e);
                    } finally {
                        client = null;
                        main.post(() -> {
                            if (!closed && online) {
                                online = false;
                                duration = 0;
                                drain();
                                listener.update(null);
                            }
                        });
                    }
                }
            } catch (IOException e) {
                if (!closed) Log.w("RayMac", "Local socket unavailable", e);
            } finally {
                close();
            }
        }, "RayMac").start();
    }

    public void close() {
        closed = true;
        online = false;
        drain();
        LocalSocket socket = client;
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
        try { if (server != null) server.close(); } catch (IOException ignored) {}
    }
}
