package com.carjump;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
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
    private static final int PICKER = 3;
    private static final String GITHUB = "https://github.com/";

    private final AppListActivity a;
    private final Ui ui;
    private final Updater updater;
    int tab;
    private boolean picking;

    PhonePages(AppListActivity a, int tab) {
        this.a = a;
        this.ui = a.ui;
        this.tab = tab;
        updater = new Updater(a);
    }

    boolean back() {
        if (picking) picking = false;
        else if (tab != 0) tab = 0;
        else return false;
        refresh();
        return true;
    }

    void open(int which) {
        picking = which == PICKER;
        if (!picking) tab = which;
        refresh();
    }

    void pick() { open(PICKER); }

    void refresh() {
        if (picking) {
            a.setContentView(picker());
            return;
        }
        FrameLayout root = new FrameLayout(a);
        AppListActivity.insets(root);
        LinearLayout page = ui.column();
        page.setPadding(ui.dp(18), 0, ui.dp(18), ui.dp(110));
        if (tab == 0) home(page);
        else if (tab == 1) settings(page);
        else about(page);
        ScrollView scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(page);
        root.addView(scroll);

        LinearLayout nav = ui.row();
        nav.setBackground(ui.round(ui.surface, 32));
        nav.setElevation(ui.dp(10));
        nav.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        for (int i = 0; i < TABS.length; i++) {
            int to = i;
            boolean on = i == tab;
            TextView t = ui.text(TABS[i], 15, on ? ui.primary : ui.muted, on);
            t.setGravity(Gravity.CENTER);
            t.setSelected(on);
            t.setPadding(ui.dp(28), 0, ui.dp(28), 0);
            t.setBackground(ui.ripple(on ? ui.soft : Color.TRANSPARENT, 26));
            t.setOnClickListener(v -> open(to));
            nav.addView(t, new LinearLayout.LayoutParams(-2, ui.dp(48)));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = ui.dp(16);
        root.addView(nav, lp);
        a.setContentView(root);
        root.requestApplyInsets();
    }

    private void title(LinearLayout page, String title, String sub) {
        page.addView(ui.text(title, 30, ui.text, true), ui.size(-2, -2, 4, 22, 0, 0));
        page.addView(ui.text(sub, 14, ui.muted, false), ui.size(-2, -2, 4, 4, 0, 4));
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

        LinearLayout info = ui.section(page, null);
        ui.value(info, "跳转开关", allowed ? "已开启" : "未开启", null, allowed ? null : this::switchHelp);
        String v = CarWith.version(a);
        ui.value(info, "CarWith", v == null ? "没有找到" : v, null, null);

        LinearLayout how = ui.section(page, "怎么用");
        ui.value(how, "1  选好要跳转的应用", "", null, null);
        ui.value(how, "2  停车时连接 CarWith", "", null, null);
        ui.value(how, "3  在车机上点开“宝宝巴士故事”", "", "HamzaCarApp 在车机上可能显示成这个名字", null);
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
        title(page, "设置", "跳转和兼容选项");
        String label = a.targetLabel();
        LinearLayout jump = ui.section(page, "跳转");
        ui.value(jump, "跳转应用", label == null ? "未选择" : label, null, this::pick);
        ui.toggle(jump, "点开后直接跳转", "关闭后，在车机上点开会先显示应用列表", a.prefs.autoJump(), a.prefs::setAutoJump);
        if (label != null) {
            ui.value(jump, "清除跳转应用", "清除", null, () -> { a.prefs.setDefaultPkg(null); refresh(); });
        }

        LinearLayout compat = ui.section(page, "兼容");
        if (label != null) {
            ui.value(compat, "启动方式", a.prefs.mode(a.prefs.defaultPkg()).label, "打开后跑回手机屏时，换一个试试", this::modes);
        }
        ui.value(compat, "跳转开关", CarWith.jumpAllowed(a) ? "已开启" : "未开启", "CarWith 是否允许应用之间跳转", this::switchHelp);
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
        link(thanks, "CarWithAppLauncher", "XanderYe · 同类应用，思路参考，未使用其代码", "XanderYe/CarWithAppLauncher");
        link(thanks, "CarWithAny", "liangalien · CarWith 跳转开关的研究，未使用其代码", "liangalien/carwithany");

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
