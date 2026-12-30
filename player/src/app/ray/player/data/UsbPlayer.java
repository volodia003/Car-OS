package app.ray.player.data;

import android.media.AudioManager;
import android.media.MediaPlayer;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fast, zero-bloat native USB music engine replacing com.nwd.android.music.ui (7 MB Vitamio stack).
 * Supports recursive folder browsing, sorting (folder / name / artist / date),
 * shuffle, repeat modes (OFF / ALL / ONE), and hardware android.media.MediaPlayer with seeking.
 */
public final class UsbPlayer {
    public enum SortMode {
        BY_FOLDER("По папке"),
        BY_NAME("По имени"),
        BY_ARTIST("По артисту"),
        BY_DATE("Новые");

        public final String label;
        SortMode(String label) { this.label = label; }
        public SortMode next() {
            SortMode[] v = values();
            return v[(ordinal() + 1) % v.length];
        }
    }

    public enum RepeatMode {
        OFF("Выкл"),
        ALL("Все"),
        ONE("1");

        public final String label;
        RepeatMode(String label) { this.label = label; }
        public RepeatMode next() {
            RepeatMode[] v = values();
            return v[(ordinal() + 1) % v.length];
        }
    }

    public static final class Track {
        public final String path;
        public final String folder;
        public final String artist;
        public final String title;
        public final long lastModified;
        public final long sizeBytes;

        public Track(String path, String folder, String artist, String title, long lastModified, long sizeBytes) {
            this.path = path;
            this.folder = folder;
            this.artist = artist;
            this.title = title;
            this.lastModified = lastModified;
            this.sizeBytes = sizeBytes;
        }
    }

    public static final class FolderItem {
        public final String name;
        public final int count;

        public FolderItem(String name, int count) {
            this.name = name;
            this.count = count;
        }
    }

    public interface Listener {
        void onScanFinished(List<Track> tracks, String rootPath);
        void onTrackChanged(Track track, int index);
        void onStateChanged(boolean playing);
        void onError(String message);
    }

    private static final String[] ROOTS = { "/mnt/udisk", "/mnt/udisk3", "/mnt/usbhost" };
    private static final String[] EXTS = { ".mp3", ".flac", ".wav", ".m4a", ".ogg", ".aac" };

