package app.ray.player;

import app.ray.player.core.Style;
import android.view.View;
import app.ray.player.data.LyricTimeline;
import android.widget.TextView;
import app.ray.player.core.Motion;
import app.ray.player.core.UiFactory;
import app.ray.player.data.MediaStore;
import app.ray.player.ui.components.LyricsView;

public final class NowPlayingController {
    private final TextView lyricMiniView, lyricMiniNextView;
    private final LyricsView lyricsView;
    private int lastLyricIdx = -1;

    public NowPlayingController(TextView line, TextView next, LyricsView lyrics) {
        lyricMiniView = line;
        lyricMiniNextView = next;
        lyricsView = lyrics;
    }

    public void resetLyrics() { lastLyricIdx = -99; }

    public void lyrics(MediaStore.TrackMedia currentMedia, long elapsedMs, long lyricOffsetMs, boolean karaokeOpen) {
        if (currentMedia == null || !currentMedia.hasLyrics()) return;
        long posMs = elapsedMs + lyricOffsetMs;
        int idx = LyricTimeline.indexAt(currentMedia.lyrics, posMs);
        if (idx == lastLyricIdx) return;
        String cur = idx < 0 ? "♪" : currentMedia.lyrics.get(idx).display();
        int nextIdx = idx + 1;
        String next = nextIdx < currentMedia.lyrics.size() ? currentMedia.lyrics.get(nextIdx).text : "";
        if (!karaokeOpen) {
            Motion.animateLyricLine(lyricMiniView, cur, UiFactory.dp(lyricMiniView.getContext(), 6), Motion.LYRIC_TICK_MS);
            if (lyricMiniNextView != null) {
                if (Style.NEXT.on() && next.length() > 0) {
                    lyricMiniNextView.setVisibility(View.VISIBLE);
                    Motion.animateLyricLine(lyricMiniNextView, next, UiFactory.dp(lyricMiniView.getContext(), 4), Motion.LYRIC_NEXT_TICK_MS);
                } else {
                    lyricMiniNextView.animate().cancel();
                    lyricMiniNextView.setVisibility(View.GONE);
                }
            }
        }
        if (karaokeOpen && lyricsView != null) {
            boolean wasUnset = (lastLyricIdx == -99);
            lyricsView.setLyrics(currentMedia.lyrics, idx, wasUnset);
        }
        lastLyricIdx = idx;
    }

}
