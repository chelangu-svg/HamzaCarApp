package com.carjump;

import android.provider.Settings;
import android.net.Uri;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** 手机上的三页：首页、设置、关于，加一个选应用的子页。 */
final class PhonePages {
    private static final String[] TABS = {"首页", "设置", "关于"};
    private static final int[] ICONS = {R.drawable.ic_home, R.drawable.ic_settings, R.drawable.ic_info};
    private static final int PICKER = 3, ROOT = 4;

    private final AppListActivity a;
    private final Ui ui;
    private final Updater updater;
    int tab;
    private boolean picking;
    /** 打开的子页，{@link #PICKER} 或 {@link #ROOT}。 */
    private int sub;
    private Pager pager;
    /** 选应用时为 null，返回后重建。 */
    private GlassNav nav;

    PhonePages(AppListActivity a, int tab) {
        this.a = a;
        this.ui = a.ui;
        this.tab = tab;
        updater = new Updater(a);
    }

    boolean back() {
        if (picking) open(tab);
        else if (tab != 0) open(0);
        else return false;
        return true;
    }

    void open(int which) {
        boolean wasPicking = picking;
        picking = which >= PICKER;
        if (picking) sub = which;
        else tab = which;
        if (picking || wasPicking || nav == null) refresh();
        else pager.go(tab, true);
    }

    void pick() { open(PICKER); }

    /** 按当前设置重新生成内容。 */
    void refresh() {
        if (picking) {
            nav = null;
            View v = sub == ROOT ? rootPicker() : picker();
            a.setContentView(v);
            appear(v, 0.25f);
            return;
        }
        boolean fresh = nav == null;
        if (fresh) frame();
        for (int i = 0; i < TABS.length; i++) fill(i);
        if (fresh) pager.go(tab, false);
        nav.view.invalidate();
    }

    private void fill(int i) {
        LinearLayout page = ui.column();
        page.setPadding(ui.dp(18), 0, ui.dp(18), 0);
        if (i == 0) home(page);
        else if (i == 1) settings(page);
        else about(page);
        ScrollView scroll = (ScrollView) pager.getChildAt(i);
        scroll.removeAllViews();
        scroll.addView(page);
    }

    /** 从右侧滑入并淡入。 */
    private void appear(View v, float from) {
        v.setAlpha(0);
        v.setTranslationX(a.getResources().getDisplayMetrics().widthPixels * from);
        v.animate().alpha(1).translationX(0).setDuration(280).setInterpolator(new DecelerateInterpolator(2)).start();
    }

