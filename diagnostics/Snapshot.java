package app.ray.diagnostics;

import android.app.ActivityManager;
import android.bluetooth.BluetoothAdapter;
import android.content.*;
import android.content.pm.*;
import android.media.AudioManager;
import android.os.Build;
import android.os.Debug;
import android.provider.Settings;
import org.json.*;
import java.io.*;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.*;

final class Snapshot {
    private static final String[] TARGET_PACKAGES = {
        "com.goodocom.gocsdk",
        "com.bt.bc03",
        "com.nwd.bt.music",
        "com.nwd.android.phone",
        "com.nwd.android.music.ui",
        "com.nwd.kernel",
        "com.nwd.radio",
        "com.nwd.audio.setting",
        "com.nwd.systemmonitor",
        "com.nwd.rk.quickupdate",
        "com.nwd.volumeview",
        "com.nwd.backcar",
        "com.nwd.can.setting",
        "com.nwd.onekeynavi.service",
        "com.nwd.factory.setting",
        "com.nwd.autostart",
        "com.nwd.carkit.memory.service",
        "com.nwd.all.app",
        "com.example.android.usbbt",
        "com.android.bluetooth",
        "com.android.launcher",
        "com.lenovo.anyshare.gps",
        "net.easyconn",
        "com.txznet.txz",
        "com.bizhi.mogudongtai",
        "com.estrongs.android.pop"
    };

    private static final Set<String> DEEP_COMPONENT_PACKAGES = new HashSet<>(Arrays.asList(
        "com.goodocom.gocsdk",
        "com.bt.bc03",
        "com.nwd.bt.music",
        "com.nwd.android.phone",
        "com.nwd.kernel",
        "com.nwd.radio",
        "com.example.android.usbbt"
    ));

    static void capture(Context context, JSONObject report) throws JSONException {
        PackageManager pm = context.getPackageManager();
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);

        captureAudio(audio, report);
        captureMemAndLoad(report);
        captureEnvironment(context, report);
        captureLaunchers(pm, report);
        captureBluetoothSummary(report);
        captureProcesses(am, report);
        captureRunningServices(am, report);

        receivers(pm, report, "bootReceivers", Intent.ACTION_BOOT_COMPLETED);
        receivers(pm, report, "mediaButtonReceivers", Intent.ACTION_MEDIA_BUTTON);

        JSONObject apps = new JSONObject();
        report.put("appInfo", apps);
        String self = context.getPackageName();
        List<String> targets = new ArrayList<>();
        targets.add(self);
        Collections.addAll(targets, TARGET_PACKAGES);

