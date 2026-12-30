package app.ray.player.ui.components;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import app.ray.player.core.Theme;
import app.ray.player.core.UiFactory;
import app.ray.player.data.UsbPlayer;
import java.util.Collections;
import java.util.List;

/** Only visible rows are inflated, including in large folders. */
public final class UsbLibrary extends ListView {
    private final UsbPlayer player;
    private final Rows rows = new Rows();
    private List<UsbPlayer.Track> tracks = Collections.emptyList();
    private List<UsbPlayer.FolderItem> folders;
    private Theme theme;

    public UsbLibrary(Context context, UsbPlayer player, Theme theme) {
        super(context);
        this.player = player;
        this.theme = theme;
        setDivider(null);
        setVerticalFadingEdgeEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setAdapter(rows);
    }

    public void refresh(Theme value) {
        theme = value;
        rows.notifyDataSetChanged();
    }

    public void showFolders(List<UsbPlayer.FolderItem> items) {
        folders = items;
        tracks = Collections.emptyList();
        resetRows();
    }

    public void showTracks(List<UsbPlayer.Track> items) {
        folders = null;
        tracks = items;
        resetRows();
    }

    private void resetRows() {
        rows.notifyDataSetChanged();
        setSelection(0);
    }

    public void locateCurrent() {
        String path = player.getCurrentPath();
        for (int i=0; i<tracks.size(); i++) {
            if (path.equals(tracks.get(i).path)) {
                setSelection(Math.max(0, i-1));
                return;
            }
        }
    }

    private int dp(int value) { return UiFactory.dp(getContext(), value); }

    private final class Row extends LinearLayout {
        final TextView number, title, subtitle, count;
        Row(Context context) {
            super(context);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(0,0,dp(12),0);
            setLayoutParams(new AbsListView.LayoutParams(-1, dp(64)));
            number = label(15, true);
            number.setGravity(Gravity.CENTER);
            addView(number, new LinearLayout.LayoutParams(dp(50), -2));
            LinearLayout text = new LinearLayout(context);
            text.setOrientation(VERTICAL);
            title = label(17,true);
            subtitle = label(14,false);
            text.addView(title);
            text.addView(subtitle);
            addView(text,new LinearLayout.LayoutParams(0,-2,1));
            count = label(15,false);
            count.setPadding(dp(6),0,0,0);
            addView(count);
        }

        TextView label(int size, boolean bold) {
            TextView t = new TextView(getContext());
            t.setTextSize(size);
            t.setTextColor(Theme.TEXT_DIM);
            if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setSingleLine();
            t.setEllipsize(TextUtils.TruncateAt.END);
            return t;
        }
    }

    private final class Rows extends BaseAdapter {
        public int getCount() { return folders == null ? tracks.size() : folders.size(); }
        public Object getItem(int i) { return folders == null ? tracks.get(i) : folders.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View old, ViewGroup parent) {
            Row row = old == null ? new Row(getContext()) : (Row)old;
            boolean selected = false;
            if (folders != null) {
                UsbPlayer.FolderItem f = folders.get(i);
                int split = f.name.lastIndexOf('/');
                row.number.setText("›");
                row.title.setText(f.name.substring(split+1));
                row.subtitle.setText(split < 0 ? "" : f.name.substring(0,split));
                row.subtitle.setVisibility(split < 0 ? GONE : VISIBLE);
                row.count.setText(String.valueOf(f.count));
            } else {
                UsbPlayer.Track t = tracks.get(i);
                selected = t.path.equals(player.getCurrentPath());
                row.number.setText(selected ? "♪" : String.valueOf(i+1));
                row.title.setText(t.title);
                row.subtitle.setText(t.artist.isEmpty() ? t.folder : t.artist);
                row.subtitle.setVisibility(row.subtitle.length() == 0 ? GONE : VISIBLE);
                row.count.setText("");
            }
            row.title.setTextColor(Theme.TEXT_MAIN);
            row.number.setTextColor(selected ? Theme.TEXT_MAIN : Theme.TEXT_DIM);
            row.setBackground(selected ? UiFactory.roundRect(getContext(),theme.accentSoftBg,12,theme.accent) : null);
            return row;
        }
    }
}
