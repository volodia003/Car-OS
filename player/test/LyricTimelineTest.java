package app.ray.player.data;

import java.util.ArrayList;
import java.util.List;
import app.ray.player.data.LyricTimeline.Line;

public final class LyricTimelineTest {
    public static void main(String[] args) {
        List<Line> lines = new ArrayList<>();
        LyricTimeline.parse("[offset:+250]\n[00:02.5][00:06,50]A\n[00:05.001]\n[00:08.001]B\n[00:08.001]C\n[00:09.0]", lines);
        assert lines.size() == 6;
        assert lines.get(0).text.isEmpty();
        assert lines.get(1).timeMs == 2250;
        assert lines.get(2).timeMs == 4751;
        assert lines.get(3).timeMs == 6250;
        assert lines.get(4).text.equals("B\nC");
        assert LyricTimeline.indexAt(lines, 2249) == 0;
        assert LyricTimeline.indexAt(lines, 2250) == 1;
        assert LyricTimeline.indexAt(lines, 5200) == 2;
        assert LyricTimeline.indexAt(lines, 12000) == 5;
        assert LyricTimeline.indexAt(lines, 6500) == 3;
        assert LyricTimeline.indexAt(lines, -1) == -1;
        LyricTimeline.parse("[offset:-500]\n[00:00.00]A", lines);
        assert lines.get(1).timeMs == 500;
        LyricTimeline.parse("[00:01.00]\n[00:02.00]", lines);
        assert lines.isEmpty();
        System.out.println("Lyric timeline checks passed");
    }
}
