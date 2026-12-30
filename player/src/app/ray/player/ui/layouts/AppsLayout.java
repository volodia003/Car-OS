package app.ray.player.ui.layouts;

import app.ray.player.ui.components.PanelDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import app.ray.player.core.Theme;
import app.ray.player.core.ThemeTokens;
import app.ray.player.core.UiFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 4-column launcher app grid page. Lazily populated on first open.
 */
public class AppsLayout extends LinearLayout {
    public interface Callbacks {
        void onLaunchApp(String pkg);
    }

    private final Callbacks callbacks;
    private final TextView headerView;
    private final LinearLayout grid;
    private boolean loaded;

    public AppsLayout(Context context, Callbacks callbacks) {
        super(context);
        this.callbacks = callbacks;

        setOrientation(VERTICAL);
        setBackgroundColor(Theme.BG_ROOT);
        int padH = UiFactory.dp(context, ThemeTokens.PAD);
        int padV = UiFactory.dp(context, 16);
        setPadding(padH, padV, padH, padV);

        headerView = new TextView(context);
        headerView.setText("Приложения");
        headerView.setTextColor(Theme.TEXT_MAIN);
        headerView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        headerView.setTypeface(Typeface.DEFAULT_BOLD);
        headerView.setPadding(0, 0, 0, UiFactory.dp(context, ThemeTokens.GAP));
        LinearLayout header = new LinearLayout(context);
        header.addView(headerView, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        TextView hint = new TextView(context);
        hint.setText("Удерживайте значок, чтобы закрепить или открепить");
        hint.setTextColor(Theme.TEXT_DIM);
        hint.setTextSize(14);
        header.addView(hint);
        addView(header);

        ScrollView scroll = new ScrollView(context);
        grid = new LinearLayout(context);
        grid.setOrientation(VERTICAL);
        scroll.addView(grid);

        addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
    }

    public void populateIfNeeded() {
        if (loaded) return;
        loaded = true;
        populateGrid();
    }

    public void applyTheme() {
        setBackgroundColor(Theme.BG_ROOT);
        headerView.setTextColor(Theme.TEXT_MAIN);
    }

    private void populateGrid() {
        final Context ctx = getContext();
        grid.removeAllViews();
        final android.content.SharedPreferences pins = ctx.getSharedPreferences("pinned_apps", 0);
        final PackageManager pm = ctx.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = new ArrayList<ResolveInfo>(pm.queryIntentActivities(main, 0));
        Collections.sort(apps, new Comparator<ResolveInfo>() {
            @Override
            public int compare(ResolveInfo a, ResolveInfo b) {
                boolean first = pins.getBoolean(a.activityInfo.packageName, false);
                boolean second = pins.getBoolean(b.activityInfo.packageName, false);
                if (first != second) return first ? -1 : 1;
                return String.valueOf(a.loadLabel(pm))
                    .compareToIgnoreCase(String.valueOf(b.loadLabel(pm)));
            }
        });

        LinearLayout row = null;
        int col = 0;
        String self = ctx.getPackageName();
        int pad8 = UiFactory.dp(ctx, 8);
        int pad12 = UiFactory.dp(ctx, 12);
        int pad16 = UiFactory.dp(ctx, 16);
        int iconSize = UiFactory.dp(ctx, 50);
        int tileH = UiFactory.dp(ctx, 116);
        int m4 = UiFactory.dp(ctx, 4);

        for (final ResolveInfo info : apps) {
            final String pkg = info.activityInfo.packageName;
            if (pkg.equals(self)) continue;
            if (col == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(HORIZONTAL);
                grid.addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            }

            LinearLayout tile = new LinearLayout(ctx);
            tile.setOrientation(VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setBackground(UiFactory.roundRect(ctx, Theme.BG_CARD, 16, Theme.STROKE_SUBTLE));
            tile.setPadding(pad8, pad8, pad8, pad8);

            ImageView iv = new ImageView(ctx);
            Drawable d = info.loadIcon(pm);
            iv.setImageDrawable(d);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            tile.addView(iv, new LayoutParams(iconSize, iconSize));

            TextView label = new TextView(ctx);
            final boolean pinned = pins.getBoolean(pkg, false);
            label.setText((pinned ? "★ " : "") + info.loadLabel(pm));
            tile.setOnLongClickListener(v -> {
                pins.edit().putBoolean(pkg, !pinned).apply();
                populateGrid();
                grid.post(() -> ((ScrollView)grid.getParent()).scrollTo(0,0));
                PanelDialog.notifyUser(ctx, pinned ? "Приложение откреплено" : "Приложение закреплено");
                return true;
            });
            label.setTextColor(Theme.TEXT_MAIN);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            label.setMaxLines(2);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, pad8, 0, 0);
            tile.addView(label);

            tile.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (callbacks != null) callbacks.onLaunchApp(pkg);
                }
            });

            LayoutParams lp = new LayoutParams(0, tileH, 1f);
            lp.setMargins(m4, m4, m4, m4);
            row.addView(tile, lp);
            col = (col + 1) % 4;
        }

        while (row != null && col != 0 && col < 4) {
            View spacer = new View(ctx);
            LayoutParams lp = new LayoutParams(0, tileH, 1f);
            lp.setMargins(m4, m4, m4, m4);
            row.addView(spacer, lp);
            col++;
        }
    }
}
