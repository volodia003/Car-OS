package app.ray.player;

import app.ray.player.ui.layouts.BluetoothLayout;

import app.ray.player.ui.components.IconButton;
import app.ray.player.ui.components.SidePanel;
import app.ray.player.ui.layouts.AppsLayout;
import app.ray.player.ui.layouts.PhoneLayout;
import app.ray.player.ui.layouts.EqLayout;
import app.ray.player.ui.layouts.RadioLayout;
import app.ray.player.ui.layouts.SettingsLayout;
import app.ray.player.ui.layouts.UsbMusicLayout;
import app.ray.player.ui.layouts.WheelLayout;
import app.ray.player.ui.components.VolumeBar;
import app.ray.player.ui.components.VolumeLimitPanel;

import app.ray.player.bridge.GocBridge;
import app.ray.player.bridge.KernelBridge;
import app.ray.player.bridge.RadioBridge;
import app.ray.player.bridge.SwcBridge;
import app.ray.player.core.Motion;
import app.ray.player.core.Theme;
import app.ray.player.core.UiFactory;
import app.ray.player.data.AudioController;
import app.ray.player.data.DspController;
import app.ray.player.data.MediaStore;
import app.ray.player.data.PrefsStore;
import app.ray.player.data.UsbPlayer;

import app.ray.player.ui.components.PanelDialog;
import app.ray.player.core.Style;
import android.app.Activity;
import android.content.BroadcastReceiver;
import app.ray.player.ui.components.MenuIcon;
import android.content.Context;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import app.ray.player.ui.components.StartupIntro;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Android entry point, shell navigation and hardware lifecycle. */
public final class MainLayout extends Activity implements RayCoreService.UiListener {
    private static final MenuIcon.Kind[] NAV_ICONS = {MenuIcon.Kind.MUSIC, MenuIcon.Kind.APPS, MenuIcon.Kind.SETTINGS, MenuIcon.Kind.SOUND};
    private static final String[] NAV_LABELS = {"Плеер", "Приложения", "Настройки", "Эквалайзер"};
    private static final int[] NAV_TABS = {0, 2, 5, 3};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("EEE, d MMM", new Locale("ru"));

    private Theme theme;
    private RayCoreService core;
    private boolean bound, resumed, ready;
    private boolean showIntro;
    private StartupIntro intro;

