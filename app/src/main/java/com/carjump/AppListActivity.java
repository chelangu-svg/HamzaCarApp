package com.carjump;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * 手机屏显示 {@link PhonePages}；车机屏直接跳转，没设目标或跳不动时显示两个大按钮。
 * CarWith 在不同车机上可能打开任何一个入口，所以两个入口都带全部逻辑，按所在屏幕决定。
 */
public abstract class AppListActivity extends Activity {
    /**
     * CarWith 把本应用放上车机屏后还会再改一次屏幕的 DPI。太早跳，目标应用会按错误的尺寸启动，
     * 也可能被它的切换动作盖掉。所以等画面这么久没有变化再跳，最多等 {@link #SETTLE_LIMIT_MS}。
     */
    static final int SETTLE_MS = 600;
    static final int SETTLE_LIMIT_MS = 2000;
    /** 跳转后最多这么久就关掉自己，不挡住目标应用。 */
    static final int LEAVE_MS = 800;
    /** 短时间内反复被拉起又跳转时停下来显示按钮页，避免死循环。 */
    private static final int LOOP_WINDOW_MS = 10_000, LOOP_MAX = 3;
    /** 跳转开关没开时，跳转后这么久还停在本页就换成按钮页。 */
    static final int JUMP_TIMEOUT_MS = 4000;

    /** 悬浮按钮打开本页时带上：只显示按钮页，不跳转。 */
    static final String NO_JUMP = "noJump";
    /** 本页下面还压着的目标应用，返回主页时要先移走它。 */
    static final String BELOW = "below";

    private enum Page { NONE, PHONE, CAR, JUMPING }