    private Listener listener;
    private String rootPath = "";
    private boolean closed;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());

    public void setListener(Listener value) { listener = value; }

    public void publishState() {
        if (listener == null) return;
        if (!allTracks.isEmpty()) listener.onScanFinished(allTracks, rootPath);
        if (currentIdx >= 0 && currentIdx < queue.size()) listener.onTrackChanged(queue.get(currentIdx), currentIdx);
        listener.onStateChanged(isPlaying());
    }

    public void close() {
        closed = true;
        listener = null;
        releasePlayer();
        io.shutdownNow();
    }
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Random rng = new Random();
    private final List<Track> allTracks = new ArrayList<Track>();
    private final List<Track> queue = new ArrayList<Track>();
    private MediaPlayer mp;
    private String currentPath = "";
    private int currentIdx = -1;
    private boolean prepared;
    private boolean shuffle;
    private RepeatMode repeatMode = RepeatMode.ALL;
    private SortMode sortMode = SortMode.BY_FOLDER;

    public UsbPlayer(Listener listener) {
        this.listener = listener;
    }

    public List<Track> getTracks() {
        return allTracks;
    }

    public List<Track> getQueue() {
        return queue;
    }

    public String getCurrentPath() {
        return currentPath;
    }

    public int getCurrentIndex() {
        return currentIdx;
    }

    public boolean isShuffle() {
        return shuffle;
    }

    public RepeatMode getRepeatMode() {
        return repeatMode;
    }

    public SortMode getSortMode() {
        return sortMode;
    }

    public boolean toggleShuffle() {
        shuffle = !shuffle;
        return shuffle;
    }

    public RepeatMode cycleRepeatMode() {
        repeatMode = repeatMode.next();
        return repeatMode;
    }

    public SortMode cycleSortMode() {
        sortMode = sortMode.next();
        sortList(allTracks, sortMode);
        return sortMode;
    }

    public List<FolderItem> getFolders() {
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        for (Track t : allTracks) {
            String f = t.folder.length() > 0 ? t.folder : "Корень флешки";
            Integer c = counts.get(f);
            counts.put(f, c == null ? 1 : c + 1);
        }
        List<FolderItem> out = new ArrayList<FolderItem>(counts.size());
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            out.add(new FolderItem(e.getKey(), e.getValue()));
        }
        Collections.sort(out, new Comparator<FolderItem>() {
            @Override
            public int compare(FolderItem a, FolderItem b) {
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return out;
    }

    public List<Track> getFilteredTracks(String folderFilter) {
        List<Track> out = new ArrayList<Track>();
        if (folderFilter == null || folderFilter.length() == 0) {
            out.addAll(allTracks);
        } else {
            boolean isRoot = "Корень флешки".equals(folderFilter);
            for (Track t : allTracks) {
                if (isRoot ? t.folder.length() == 0 : folderFilter.equals(t.folder)) {
                    out.add(t);
                }
            }
        }
        sortList(out, sortMode);
        return out;
    }

    private static void sortList(List<Track> list, final SortMode mode) {
        Collections.sort(list, new Comparator<Track>() {
            @Override
            public int compare(Track a, Track b) {
                switch (mode) {
                    case BY_NAME:
                        return a.title.compareToIgnoreCase(b.title);
                    case BY_ARTIST: {
                        int ac = a.artist.compareToIgnoreCase(b.artist);
                        return ac != 0 ? ac : a.title.compareToIgnoreCase(b.title);
                    }
                    case BY_DATE:
                        if (a.lastModified != b.lastModified) {
                            return a.lastModified > b.lastModified ? -1 : 1;
                        }
                        return a.title.compareToIgnoreCase(b.title);
                    case BY_FOLDER:
                    default: {
                        int fc = a.folder.compareToIgnoreCase(b.folder);
                        return fc != 0 ? fc : a.path.compareToIgnoreCase(b.path);
                    }
                }
            }
        });
    }

    public boolean isPlaying() {
        try {
            return mp != null && prepared && mp.isPlaying();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public int getPositionMs() {
        try {
            return (mp != null && prepared) ? mp.getCurrentPosition() : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public int getDurationMs() {
        try {
            return (mp != null && prepared) ? Math.max(0, mp.getDuration()) : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static boolean isEmulator() {
        String hardware = android.os.Build.HARDWARE;
        return "ranchu".equals(hardware) || "goldfish".equals(hardware);
    }

    public void scanAsync() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                final List<Track> found = new ArrayList<Track>();
                String activeRoot = "/mnt/udisk";
                String[] roots = isEmulator() ? new String[]{"/sdcard/Music"} : ROOTS;
                for (String r : roots) {
                    File dir = new File(r);
                    if (dir.exists() && dir.isDirectory() && dir.canRead()) {
                        scanDir(dir, "", found);
                        if (!found.isEmpty()) {
                            activeRoot = r;
                            break;
                        }
                    }
                }
                sortList(found, sortMode);
                final String path = activeRoot;
                main.post(() -> {
                    if (closed) return;
                    rootPath = path;
                    allTracks.clear();
                    allTracks.addAll(found);
                    java.util.Set<String> paths = new java.util.HashSet<>();
                    for (Track track : found) paths.add(track.path);
                    if (!paths.contains(currentPath)) {
                        releasePlayer();
                        currentPath = "";
                        currentIdx = -1;
                        queue.clear();
                        queue.addAll(found);
                        if (listener != null) listener.onStateChanged(false);
                    } else {
                        for (int i = queue.size()-1; i >= 0; i--) {
                            if (!paths.contains(queue.get(i).path)) queue.remove(i);
                        }
                        for (int i = 0; i < queue.size(); i++) {
                            if (currentPath.equals(queue.get(i).path)) currentIdx = i;
                        }
                    }
                    if (listener != null) listener.onScanFinished(found, path);
                });
            }
        });
    }

    private void scanDir(File dir, String folderLabel, List<Track> out) {
        if (out.size() >= 2000) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            String n = f.getName();
            if (n.startsWith(".") || "System Volume Information".equalsIgnoreCase(n)) continue;
            if (f.isDirectory()) {
                String sub = folderLabel.length() == 0 ? n : (folderLabel + "/" + n);
                scanDir(f, sub, out);
            } else if (isAudio(n)) {
                String[] parsed = parseName(n);
                out.add(new Track(f.getAbsolutePath(), folderLabel, parsed[0], parsed[1], f.lastModified(), f.length()));
            }
        }
    }

    private static boolean isAudio(String name) {
        String low = name.toLowerCase(Locale.ROOT);
        for (String ext : EXTS) {
            if (low.endsWith(ext)) return true;
        }
        return false;
    }

    private static String[] parseName(String filename) {
        String base = filename;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = base.replaceFirst("^\\d{1,4}[.\\s_-]+", "").trim();
        int sep = base.indexOf(" - ");
        if (sep > 0) {
            return new String[]{ base.substring(0, sep).trim(), base.substring(sep + 3).trim() };
        }
        return new String[]{ "", base };
    }

    public void playFromList(List<Track> list, int index) {
        if (list == null || list.isEmpty()) return;
        queue.clear();
        queue.addAll(list);
        playIndex(index);
    }

    public void playIndex(int index) {
        if (queue.isEmpty()) {
            queue.addAll(allTracks);
        }
        if (queue.isEmpty()) return;
        if (index < 0) index = queue.size() - 1;
        if (index >= queue.size()) index = 0;
        currentIdx = index;
        final Track t = queue.get(currentIdx);
        currentPath = t.path;
        releasePlayer();
        try {
            mp = new MediaPlayer();
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            mp.setDataSource(t.path);
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer player) {
                    if (player != mp) return;
                    prepared = true;
                    if (callInterrupted) return;
                    player.start();
                    if (listener != null) listener.onStateChanged(true);
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer player) {
                    if (player != mp) return;
                    if (repeatMode == RepeatMode.ONE) {
                        playIndex(currentIdx);
                    } else if (repeatMode == RepeatMode.OFF && !shuffle && currentIdx + 1 >= queue.size()) {
                        if (listener != null) listener.onStateChanged(false);
                    } else {
                        next();
                    }
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer player, int what, int extra) {
                    if (player != mp) return true;
                    prepared = false;
                    if (listener != null) listener.onError("Ошибка файла: " + t.title);
                    return true;
                }
            });
            if (listener != null) listener.onTrackChanged(t, currentIdx);
            mp.prepareAsync();
        } catch (Throwable e) {
            prepared = false;
            if (listener != null) listener.onError("Не удалось открыть: " + t.title);
        }
    }

    private boolean callInterrupted;
    public void interruptForCall() {
        if (mp != null && (!prepared || isPlaying())) {
            callInterrupted = true;
            pause();
        }
    }

    public void finishCall(boolean stillSelected) {
        boolean resume = callInterrupted && stillSelected;
        callInterrupted = false;
        if (resume && mp != null && prepared && !isPlaying()) togglePlayPause();
    }

    public void togglePlayPause() {
        if (mp == null || !prepared) {
            if (!queue.isEmpty() || !allTracks.isEmpty()) playIndex(currentIdx >= 0 ? currentIdx : 0);
            return;
        }
        try {
            if (mp.isPlaying()) {
                mp.pause();
                if (listener != null) listener.onStateChanged(false);
            } else {
                mp.start();
                if (listener != null) listener.onStateChanged(true);
            }
        } catch (Throwable ignored) {}
    }

    public void suspendPlayback() {
        if (mp != null && !prepared) releasePlayer();
        else pause();
    }

    public void pause() {
        try {
            if (mp != null && prepared && mp.isPlaying()) {
                mp.pause();
                if (listener != null) listener.onStateChanged(false);
            }
        } catch (Throwable ignored) {}
    }

    public void next() {
        if (queue.isEmpty()) queue.addAll(allTracks);
        if (queue.isEmpty()) return;
        if (shuffle && queue.size() > 1) {
            int n = rng.nextInt(queue.size());
            if (n == currentIdx) n = (n + 1) % queue.size();
            playIndex(n);
        } else {
            playIndex(currentIdx + 1);
        }
    }

    public void prev() {
        if (queue.isEmpty()) queue.addAll(allTracks);
        if (queue.isEmpty()) return;
        if (getPositionMs() > 3500) {
            seekTo(0);
            return;
        }
        playIndex(currentIdx - 1);
    }

    public void seekTo(int ms) {
        try {
            if (mp != null && prepared) mp.seekTo(Math.max(0, ms));
        } catch (Throwable ignored) {}
    }

    public void releasePlayer() {
        callInterrupted = false;
        prepared = false;
        if (mp != null) {
            try { mp.reset(); } catch (Throwable ignored) {}
            try { mp.release(); } catch (Throwable ignored) {}
            mp = null;
        }
    }
}