        for (String id : targets) {
            apps.put(id, inspectPackage(pm, id, DEEP_COMPONENT_PACKAGES.contains(id)));
        }
    }

    private static void captureAudio(AudioManager audio, JSONObject report) throws JSONException {
        try {
            JSONObject a = new JSONObject()
                .put("mode", audio.getMode())
                .put("musicActive", audio.isMusicActive())
                .put("a2dp", audio.isBluetoothA2dpOn())
                .put("sco", audio.isBluetoothScoOn())
                .put("speakerphoneOn", audio.isSpeakerphoneOn())
                .put("musicVolume", audio.getStreamVolume(AudioManager.STREAM_MUSIC))
                .put("musicMax", audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
                .put("ringVolume", audio.getStreamVolume(AudioManager.STREAM_RING))
                .put("ringMax", audio.getStreamMaxVolume(AudioManager.STREAM_RING))
                .put("callVolume", audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL))
                .put("callMax", audio.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL))
                .put("systemVolume", audio.getStreamVolume(AudioManager.STREAM_SYSTEM))
                .put("systemMax", audio.getStreamMaxVolume(AudioManager.STREAM_SYSTEM))
                .put("alarmVolume", audio.getStreamVolume(AudioManager.STREAM_ALARM))
                .put("alarmMax", audio.getStreamMaxVolume(AudioManager.STREAM_ALARM));
            report.put("audio", a);
        } catch (RuntimeException e) {
            report.put("audioError", e.getClass().getSimpleName());
        }
    }

    private static void captureMemAndLoad(JSONObject report) throws JSONException {
        JSONObject mem = new JSONObject();
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String line;
            while ((line = r.readLine()) != null) {
                int idx = line.indexOf(':');
                if (idx <= 0) continue;
                String key = line.substring(0, idx).trim();
                if (key.equals("MemTotal") || key.equals("MemFree") || key.equals("Buffers")
                    || key.equals("Cached") || key.equals("SwapTotal") || key.equals("SwapFree")
                    || key.equals("MemAvailable")) {
                    mem.put(key, line.substring(idx + 1).trim());
                }
            }
        } catch (Exception e) {
            mem.put("error", e.getClass().getSimpleName());
        }
        report.put("meminfo", mem);

        String load = readFirstLine("/proc/loadavg");
        if (load != null) report.put("loadavg", load);
        String uptime = readFirstLine("/proc/uptime");
        if (uptime != null) report.put("uptime", uptime);
    }

    private static void captureEnvironment(Context context, JSONObject report) throws JSONException {
        JSONObject env = new JSONObject();
        ContentResolver cr = context.getContentResolver();
        try {
            int adbEnabled = Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, -1);
            int devEnabled = Settings.Global.getInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, -1);
            env.put("adbEnabledSetting", adbEnabled);
            env.put("devSettingsEnabled", devEnabled);
        } catch (Throwable e) {
            env.put("adbSettingError", e.getClass().getSimpleName());
        }

        env.put("adbTcp5555Open", isLocalPortOpen(5555, 350));

        JSONArray suPaths = new JSONArray();
        for (String path : new String[]{"/system/xbin/su", "/system/bin/su", "/sbin/su", "/su/bin/su"}) {
            try {
                if (new File(path).exists()) suPaths.put(path);
            } catch (Throwable ignored) {}
        }
        env.put("suPaths", suPaths);

        JSONArray ips = new JSONArray();
        try {
            Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces();
            if (nics != null) while (nics.hasMoreElements()) {
                NetworkInterface nic = nics.nextElement();
                Enumeration<InetAddress> addrs = nic.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) {
                        ips.put(nic.getName() + ":" + addr.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) {}
        env.put("ipv4", ips);

        env.put("props", collectSafeProps());
        report.put("environment", env);
    }

    private static JSONObject collectSafeProps() throws JSONException {
        JSONObject props = new JSONObject();
        Process proc = null;
        try {
            proc = Runtime.getRuntime().exec(new String[]{"getprop"});
            try (BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                String line;
                int count = 0;
                while ((line = r.readLine()) != null && count < 180) {
                    if (!line.startsWith("[")) continue;
                    int mid = line.indexOf("]: [");
                    if (mid <= 1 || !line.endsWith("]")) continue;
                    String k = line.substring(1, mid);
                    String v = line.substring(mid + 4, line.length() - 1);
                    if (isInterestingProp(k)) {
                        props.put(k, v);
                        count++;
                    }
                }
            }
        } catch (Throwable e) {
            props.put("_error", e.getClass().getSimpleName());
        } finally {
            if (proc != null) proc.destroy();
        }
        return props;
    }

    private static boolean isInterestingProp(String k) {
        String l = k.toLowerCase(Locale.US);
        if (l.contains("serial") || l.contains("imei") || l.contains("mac") || l.contains("bssid") || l.contains("token")) {
            return false;
        }
        return k.startsWith("ro.build.")
            || k.startsWith("ro.product.")
            || k.equals("ro.hardware")
            || k.startsWith("ro.board.")
            || k.equals("ro.debuggable")
            || k.equals("ro.secure")
            || k.startsWith("service.adb.")
            || k.startsWith("persist.service.adb.")
            || k.startsWith("sys.usb.")
            || k.startsWith("persist.sys.usb.")
            || k.equals("init.svc.adbd")
            || l.contains("nwd")
            || l.contains("goc")
            || l.contains(".bt")
            || l.contains("bt.")
            || l.contains("mcu")
            || l.contains("sun8i")
            || l.contains("allwinner")
            || l.contains("radio")
            || l.contains("canbus");
    }

    private static boolean isLocalPortOpen(int port, int timeoutMs) {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress("127.0.0.1", port), timeoutMs);
            return true;
        } catch (IOException e) {
            return false;
        } finally {
            try { s.close(); } catch (IOException ignored) {}
        }
    }

    private static void captureLaunchers(PackageManager pm, JSONObject report) throws JSONException {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo def = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            if (def != null && def.activityInfo != null) {
                report.put("defaultHome", def.activityInfo.packageName + "/" + def.activityInfo.name);
            }
            JSONArray homes = new JSONArray();
            for (ResolveInfo r : pm.queryIntentActivities(home, 0)) {
                if (r.activityInfo != null) {
                    homes.put(r.activityInfo.packageName + "/" + r.activityInfo.name);
                }
            }
            report.put("homeActivities", homes);
        } catch (RuntimeException e) {
            report.put("homeError", e.getClass().getSimpleName());
        }
    }

    private static void captureBluetoothSummary(JSONObject report) throws JSONException {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a != null && a.isEnabled()) {
                Set<?> bonded = a.getBondedDevices();
                report.put("btBondedCount", bonded == null ? 0 : bonded.size());
            }
        } catch (Throwable e) {
            report.put("btBondedError", e.getClass().getSimpleName());
        }
    }

    private static void captureProcesses(ActivityManager am, JSONObject report) throws JSONException {
        JSONArray processes = new JSONArray();
        report.put("processes", processes);
        try {
            List<ActivityManager.RunningAppProcessInfo> list = am.getRunningAppProcesses();
            if (list != null) for (ActivityManager.RunningAppProcessInfo p : list) {
                JSONObject row = new JSONObject()
                    .put("name", p.processName)
                    .put("pid", p.pid)
                    .put("uid", p.uid)
                    .put("importance", p.importance);
                if (p.pkgList != null) row.put("packages", new JSONArray(Arrays.asList(p.pkgList)));
                try {
                    Debug.MemoryInfo[] stats = am.getProcessMemoryInfo(new int[]{p.pid});
                    if (stats.length > 0 && stats[0].getTotalPss() > 0) {
                        row.put("pssKiB", stats[0].getTotalPss());
                    }
                } catch (RuntimeException ignored) {}
                processes.put(row);
            }
        } catch (RuntimeException e) {
            report.put("processError", e.getClass().getSimpleName());
        }
    }

    private static void captureRunningServices(ActivityManager am, JSONObject report) throws JSONException {
        JSONArray running = new JSONArray();
        report.put("runningServices", running);
        try {
            for (ActivityManager.RunningServiceInfo s : am.getRunningServices(256)) {
                running.put(new JSONObject()
                    .put("component", s.service.flattenToShortString())
                    .put("process", s.process)
                    .put("pid", s.pid)
                    .put("started", s.started)
                    .put("foreground", s.foreground));
            }
        } catch (RuntimeException e) {
            report.put("servicesError", e.getClass().getSimpleName());
        }
    }

    private static JSONObject inspectPackage(PackageManager pm, String id, boolean includeAllComponents) throws JSONException {
        JSONObject data = new JSONObject();
        try {
            int flags = PackageManager.GET_PERMISSIONS
                | PackageManager.GET_ACTIVITIES
                | PackageManager.GET_SERVICES
                | PackageManager.GET_RECEIVERS
                | PackageManager.GET_PROVIDERS;
            PackageInfo p = pm.getPackageInfo(id, flags);
            ApplicationInfo a = p.applicationInfo;
            data.put("versionName", p.versionName);
            data.put("versionCode", p.versionCode);
            if (p.sharedUserId != null) data.put("sharedUserId", p.sharedUserId);
            if (a != null) {
                data.put("uid", a.uid);
                data.put("isSystem", (a.flags & ApplicationInfo.FLAG_SYSTEM) != 0);
                data.put("updatedSystem", (a.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0);
                data.put("enabled", a.enabled);
                data.put("targetSdk", a.targetSdkVersion);
                if (Build.VERSION.SDK_INT >= 24) data.put("minSdk", a.minSdkVersion);
                if (a.sourceDir != null) {
                    File apk = new File(a.sourceDir);
                    data.put("sourceDir", a.sourceDir);
                    data.put("sourceReadable", apk.canRead());
                    data.put("sourceSizeBytes", apk.length());
                }
                if (a.dataDir != null) data.put("dataDir", a.dataDir);
            }

            JSONObject perms = new JSONObject();
            if (p.requestedPermissions != null) for (String permission : p.requestedPermissions) {
                perms.put(permission, pm.checkPermission(permission, id) == PackageManager.PERMISSION_GRANTED);
            }
            data.put("permissions", perms);

            Intent launch = pm.getLaunchIntentForPackage(id);
            if (launch != null && launch.getComponent() != null) {
                data.put("launcher", launch.getComponent().flattenToShortString());
            }

            components(data, "activities", p.activities);
            components(data, "services", p.services);
            components(data, "receivers", p.receivers);
            components(data, "providers", p.providers);

            if (includeAllComponents) {
                allComponents(data, "allActivities", p.activities);
                allComponents(data, "allServices", p.services);
                allComponents(data, "allReceivers", p.receivers);
                allComponents(data, "allProviders", p.providers);
            }
        } catch (Exception e) {
            data.put("error", e.getClass().getSimpleName());
        }
        return data;
    }

    static void receivers(PackageManager pm, JSONObject j, String key, String action) throws JSONException {
        JSONArray entries = new JSONArray();
        try {
            for (ResolveInfo r : pm.queryBroadcastReceivers(new Intent(action), 0)) {
                entries.put(r.activityInfo.packageName + "/" + r.activityInfo.name);
            }
            j.put(key, entries);
        } catch (RuntimeException e) {
            j.put(key + "Error", e.getClass().getSimpleName());
        }
    }

    static void components(JSONObject data, String key, ComponentInfo[] list) throws JSONException {
        JSONArray entries = new JSONArray();
        if (list != null) for (ComponentInfo component : list) {
            if (component.exported && component.enabled) entries.put(component.name);
        }
        data.put(key, entries);
    }

    static void allComponents(JSONObject data, String key, ComponentInfo[] list) throws JSONException {
        JSONArray entries = new JSONArray();
        if (list != null) for (ComponentInfo c : list) {
            String tag = (c.exported ? "E" : "-") + (c.enabled ? "1" : "0");
            entries.put(tag + " " + c.name);
        }
        data.put(key, entries);
    }

    private static String readFirstLine(String path) {
        try (BufferedReader r = new BufferedReader(new FileReader(path))) {
            return r.readLine();
        } catch (Exception e) {
            return null;
        }
    }
}
