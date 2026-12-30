package app.ray.player.ui.layouts;

import app.ray.player.ui.components.PanelDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import app.ray.player.core.Theme;
import app.ray.player.core.Style;
import app.ray.player.core.UiFactory;
import app.ray.player.data.UsbPlayer;
import app.ray.player.ui.components.*;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class UsbMusicLayout extends LinearLayout {
    private static final int SHUFFLE=1, PREV=2, PLAY=3, NEXT=4, REPEAT=5;
    private final UsbPlayer player;
    private final Runnable beforePlay;
    private final MediaCardShell shell;
    private final TransportBar controls;
    private final UsbLibrary library;
    private final LinearLayout browser, empty;
    private final TextView all, folders, sort, refresh, title, artist, time, heading, hint, retry;
    private final UsbArtwork artwork, emptyArt;
    private final SeekBar seek;
    private Theme theme;
    private List<UsbPlayer.FolderItem> directories = Collections.emptyList();
    private List<UsbPlayer.Track> visible = Collections.emptyList();
    private String folder = "";
    private boolean browsingFolders, seeking, scanning;
    private int folderPosition;
    private final Runnable tick = new Runnable() {
        public void run() {
            if (!isShown()) return;
            updateProgress();
            if (player.isPlaying()) postDelayed(this, 500);
        }
    };

    public UsbMusicLayout(Context context, UsbPlayer player, Theme theme, Runnable beforePlay,
                          UiFactory.SourceSelectListener select) {
        super(context);
        this.player = player;
        this.theme = theme;
        this.beforePlay = beforePlay;
        setOrientation(VERTICAL);
        setBackgroundColor(Theme.BG_ROOT);
        int pad = dp(Theme.PAD);
        setPadding(pad,pad,pad,pad);
        shell = new MediaCardShell(context, theme, 7, select);
        FrameLayout content = new FrameLayout(context);
        browser = column();
        browser.setPadding(dp(12),dp(8),dp(12),dp(8));
        LinearLayout tools = new LinearLayout(context);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        all = button("Треки", () -> browse(false, ""));
        folders = button("Папки", () -> browse(true, ""));
        sort = button("", () -> { player.cycleSortMode(); showRows(); });
        refresh = button("↻", this::scan);
        refresh.setTextSize(25);
        refresh.setContentDescription("Обновить медиатеку");
        tools.addView(all, slot(114));
        tools.addView(folders, slot(116));
        tools.addView(sort, slot(138));
        tools.addView(refresh, slot(50));
        browser.addView(tools, new LayoutParams(-1, dp(52)));

        LinearLayout body = new LinearLayout(context);
        LinearLayout now = column();
        now.setGravity(Gravity.CENTER);
        now.setPadding(dp(10),dp(10),dp(10),dp(4));
        now.setBackground(UiFactory.roundRect(context, Theme.BG_BTN, 15, Theme.STROKE_SUBTLE));
        now.setContentDescription("Показать текущий трек в списке");
        artwork = new UsbArtwork(context);
        now.addView(artwork, new LayoutParams(-1,0,1));
        title = label("Выбери трек",20,true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(0,dp(8),0,0);
        now.addView(title);
        artist = label("",15,false);
        artist.setSingleLine();
        artist.setEllipsize(TextUtils.TruncateAt.END);
        now.addView(artist);
        time = label("",14,false);
        time.setPadding(0,dp(5),0,0);
        now.addView(time);
        seek = new SeekBar(context);
        seek.setMax(1000);
        seek.setContentDescription("Перемотка");
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) { seeking = true; }
            public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (user) showTime((int)(player.getDurationMs()*(long)value/1000L), player.getDurationMs());
            }
            public void onStopTrackingTouch(SeekBar bar) {
                seeking = false;
                int duration = player.getDurationMs();
                if (duration > 0) player.seekTo((int)(bar.getProgress()*(long)duration/1000));
            }
        });
        now.addView(seek,new LayoutParams(-1,dp(48)));
        body.addView(now,new LayoutParams(0,-1,0.38f));
        library = new UsbLibrary(context,player,theme);
        now.setOnClickListener(v -> {
            if (player.getCurrentPath().isEmpty()) return;
            browse(false, "");
            library.locateCurrent();
        });
        library.setOnItemClickListener((parent,row,index,id) -> {
            if (browsingFolders) {
                folderPosition = library.getFirstVisiblePosition();
                browse(false, directories.get(index).name);
            } else {
                beforePlay.run();
                if (visible.get(index).path.equals(player.getCurrentPath())) player.togglePlayPause();
                else player.playFromList(visible,index);
            }
        });
        LayoutParams right = new LayoutParams(0,-1,0.62f);
        right.leftMargin = dp(12);
        body.addView(library,right);
        LayoutParams lower = new LayoutParams(-1,0,1);
        lower.topMargin = dp(6);
        browser.addView(body,lower);
        content.addView(browser);

        empty = column();
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(24),dp(36),dp(24),dp(12));
        emptyArt = new UsbArtwork(context);
        empty.addView(emptyArt,new LayoutParams(-1,dp(128)));
        heading = label("Музыка с USB",26,true);
        heading.setPadding(0,dp(20),0,0);
        empty.addView(heading);
        hint = label("",17,false);
        hint.setPadding(0,dp(6),0,dp(18));
        empty.addView(hint);
        retry = button("Повторить поиск",this::scan);
        empty.addView(retry,new LayoutParams(dp(210),dp(52)));
        content.addView(empty);
        shell.setContent(content);
        addView(shell,new LayoutParams(-1,0,1));

        controls = new TransportBar(context,theme,new TransportBar.Slot[]{
            new TransportBar.Slot(SHUFFLE,IconButton.ICON_SHUFFLE,.72f,false),
            new TransportBar.Slot(PREV,IconButton.ICON_PREV,1,false),
            new TransportBar.Slot(PLAY,IconButton.ICON_PLAY,1.1f,true),
            new TransportBar.Slot(NEXT,IconButton.ICON_NEXT,1,false),
            new TransportBar.Slot(REPEAT,IconButton.ICON_REPEAT,.72f,false)
        });
        controls.setListener((id,button) -> {
            if (id == SHUFFLE) player.toggleShuffle();
            else if (id == REPEAT) player.cycleRepeatMode();
            else {
                beforePlay.run();
                if (player.getCurrentPath().isEmpty() && !visible.isEmpty())
                    player.playFromList(visible, id == PREV ? visible.size()-1 : 0);
                else if (id == PREV) player.prev();
                else if (id == NEXT) player.next();
                else player.togglePlayPause();
            }
            updateModes();
        });
        addView(controls,new LayoutParams(-1,-2));
        applyTheme(theme);
        showAvailability();
        updateProgress();
    }

    private int dp(int value) { return UiFactory.dp(getContext(),value); }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(VERTICAL);
        return column;
    }

    private LayoutParams slot(int width) {
        LayoutParams lp = new LayoutParams(dp(width),dp(48));
        lp.rightMargin = dp(6);
        return lp;
    }

    private TextView label(String value,int size,boolean bold) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setGravity(Gravity.CENTER);
        view.setTextSize(size);
        view.setTextColor(bold ? Theme.TEXT_MAIN : Theme.TEXT_DIM);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private TextView button(String value,Runnable action) {
        TextView view = label(value,15,true);
        view.setSingleLine();
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setOnClickListener(v -> action.run());
        style(view,false);
        return view;
    }

    private void style(TextView v,boolean selected) {
        v.setBackground(UiFactory.roundRect(getContext(),selected ? theme.accent : Theme.BG_BTN,12,0));
        v.setTextColor(selected ? theme.accentText : Theme.TEXT_MAIN);
        v.setSelected(selected);
    }

    private void updateModes() {
        controls.setSlotActive(SHUFFLE, player.isShuffle());
        controls.setSlotActive(REPEAT,player.getRepeatMode()!=UsbPlayer.RepeatMode.OFF);
        controls.setSlotIcon(REPEAT,player.getRepeatMode()==UsbPlayer.RepeatMode.ONE ?
            IconButton.ICON_REPEAT_ONE : IconButton.ICON_REPEAT);
        controls.getButton(REPEAT).setContentDescription(player.getRepeatMode().label);
    }

    public void applyTheme(Theme value) {
        theme = value;
        title.setTextSize(20+3*(Style.TITLE.value-1));
        artist.setTextSize(15+2*(Style.ARTIST.value-1));
        title.setTypeface(Style.type(),android.graphics.Typeface.BOLD);
        time.setTypeface(Style.type());
        title.setSingleLine(Style.MARQUEE.on());
        if(!Style.MARQUEE.on())title.setMaxLines(2);
        title.setEllipsize(Style.MARQUEE.on()?TextUtils.TruncateAt.MARQUEE:TextUtils.TruncateAt.END);
        title.setMarqueeRepeatLimit(-1);
        title.setSelected(Style.MARQUEE.on());
        shell.refreshTheme();
        artwork.tint(value.accent);
        emptyArt.tint(value.accent);
        style(retry,true);
        UiFactory.tintSeekBar(seek,value.accent);
        controls.applyTheme(value);
        updateModes();
        updateTabs();
        library.refresh(value);
    }

    public void onOpen() {
        applyTheme(theme);
        if (player.getTracks().isEmpty()) scan();
        removeCallbacks(tick);
        post(tick);
    }

    public void release() { removeCallbacks(tick); }

    public void scan() {
        if (scanning) return;
        scanning = true;
        showAvailability();
        player.scanAsync();
    }

    private void showAvailability() {
        boolean hasMusic = !player.getTracks().isEmpty();
        empty.setVisibility(hasMusic ? GONE : VISIBLE);
        browser.setVisibility(hasMusic ? VISIBLE : GONE);
        controls.setVisibility(hasMusic ? VISIBLE : GONE);
        refresh.setEnabled(!scanning);
        refresh.setText(scanning ? "…" : "↻");
        retry.setVisibility(scanning ? INVISIBLE : VISIBLE);
        heading.setText(scanning ? "Ищем музыку…" : "Музыка не найдена");
        String help = UsbPlayer.isEmulator() ? "Подключи накопитель или добавь файлы в папку Music"
            : "Подключи флешку с музыкой и повтори поиск";
        hint.setText(scanning ? "Проверяем папки на USB" : help);
    }

    public void onScanFinished(List<UsbPlayer.Track> tracks,String rootPath) {
        scanning = false;
        directories = player.getFolders();
        if (!folder.isEmpty() && player.getFilteredTracks(folder).isEmpty()) folder = "";
        if (player.getCurrentPath().isEmpty()) {
            title.setText("Выбери трек");
            artist.setText("USB");
        }
        showAvailability();
        showRows();
        updateProgress();
    }

    private void browse(boolean showFolders,String name) {
        boolean back = showFolders && !folder.isEmpty();
        browsingFolders = showFolders;
        folder = name;
        showRows();
        if (back) library.setSelection(folderPosition);
    }

    public boolean backToFolders() {
        if (folder.isEmpty()) return false;
        browse(true,"");
        return true;
    }

    private void updateTabs() {
        style(all,!browsingFolders && folder.isEmpty());
        style(folders,browsingFolders || !folder.isEmpty());
        all.setText("Треки  " + player.getTracks().size());
        folders.setText(folder.isEmpty() ? "Папки  " + directories.size() : "‹  " + folder.substring(folder.lastIndexOf('/')+1));
        folders.setContentDescription(folder.isEmpty() ? "Папки" : "К списку папок. Открыта " + folder);
        sort.setVisibility(browsingFolders ? GONE : VISIBLE);
        sort.setText("↕  " + player.getSortMode().label);
    }

    private void showRows() {
        updateTabs();
        visible = browsingFolders ? Collections.emptyList() : player.getFilteredTracks(folder);
        if (browsingFolders) library.showFolders(directories);
        else library.showTracks(visible);
    }

    public void onTrackChanged(UsbPlayer.Track track,int index) {
        title.setText(track.title);
        String detail = track.artist.isEmpty() ? track.folder : track.artist;
        artist.setText(detail.isEmpty() ? "USB" : detail);
        library.refresh(theme);
        updateProgress();
    }

    public void onStateChanged(boolean playing) {
        controls.setSlotIcon(PLAY,playing ? IconButton.ICON_PAUSE : IconButton.ICON_PLAY);
        controls.getButton(PLAY).setContentDescription(playing ? "Пауза" : "Воспроизвести");
        removeCallbacks(tick);
        updateProgress();
        if (playing) post(tick);
    }

    public void onError(String message) {
        onStateChanged(false);
        PanelDialog.notifyUser(getContext(), message);
    }

    private void updateProgress() {
        if (seeking) return;
        int duration = player.getDurationMs();
        int position = player.getPositionMs();
        seek.setEnabled(duration > 0);
        seek.setProgress(duration > 0 ? (int)(position*1000L/duration) : 0);
        showTime(position,duration);
    }

    private void showTime(int position,int duration) {
        time.setText(format(position)+(Style.LEFT.on()?"   /   −"+format(duration-position):"   /   "+format(duration)));
    }

    private static String format(int ms) {
        int seconds = Math.max(0,ms/1000);
        return String.format(Locale.US,"%d:%02d",seconds/60,seconds%60);
    }
}