    private void dismissIntro() {
        if (intro != null) {
            intro.dismiss();
            intro = null;
        }
    }
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (isFinishing() || isDestroyed()) return;
            core = ((RayCoreService.LocalBinder) binder).getService();
            buildShell();
            ready = true;
            core.setUiListener(MainLayout.this);
            if (resumed) resumeShell();
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            ready = false;
            core = null;
            if (!isFinishing() && !isDestroyed()) recreate();
        }
    };

    private GocBridge goc;
    private KernelBridge kernel;
    private SwcBridge swc;
    private RadioBridge radio;
    private MediaStore mediaStore;
    private boolean nightMode;
    private LinearLayout shell, rail;
    private FrameLayout root;
    private TextView shortcut;
    private int railVersion=-1;
    private static final int PICK_BACKGROUND=703;
    private View nightOverlay;
    private TextView nightBtn;
    private RadioLayout radioLayout;
    private AppsLayout appsLayout;
    private SettingsLayout settingsLayout;
    private PrefsStore prefsStore;
    private AudioController audioCtrl;
    private DspController dspCtrl;
    private EqLayout eqLayout;
    private WheelLayout wheelLayout;

    // Left rail + drawer
    private TextView clockView;
    private View railBtDot;
    private final UiFactory.SourceSelectListener sourceSelectListener = new UiFactory.SourceSelectListener() {
        @Override
        public void onSourceSelected(int targetTab) {
            selectTab(targetTab);
        }
    };

    private NavigationController navigation;
    private MediaSourceController sources;
    private CallController calls;
    private IconButton menuBtn, muteBtn;
    private VolumeBar volumeBar;
    private VolumeLimitPanel volLimitPanel;
    private SidePanel sidePanel;
    private View drawerBackdrop;
    private LinearLayout drawer;
    private final TextView[] navItems = new TextView[NAV_TABS.length];
    private int eqReturn = 5, phoneReturn = 5;
    private final View[] layouts = new View[8];
    private FrameLayout contentHost;
    private PhoneLayout phoneLayout;
    private UsbPlayer usbPlayer;
    private UsbMusicLayout usbLayout;
    private int activeTab;
    private boolean drawerOpen;
    private VolumeController volumeUi;

    private TextView drawerBtStatusView;

    // SWC + themes
    private String lastSwcKey = "";

    private boolean volRxRegistered;
    private BluetoothLayout bluetoothLayout;
    private int animTick;

    private final BroadcastReceiver volumeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            String a = intent.getAction();
            if (RayCoreService.ACTION_MUTE_CHANGE.equals(a)) {
                audioCtrl.setMutedState(audioCtrl.readMuteFromIntent(intent));
                volumeUi.updateMuteUi();
            } else if (RayCoreService.ACTION_WAKE_UP.equals(a)) {

                if (audioCtrl.syncMuteFromDb()) volumeUi.updateMuteUi();
            }
            volumeUi.updateVolumeUi();
        }
    };

    private final ContentObserver mcuVolObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            if (audioCtrl.syncMuteFromDb()) volumeUi.updateMuteUi();
            volumeUi.updateVolumeUi();
        }
    };

    private final Runnable refreshWheelVolume = () -> volumeUi.updateVolumeUi();

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (animTick % 12 == 0) updateClock();
            animTick++;
            bluetoothLayout.tick(animTick);
            if (animTick % 25 == 0) volumeUi.updateVolumeUi();
            handler.postDelayed(this, 80);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Style.init(this);
        showIntro = savedInstanceState == null && Style.INTRO.on() &&
            (!Style.BOOT.on() || getIntent().getBooleanExtra("cold_boot",false));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        theme = Theme.load(this);
        prefsStore = new PrefsStore(this);
        Intent service = new Intent(this, RayCoreService.class);
        startService(service);
        bound = bindService(service, connection, Context.BIND_AUTO_CREATE);
        if (!bound) {
            TextView error = new TextView(this);
            error.setText("Служба плеера недоступна. Откройте приложение повторно.");
            setContentView(error);
        }
    }

    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(Style.BOOT.on() && Style.INTRO.on() && intent.getBooleanExtra("cold_boot",false)){
            if(!ready)showIntro=true;
            else if(core.callState==0 && (intro==null || intro.getParent()==null)){
                intro=new StartupIntro(this);
                root.addView(intro,new FrameLayout.LayoutParams(-1,-1));
            }
        }
    }

    private void buildShell() {
        goc = core.goc();
        goc.setPhoneListener(new GocBridge.PhoneListener() {
            @Override
            public void onSoundChannelChanged(final int channel) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        calls.setChannel(channel);
                    }
                });
            }

            @Override
            public void onDeviceRecord(final String name, final String address, final boolean paired, final int pairIndex) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { if (phoneLayout != null) phoneLayout.onDeviceRecord(name, address, paired, pairIndex); }
                });
            }

            @Override
            public void onDiscoveryFinished() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { if (phoneLayout != null) phoneLayout.onDiscoveryFinished(); }
                });
            }

            @Override
            public void onContact(final String name, final String number) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { if (phoneLayout != null) phoneLayout.onContact(name, number); }
                });
            }

            @Override
            public void onContactsSyncFinished() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { if (phoneLayout != null) phoneLayout.onContactsSyncFinished(); }
                });
            }
        });
        kernel = core.kernel();
        swc = core.swc();
        radio = core.radio();
        mediaStore = new MediaStore(this);
        audioCtrl = new AudioController(this, kernel, goc, prefsStore);
        dspCtrl = new DspController(this, kernel, prefsStore);
        nightMode = Style.night;

        root = new FrameLayout(this);
        root.setBackgroundColor(Theme.BG_ROOT);

        shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(shell, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));

        rail=buildLeftRail();
        shell.addView(rail, new LinearLayout.LayoutParams(dp(84), LinearLayout.LayoutParams.MATCH_PARENT));

        FrameLayout content = new FrameLayout(this);
        volumeUi = new VolumeController(audioCtrl, muteBtn, volumeBar);
        bluetoothLayout = new BluetoothLayout(this, theme, goc, core.clock(), mediaStore, sourceSelectListener,
                new BluetoothLayout.Callbacks() {
                    @Override public void openPhone() { openPhoneLayout(); }
                    @Override public void openNavigation() { launchApp("ru.yandex.yandexnavi"); }
                    @Override public void onConnection(boolean connected) {
                        if (phoneLayout != null) phoneLayout.setConnected(connected);
                        railBtDot.setBackground(roundRect(connected ? 0xFF0FA846 : 0xFFFF8F00, 4, 0));
                    }
                    @Override public void onAccent(int color) { volumeBar.setAccent(color); }
                    @Override public void onThemeChanged() { applyTheme(); }
                    @Override public void onKaraokeChanged() {
                        if (sources != null && sources.current() == 0 && !calls.active()) goc.unmuteBtMusic();
                    }
                });
        layouts[0] = bluetoothLayout;
        radioLayout = new RadioLayout(this, radio, theme, sourceSelectListener);
        radio.setListener(new RadioBridge.Listener() {
            @Override
            public void onRadioState(boolean active, int bandIdx, int freq, String rds) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { if (radioLayout != null) radioLayout.updateUi(); }
                });
            }
        });
        layouts[1] = radioLayout;
        appsLayout = new AppsLayout(this, new AppsLayout.Callbacks() {
            @Override
            public void onLaunchApp(String pkg) { launchApp(pkg); }
        });
        layouts[2] = appsLayout;
        eqLayout = new EqLayout(this, kernel, theme, DspController.PRESET_NAMES, new EqLayout.Callbacks() {
            @Override public void onBackToSettings() { selectTab(eqReturn); }
            @Override public void onToggleEnabled() { dspCtrl.toggleEnabled(); }
            @Override public int[] presetValues(int index) { return dspCtrl.getPresetValues(index); }
            @Override public void onPresetSelected(int presetIdx) {
                int[] vals = dspCtrl.getPresetValues(presetIdx);
                for (int i = 0; i < 10; i++) {
                    float norm = (vals[i] - 3) / 3f;
                    if (eqLayout != null && eqLayout.getSliders()[i] != null) {
                        eqLayout.getSliders()[i].setValue(norm);
                        eqLayout.updateDbLabel(i, norm);
                    }
                }
                dspCtrl.applyPreset(presetIdx);
            }
            @Override public void onOpenStockDsp() { launchApp("com.android.car.setting"); }
            @Override public int readHwBand(int band) { return dspCtrl.readBand(band); }
            @Override public boolean isEqEnabled() { return dspCtrl.isEnabled(); }
        });
        layouts[3] = eqLayout;
        wheelLayout = new WheelLayout(this, swc, theme, new WheelLayout.Callbacks() {
            @Override public void onBackToSettings() { selectTab(5); }
            @Override public void onAssignRequested() { showAssignDialog(); }
            @Override public void onOpenCarSettings() { launchApp("com.android.car.setting"); }
        });
        layouts[4] = wheelLayout;
        settingsLayout = new SettingsLayout(this, mediaStore, theme, new SettingsLayout.Callbacks() {
            @Override public android.graphics.Bitmap previewCover(){return bluetoothLayout.previewCover();}
            @Override public void pickPhoto(){
                try{
                    startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                        .addCategory(Intent.CATEGORY_OPENABLE),PICK_BACKGROUND);
                }catch(android.content.ActivityNotFoundException e){
                    PanelDialog.notifyUser(MainLayout.this,"Установи файловый менеджер для выбора фото");
                }
            }
            @Override public void previewIntro(){
                if(calls.active())return;
                dismissIntro();
                intro=new StartupIntro(MainLayout.this);
                root.addView(intro,new FrameLayout.LayoutParams(-1,-1));
            }
            @Override public void onOpenEq() { eqReturn = 5; selectTab(3); }
            @Override public void onOpenWheel() { selectTab(4); }
            @Override public void onOpenPhone() { openPhoneLayout(); }
            @Override public void onOpenVolumeLimit() { setVolLimitOpen(true); }
            @Override public void onThemeOrLayoutChanged(boolean themeChanged) {
                reloadStyle();
            }
            @Override public void onOpenHomeChooser() { openHomeChooser(); }
            @Override public void onOpenStockLauncher() {
                try {
                    Intent i = new Intent();
                    i.setClassName("com.android.launcher", "com.android.launcher2.Launcher");
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Throwable t) {
                    openHomeChooser();
                }
            }
            @Override public void onOpenWifiSettings() { startSafe(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
            @Override public void onOpenAndroidSettings() { startSafe(new Intent(Settings.ACTION_SETTINGS)); }
        });
        layouts[5] = settingsLayout;
        phoneLayout = new PhoneLayout(this, goc, theme, new Runnable() {
            @Override
            public void run() { selectTab(phoneReturn); }
        });
        layouts[6] = phoneLayout;
        usbPlayer = core.usb();
        usbPlayer.setListener(new UsbPlayer.Listener() {
            @Override
            public void onScanFinished(final java.util.List<UsbPlayer.Track> tracks, final String rootPath) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { if (usbLayout != null) usbLayout.onScanFinished(tracks, rootPath); }
                });
            }

            @Override
            public void onTrackChanged(final UsbPlayer.Track track, final int index) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { if (usbLayout != null) usbLayout.onTrackChanged(track, index); }
                });
            }

            @Override
            public void onStateChanged(final boolean playing) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { if (usbLayout != null) usbLayout.onStateChanged(playing); }
                });
            }

            @Override
            public void onError(final String message) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { if (usbLayout != null) usbLayout.onError(message); }
                });
            }
        });
        usbLayout = new UsbMusicLayout(this, usbPlayer, theme, new Runnable() {
            @Override
            public void run() {
                if (bluetoothLayout.isPlaying()) goc.pause();
            }
        }, sourceSelectListener);
        layouts[7] = usbLayout;
        usbPlayer.publishState();
        contentHost = new FrameLayout(this);
        content.addView(contentHost, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // Single unified SidePanel shell shared by Navigation Drawer & Volume Limiter (zero overlap!)
        drawerBackdrop = new View(this);
        drawerBackdrop.setBackgroundColor(0x8C000000);
        drawerBackdrop.setVisibility(View.GONE);
        drawerBackdrop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { closeSidePanel(); }
        });
        content.addView(drawerBackdrop, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));

        drawer = buildDrawer();
        sidePanel = new SidePanel(this, drawerBackdrop, 272);
        content.addView(sidePanel, new FrameLayout.LayoutParams(
            sidePanel.getPanelWidthPx(), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.LEFT
        ));

        shell.addView(content, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        calls = new CallController(this, goc, theme);
        FrameLayout.LayoutParams callLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.TOP
        );
        callLp.setMargins(dp(84), 0, 0, 0);
        root.addView(calls.view(), callLp);

        // Non-blocking translucent dimming layer for manual Night Mode
        nightOverlay = new View(this);
        nightOverlay.setBackgroundColor(0x62000000);
        nightOverlay.setClickable(false);
        nightOverlay.setFocusable(false);
        nightOverlay.setVisibility(nightMode ? View.VISIBLE : View.GONE);
        root.addView(nightOverlay, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));

        if (showIntro && core.callState == 0) {
            intro = new StartupIntro(this);
            root.addView(intro, new FrameLayout.LayoutParams(-1, -1));
        }
        showIntro = false;

        // Create VolumeLimitPanel hosted inside the exact same SidePanel (zero overlap!)
        volLimitPanel = new VolumeLimitPanel(this, audioCtrl, theme, new VolumeLimitPanel.Listener() {
            @Override
            public void onLimitChanged(int newLimit) {
                settingsLayout.setSoundSummary(dspCtrl.isEnabled(), newLimit);
                volumeUi.updateVolumeUi();
            }

            @Override
            public void onDismiss() {
                closeSidePanel();
            }
        });

        setContentView(root);
        sources = new MediaSourceController(prefsStore, radio, goc, kernel, usbPlayer, usbLayout);
        navigation = new NavigationController(contentHost, layouts, sources);
        int startTab = prefsStore.getLastSourceTab();
        sources.setInCall(core.callState != 0);
        selectTab(MediaSourceController.isSource(startTab) ? startTab : 0);
        applyNightMode();
        applyTheme();
        updateClock();
        volumeUi.updateVolumeUi();
    }

    private LinearLayout buildLeftRail() {
        rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setBackgroundColor(Theme.BG_DOCK);
        rail.setPadding(dp(Theme.GAP), dp(Theme.PAD), dp(Theme.GAP), dp(Theme.PAD));
        rail.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout clockRow = new LinearLayout(this);
        clockRow.setOrientation(LinearLayout.HORIZONTAL);
        clockRow.setGravity(Gravity.CENTER);
        clockRow.setPadding(0, 0, 0, dp(Theme.GAP));

        clockView = new TextView(this);
        clockView.setTextColor(Theme.TEXT_MAIN);
        clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        clockView.setTypeface(Typeface.DEFAULT_BOLD);
        clockView.setGravity(Gravity.CENTER);
        clockRow.addView(clockView);

        railBtDot = new View(this);
        railBtDot.setBackground(roundRect(0xFFFF8F00, 4, 0));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(7), dp(7));
        dotLp.leftMargin = dp(5);
        clockRow.addView(railBtDot, dotLp);

        rail.addView(clockRow);

        menuBtn = new IconButton(this, IconButton.ICON_MENU, Theme.BG_BTN, Theme.TEXT_MAIN, dp(Theme.R_BTN));
        menuBtn.setBorderColor(Theme.STROKE_SUBTLE);
        menuBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { setDrawerOpen(!drawerOpen); }
        });
        rail.addView(menuBtn, marginTopBottom(LinearLayout.LayoutParams.MATCH_PARENT, dp(56), 0, dp(Theme.GAP)));

        // Touch-only vertical volume slider (physical +/- buttons handle step adjustments)
        volumeBar = new VolumeBar(this);
        volumeBar.setOnVolumeChangeListener(new VolumeBar.OnVolumeChangeListener() {
            @Override
            public void onVolumeChanged(int volume) {
                volumeUi.setRealVolume(volume);
            }
        });
        rail.addView(volumeBar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) {{
            bottomMargin = dp(Theme.GAP);
        }});

        volumeBar.setOnTripleTapListener(new VolumeBar.OnTripleTapListener() {
            @Override
            public void onTripleTap() {
                setVolLimitOpen(sidePanel == null || sidePanel.getActiveMode() != SidePanel.MODE_VOLUME_LIMIT);
            }
        });
        muteBtn = new IconButton(this, IconButton.ICON_VOL_ON, Theme.BG_BTN, Theme.TEXT_MAIN, dp(Theme.R_BTN));
        muteBtn.setBorderColor(Theme.STROKE_SUBTLE);
        muteBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { volumeUi.toggleMute(); }
        });
        rail.addView(muteBtn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));

        shortcut=makeControlButton("",Theme.BG_BTN,Theme.TEXT_MAIN,13);
        shortcut.setOnClickListener(v->{
            if(calls.active())return;
            closeSidePanel();
            switch(Style.QUICK.value){
                case 1: selectTab(sources.current());break;
                case 2: eqReturn=sources.current();selectTab(3);break;
                case 3: openPhoneLayout();break;
                case 4: launchApp("ru.yandex.yandexnavi");break;
                case 5:
                    if(sources.current()==0){selectTab(0);bluetoothLayout.toggleLyrics();}
                    else PanelDialog.notifyUser(this,"Караоке доступно в Bluetooth");
                    break;
            }
        });
        rail.addView(shortcut,marginTopBottom(-1,dp(48),dp(8),0));
        return rail;
    }

    private LinearLayout buildDrawer() {
        LinearLayout d = new LinearLayout(this);
        d.setOrientation(LinearLayout.VERTICAL);
        d.setBackgroundColor(0x00000000);
        d.setPadding(dp(16), dp(16), dp(16), dp(12));

        for (int i = 0; i < NAV_LABELS.length; i++) {
            final int targetTab = NAV_TABS[i];
            TextView item = new TextView(this);
            item.setText(NAV_LABELS[i]);
            item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            item.setTypeface(Typeface.DEFAULT_BOLD);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(16), 0, dp(16), 0);
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                        if (targetTab == 5 && settingsLayout != null) settingsLayout.showSub(SettingsLayout.SUB_NONE);
                    if (targetTab == 3) eqReturn = sources.current();
                    selectTab(targetTab == 0 ? sources.current() : targetTab);
                    setDrawerOpen(false);
                }
            });
            navItems[i] = item;
            d.addView(item, marginTopBottom(LinearLayout.LayoutParams.MATCH_PARENT, dp(48), dp(4), dp(4)));
        }

        d.addView(new View(this), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        View dSep = new View(this);
        dSep.setBackgroundColor(0x1EFFFFFF);
        d.addView(dSep, marginTopBottom(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)), dp(8), dp(12)));

        // Night Mode toggle right inside the slide-out drawer!
        nightBtn = makeControlButton(nightMode ? "Ночной режим · вкл" : "Ночной режим · выкл", Theme.BG_BTN, Theme.TEXT_MAIN, 13);
        nightBtn.setBackground(roundRect(nightMode ? theme.accent : Theme.BG_BTN, Theme.R_CHIP, nightMode ? theme.accent : Theme.STROKE_SUBTLE));
        nightBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Style.MODE.value=0;
                Style.NIGHT.set(nightMode?0:1);
                reloadStyle();
            }
        });
        d.addView(nightBtn, marginTopBottom(LinearLayout.LayoutParams.MATCH_PARENT, dp(48), 0, dp(8)));

        TextView close = makeControlButton("Закрыть", Theme.BG_BTN, Theme.TEXT_DIM, 13);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { setDrawerOpen(false); }
        });
        d.addView(close, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));
        return d;
    }

    private void applyNightMode() {
        nightMode=Style.night;
        if (nightOverlay != null) {
            // Pure dimming overlay — zero Allwinner T3 PWM backlight flicker!
            int dim=Style.NIGHT_SHADE.value;
            nightOverlay.setBackgroundColor((dim==5?120:dim*255/10)<<24);
            nightOverlay.setVisibility(nightMode ? View.VISIBLE : View.GONE);
        }
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        int brightness=nightMode?Style.NIGHT_LEVEL.value:Style.DAY_LEVEL.value;
        lp.screenBrightness=brightness==0?-1f:brightness/10f;
        getWindow().setAttributes(lp);
        if (nightBtn != null) {
            nightBtn.setPadding(dp(16), 0, dp(16), 0);
            nightBtn.setGravity(Gravity.CENTER_VERTICAL);
            nightBtn.setText(nightMode ? "Ночной режим · вкл" : "Ночной режим · выкл");
            nightBtn.setBackground(roundRect(nightMode ? theme.accent : Theme.BG_BTN, Theme.R_CHIP, nightMode ? theme.accent : Theme.STROKE_SUBTLE));
            nightBtn.setTextColor(nightMode ? theme.accentText : Theme.TEXT_MAIN);
            MenuIcon.attach(nightBtn, MenuIcon.Kind.NIGHT);
        }
    }

    private void closeSidePanel() {
        drawerOpen = false;
        if (sidePanel != null) sidePanel.close();
        updateMenuButtonUi();
    }

    private void setDrawerOpen(final boolean open) {
        if (sidePanel == null) return;
        if (open) {
            drawerOpen = true;
            sidePanel.show(SidePanel.MODE_NAV, drawer);
        } else {
            drawerOpen = false;
            if (sidePanel.getActiveMode() == SidePanel.MODE_NAV) {
                sidePanel.close();
            }
        }
        updateMenuButtonUi();
    }

    private void selectTab(int idx) {
        if (idx < 0 || idx >= layouts.length || layouts[idx] == null) return;
        if (calls.active()) return;
        boolean changed = (activeTab != idx);
        if (changed && activeTab == 6) phoneLayout.stopScan();
        if (idx == 3) eqLayout.setReturnLabel(eqReturn == 5 ? "Звук" : "Плеер");
        if (idx == 5) {
            settingsLayout.setSoundSummary(dspCtrl.isEnabled(), audioCtrl.getMaxVolume());
            settingsLayout.applyTheme(theme);
        }
        activeTab = idx;
        navigation.show(idx, changed, bluetoothLayout.isPlaying());
        if (idx == 2 && appsLayout != null) {
            appsLayout.populateIfNeeded();
        }
        updateDrawerItemsUi();
    }

    private void bounce(View v) {
        Motion.bounce(v);
    }

    private void openPhoneLayout() {
        phoneReturn = activeTab == 5 ? 5 : sources.current();
        phoneLayout.setReturnLabel(phoneReturn == 5 ? "Настройки" : "Плеер");
        selectTab(6);
        if (phoneLayout != null) phoneLayout.onOpen();
    }

    private void reloadStyle(){
        theme.reload(this);
        bluetoothLayout.useCoverAccent(theme);
        applyTheme();
    }

    private void arrangeRail(){
        if(railVersion==Style.version)return;
        railVersion=Style.version;
        boolean right=Style.RIGHT.on();
        int width=dp(Style.width());
        if(shell.indexOfChild(rail)!=(right?1:0)){
            shell.removeView(rail);
            shell.addView(rail,right?1:0);
        }
        rail.getLayoutParams().width=width;
        rail.requestLayout();
        clockView.setTypeface(Style.type());
        clockView.setTextSize(Style.WIDTH.value==0?13:15);
        muteBtn.setVisibility(Style.MUTE.on()?View.VISIBLE:View.GONE);
        shortcut.setVisibility(Style.QUICK.on()?View.VISIBLE:View.GONE);
        shortcut.setText(new String[]{"","Плеер","EQ","Тел.","Нави","Текст"}[Style.QUICK.value]);
        shortcut.setContentDescription(Style.QUICK.display());
        FrameLayout.LayoutParams panel=(FrameLayout.LayoutParams)sidePanel.getLayoutParams();
        panel.gravity=right?Gravity.RIGHT:Gravity.LEFT;
        sidePanel.requestLayout();
        FrameLayout.LayoutParams call=(FrameLayout.LayoutParams)calls.view().getLayoutParams();
        call.setMargins(right?0:width,0,right?width:0,0);
        calls.view().requestLayout();
        for(TextView item:navItems)drawer.removeView(item);
        for(int i=0;i<navItems.length;i++){
            int index=Style.menu(i);
            TextView item=navItems[index];
            item.setVisibility((index==1&&!Style.APPS.on())||(index==3&&!Style.EQ.on())?View.GONE:View.VISIBLE);
            drawer.addView(item,i,marginTopBottom(-1,dp(48),dp(4),dp(4)));
        }
    }

    private void applyTheme() {
        arrangeRail();
        updateMenuButtonUi();
        updateDrawerItemsUi();
        volumeUi.updateMuteUi();
        volumeBar.setAccent(theme.accent);
        bluetoothLayout.applyTheme(theme);
        if (phoneLayout != null) phoneLayout.applyTheme();
        if (usbLayout != null) usbLayout.applyTheme(theme);
        calls.applyTheme(theme);
        if (wheelLayout != null) wheelLayout.applyTheme();
        if (eqLayout != null) eqLayout.applyTheme();
        if (appsLayout != null) appsLayout.applyTheme();
        if (settingsLayout != null) settingsLayout.applyTheme(theme);
        if (eqLayout != null) eqLayout.updateToggleUi();
        if (radioLayout != null) radioLayout.applyTheme(theme);
        if (volLimitPanel != null) volLimitPanel.applyTheme(theme);
        applyNightMode();
    }

    private void updateMenuButtonUi() {
        menuBtn.setBgColor(drawerOpen ? theme.accentSoftBg : Theme.BG_BTN);
        menuBtn.setBorderColor(drawerOpen ? theme.accent : Theme.STROKE_SUBTLE);
        menuBtn.setFgColor(Theme.TEXT_MAIN);
    }

    private void updateDrawerItemsUi() {
        for (int i = 0; i < navItems.length; i++) {
            if (i == 0) navItems[i].setText("Плеер · " + (sources.current() == 1 ? "FM" : sources.current() == 7 ? "USB" : "BT"));
            boolean sel = (i == 0 && MediaSourceController.isSource(activeTab)) || (NAV_TABS[i] == activeTab)
                || (NAV_TABS[i] == 5 && (activeTab == 6 || activeTab == 4));
            navItems[i].setBackground(roundRect(sel ? theme.accent : 0x00000000, Theme.R_CHIP, 0));
            navItems[i].setTextColor(sel ? theme.accentText : Theme.TEXT_MAIN);
            MenuIcon.attach(navItems[i], NAV_ICONS[i]);
        }
    }

    private void showAssignDialog() {
        if (lastSwcKey.length() == 0) {
            new PanelDialog(this, theme)
                .setTitle("Сначала нажми кнопку руля")
                .setMessage("Нажми любую физическую кнопку на руле — здесь появится её код, после чего можно выбрать новую команду.")
                .setPositiveButton("ОК", null)
                .show();
            return;
        }
        final String key = lastSwcKey;
        new PanelDialog(this, theme)
            .setTitle("Команда для " + key)
            .setItems(SwcBridge.ACTION_LABELS, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    swc.setMapping(key, which);
                    if (wheelLayout != null) wheelLayout.updateMapping(key);
                }
            })
            .show();
    }

    private void openHomeChooser() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startSafe(Intent.createChooser(i, "Выбери главный экран"));
    }

    private void startSafe(Intent i) {
        try { startActivity(i); } catch (Throwable ignored) {}
    }

    private TextView makeChip(String text, int bg, int fg) {
        return UiFactory.makeChip(this, text, bg, fg);
    }

    private TextView makeControlButton(String text, int bg, int fg, int sp) {
        return UiFactory.makeControlButton(this, text, bg, fg, sp);
    }

    private LinearLayout.LayoutParams marginLp(int w, int h, int left, int right) {
        return UiFactory.marginLp(w, h, left, right);
    }

    private LinearLayout.LayoutParams marginTopBottom(int w, int h, int top, int bottom) {
        return UiFactory.marginTopBottom(w, h, top, bottom);
    }

    private GradientDrawable roundRect(int color, int radiusDp, int strokeColor) {
        return UiFactory.roundRect(this, color, radiusDp, strokeColor);
    }

    private void updateClock() {
        if(Style.MODE.on() && Style.checkNight())reloadStyle();
        Date now = new Date();
        String hm = clockFmt.format(now);
        clockView.setText(hm);
        bluetoothLayout.updateClock(hm, dateFmt.format(now));
    }

    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK_BACKGROUND || result!=RESULT_OK || data==null || data.getData()==null)return;
        android.net.Uri uri=data.getData();
        new Thread(()->{
            try{
                android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
                options.inJustDecodeBounds=true;
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                    android.graphics.BitmapFactory.decodeStream(in,null,options);
                }
                options.inSampleSize=1;
                while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>1280)options.inSampleSize*=2;
                options.inJustDecodeBounds=false;
                android.graphics.Bitmap image;
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                    image=android.graphics.BitmapFactory.decodeStream(in,null,options);
                }
                if(image==null)throw new java.io.IOException();
                java.io.File file=java.io.File.createTempFile("wallpaper-", ".jpg", getFilesDir());
                try(java.io.FileOutputStream out=new java.io.FileOutputStream(file)){
                    if(!image.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,out))throw new java.io.IOException();
                }finally{image.recycle();}
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    Style.setPicture(file.getAbsolutePath());
                    if(ready)reloadStyle();
                });
            }catch(Exception e){
                runOnUiThread(()->PanelDialog.notifyUser(this,"Не удалось открыть фото"));
            }
        },"ray-photo").start();
    }

    private void launchApp(String pkg) {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            }
        } catch (Throwable ignored) {}
    }

    private int dp(int value) {
        return UiFactory.dp(this, value);
    }

    private void setVolLimitOpen(final boolean open) {
        if (volLimitPanel == null || sidePanel == null) return;
        if (open) {
            drawerOpen = false;
            volLimitPanel.refresh();
            sidePanel.show(SidePanel.MODE_VOLUME_LIMIT, volLimitPanel);
            updateMenuButtonUi();
        } else {
            closeSidePanel();
        }
    }

    @Override
    public void onBackPressed() {
        if (!ready) { super.onBackPressed(); return; }
        if (calls.active()) return;
        if (intro!=null && intro.getParent()!=null){dismissIntro();return;}
        if (sidePanel != null && sidePanel.isOpen()) {
            closeSidePanel();
        } else if (drawerOpen) {
            setDrawerOpen(false);
        } else if (activeTab == 0 && bluetoothLayout.closeKaraoke()) {
            return;
        } else if (activeTab == 1 && radioLayout.cancelSave()) {
            return;
        } else if (activeTab == 7 && usbLayout.backToFolders()) {
            return;
        } else if (activeTab == 5 && settingsLayout != null && settingsLayout.hasOpenSub()) {
            settingsLayout.showSub(SettingsLayout.SUB_NONE);
        } else if (activeTab == 3) {
            eqLayout.navigateBack();
        } else if (activeTab == 4) {
            wheelLayout.navigateBack();
        } else if (activeTab == 6) {
            phoneLayout.navigateBack();
        } else if (activeTab != sources.current()) {
            selectTab(sources.current());
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (ready && !calls.active() && activeTab == 4 && keyCode != KeyEvent.KEYCODE_BACK && keyCode != KeyEvent.KEYCODE_HOME) {
            lastSwcKey = "KEY:" + keyCode;
            if (wheelLayout != null) wheelLayout.showKey(lastSwcKey, "Android KeyEvent (" + KeyEvent.keyCodeToString(keyCode) + ")");
            int mapped = swc.getMapping(lastSwcKey);
            if (mapped != SwcBridge.ACT_NONE) {
                onActionTriggered(mapped);
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (ready) resumeShell();
    }

    private void resumeShell() {
        core.refreshHardware();
        if (sources.current() == 0 && !calls.active()) goc.unmuteBtMusic();
        if (!volRxRegistered) {
            IntentFilter vf = new IntentFilter();
            vf.addAction("com.nwd.action.ACTION_VOLUME_STATE_CHANGE");
            vf.addAction("android.media.VOLUME_CHANGED_ACTION");
            vf.addAction(RayCoreService.ACTION_MUTE_CHANGE);
            vf.addAction(RayCoreService.ACTION_WAKE_UP);
            registerReceiver(volumeReceiver, vf);
            getContentResolver().registerContentObserver(
                Settings.System.getUriFor("mcu_system_volume"), false, mcuVolObserver
            );
            getContentResolver().registerContentObserver(
                Settings.System.getUriFor("mcu_mute_state"), false, mcuVolObserver
            );
            volRxRegistered = true;
        }
        if (audioCtrl.syncMuteFromDb()) volumeUi.updateMuteUi();
        volumeUi.updateVolumeUi();

        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        resumed = false;
        dismissIntro();
        handler.removeCallbacks(ticker);
        if (volRxRegistered) {
            try { unregisterReceiver(volumeReceiver); } catch (IllegalArgumentException ignored) {}
            try { getContentResolver().unregisterContentObserver(mcuVolObserver); } catch (Throwable ignored) {}
            volRxRegistered = false;
        }
        if (usbPlayer != null && usbPlayer.getCurrentPath().length() > 0) {
            prefsStore.setLastUsbState(usbPlayer.getCurrentPath(), usbPlayer.getPositionMs());
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        ready = false;
        handler.removeCallbacksAndMessages(null);
        if (bluetoothLayout != null) bluetoothLayout.release();
        if (usbLayout != null) usbLayout.release();
        if (calls != null) calls.update(0, "", 0);
        if (core != null) core.detach(this);
        if (bound) unbindService(connection);
        super.onDestroy();
    }

    @Override
    public void onKeyObserved(final String keyId, final String detail) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                // Only update on MCU key (K:14/K:15) — ignore OS:2/OS:3 to prevent +2 jump & snap-back!
                if ("OS:2".equals(keyId) || "OS:3".equals(keyId) || SwcBridge.isIgnoredKey(keyId)) {
                    return;
                }
                if ("K:2".equals(keyId) || "OS:1".equals(keyId)) {
                    // Instant UI flip on physical Mute press (before SQLite write!)
                    if ("K:2".equals(keyId)) {
                        if (app.ray.player.bridge.MacBridge.active()) {
                            volumeUi.toggleMute();
                            return;
                        }
                        audioCtrl.setMutedState(!audioCtrl.isMuted());
                        volumeUi.updateMuteUi();
                        volumeUi.updateVolumeUi();
                    }
                    return;
                }
                if ("K:14".equals(keyId) || "K:15".equals(keyId)) {
                    if (app.ray.player.bridge.MacBridge.active()) {
                        // The emulator has no MCU to apply the original key.
                        volumeUi.adjustVolume("K:14".equals(keyId) ? 1 : -1);
                    } else {
                        // K2001 already applies the step. The settings observer may run
                        // before or after this broadcast, so never add a speculative step.
                        audioCtrl.hardwareKey();
                        handler.removeCallbacks(refreshWheelVolume);
                        handler.postDelayed(refreshWheelVolume, 120);
                    }
                    return;
                }
                lastSwcKey = keyId;
                if (wheelLayout != null) wheelLayout.showKey(keyId, detail);
            }
        });
    }

    @Override
    public void onActionTriggered(final int actionId) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                switch (actionId) {
                    case SwcBridge.ACT_PLAY_PAUSE:
                        if (calls.active() || sources.transport(0)) break;
                        bluetoothLayout.transport(0);
                        break;
                    case SwcBridge.ACT_NEXT:
                        if (calls.active() || sources.transport(1)) break;
                        bluetoothLayout.transport(1);
                        break;
                    case SwcBridge.ACT_PREV:
                        if (calls.active() || sources.transport(-1)) break;
                        bluetoothLayout.transport(-1);
                        break;
                    case SwcBridge.ACT_MUTE:
                        Motion.bouncePop(muteBtn, 0.84f, Motion.MUTE_PULSE_MS);
                        volumeUi.toggleMute();
                        break;
                    case SwcBridge.ACT_VOL_UP: volumeUi.adjustVolume(1); break;
                    case SwcBridge.ACT_VOL_DOWN: volumeUi.adjustVolume(-1); break;
                    case SwcBridge.ACT_OPEN_PLAYER: selectTab(0); setDrawerOpen(false); break;
                    case SwcBridge.ACT_OPEN_RADIO: selectTab(1); setDrawerOpen(false); break;
                    case SwcBridge.ACT_OPEN_NAVI: launchApp("ru.yandex.yandexnavi"); break;
                    case SwcBridge.ACT_ANSWER: goc.answerCall(); break;
                    case SwcBridge.ACT_HANGUP: goc.hangUp(); break;
                }
            }
        });
    }

    @Override public void onMuteChanged(boolean muted) {
        audioCtrl.setMutedState(muted);
        volumeUi.updateMuteUi();
        volumeUi.updateVolumeUi();
    }
    @Override public void onServiceState(boolean connected) { bluetoothLayout.onServiceState(connected); }
    @Override public void onA2dpState(boolean connected) { bluetoothLayout.onA2dpState(connected); }
    @Override public void onDeviceName(String name) {}
    @Override public void onMusicInfo(String title, String artist) { bluetoothLayout.onMusicInfo(title, artist); }
    @Override public void onPlaybackState(boolean playing) { bluetoothLayout.onPlaybackState(playing); }

    @Override
    public void onCallState(final int state, final String number) {
        runOnUiThread(() -> {
            if (state != 0) {
                dismissIntro();
                PanelDialog.dismissForCall();
                if (sidePanel.isOpen()) closeSidePanel();
            }
            sources.setInCall(state != 0);
            menuBtn.setEnabled(state == 0);
            calls.update(state, number, core.onlineSince);
        });
    }
}
