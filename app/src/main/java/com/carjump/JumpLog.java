package com.carjump;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.os.Build;
import android.view.Display;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 最近几次车机跳转的过程。只存在手机里，用户自己复制出来才会离开应用。 */
final class JumpLog {
    private static final int MAX_CHARS = 6000;

    private JumpLog() { }

    private static SharedPreferences store(Context c) { return c.getSharedPreferences("jumplog", Context.MODE_PRIVATE); }

    /** 记一步，附上当前所在屏幕的编号、尺寸和 DPI。 */
    static void add(Activity a, String what) {
        Display d = a.getWindowManager().getDefaultDisplay();
        Point size = new Point();
        d.getRealSize(size);
        int dpi = a.getResources().getConfiguration().densityDpi;
        note(a, what + " | 屏幕" + d.getDisplayId() + " " + size.x + "x" + size.y + " " + dpi + "dpi");
    }

    static void note(Context a, String what) {
        String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT).format(new Date()) + " " + what + "\n";
        String all = store(a).getString("log", "") + line;
        if (all.length() > MAX_CHARS) all = all.substring(all.indexOf('\n', all.length() - MAX_CHARS) + 1);
        store(a).edit().putString("log", all).apply();
    }

    static String report(Context c, Prefs prefs) {
        String log = store(c).getString("log", "");
        String target = prefs.defaultPkg();
        return "HamzaCarApp " + BuildConfig.VERSION_NAME + "\nAndroid " + Build.VERSION.RELEASE + " " + Build.MODEL
                + "\nCarWith " + CarWith.version(c) + "\n跳转开关 " + (CarWith.jumpAllowed(c) ? "已开启" : "未开启")
                + "\n悬浮按钮 " + (!prefs.floatButton() ? "已关闭" : FloatButton.allowed(c) ? "已开启" : "没有悬浮窗权限")
                + "\n跳转应用 " + target + (target == null ? "" : "（" + prefs.mode(target).label + "）")
                + "\n\n" + (log.isEmpty() ? "还没有在车机上打开过" : log);
    }
}
