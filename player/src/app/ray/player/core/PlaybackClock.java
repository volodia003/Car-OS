package app.ray.player.core;

import android.os.SystemClock;

/** Main-thread estimate since first observation, independent of UI refresh and recreation. */
public final class PlaybackClock {
    private long accumulated, started;
    private boolean running;
    private String track = "";

    public static String key(String artist, String title) {
        return artist.length() + ":" + artist + title;
    }

    public void track(String artist, String title) {
        String next = key(artist, title);
        if (!track.equals(next)) {
            track = next;
            accumulated = 0;
            started = SystemClock.elapsedRealtime();
        }
    }

    public long positionMs() {
        return accumulated + (running ? SystemClock.elapsedRealtime() - started : 0L);
    }

    public void playing(boolean value) {
        if (value == running) return;
        long now = SystemClock.elapsedRealtime();
        if (value) started = now;
        else accumulated += now - started;
        running = value;
    }

    public void synchronize(long position) {
        accumulated = Math.max(0L, position);
        started = SystemClock.elapsedRealtime();
    }

    public void clear() {
        running = false;
        accumulated = 0;
        track = "";
    }
}
