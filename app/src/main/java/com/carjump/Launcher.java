package com.carjump;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.view.Display;

import java.util.List;

/** 从当前屏幕（车机屏或手机屏）拉起目标应用。 */
final class Launcher {
    static final String UCAR_ACTION = "com.ucar.intent.action.UCAR";
    static final String UCAR_CATEGORY = "com.ucar.intent.category.UCAR";

    enum Mode {
        AUTO("自动（推荐）"),
        NORMAL("普通启动"),
        UCAR("车机版界面"),
        COMPAT("兼容启动");

        final String label;
        Mode(String label) { this.label = label; }
    }

    /** 最近一次成功打开目标应用用的 Intent，悬浮按钮靠它把应用移回手机屏。 */
    static Intent last;

    private Launcher() { }

    static int displayId(Activity a) {
        Display d = a.getWindowManager().getDefaultDisplay();
        return d == null ? Display.DEFAULT_DISPLAY : d.getDisplayId();
    }

    /** @return 成功返回 null，失败返回给用户看的原因 */
    static String launch(Activity a, String pkg, Mode mode) {
        int display = displayId(a);
        boolean onCar = display != Display.DEFAULT_DISPLAY;
        Intent ucar = ucarIntent(a.getPackageManager(), pkg, display);
        Intent normal = a.getPackageManager().getLaunchIntentForPackage(pkg);

        // 自动模式只在车机屏上优先用目标应用自己的车机版界面。
        Intent i = (mode == Mode.UCAR || (mode == Mode.AUTO && onCar)) && ucar != null ? ucar : normal;
        if (i == null) return "这个应用没有可以打开的界面";
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        last = new Intent(i);
        try {
            if (onCar && mode != Mode.COMPAT) {
                try {
                    a.startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle());
                    return null;
                } catch (SecurityException e) {
                    // 系统不许指定屏幕时，改为不指定，由系统沿用当前屏幕或由 CarWith 接管。
                }
            }
            a.startActivity(i);
            return null;
        } catch (ActivityNotFoundException | SecurityException e) {
            return "打开失败：" + e.getMessage();
        }
    }

    /** 同一个应用换到手机屏打开，系统会把它的任务整个移过去，车机屏就空出来了。 */
    static void moveToPhone(Context c, Intent target) {
        Intent i = new Intent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        if (i.hasExtra("displayId")) i.putExtra("displayId", Display.DEFAULT_DISPLAY);
        c.startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
    }

    /** 目标应用声明了 CarWith 车机入口时返回对应 Intent，否则 null。 */
    static Intent ucarIntent(PackageManager pm, String pkg, int display) {
        List<ResolveInfo> found = pm.queryIntentActivities(new Intent(UCAR_ACTION).setPackage(pkg), 0);
        for (ResolveInfo r : found) {
            if (!r.activityInfo.exported) continue;
            return new Intent(UCAR_ACTION)
                    .addCategory(UCAR_CATEGORY)
                    .setClassName(pkg, r.activityInfo.name)
                    .putExtra("isUcarMode", true)
                    .putExtra("displayId", display);
        }
        return null;
    }
}
