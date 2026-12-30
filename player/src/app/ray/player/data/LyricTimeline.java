package app.ray.player.data;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LyricTimeline {
    private static final Pattern TIME = Pattern.compile("\\[(\\d{1,3}):([0-5]\\d)(?:[.,](\\d{1,3}))?]");
    private static final Pattern OFFSET = Pattern.compile("(?i)\\[offset:\\s*([+-]?\\d{1,8})\\s*]");
    public static final class Line {
        public final long timeMs;
        public final String text;
        Line(long timeMs, String text) { this.timeMs = timeMs; this.text = text; }
        public String display() { return text.isEmpty() ? "♪" : text; }
    }

    private LyricTimeline() {}

    public static void parse(String lrc, List<Line> output) {
        output.clear();
        if (lrc == null) return;
        Matcher tag = OFFSET.matcher(lrc);
        long advance = tag.find() ? Long.parseLong(tag.group(1)) : 0;
        TreeMap<Long, String> cues = new TreeMap<>();
        boolean hasText = false;
        for (String row : lrc.split("\\r?\\n")) {
            Matcher stamp = TIME.matcher(row);
            if (!stamp.find()) continue;
            String words = stamp.replaceAll("").trim();
            hasText |= !words.isEmpty();
            stamp.reset();
            while (stamp.find()) {
                String fraction = stamp.group(3);
                long millis = fraction == null ? 0 : Integer.parseInt((fraction + "00").substring(0, 3));
                long time = Long.parseLong(stamp.group(1)) * 60000L
                    + Long.parseLong(stamp.group(2)) * 1000L + millis - advance;
                String previous = cues.get(time);
                if (previous == null || previous.isEmpty()) cues.put(time, words);
                else if (!words.isEmpty() && !previous.equals(words)) cues.put(time, previous + "\n" + words);
            }
        }
        if (!hasText) return;
        if (cues.firstKey() > 0) output.add(new Line(0, ""));
        for (Map.Entry<Long,String> cue : cues.entrySet()) {
            if (cue.getValue().isEmpty() && !output.isEmpty() && output.get(output.size()-1).text.isEmpty()) continue;
            output.add(new Line(cue.getKey(), cue.getValue()));
        }
    }

    public static int indexAt(List<Line> lines, long position) {
        int low = 0, high = lines.size();
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (lines.get(mid).timeMs <= position) low = mid + 1;
            else high = mid;
        }
        return low - 1;
    }
}
