package app.ray.player.data;

import app.ray.player.R;

import android.content.Context;
import app.ray.player.data.PrefsStore;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Environment;
import android.util.Log;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collection;
import javax.net.ssl.TrustManagerFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Offline-first media store for Ray Car OS 7.0.
 * Reads pre-synced covers, pre-blurred backgrounds, real durations, and STRICTLY synced .lrc
 * lyrics from /sdcard/RayMedia/ (zero internet required while driving!).
 * Optional Wi-Fi auto-fetch downloads missing covers + synced .lrc permanently into cache.
 */
public final class MediaStore {
    public static final class TrackMedia {
        public String key = "";
        public int durationSec;
        public Bitmap cover;
        public Bitmap bg;
        public final List<LyricTimeline.Line> lyrics = new ArrayList<LyricTimeline.Line>();

        public boolean hasLyrics() {
            return !lyrics.isEmpty();
        }
    }

    public interface StatsCallback {
        void onStats(int coversCount, int lyricsCount, long totalBytes, int indexEntries);
    }

    public interface Callback {
        void onMediaReady(String artist, String title, TrackMedia media);
    }

    private final Context context;
    private final PrefsStore prefs;
    private final File rootDir;
    private final File coversDir;
    private final File bgDir;
    private final File lrcDir;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Map<String, JSONObject> byArtistTitle = new HashMap<String, JSONObject>();
    private final Map<String, JSONObject> byTitle = new HashMap<String, JSONObject>();
    private boolean indexLoaded;
    private boolean autoFetchEnabled;
    private String lastRequestId = "";

    public MediaStore(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = new PrefsStore(this.context);
        this.autoFetchEnabled = prefs.isAutoFetchEnabled();
        File ext = Environment.getExternalStorageDirectory();
        this.rootDir = new File(ext, "RayMedia");
        this.coversDir = new File(rootDir, "covers");
        this.bgDir = new File(rootDir, "bg");
        this.lrcDir = new File(rootDir, "lyrics");
        initTlsFactory();
        loadIndexAsync();
    }

    public boolean isAutoFetchEnabled() {
        return autoFetchEnabled;
    }

    public boolean toggleAutoFetch() {
        autoFetchEnabled = !autoFetchEnabled;
        prefs.setAutoFetchEnabled(autoFetchEnabled);
        return autoFetchEnabled;
    }

    public void loadIndexAsync() {
        io.execute(new Runnable() {
            @Override
            public void run() {
                loadIndexSync();
            }
        });
    }

