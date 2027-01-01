package com.carjump;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.ImageView;

/**
 * 跳转后留在车机屏上的圆形按钮。
 *
 * CarWith 的主页不对外开放，不能直接打开。所以点按钮时把目标应用移回手机屏，
 * 车机屏上就露出它下面的 CarWith 主页。长按打开本应用的列表，换一个应用。
 */
public final class FloatButton extends Service {
    private static final String CHANNEL = "float", DISPLAY = "display", TARGET = "target";
    /** 回主页后按钮再留一会儿，主页没露出来时还能再点一次打开列表。 */
    static final int LINGER_MS = 6000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable stop = this::stopSelf;
    private DisplayManager displays;
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private Point screen;
    private Intent target;
    private int display = -1;
    private boolean wentHome;
    View button;

    private final DisplayManager.DisplayListener gone = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { }
        @Override public void onDisplayChanged(int id) { }
        @Override public void onDisplayRemoved(int id) { if (id == display) stopSelf(); }
    };

    static boolean allowed(Context c) { return Settings.canDrawOverlays(c); }

    static boolean enabled(Context c, Prefs p) { return p.floatButton() && allowed(c); }

    /** 在 a 所在的车机屏上显示按钮。target 是刚刚打开目标应用用的 Intent。 */
    static void show(Activity a, Intent target) {
        try {
            a.startForegroundService(new Intent(a, FloatButton.class)
                    .putExtra(DISPLAY, Launcher.displayId(a)).putExtra(TARGET, target));
        } catch (RuntimeException e) {
            JumpLog.add(a, "悬浮按钮启动失败 " + e);
        }
    }

    static void hide(Context c) { c.stopService(new Intent(c, FloatButton.class)); }

    @Override
    public void onCreate() {
        super.onCreate();
        displays = getSystemService(DisplayManager.class);
        displays.registerDisplayListener(gone, main);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        keepAlive();
        main.removeCallbacks(stop);
        remove();
        if (i == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        display = i.getIntExtra(DISPLAY, -1);
        target = i.getParcelableExtra(TARGET);
        wentHome = false;
        try {
            add();
            JumpLog.note(this, "显示悬浮按钮 | 屏幕" + display);
        } catch (RuntimeException e) {
            JumpLog.note(this, "悬浮按钮显示失败 " + e);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void keepAlive() {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "悬浮返回按钮", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_home)
                .setContentTitle("车机上正在显示返回按钮").build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }

    private void add() {
        Display d = displays.getDisplay(display);
        if (d == null) throw new IllegalStateException("找不到车机屏");
        Context c = createDisplayContext(d);
        if (Build.VERSION.SDK_INT >= 30) c = c.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        wm = c.getSystemService(WindowManager.class);
        screen = new Point();
        d.getRealSize(screen);
        float dp = c.getResources().getDisplayMetrics().density;
        int size = Math.round(54 * dp), pad = Math.round(14 * dp);

        ImageView v = new ImageView(c);
        v.setImageResource(R.drawable.ic_home);
        v.setColorFilter(0xFFFFFFFF);
        v.setPadding(pad, pad, pad, pad);
        v.setContentDescription("回到车机主页");
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0x990B2540);
        circle.setStroke(Math.max(1, Math.round(1.2f * dp)), 0x80FFFFFF);
        v.setBackground(circle);
        v.setOnClickListener(x -> home());
        v.setOnLongClickListener(x -> { list(); return true; });
        v.setOnTouchListener(new Drag(ViewConfiguration.get(c).getScaledTouchSlop()));

        lp = new WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        SharedPreferences sp = place();
        move(sp.getFloat("x", 0.02f) * screen.x, sp.getFloat("y", 0.5f) * screen.y);
        wm.addView(v, lp);
        button = v;
    }

    private SharedPreferences place() { return getSharedPreferences("float", MODE_PRIVATE); }

    private void move(float x, float y) {
        lp.x = Math.round(Math.max(0, Math.min(x, screen.x - lp.width)));
        lp.y = Math.round(Math.max(0, Math.min(y, screen.y - lp.height)));
    }

    void home() {
        if (wentHome || target == null) {
            list();
            return;
        }
        wentHome = true;
        try {
            // 同一个应用换到手机屏打开，系统会把它的任务整个移过去。
            Intent i = new Intent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            if (i.hasExtra("displayId")) i.putExtra("displayId", Display.DEFAULT_DISPLAY);
            startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
            JumpLog.note(this, "点返回，目标应用移回手机");
        } catch (RuntimeException e) {
            JumpLog.note(this, "返回失败 " + e);
        }
        button.setAlpha(0.5f);
        main.postDelayed(stop, LINGER_MS);
    }

    void list() {
        try {
            startActivity(new Intent(Launcher.UCAR_ACTION).setClass(this, CarActivity.class)
                            .addCategory(Launcher.UCAR_CATEGORY).putExtra("isUcarMode", true)
                            .putExtra(AppListActivity.LIST_ONLY, true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK),
                    ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle());
            JumpLog.note(this, "从悬浮按钮打开列表");
            stopSelf();
        } catch (RuntimeException e) {
            JumpLog.note(this, "打开列表失败 " + e);
        }
    }

    private void remove() {
        if (button == null) return;
        try {
            wm.removeViewImmediate(button);
        } catch (RuntimeException e) {
            // 屏幕断开时系统已经收走了窗口。
        }
        button = null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
        displays.unregisterDisplayListener(gone);
        remove();
        // 车机断开后，别让留在车机屏的页面跑到手机上。
        if (display != -1 && displays.getDisplay(display) == null) AppListActivity.finishParked();
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    /** 拖动换位置，没拖动就照常算点击或长按。 */
    private final class Drag implements View.OnTouchListener {
        private final int slop;
        private float downX, downY;
        private int startX, startY;
        private boolean dragging;

        Drag(int slop) { this.slop = slop; }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = lp.x;
                    startY = lp.y;
                    dragging = false;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (!dragging && Math.hypot(dx, dy) > slop) {
                        dragging = true;
                        v.cancelLongPress();
                        v.setPressed(false);
                    }
                    if (!dragging) return false;
                    move(startX + dx, startY + dy);
                    wm.updateViewLayout(v, lp);
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!dragging) return false;
                    place().edit().putFloat("x", lp.x / (float) screen.x).putFloat("y", lp.y / (float) screen.y).apply();
                    return true;
                default:
                    return dragging;
            }
        }
    }
}
