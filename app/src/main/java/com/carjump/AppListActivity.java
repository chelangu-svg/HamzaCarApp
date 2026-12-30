package com.carjump;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 手机屏显示 {@link PhonePages}；车机屏直接跳转，没设目标或跳不动时显示应用列表。
 * CarWith 在不同车机上可能打开任何一个入口，所以两个入口都带全部逻辑，按所在屏幕决定。
 */
public abstract class AppListActivity extends Activity {
    /** 等 CarWith 把本应用切到前台再跳，太早可能被它的切换动作盖掉。人感觉不到。 */
    static final int JUMP_DELAY_MS = 250;
    /** 跳转后这么久还停在本页，说明没跳成，换成列表。 */
    static final int JUMP_TIMEOUT_MS = 4000;

    private enum Page { NONE, PHONE, CAR_LIST, JUMPING }

    final Handler main = new Handler(Looper.getMainLooper());
    final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Runnable jump = this::jump;
    private final Runnable showCarList = () -> show(Page.CAR_LIST);
    Prefs prefs;
    Ui ui;
    PhonePages phone;
    private Page page = Page.NONE;
    private boolean jumped;
    private Bundle saved;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        saved = state;
        prefs = new Prefs(this);
        ui = new Ui(this);
        // 背景铺到状态栏和手势条下面。
        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.setNavigationBarContrastEnforced(false);
        View decor = w.getDecorView();
        decor.setSystemUiVisibility(decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        w.setBackgroundDrawable(new Glass.Backdrop(ui.dark));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!onCar()) {
            jumped = false;
            show(Page.PHONE);
        } else if (!jumped && prefs.autoJump() && targetLabel() != null) {
            show(Page.JUMPING);
            main.postDelayed(jump, JUMP_DELAY_MS);
        } else {
            show(Page.CAR_LIST);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        main.removeCallbacks(jump);
        main.removeCallbacks(showCarList);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // 目标应用已经盖住本页。关掉自己，下次在车机上点开才会重新跳转。
        if (jumped && !isChangingConfigurations()) finish();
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
        if (open(prefs.defaultPkg())) main.postDelayed(showCarList, JUMP_TIMEOUT_MS);
        else show(Page.CAR_LIST);
    }

    private boolean open(String pkg) {
        String error = Launcher.launch(this, pkg, prefs.mode(pkg));
        if (error != null) Toast.makeText(this, error, Toast.LENGTH_LONG).show();
        // 从列表里点开的不算，按返回还能回到列表。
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
            setContentView(p == Page.JUMPING ? jumpingPage() : carList());
        }
    }

    private View jumpingPage() {
        LinearLayout box = ui.column();
        box.setGravity(Gravity.CENTER);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(targetIcon());
        box.addView(icon, new LinearLayout.LayoutParams(ui.dp(88), ui.dp(88)));
        TextView t = ui.text("正在打开 " + targetLabel(), 18, ui.text, false);
        t.setPadding(0, ui.dp(18), 0, 0);
        box.addView(t, new LinearLayout.LayoutParams(-2, -2));
        return box;
    }

    private View carList() {
        LinearLayout root = ui.column();
        insets(root);
        AppGrid apps = new AppGrid(ui, true, prefs.defaultPkg(), a -> open(a.pkg));
        LinearLayout bar = ui.row();
        bar.addView(ui.text(getString(R.string.app_name), 22, ui.text, true));
        bar.addView(apps.search, ui.size(0, ui.dp(52), 24, 0, 0, 0));
        ((LinearLayout.LayoutParams) apps.search.getLayoutParams()).weight = 1;
        root.addView(bar, ui.size(-1, -2, 20, 12, 20, 6));
        root.addView(apps.grid, new LinearLayout.LayoutParams(-1, 0, 1));
        load(apps);
        return root;
    }

    void load(AppGrid apps) {
        io.execute(() -> {
            List<AppGrid.App> found = AppGrid.query(getPackageManager(), getPackageName());
            main.post(() -> apps.setApps(found));
        });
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