    private synchronized void loadIndexSync() {
        File idx = new File(rootDir, "index.json");
        if (!idx.exists()) {
            indexLoaded = true;
            return;
        }
        try {
            String raw = readTextFile(idx);
            JSONObject root = new JSONObject(raw);
            JSONObject tracks = root.optJSONObject("tracks");
            if (tracks != null) {
                byArtistTitle.clear();
                java.util.Iterator<String> it = tracks.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    byArtistTitle.put(k, tracks.optJSONObject(k));
                }
            }
            JSONObject bt = root.optJSONObject("byTitle");
            if (bt != null) {
                byTitle.clear();
                java.util.Iterator<String> it = bt.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    byTitle.put(k, bt.optJSONObject(k));
                }
            }
            int pruned = pruneEmptyEntriesLocked();
            if (pruned > 0) {
                saveIndexSync();
                Log.d("RayMedia", "Pruned " + pruned + " empty index entries");
            }
        } catch (Throwable ignored) {}
        indexLoaded = true;
    }

    private int pruneEmptyEntriesLocked() {
        int removed = 0;
        java.util.Iterator<Map.Entry<String, JSONObject>> it1 = byArtistTitle.entrySet().iterator();
        while (it1.hasNext()) {
            JSONObject o = it1.next().getValue();
            if (o == null || (o.optInt("c", 0) == 0 && o.optInt("l", 0) == 0 && o.optInt("d", 0) == 0)) {
                it1.remove();
                removed++;
            }
        }
        java.util.Iterator<Map.Entry<String, JSONObject>> it2 = byTitle.entrySet().iterator();
        while (it2.hasNext()) {
            JSONObject o = it2.next().getValue();
            if (o == null || (o.optInt("c", 0) == 0 && o.optInt("l", 0) == 0 && o.optInt("d", 0) == 0)) {
                it2.remove();
                removed++;
            }
        }
        return removed;
    }

    public void getCacheStats(final StatsCallback cb) {
        if (cb == null) return;
        io.execute(new Runnable() {
            @Override
            public void run() {
                if (!indexLoaded) loadIndexSync();
                int cov = 0, lrc = 0;
                long bytes = 0L;
                File[] cf = coversDir.listFiles();
                if (cf != null) {
                    for (File f : cf) { if (f.isFile()) { cov++; bytes += f.length(); } }
                }
                File[] lf = lrcDir.listFiles();
                if (lf != null) {
                    for (File f : lf) { if (f.isFile()) { lrc++; bytes += f.length(); } }
                }
                File[] bf = bgDir.listFiles();
                if (bf != null) {
                    for (File f : bf) { if (f.isFile()) bytes += f.length(); }
                }
                File idx = new File(rootDir, "index.json");
                if (idx.exists()) bytes += idx.length();
                cb.onStats(cov, lrc, bytes, byArtistTitle.size());
            }
        });
    }


    public void lookup(final String artist, final String title, final Callback cb) {
        final String na = norm(artist);
        final String nt = norm(title);
        final String reqId = na + "|" + nt;
        lastRequestId = reqId;

        if (na.length() == 0 && nt.length() == 0) {
            if (cb != null) cb.onMediaReady(artist, title, null);
            return;
        }

        io.execute(new Runnable() {
            @Override
            public void run() {
                if (!indexLoaded) loadIndexSync();
                JSONObject entry = byArtistTitle.get(reqId);
                if (entry == null && na.isEmpty() && !nt.isEmpty()) {
                    // Without an artist, do not guess between different recordings.
                    for (Map.Entry<String, JSONObject> item : byArtistTitle.entrySet()) {
                        if (!item.getKey().endsWith("|" + nt)) continue;
                        if (entry != null) { entry = null; break; }
                        entry = item.getValue();
                    }
                }
                // Handle symbol-only legacy index key (e.g. "земфира|" for "Земфира - ∞")
                if (entry == null && na.length() > 0 && (title != null && title.contains("∞"))) {
                    entry = byArtistTitle.get(na + "|");
                }

                TrackMedia media = null;
                if (entry != null) {
                    media = loadLocalEntry(entry);
                    // Deliver cached local cover/lyrics IMMEDIATELY (<15ms — zero network wait!)
                    if (reqId.equals(lastRequestId) && cb != null) {
                        cb.onMediaReady(artist, title, media);
                    }
                    // Backfill missing cover or .lrc in background without blocking the UI!
                    if (autoFetchEnabled && isWifiConnected() && reqId.equals(lastRequestId)
                            && (media == null || !media.hasLyrics() || media.cover == null)) {
                        TrackMedia updated = backfillMissing(artist, title, na, nt, entry, media);
                        if (updated != null && reqId.equals(lastRequestId) && cb != null) {
                            cb.onMediaReady(artist, title, updated);
                        }
                    }
                    return;
                }
                if (autoFetchEnabled && isWifiConnected() && reqId.equals(lastRequestId)) {
                    media = fetchOnlineAndCache(artist, title, na, nt);
                }
                if (reqId.equals(lastRequestId) && cb != null) {
                    cb.onMediaReady(artist, title, media);
                }
            }
        });
    }

    private TrackMedia loadLocalEntry(JSONObject entry) {
        String key = entry.optString("k", "");
        if (key.length() == 0) return null;
        TrackMedia m = new TrackMedia();
        m.key = key;
        m.durationSec = entry.optInt("d", 0);

        File cf = new File(coversDir, key + ".jpg");
        if (cf.exists()) {
            m.cover = BitmapFactory.decodeFile(cf.getAbsolutePath());
            m.bg = m.cover;
        }
        File lf = new File(lrcDir, key + ".lrc");
        if (lf.exists()) {
            try {
                LyricTimeline.parse(readTextFile(lf), m.lyrics);
            } catch (Throwable ignored) {}
        }
        return m;
    }

    private TrackMedia backfillMissing(String artist, String title, String na, String nt, JSONObject entry, TrackMedia existing) {
        try {
            String key = entry.optString("k", "");
            if (key.length() == 0) return existing;
            TrackMedia m = new TrackMedia();
            if (existing != null) {
                m.durationSec = existing.durationSec;
                m.cover = existing.cover;
                m.bg = existing.bg;
                m.lyrics.addAll(existing.lyrics);
            }
            m.key = key;
            boolean changed = false;

            // Parse iOS format: artist="Играет тут: iPhone" / title="Track • Artist"
            String qArtist = artist == null ? "" : artist.trim();
            String qTitle = title == null ? "" : title.trim();
            if (qArtist.toLowerCase(Locale.ROOT).startsWith("играет тут") && qTitle.contains("•")) {
                int dot = qTitle.indexOf('•');
                qArtist = qTitle.substring(dot + 1).trim();
                qTitle = qTitle.substring(0, dot).trim();
            }
            qArtist = cleanArtistForSearch(qArtist);
            qTitle = cleanTitleForSearch(qTitle);
            String q = URLEncoder.encode((qArtist + " " + qTitle).trim(), "UTF-8");
            if (!m.hasLyrics()) {
                lrcDir.mkdirs();
                String synced = fetchSyncedLrcOnline(qArtist, qTitle, q, m.durationSec);
                if (synced.length() > 0) {
                    writeTextFile(new File(lrcDir, key + ".lrc"), synced);
                    LyricTimeline.parse(synced, m.lyrics);
                    entry.put("l", 1);
                    changed = true;
                }
            }
            if (m.cover == null) {
                coversDir.mkdirs();
                String dzBody = httpGet("https://api.deezer.com/search?q=" + q + "&limit=1");
                if (dzBody != null) {
                    JSONArray res = new JSONObject(dzBody).optJSONArray("data");
                    if (res != null && res.length() > 0) {
                        JSONObject item = res.getJSONObject(0);
                        if (m.durationSec == 0) m.durationSec = item.optInt("duration", 0);
                        JSONObject alb = item.optJSONObject("album");
                        String artUrl = alb != null ? alb.optString("cover_medium", "") : "";
                        if (artUrl.length() > 0) {
                            File cf = new File(coversDir, key + ".jpg");
                            if (downloadFile(artUrl, cf)) {
                                m.cover = BitmapFactory.decodeFile(cf.getAbsolutePath());
                                m.bg = m.cover;
                                entry.put("c", 1);
                                entry.put("d", m.durationSec);
                                changed = true;
                            }
                        }
                    }
                }
            }
            if (changed) {
                byArtistTitle.put(na + "|" + nt, entry);
                if (nt.length() > 0) byTitle.put(nt, entry);
                saveIndexSync();
                Log.d("RayMedia", "Backfilled: " + artist + " - " + title + " cov=" + (m.cover != null) + " lrc=" + m.hasLyrics());
            }
            return m;
        } catch (Throwable t) {
            Log.w("RayMedia", "Backfill err: " + t);
            return existing;
        }
    }

    private static String cleanTitleForSearch(String raw) {
        if (raw == null) return "";
        String s = raw;
        // Strip bracketed noise: (feat. ...), [Official Video], (Remastered 2020), (Explicit), etc.
        s = s.replaceAll("(?i)\\s*[\\(\\[](feat\\.?|ft\\.?|with|official\\s*(music\\s*)?(video|audio|visualizer|lyric)?|lyrics?|remaster(ed)?|explicit|clean|radio\\s*edit|original\\s*mix|live|version|bonus\\s*track|hd|4k)[^\\)\\]]*[\\)\\]]", "");
        // Strip trailing "feat. ..." without brackets
        s = s.replaceAll("(?i)\\s+(feat\\.?|ft\\.?)\\s+.*$", "");
        // Strip trailing " - Remastered..." / " - Radio Edit..."
        s = s.replaceAll("(?i)\\s+[-–—]\\s+(remaster(ed)?|radio\\s*edit|live|single\\s*version|explicit|clean|official).*$", "");
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > 0 ? s : raw.trim();
    }

    private static String cleanArtistForSearch(String raw) {
        if (raw == null) return "";
        String s = raw;
        s = s.replaceAll("(?i)\\s+(feat\\.?|ft\\.?)\\s+.*$", "");
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > 0 ? s : raw.trim();
    }

    private String verifiedLyrics(JSONObject item, String artist, String title, int duration) {
        if (artist.isEmpty() || !norm(artist).equals(norm(item.optString("artistName"))) ||
                !norm(title).equals(norm(item.optString("trackName")))) return "";
        int seconds = item.optInt("duration", 0);
        if (duration > 0 && seconds > 0 && Math.abs(duration - seconds) > 5) return "";
        return item.optString("syncedLyrics", "").trim();
    }

    private String fetchSyncedLrcOnline(String artist, String title, String q, int duration) {
        try {
            String lrcBody = httpGet("https://lrclib.net/api/get?artist_name="
                + URLEncoder.encode(artist == null ? "" : artist, "UTF-8")
                + "&track_name=" + URLEncoder.encode(title == null ? "" : title, "UTF-8"));
            if (lrcBody != null) {
                String synced = verifiedLyrics(new JSONObject(lrcBody), artist, title, duration);
                if (synced.length() > 0 && synced.contains("[")) return synced;
            }
            String sBody = httpGet("https://lrclib.net/api/search?q=" + q);
            if (sBody != null && sBody.trim().startsWith("[")) {
                JSONArray arr = new JSONArray(sBody);
                for (int i = 0; i < arr.length(); i++) {
                    String cand = verifiedLyrics(arr.getJSONObject(i), artist, title, duration);
                    if (cand.length() > 0 && cand.contains("[")) return cand;
                }
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private TrackMedia fetchOnlineAndCache(String artist, String title, String na, String nt) {
        try {
            coversDir.mkdirs();
            bgDir.mkdirs();
            lrcDir.mkdirs();
            String key = Integer.toHexString((na + "|" + nt).hashCode());
            TrackMedia m = new TrackMedia();
            m.key = key;

            // 1. Deezer API first (reliable TLS 1.2 + modern DigiCert CA on Android 4.4!)
            // Parse iOS format: artist="Играет тут: iPhone" / title="Track • Artist"
            String qArtist = artist == null ? "" : artist.trim();
            String qTitle = title == null ? "" : title.trim();
            if (qArtist.toLowerCase(Locale.ROOT).startsWith("играет тут") && qTitle.contains("•")) {
                int dot = qTitle.indexOf('•');
                qArtist = qTitle.substring(dot + 1).trim();
                qTitle = qTitle.substring(0, dot).trim();
            }
            qArtist = cleanArtistForSearch(qArtist);
            qTitle = cleanTitleForSearch(qTitle);
            String q = URLEncoder.encode((qArtist + " " + qTitle).trim(), "UTF-8");
            String dzBody = httpGet("https://api.deezer.com/search?q=" + q + "&limit=1");
            if (dzBody != null) {
                JSONArray res = new JSONObject(dzBody).optJSONArray("data");
                if (res != null && res.length() > 0) {
                    JSONObject item = res.getJSONObject(0);
                    m.durationSec = item.optInt("duration", 0);
                    JSONObject alb = item.optJSONObject("album");
                    String artUrl = alb != null ? alb.optString("cover_medium", "") : "";
                    if (artUrl.length() > 0) {
                        File cf = new File(coversDir, key + ".jpg");
                        if (downloadFile(artUrl, cf)) {
                            m.cover = BitmapFactory.decodeFile(cf.getAbsolutePath());
                            m.bg = m.cover;
                        }
                    }
                }
            }

            String synced = fetchSyncedLrcOnline(qArtist, qTitle, q, m.durationSec);
            if (synced.length() > 0 && synced.contains("[")) {
                File lf = new File(lrcDir, key + ".lrc");
                writeTextFile(lf, synced);
                LyricTimeline.parse(synced, m.lyrics);
            }

            // Update in-memory index AND persist to disk ONLY if real data was fetched!
            if (m.cover != null || m.hasLyrics() || m.durationSec > 0) {
                JSONObject entry = new JSONObject();
                entry.put("k", key);
                entry.put("d", m.durationSec);
                entry.put("c", m.cover != null ? 1 : 0);
                entry.put("l", m.hasLyrics() ? 1 : 0);
                byArtistTitle.put(na + "|" + nt, entry);
                if (nt.length() > 0) byTitle.put(nt, entry);
                saveIndexSync();
                Log.d("RayMedia", "Cached online: " + artist + " - " + title + " cov=" + (m.cover != null) + " lrc=" + m.hasLyrics() + " dur=" + m.durationSec);
                return m;
            }
            Log.d("RayMedia", "Fetch empty (not cached): " + artist + " - " + title);
            return null;
        } catch (Throwable t) {
            Log.w("RayMedia", "Online fetch failed: " + t);
        }
        return null;
    }

    private synchronized void saveIndexSync() {
        try {
            JSONObject root = new JSONObject();
            JSONObject tr = new JSONObject();
            for (Map.Entry<String, JSONObject> e : byArtistTitle.entrySet()) {
                tr.put(e.getKey(), e.getValue());
            }
            JSONObject bt = new JSONObject();
            for (Map.Entry<String, JSONObject> e : byTitle.entrySet()) {
                bt.put(e.getKey(), e.getValue());
            }
            root.put("tracks", tr);
            root.put("byTitle", bt);
            writeTextFile(new File(rootDir, "index.json"), root.toString());
        } catch (Throwable ignored) {}
    }

    private boolean isWifiConnected() {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            NetworkInfo ni = cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI);
            return ni != null && ni.isConnected();
        } catch (Throwable ignored) {}
        return false;
    }

    public static String norm(String s) {
        if (s == null) return "";
        String r = s.toLowerCase(Locale.ROOT).trim();
        r = r.replace("∞", " infinity ");
        r = r.replaceAll("\\s*\\((?:remastered|feat\\.?[^)]*|radio edit|live|original mix)\\)\\s*", " ");
        r = r.replaceAll("[^\\p{L}\\p{N}]+", " ");
        return r.replaceAll("\\s+", " ").trim();
    }

    private static String readTextFile(File f) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[2048];
        int n;
        while ((n = br.read(buf)) != -1) sb.append(buf, 0, n);
        br.close();
        return sb.toString();
    }

    private static void writeTextFile(File f, String content) throws Exception {
        FileOutputStream fos = new FileOutputStream(f);
        fos.write(content.getBytes("UTF-8"));
        fos.close();
    }

    private static SSLSocketFactory tls12Factory;

    private void initTlsFactory() {
        if (tls12Factory != null) return;
        try {
            KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
            ks.load(null, null);
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            InputStream caIn = context.getResources().openRawResource(R.raw.modern_ca);
            try {
                Collection<? extends Certificate> certs = cf.generateCertificates(caIn);
                int idx = 0;
                for (Certificate c : certs) {
                    ks.setCertificateEntry("ca_" + (idx++), c);
                }
            } finally {
                caIn.close();
            }
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(ks);
            SSLContext sc = SSLContext.getInstance("TLSv1.2");
            sc.init(null, tmf.getTrustManagers(), null);
            tls12Factory = new Tls12SocketFactory(sc.getSocketFactory());
            Log.d("RayMedia", "Loaded modern root CAs + TLSv1.2");
        } catch (Throwable t) {
            Log.w("RayMedia", "TLS init err: " + t);
        }
    }

    private static SSLSocketFactory getTls12Factory() {
        return tls12Factory;
    }

    /** Enables TLSv1.2 explicitly on Android 4.4 / SDK 19 (disabled by default!). */
    private static final class Tls12SocketFactory extends SSLSocketFactory {
        private final SSLSocketFactory delegate;
        Tls12SocketFactory(SSLSocketFactory d) { this.delegate = d; }
        @Override public String[] getDefaultCipherSuites() { return delegate.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return delegate.getSupportedCipherSuites(); }
        @Override public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            return patch(delegate.createSocket(s, host, port, autoClose));
        }
        @Override public Socket createSocket(String host, int port) throws IOException {
            return patch(delegate.createSocket(host, port));
        }
        @Override public Socket createSocket(String host, int port, InetAddress lh, int lp) throws IOException {
            return patch(delegate.createSocket(host, port, lh, lp));
        }
        @Override public Socket createSocket(InetAddress host, int port) throws IOException {
            return patch(delegate.createSocket(host, port));
        }
        @Override public Socket createSocket(InetAddress addr, int port, InetAddress la, int lp) throws IOException {
            return patch(delegate.createSocket(addr, port, la, lp));
        }
        private Socket patch(Socket s) {
            if (s instanceof SSLSocket) {
                try { ((SSLSocket) s).setEnabledProtocols(new String[]{"TLSv1.2", "TLSv1.1", "TLSv1"}); } catch (Throwable ignored) {}
            }
            return s;
        }
    }

    private static HttpURLConnection openConn(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        if (conn instanceof HttpsURLConnection) {
            SSLSocketFactory sf = getTls12Factory();
            if (sf != null) ((HttpsURLConnection) conn).setSSLSocketFactory(sf);
        }
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(4000);
        conn.setRequestProperty("User-Agent", "VolodiaOS/9.5");
        return conn;
    }

    private static String httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = openConn(urlStr);
            int code = conn.getResponseCode();
            if (code != 200) {
                Log.w("RayMedia", "HTTP " + code + " for " + urlStr);
                return null;
            }
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[2048];
            int n;
            while ((n = br.read(buf)) != -1) sb.append(buf, 0, n);
            br.close();
            return sb.toString();
        } catch (Throwable t) {
            Log.w("RayMedia", "httpGet err: " + urlStr + " -> " + t);
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static boolean downloadFile(String urlStr, File dest) {
        HttpURLConnection conn = null;
        try {
            conn = openConn(urlStr);
            if (conn.getResponseCode() != 200) return false;
            InputStream in = conn.getInputStream();
            FileOutputStream out = new FileOutputStream(dest);
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            out.close();
            in.close();
            return dest.length() > 512;
        } catch (Throwable t) {
            Log.w("RayMedia", "dl err: " + t);
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
