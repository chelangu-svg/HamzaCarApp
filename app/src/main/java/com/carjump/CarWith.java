package com.carjump;

import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;

/** CarWith 的状态。 */
final class CarWith {
    static final String PKG = "com.miui.carlink";
    static final String SWITCH_KEY = "ucar_ae_projection_debug_mode";
    static final String ADB_ON = "adb shell settings put global " + SWITCH_KEY + " 2";

    private CarWith() { }

    /** 没装时返回 null。 */
    static String version(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(PKG, 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** CarWith 是否放行投屏内的跳转。 */
    static boolean jumpAllowed(Context c) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), SWITCH_KEY, 0) == 2;
        } catch (SecurityException e) {
            return false;
        }
    }
}