    /** 不随内容重建的部分：可左右滑的三页和悬浮菜单。 */
    private void frame() {
        FrameLayout root = new FrameLayout(a);
        pager = new Pager(a, at -> {
            if (nav != null) nav.follow(at);
        }, i -> {
            // 页面被换掉时系统会取消手势，这时不能再翻页。
            if (!picking) open(i);
        });
        for (int i = 0; i < TABS.length; i++) {
            ScrollView scroll = new ScrollView(a);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setClipToPadding(false);
            scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> nav.view.invalidate());
            pager.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        }
        root.addView(pager, new FrameLayout.LayoutParams(-1, -1));
        nav = new GlassNav(ui, pager, ICONS, TABS, this::open);
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(ui.dp(GlassNav.WIDTH), ui.dp(GlassNav.HEIGHT),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        root.addView(nav.view, at);
        Pager pages = pager;
        View menu = nav.view;
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int bottom = in.getSystemWindowInsetBottom();
            root.setPadding(in.getSystemWindowInsetLeft(), 0, in.getSystemWindowInsetRight(), 0);
            // 最后一行能滚到菜单上方。
            for (int i = 0; i < pages.getChildCount(); i++) {
                pages.getChildAt(i).setPadding(0, in.getSystemWindowInsetTop(), 0, bottom + ui.dp(GlassNav.HEIGHT + 2 * GlassNav.MARGIN));
            }
            at.bottomMargin = bottom + ui.dp(GlassNav.MARGIN);
            menu.setLayoutParams(at);
            return in;
        });
        a.setContentView(root);
        root.requestApplyInsets();
    }

    private void title(LinearLayout page, String title, String sub) {
        page.addView(ui.text(title, 30, ui.text, true), ui.size(-2, -2, 4, 22, 0, 0));
        if (sub != null) page.addView(ui.text(sub, 14, ui.muted, false), ui.size(-2, -2, 4, 4, 0, 4));
    }

    // ---------------------------------------------------------------- 首页

    /** 应用图标，固定用圆角方形，不随桌面的图标形状变化。 */
    private View logo() {
        FrameLayout box = new FrameLayout(a);
        GradientDrawable bg = (GradientDrawable) a.getDrawable(R.drawable.ic_launcher_background).mutate();
        bg.setCornerRadius(ui.dp(12));
        box.setBackground(bg);
        ImageView mark = new ImageView(a);
        mark.setImageResource(R.drawable.ic_launcher_foreground);
        // 前景图四周是给桌面裁切留的空白，放大后只露出中间。
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ui.dp(66), ui.dp(66), Gravity.CENTER);
        lp.setMargins(-ui.dp(11), -ui.dp(11), -ui.dp(11), -ui.dp(11));
        box.addView(mark, lp);
        return box;
    }

    private void home(LinearLayout page) {
        LinearLayout brand = ui.row();
        brand.addView(logo(), ui.size(ui.dp(44), ui.dp(44), 0, 0, 12, 0));
        brand.addView(ui.text("HamzaCarApp", 30, ui.text, true));
        page.addView(brand, ui.size(-2, -2, 4, 22, 0, 0));
        page.addView(ui.text("在车机上打开手机里的任意应用", 14, ui.muted, false), ui.size(-2, -2, 4, 8, 0, 4));
        boolean allowed = CarWith.jumpAllowed(a);
        String label = a.targetLabel();

        LinearLayout state = ui.row();
        android.view.View dot = new android.view.View(a);
        dot.setBackground(ui.round(allowed ? ui.ok : ui.warn, 5));
        state.addView(dot, new LinearLayout.LayoutParams(ui.dp(9), ui.dp(9)));
        state.addView(ui.text(!allowed ? "还需要打开跳转开关" : label == null ? "选好应用就能用" : "已就绪，连上 CarWith 就能用",
                14, ui.muted, false), ui.size(-2, -2, 9, 0, 0, 0));
        page.addView(state, ui.size(-1, -2, 6, 12, 0, 0));

        LinearLayout card = ui.section(page, null);
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(16));
        card.addView(box);
        LinearLayout top = ui.row();
        if (label != null) {
            ImageView icon = new ImageView(a);
            icon.setImageDrawable(a.targetIcon());
            top.addView(icon, ui.size(ui.dp(64), ui.dp(64), 0, 0, 16, 0));
        }
        LinearLayout words = ui.column();
        words.addView(Ui.oneLine(ui.text(label == null ? "还没选应用" : label, 28, ui.text, true)));
        words.addView(ui.text(label == null ? "选一个，在车机上点开就会直接进入"
                : a.prefs.autoJump() ? "在车机上点开，直接进入" : "已关闭直接跳转，车机上会先显示按钮",
                14, ui.muted, false), ui.size(-2, -2, 0, 4, 0, 0));
        top.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(top);
        box.addView(ui.button(label == null ? "选择应用" : "更换应用", false, this::pick), ui.size(-1, ui.dp(54), 0, 20, 0, 0));
        if (!allowed) box.addView(ui.button("打开跳转开关", true, this::switchHelp), ui.size(-1, ui.dp(54), 0, 10, 0, 0));

        TextView hint = ui.text("车机上可能显示成“宝宝巴士故事”，点它就行。", 13, ui.muted, false);
        page.addView(hint, ui.size(-1, -2, 6, 14, 6, 0));
    }

    private void overlayHelp() {
        try {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName())));
        } catch (ActivityNotFoundException e) {
            appPermissions();
        }
    }

    /** 小米的权限页；别的手机打开系统的应用信息页。 */
    private void appPermissions() {
        try {
            a.startActivity(new Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", a.getPackageName()));
        } catch (ActivityNotFoundException | SecurityException e) {
            a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())));
        }
    }

    void switchHelp() {
        new AlertDialog.Builder(a).setTitle("打开跳转开关")
                .setMessage("CarWith 默认不允许应用之间跳转。用数据线连接电脑，执行一次下面的命令，再重连 CarWith：\n\n"
                        + CarWith.ADB_ON + "\n\n需要先在开发者选项里打开“USB 调试”和“USB 调试（安全设置）”。")
                .setPositiveButton("复制命令", (d, w) -> copy(CarWith.ADB_ON))
                .setNegativeButton("关闭", null).show();
    }

    private void copy(String text) {
        a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("HamzaCarApp", text));
        Toast.makeText(a, "已复制", Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- 选应用

    private LinearLayout subPage(String title) {
        LinearLayout root = ui.column();
        AppListActivity.insets(root);
        TextView back = ui.text("‹ 返回", 16, ui.primary, false);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(ui.dp(4), 0, ui.dp(24), 0);
        back.setOnClickListener(v -> back());
        root.addView(back, ui.size(-2, ui.dp(48), 18, 6, 0, 0));
        root.addView(ui.text(title, 30, ui.text, true), ui.size(-2, -2, 22, 0, 0, 14));
        return root;
    }

    private LinearLayout picker() {
        LinearLayout root = subPage("选择应用");
        AppGrid apps = new AppGrid(ui, Collections.singletonMap(a.prefs.defaultPkg(), null), app -> {
            a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
            a.prefs.setDefaultPkg(app.pkg);
            back();
        });
        root.addView(apps.search, ui.size(-1, ui.dp(52), 18, 0, 18, 4));
        root.addView(apps.grid, new LinearLayout.LayoutParams(-1, 0, 1));
        a.load(apps);
        return root;
    }

    /** 多选：直接加进 CarWith 名单的应用。 */
    private LinearLayout rootPicker() {
        LinearLayout root = subPage("加到车机主页");
        root.addView(ui.text("点应用选类型，选好后点保存。CarWith 会重启，请停车时操作。卸载本应用前，先在这里取消全部应用并保存。", 13, ui.muted, false),
                ui.size(-1, -2, 22, 0, 22, 14));
        Map<String, AppType> chosen = a.prefs.rootApps(a);
        Map<String, String> notes = new HashMap<>();
        chosen.forEach((pkg, type) -> notes.put(pkg, type.brief()));
        AppGrid[] apps = new AppGrid[1];
        apps[0] = new AppGrid(ui, notes, app -> chooseType(app, chosen.get(app.pkg), type -> {
            if (type == null) {
                chosen.remove(app.pkg);
                notes.remove(app.pkg);
            } else {
                chosen.put(app.pkg, type);
                notes.put(app.pkg, type.brief());
            }
            apps[0].notifyDataSetChanged();
        }));
        root.addView(apps[0].search, ui.size(-1, ui.dp(52), 18, 0, 18, 4));
        root.addView(apps[0].grid, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView[] save = new TextView[1];
        save[0] = ui.button("保存", false, () -> {
            a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
            save[0].setEnabled(false);
            save[0].setText("正在保存…");
            a.saveRootApps(chosen, error -> {
                boolean here = root.isAttachedToWindow();
                if (error == null) {
                    Toast.makeText(a, chosen.isEmpty() ? "已还原，重连 CarWith 后生效" : "已保存，重连 CarWith 后生效", Toast.LENGTH_LONG).show();
                    if (here) back();
                    else if (!picking) fill(1);
                    return;
                }
                save[0].setEnabled(true);
                save[0].setText("保存");
                new AlertDialog.Builder(a).setTitle("没有保存成功").setMessage(error).setPositiveButton("知道了", null).show();
            });
        });
        root.addView(save[0], ui.size(-1, ui.dp(54), 18, 8, 18, 14));
        a.load(apps[0]);
        return root;
    }

    /** 选类型，已加入的还可以移除（传回 null）。 */
    private void chooseType(AppGrid.App app, AppType now, Consumer<AppType> done) {
        boolean parked = AppType.parkedOnly(a, app.pkg);
        AppType[] all = parked ? new AppType[]{AppType.VIDEO} : AppType.values();
        String[] names = new String[all.length];
        for (int i = 0; i < all.length; i++) names[i] = all[i].label;
        AppType on = parked ? AppType.VIDEO : now == null ? AppType.guess(a, app.pkg) : now;
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(app.label + "是什么类型")
                .setSingleChoiceItems(names, Arrays.asList(all).indexOf(on), (d, i) -> {
                    done.accept(all[i]);
                    d.dismiss();
                })
                .setNegativeButton("取消", null);
        if (now != null) b.setNeutralButton("移除", (d, w) -> done.accept(null));
        b.show();
    }

    // ---------------------------------------------------------------- 设置

    private void settings(LinearLayout page) {
        title(page, "设置", null);
        String label = a.targetLabel();
        LinearLayout jump = ui.section(page, "跳转");
        ui.value(jump, "跳转应用", label == null ? "未选择" : label, null, this::pick);
        ui.toggle(jump, "点开后直接跳转", "关闭后，在车机上点开会先显示“打开”和“返回”两个按钮", a.prefs.autoJump(), on -> {
            a.prefs.setAutoJump(on);
            fill(0); // 首页的说明跟着变
        });
        if (label != null) {
            ui.value(jump, "清除跳转应用", "清除", null, () -> { a.prefs.setDefaultPkg(null); refresh(); });
        }

        LinearLayout back = ui.section(page, "车机上的返回按钮");
        ui.toggle(back, "悬浮返回按钮", "跳转后点它回车机主页，可以拖动", FloatButton.enabled(a, a.prefs), on -> {
            a.prefs.setFloatButton(on);
            if (on && !FloatButton.allowed(a)) overlayHelp();
        });
        if (CarWith.version(a) != null) {
            ui.value(back, "后台弹出界面", "去允许", "小米手机要允许这一项，返回按钮才有反应", this::appPermissions);
        }

        LinearLayout su = ui.section(page, "需要 Root");
        int added = a.prefs.rootApps(a).size();
        ui.value(su, "加到车机主页", added == 0 ? "选择应用" : added + " 个应用", "直接显示在 CarWith 里，点开不用跳转。手机没有 Root 就不用管", () -> open(ROOT));

        LinearLayout compat = ui.section(page, "兼容");
        if (label != null) {
            ui.value(compat, "启动方式", a.prefs.mode(a.prefs.defaultPkg()).label, "跑回手机屏时换一个", this::modes);
        }
        ui.value(compat, "跳转开关", CarWith.jumpAllowed(a) ? "已开启" : "未开启", "CarWith 是否允许应用之间跳转", this::switchHelp);
        String v = CarWith.version(a);
        ui.value(compat, "CarWith 版本", v == null ? "没有找到" : v, null, null);
        ui.value(compat, "跳转记录", "复制", "车机上不正常时，保持画面不动，在这里复制出来反馈", this::copyReport);
    }

    private void copyReport() {
        String log = JumpLog.report(a, a.prefs);
        if (a.prefs.rootApps(a).isEmpty()) copy(log);
        else a.rootDiag(said -> copy(log + "\n\n" + said));
    }

    private void modes() {
        String pkg = a.prefs.defaultPkg();
        Launcher.Mode[] all = Launcher.Mode.values();
        String[] names = new String[all.length];
        for (int i = 0; i < all.length; i++) names[i] = all[i].label;
        new AlertDialog.Builder(a).setTitle("启动方式")
                .setSingleChoiceItems(names, a.prefs.mode(pkg).ordinal(), (d, i) -> {
                    a.prefs.setMode(pkg, all[i]);
                    d.dismiss();
                    refresh();
                }).setNegativeButton("取消", null).show();
    }

    // ---------------------------------------------------------------- 关于

    private void about(LinearLayout page) {
        title(page, "关于", "HamzaCarApp " + BuildConfig.VERSION_NAME);
        LinearLayout update = ui.section(page, null);
        LinearLayout[] row = new LinearLayout[1];
        row[0] = ui.value(update, "检查更新", "检查", "", () -> updater.click());
        updater.bind((TextView[]) row[0].getTag());

        TextView note = ui.text("为了能出现在车机上，本应用使用了 CarWith 支持的包名 " + a.getPackageName()
                + "，与宝宝巴士、小米等公司没有关联。应用不含统计和上报，只有点“检查更新”时才会访问 GitHub。\n\n行车时请勿操作手机。",
                13, ui.muted, false);
        note.setLineSpacing(ui.dp(4), 1);
        page.addView(note, ui.size(-1, -2, 6, 18, 6, 0));
    }
}
