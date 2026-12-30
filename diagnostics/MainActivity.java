package app.ray.diagnostics;

import android.app.*;
import android.os.*;
import android.content.pm.*;
import android.bluetooth.*;
import android.util.DisplayMetrics;
import android.widget.*;
import java.net.*;
import java.io.*;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity {
 TextView status, summary, preview;
 Button send;
 ScrollView scroll;
 String report;
 boolean busy, visible;
 volatile boolean remote;
 final String[] modes = {"Покой", "Музыка", "Звонок"};
 final Button[] buttons = new Button[3];
 CheckBox sync;

 public void onCreate(Bundle b) {
  super.onCreate(b);
  LinearLayout layout = new LinearLayout(this);
  layout.setOrientation(LinearLayout.VERTICAL);
  layout.setPadding(14, 6, 14, 6);

  status = new TextView(this);
  status.setTextSize(17);
  layout.addView(status);

  LinearLayout row = new LinearLayout(this);
  layout.addView(row);
  for (int i = 0; i < 3; i++) {
   final int idx = i;
   Button button = buttons[i] = new Button(this);
   button.setText(modes[i]);
   row.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
   button.setOnClickListener(v -> capture(idx));
  }

  sync = new CheckBox(this);
  sync.setText("Разрешить Mac запросить замер на этом экране");
  layout.addView(sync);
  sync.setOnCheckedChangeListener((v, checked) -> remote = checked);

  summary = new TextView(this);
  summary.setTextSize(14);
  summary.setTextColor(0xff9fecbe);
  summary.setPadding(0, 4, 0, 4);
  layout.addView(summary);

  scroll = new ScrollView(this);
  preview = new TextView(this);
  preview.setTextSize(14);
  preview.setTextIsSelectable(true);
  scroll.addView(preview);
  layout.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

  send = new Button(this);
  send.setText("Отправить на Mac • " + Endpoint.HOST);
  send.setEnabled(false);
  layout.addView(send);
  setContentView(layout);

  status.setText("Ray 3.0 • Выбери текущее состояние для замера");
  summary.setText("Сбор: BT/NWD/GOC компоненты, meminfo, свойства системы, adb:5555, su, пути APK.");
  preview.setText("Состояние отмечается вручную. Передача отчёта по Wi-Fi без шифрования только по кнопке ниже.");
  send.setOnClickListener(v -> {
   if (busy || report == null) return;
   lock(true);
   status.setText("Отправляю…");
   new Thread(this::upload).start();
  });
 }

 void lock(boolean value) {
  busy = value;
  for (Button b : buttons) b.setEnabled(!value);
  send.setEnabled(!value && report != null);
 }

 void capture(int idx) {
  if (busy) return;
  lock(true);
  report = null;
  status.setText(modes[idx] + " • Идёт замер 3.0…");
  preview.setText("");
  new Thread(() -> {
   try {
    JSONObject j = new JSONObject()
     .put("version", 3)
     .put("modeLabel", modes[idx])
     .put("timeMs", System.currentTimeMillis());
    Snapshot.capture(this, j);
    JSONObject base = collect();
    for (Iterator<String> i = base.keys(); i.hasNext(); ) {
     String k = i.next();
     j.put(k, base.get(k));
    }
    String result = j.toString(2);
    JSONObject env = j.optJSONObject("environment");
    boolean adbOpen = env != null && env.optBoolean("adbTcp5555Open", false);
    int suCount = env != null && env.optJSONArray("suPaths") != null ? env.optJSONArray("suPaths").length() : 0;
    int pkgCount = j.optJSONObject("packages") != null ? j.optJSONObject("packages").length() : 0;
    int procCount = j.optJSONArray("processes") != null ? j.optJSONArray("processes").length() : 0;
    String sumText = "RAM своб: " + j.optLong("availableMiB") + "/" + j.optLong("ramMiB") + " МиБ"
     + " | Пакеты: " + pkgCount + " | Процессы: " + procCount
     + " | adb:5555=" + (adbOpen ? "OPEN" : "closed")
     + " | su=" + (suCount > 0 ? "found(" + suCount + ")" : "no")
     + " | Размер: " + (result.length() / 1024) + " КБ";
    runOnUiThread(() -> {
     report = result;
     summary.setText(sumText);
     preview.setText(result);
     scroll.scrollTo(0, 0);
     status.setText(modes[idx] + " • Проверь отчёт. Передача без шифрования.");
     lock(false);
    });
   } catch (Exception e) {
    runOnUiThread(() -> {
     status.setText("Ошибка сбора: " + e);
     lock(false);
    });
   }
  }).start();
 }

 final Handler handler = new Handler(Looper.getMainLooper());
 final Runnable poll = new Runnable() {
  public void run() {
   if (!visible) return;
   handler.postDelayed(this, 5000);
   if (!remote || busy || report != null) return;
   new Thread(() -> {
    HttpURLConnection c = null;
    try {
     c = (HttpURLConnection) new URL(Endpoint.URL + "/request").openConnection();
     c.setInstanceFollowRedirects(false);
     c.setUseCaches(false);
     c.setConnectTimeout(1500);
     c.setReadTimeout(1500);
     if (c.getResponseCode() == 200) {
      int index = c.getInputStream().read() - 48;
      runOnUiThread(() -> {
       if (visible && remote && !busy && report == null && index >= 0 && index < 3) capture(index);
      });
     }
    } catch (IOException ignored) {
    } finally {
     if (c != null) c.disconnect();
    }
   }).start();
  }
 };

 protected void onResume() {
  super.onResume();
  visible = true;
  handler.post(poll);
 }

 protected void onPause() {
  visible = false;
  handler.removeCallbacks(poll);
  sync.setChecked(false);
  super.onPause();
 }

 JSONObject collect() throws Exception {
  JSONObject j = new JSONObject();
  j.put("model", Build.MODEL).put("manufacturer", Build.MANUFACTURER).put("android", Build.VERSION.RELEASE)
   .put("sdk", Build.VERSION.SDK_INT).put("build", Build.DISPLAY).put("hardware", Build.HARDWARE)
   .put("board", Build.BOARD).put("abi", Build.VERSION.SDK_INT >= 21 ? Arrays.toString(Build.SUPPORTED_ABIS) : Build.CPU_ABI)
   .put("cpuCount", Runtime.getRuntime().availableProcessors()).put("kernel", System.getProperty("os.version"));
  try (BufferedReader r = new BufferedReader(new FileReader("/proc/cpuinfo"))) {
   String s;
   while ((s = r.readLine()) != null) {
    if (s.startsWith("Hardware") || s.startsWith("model name") || s.startsWith("Processor")) {
     j.put(s.split(":")[0].trim(), s.substring(s.indexOf(':') + 1).trim());
    }
   }
  } catch (Exception ignored) {}
  DisplayMetrics d = new DisplayMetrics();
  getWindowManager().getDefaultDisplay().getRealMetrics(d);
  j.put("screen", d.widthPixels + "x" + d.heightPixels).put("dpi", d.densityDpi);
  ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
  ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);
  StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
  j.put("ramMiB", m.totalMem >> 20).put("availableMiB", m.availMem >> 20)
   .put("storageMiB", fs.getTotalBytes() >> 20).put("freeMiB", fs.getAvailableBytes() >> 20);
  try {
   j.put("webviewUA", android.webkit.WebSettings.getDefaultUserAgent(this));
  } catch (Throwable e) {
   j.put("webviewUA", "unknown");
  }
  PackageManager pm = getPackageManager();
  try {
   BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
   j.put("androidBluetoothAdapter", a != null);
   if (a != null) {
    j.put("btEnabled", a.isEnabled());
    if (a.isEnabled()) for (int p : new int[]{BluetoothProfile.A2DP, BluetoothProfile.HEADSET, BluetoothProfile.GATT}) {
     try {
      j.put((p == 2 ? "A2DP" : p == 1 ? "HEADSET" : "GATT") + "ConnectionState", a.getProfileConnectionState(p));
     } catch (Exception ignored) {}
    }
   }
  } catch (Exception e) {
   j.put("btStatus", "unavailable");
  }
  JSONArray services = new JSONArray();
  for (String key : new String[]{"audio", "bluetooth", "wifi", "media_session", "media_router", "usb", "display", "activity", "accessibility", "sensor", "location"}) {
   try {
    if (getSystemService(key) != null) services.put(key);
   } catch (Exception ignored) {}
  }
  j.put("availableServices", services);

  TreeMap<String, String> packages = new TreeMap<>();
  JSONObject packageDetails = new JSONObject();
  for (PackageInfo p : pm.getInstalledPackages(0)) {
   ApplicationInfo a = p.applicationInfo;
   boolean isSystem = (a.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
   boolean isUpdated = (a.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
   packages.put(p.packageName, p.versionName + (isSystem ? " system" : " user") + (a.enabled ? "" : " disabled"));
   JSONObject meta = new JSONObject()
    .put("v", p.versionName)
    .put("sys", isSystem)
    .put("upd", isUpdated)
    .put("en", a.enabled)
    .put("uid", a.uid)
    .put("tgt", a.targetSdkVersion);
   if (a.sourceDir != null) {
    File f = new File(a.sourceDir);
    meta.put("apk", a.sourceDir).put("bytes", f.length()).put("read", f.canRead());
   }
   packageDetails.put(p.packageName, meta);
  }
  j.put("packages", new JSONObject(packages));
  j.put("packageDetails", packageDetails);
  return j;
 }

 void upload() {
  HttpURLConnection c = null;
  try {
   byte[] data = report.getBytes("UTF-8");
   c = (HttpURLConnection) new URL(Endpoint.URL).openConnection();
   c.setInstanceFollowRedirects(false);
   c.setConnectTimeout(6000);
   c.setReadTimeout(10000);
   c.setRequestMethod("POST");
   c.setDoOutput(true);
   c.setFixedLengthStreamingMode(data.length);
   c.setRequestProperty("Content-Type", "application/json");
   try (OutputStream out = c.getOutputStream()) {
    out.write(data);
   }
   int code = c.getResponseCode();
   if (code != 201) throw new IOException("HTTP " + code);
   runOnUiThread(() -> {
    status.setText("Отчёт 3.0 получен на Mac");
    report = null;
    lock(false);
   });
  } catch (Exception e) {
   runOnUiThread(() -> {
    status.setText("Ошибка отправки: " + e);
    lock(false);
   });
  } finally {
   if (c != null) c.disconnect();
  }
 }
}