    final Handler main = new Handler(Looper.getMainLooper());
    final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Runnable jump = this::jump;
    private final Runnable showCar = () -> show(Page.CAR);
    private final Runnable leave = this::leave;
    static final ArrayDeque<Long> recentJumps = new ArrayDeque<>();
    private long shownAt;
    Prefs prefs;
    Ui ui;
    PhonePages phone;
    private Page page = Page.NONE;
    private boolean jumped;
    /** 跳转后退到最底层待命的页面。留着它，系统才允许本应用继续在车机屏上显示按钮、打开列表。 */
    private static WeakReference<AppListActivity> parked = new WeakReference<>(null);
    private Bundle saved;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        saved = state;
        prefs = new Prefs(this);
        ui = new Ui(this, onCar());
        // 背景铺到状态栏和手势条下面。
        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.setNavigationBarContrastEnforced(false);
        View decor = w.getDecorView();
        decor.setSystemUiVisibility(decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        w.setBackgroundDrawable(onCar() ? new ColorDrawable(ui.dark ? 0xFF0E1A2A : 0xFFE6EEF6) : new Glass.Backdrop(ui.dark));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (parked.get() == this) {
            parked.clear();
            if (Launcher.displayId(this) == Display.DEFAULT_DISPLAY) {
                // 车机断开，系统把它挪到了手机屏。
                finishAndRemoveTask();
                return;
            }
            // 又在车机上点开了。
            jumped = false;
        }
        if (!onCar()) {
            jumped = false;
            show(Page.PHONE);
            return;
        }
        FloatButton.hide(this);
        JumpLog.add(this, jumped ? "又回到前台" : "在车机上打开");
        if (!jumped && !getIntent().getBooleanExtra(NO_JUMP, false) && prefs.autoJump() && targetLabel() != null && !looping()) {
            show(Page.JUMPING);
            shownAt = SystemClock.uptimeMillis();
            main.postDelayed(jump, SETTLE_MS);
        } else {
            show(Page.CAR);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (page != Page.JUMPING && page != Page.CAR) return;
        JumpLog.add(this, "画面变化");
        // 尺寸都是按旧 DPI 算的，重新排一遍。
        Page now = page;
        ui = new Ui(this, onCar());
        page = Page.NONE;
        show(now);
        if (now == Page.JUMPING && !jumped && main.hasCallbacks(jump)) {
            main.removeCallbacks(jump);
            long left = shownAt + SETTLE_LIMIT_MS - SystemClock.uptimeMillis();
            main.postDelayed(jump, Math.max(0, Math.min(SETTLE_MS, left)));
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        main.removeCallbacks(jump);
        main.removeCallbacks(showCar);
        // 有别的画面盖上来了，说明跳转已经开始，立刻让开。
        if (main.hasCallbacks(leave)) leave();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // 目标应用已经盖住本页。关掉自己，下次在车机上点开才会重新跳转。
        if (jumped && parked.get() != this && !isChangingConfigurations() && !isFinishing()) finish();
    }

    private void leave() {
        main.removeCallbacks(leave);
        if (isFinishing()) return;
        if (FloatButton.enabled(this, prefs)) {
            parked = new WeakReference<>(this);
            if (moveTaskToBack(true)) {
                JumpLog.add(this, "退到后面");
                return;
            }
            parked.clear();
        }
        JumpLog.add(this, "关闭自己");
        finishAndRemoveTask();
    }

    static void finishParked() {
        AppListActivity a = parked.get();
        parked.clear();
        if (a != null) a.finishAndRemoveTask();
    }

    private static boolean looping() {
        long now = SystemClock.uptimeMillis();
        while (!recentJumps.isEmpty() && now - recentJumps.peek() > LOOP_WINDOW_MS) recentJumps.poll();
        return recentJumps.size() >= LOOP_MAX;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
        main.removeCallbacksAndMessages(null);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (phone != null) out.putInt("tab", phone.tab);
    }

    @Override
    public void onBackPressed() {
        if (page != Page.PHONE || !phone.back()) super.onBackPressed();
    }

    private boolean onCar() {
        return Launcher.displayId(this) != Display.DEFAULT_DISPLAY
                || getIntent().getBooleanExtra("isUcarMode", false);
    }

    // ---------------------------------------------------------------- 跳转

    private void jump() {
        recentJumps.add(SystemClock.uptimeMillis());
        if (!open(prefs.defaultPkg())) show(Page.CAR);
        else if (!CarWith.jumpAllowed(this)) main.postDelayed(showCar, JUMP_TIMEOUT_MS);
    }

    private boolean open(String pkg) {
        String error = Launcher.launch(this, pkg, prefs.mode(pkg));
        if (error != null) Toast.makeText(this, error, Toast.LENGTH_LONG).show();
        JumpLog.add(this, "打开 " + pkg + (error == null ? "" : " " + error));
        // 开关没开时跳转会被拦，留在原处，不能把自己关掉。
        if (error == null && CarWith.jumpAllowed(this)) {
            main.postDelayed(leave, LEAVE_MS);
            if (onCar() && FloatButton.enabled(this, prefs)) FloatButton.show(this, Launcher.last);
        }
        jumped = error == null && page == Page.JUMPING;
        return error == null;
    }

    /** 跳转目标的名字；没设置或已卸载时为 null。 */
    String targetLabel() {
        String pkg = prefs.defaultPkg();
        if (pkg == null) return null;
        PackageManager pm = getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    Drawable targetIcon() {
        try {
            return getPackageManager().getApplicationIcon(prefs.defaultPkg());
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- 页面

    private void show(Page p) {
        if (p == Page.PHONE) {
            if (page != p) phone = new PhonePages(this, saved == null ? 0 : saved.getInt("tab"));
            page = p;
            phone.refresh();
        } else if (p != page) {
            page = p;
            setContentView(p == Page.JUMPING ? jumpingPage() : carPage());
        }
    }

    private View jumpingPage() {
        LinearLayout box = ui.column();
        box.setGravity(Gravity.CENTER);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(targetIcon());
        box.addView(icon, new LinearLayout.LayoutParams(ui.dp(112), ui.dp(112)));
        TextView t = ui.text("正在打开" + targetLabel(), 24, ui.text, true);
        t.setPadding(0, ui.dp(20), 0, 0);
        box.addView(t, new LinearLayout.LayoutParams(-2, -2));
        return box;
    }

    /** 车机上只有两个大按钮：跳转和返回。其余都在手机上设置。 */
    private View carPage() {
        String label = targetLabel();
        LinearLayout root = ui.column();
        insets(root);
        LinearLayout page = ui.column();
        root.addView(page, ui.size(-1, -1, 18, 18, 18, 18));
        Configuration c = getResources().getConfiguration();
        boolean wide = c.screenWidthDp >= c.screenHeightDp;
        LinearLayout both = wide ? ui.row() : ui.column();
        page.addView(both, new LinearLayout.LayoutParams(-1, 0, 1));

        if (label != null) {
            both.addView(ui.tile(targetIcon(), "打开" + label, true, () -> open(prefs.defaultPkg())), ui.half(wide, 0));
        }
        Drawable home = getDrawable(R.drawable.ic_home).mutate();
        home.setTint(ui.text);
        both.addView(ui.tile(home, "返回主页", false, this::goHome), ui.half(wide, label == null ? 0 : 20));

        String hint = label == null ? "先在手机上选好要打开的应用" : !CarWith.jumpAllowed(this) ? "先在手机上打开跳转开关" : null;
        if (hint != null) {
            TextView t = ui.text(hint, 18, ui.text, false);
            t.setGravity(Gravity.CENTER);
            page.addView(t, ui.size(-1, -2, 0, 18, 0, 0));
        }
        return root;
    }

    /** 关掉本页就露出 CarWith 主页；目标应用还压在下面时，先把它移回手机屏。 */
    private void goHome() {
        main.removeCallbacksAndMessages(null);
        Intent below = getIntent().getParcelableExtra(BELOW);
        if (below != null) {
            try {
                Launcher.moveToPhone(this, below);
            } catch (RuntimeException e) {
                JumpLog.add(this, "返回失败 " + e);
            }
        }
        JumpLog.add(this, "点返回主页");
        finishAndRemoveTask();
    }

    void load(AppGrid apps) {
        io.execute(() -> {
            List<AppGrid.App> found = AppGrid.query(getPackageManager(), getPackageName());
            main.post(() -> apps.setApps(found));
        });
    }

    /** 在后台用 root 保存名单。只提交还装着的应用，卸载了的自动去掉。 */
    void saveRootApps(Map<String, AppType> apps, Consumer<String> done) {
        Map<String, AppType> installed = new TreeMap<>(apps);
        installed.keySet().removeIf(pkg -> getPackageManager().getLaunchIntentForPackage(pkg) == null);
        new Thread(() -> {
            String error = RootList.apply(getApplicationContext(), installed);
            if (error == null) prefs.setRootApps(installed);
            main.post(() -> {
                if (!isDestroyed()) done.accept(error);
            });
        }).start();
    }

    void rootDiag(Consumer<String> done) {
        new Thread(() -> {
            String said = RootList.diag(getApplicationContext());
            main.post(() -> {
                if (!isDestroyed()) done.accept(said);
            });
        }).start();
    }

    /** 避开状态栏和手势条；焦点先停在根布局，避免一打开就弹键盘。 */
    static void insets(View root) {
        root.setFocusableInTouchMode(true);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in;
        });
    }
}
