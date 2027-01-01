package com.carjump;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** 可搜索的应用宫格。 */
final class AppGrid extends BaseAdapter {
    static final class App {
        final String pkg, label;
        final Drawable icon;
        App(String pkg, String label, Drawable icon) { this.pkg = pkg; this.label = label; this.icon = icon; }
    }

    final EditText search;
    final GridView grid;
    private final Ui ui;
    /** 选中的包名，值是图标下面的小字，可以为 null。 */
    private final Map<String, String> chosen;
    private final List<App> all = new ArrayList<>();
    private final List<App> shown = new ArrayList<>();

    AppGrid(Ui ui, Map<String, String> chosen, Consumer<App> onClick) {
        this.ui = ui;
        this.chosen = chosen;

        search = new EditText(ui.a);
        search.setHint("搜索应用");
        search.setHintTextColor(ui.muted);
        search.setTextColor(ui.text);
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setBackground(ui.pane(ui.surface, 26));
        search.setPadding(ui.dp(18), 0, ui.dp(18), 0);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { filter(); }
            @Override public void afterTextChanged(Editable s) { }
        });

        grid = new GridView(ui.a);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(ui.dp(80));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(ui.dp(4));
        grid.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(20));
        grid.setClipToPadding(false);
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setAdapter(this);
        grid.setOnItemClickListener((p, v, i, id) -> onClick.accept(shown.get(i)));
    }

    /** 读取全部应用，较慢，放在后台线程。 */
    static List<App> query(PackageManager pm, String self) {
        Map<String, App> found = new HashMap<>();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(self) || found.containsKey(pkg)) continue;
            found.put(pkg, new App(pkg, r.loadLabel(pm).toString(), r.loadIcon(pm)));
        }
        List<App> sorted = new ArrayList<>(found.values());
        Collator byName = Collator.getInstance(Locale.CHINA);
        sorted.sort((x, y) -> byName.compare(x.label, y.label));
        return sorted;
    }

    void setApps(List<App> apps) {
        all.clear();
        all.addAll(apps);
        filter();
    }

    private void filter() {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (App a : all) {
            if (q.isEmpty() || a.label.toLowerCase(Locale.ROOT).contains(q) || a.pkg.contains(q)) shown.add(a);
        }
        notifyDataSetChanged();
    }

    @Override public int getCount() { return shown.size(); }
    @Override public Object getItem(int i) { return shown.get(i); }
    @Override public long getItemId(int i) { return i; }

    @Override
    public View getView(int i, View old, ViewGroup parent) {
        LinearLayout cell = (LinearLayout) old;
        if (cell == null) {
            int icon = ui.dp(54);
            cell = ui.column();
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(ui.dp(4), ui.dp(12), ui.dp(4), ui.dp(10));
            cell.addView(new ImageView(ui.a), new LinearLayout.LayoutParams(icon, icon));
            TextView t = Ui.oneLine(ui.text("", 13, ui.text, false));
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, ui.dp(8), 0, 0);
            cell.addView(t, new LinearLayout.LayoutParams(-1, -2));
            TextView note = Ui.oneLine(ui.text("", 11, ui.muted, false));
            note.setGravity(Gravity.CENTER);
            cell.addView(note, new LinearLayout.LayoutParams(-1, -2));
        }
        App app = shown.get(i);
        boolean on = chosen.containsKey(app.pkg);
        ((ImageView) cell.getChildAt(0)).setImageDrawable(app.icon);
        TextView t = (TextView) cell.getChildAt(1);
        t.setText(app.label);
        t.setTextColor(on ? ui.primary : ui.text);
        String note = chosen.get(app.pkg);
        ((TextView) cell.getChildAt(2)).setText(note);
        cell.getChildAt(2).setVisibility(note == null ? View.GONE : View.VISIBLE);
        cell.setBackground(on ? ui.pane(ui.soft, 20) : null);
        return cell;
    }
}
