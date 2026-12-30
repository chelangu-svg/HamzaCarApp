package com.carjump;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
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

/** 手机上的三页：首页、设置、关于，加一个选应用的子页。 */
final class PhonePages {
    private static final String[] TABS = {"首页", "设置", "关于"};
    private static final int[] ICONS = {R.drawable.ic_home, R.drawable.ic_settings, R.drawable.ic_info};
    private static final int PICKER = 3;
    private static final String GITHUB = "https://github.com/";

    private final AppListActivity a;
    private final Ui ui;
    private final Updater updater;
    int tab;
    private boolean picking;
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
        picking = which == PICKER;
        if (!picking) tab = which;
        if (picking || wasPicking || nav == null) refresh();
        else pager.go(tab, true);
    }

    void pick() { open(PICKER); }

    /** 按当前设置重新生成内容。 */
    void refresh() {
        if (picking) {
            nav = null;
            View v = picker();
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

    private void home(LinearLayout page) {
        title(page, "HamzaCarApp", "在车机上打开手机里的任意应用");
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
                : a.prefs.autoJump() ? "在车机上点开，直接进入" : "已关闭直接跳转，车机上会显示应用列表",
                14, ui.muted, false), ui.size(-2, -2, 0, 4, 0, 0));
        top.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(top);
        box.addView(ui.button(label == null ? "选择应用" : "更换应用", false, this::pick), ui.size(-1, ui.dp(54), 0, 20, 0, 0));
        if (!allowed) box.addView(ui.button("打开跳转开关", true, this::switchHelp), ui.size(-1, ui.dp(54), 0, 10, 0, 0));

        TextView hint = ui.text("车机上可能显示成“宝宝巴士故事”，点它就行。", 13, ui.muted, false);
        page.addView(hint, ui.size(-1, -2, 6, 14, 6, 0));
    }

    void switchHelp() {
        new AlertDialog.Builder(a).setTitle("打开跳转开关")
                .setMessage("CarWith 默认不允许应用之间跳转。用数据线连接电脑，执行一次下面的命令，再重连 CarWith：\n\n"
                        + CarWith.ADB_ON + "\n\n需要先在开发者选项里打开“USB 调试”和“USB 调试（安全设置）”。")
                .setPositiveButton("复制命令", (d, w) -> copy())
                .setNegativeButton("关闭", null).show();
    }

    private void copy() {
        a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("adb", CarWith.ADB_ON));
        Toast.makeText(a, "已复制", Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- 选应用

    private LinearLayout picker() {
        LinearLayout root = ui.column();
        AppListActivity.insets(root);
        TextView back = ui.text("‹ 返回", 16, ui.primary, false);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(ui.dp(4), 0, ui.dp(24), 0);
        back.setOnClickListener(v -> back());
        root.addView(back, ui.size(-2, ui.dp(48), 18, 6, 0, 0));
        root.addView(ui.text("选择应用", 30, ui.text, true), ui.size(-2, -2, 22, 0, 0, 14));
        AppGrid apps = new AppGrid(ui, false, a.prefs.defaultPkg(), app -> {
            a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
            a.prefs.setDefaultPkg(app.pkg);
            back();
        });
        root.addView(apps.search, ui.size(-1, ui.dp(52), 18, 0, 18, 4));
        root.addView(apps.grid, new LinearLayout.LayoutParams(-1, 0, 1));
        a.load(apps);
        return root;
    }

    // ---------------------------------------------------------------- 设置

    private void settings(LinearLayout page) {
        title(page, "设置", null);
        String label = a.targetLabel();
        LinearLayout jump = ui.section(page, "跳转");
        ui.value(jump, "跳转应用", label == null ? "未选择" : label, null, this::pick);
        ui.toggle(jump, "点开后直接跳转", "关闭后，在车机上点开会先显示应用列表", a.prefs.autoJump(), on -> {
            a.prefs.setAutoJump(on);
            fill(0); // 首页的说明跟着变
        });
        if (label != null) {
            ui.value(jump, "清除跳转应用", "清除", null, () -> { a.prefs.setDefaultPkg(null); refresh(); });
        }

        LinearLayout compat = ui.section(page, "兼容");
        if (label != null) {
            ui.value(compat, "启动方式", a.prefs.mode(a.prefs.defaultPkg()).label, "跑回手机屏时换一个", this::modes);
        }
        ui.value(compat, "跳转开关", CarWith.jumpAllowed(a) ? "已开启" : "未开启", "CarWith 是否允许应用之间跳转", this::switchHelp);
        String v = CarWith.version(a);
        ui.value(compat, "CarWith 版本", v == null ? "没有找到" : v, null, null);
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
        LinearLayout update = ui.section(page, "更新");
        LinearLayout[] row = new LinearLayout[1];
        row[0] = ui.value(update, "检查更新", "检查", "", () -> updater.click());
        updater.bind((TextView[]) row[0].getTag());

        LinearLayout family = ui.section(page, "兄弟软件");
        link(family, "HamzaLink", "自己做的一套车机界面", "chelangu-svg/HamzaLink");
        link(family, "HamzaCarLink", "把小米 CarWith 投到亿连车机", "chelangu-svg/HamzaCarLink");

        LinearLayout thanks = ui.section(page, "开源致谢");
        link(thanks, "CarWithAppLauncher", "XanderYe · 思路参考", "XanderYe/CarWithAppLauncher");
        link(thanks, "CarWithAny", "liangalien · 跳转开关研究", "liangalien/carwithany");

        link(thanks, "Material Symbols", "Google · 图标，Apache-2.0", "google/material-design-icons");

        LinearLayout more = ui.section(page, "项目");
        link(more, "源代码", "GPL-3.0", BuildConfig.REPO);

        TextView note = ui.text("为了能出现在车机上，本应用使用了 CarWith 支持的包名 " + a.getPackageName()
                + "，与宝宝巴士、小米等公司没有关联。应用不含统计和上报，只有点“检查更新”时才会访问 GitHub。\n\n行车时请勿操作手机。",
                13, ui.muted, false);
        note.setLineSpacing(ui.dp(4), 1);
        page.addView(note, ui.size(-1, -2, 6, 18, 6, 0));
    }

    private void link(LinearLayout card, String title, String note, String repo) {
        ui.value(card, title, "查看", note, () -> {
            try {
                a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB + repo)));
            } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(a, "没有可以打开网页的应用", Toast.LENGTH_SHORT).show();
            }
        });
    }
}
