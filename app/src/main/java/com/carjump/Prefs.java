package com.carjump;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;

final class Prefs {
    private final SharedPreferences sp;

    Prefs(Context c) { sp = c.getSharedPreferences("carjump", Context.MODE_PRIVATE); }

    /** 默认跳转的应用包名，没设时为 null。 */
    String defaultPkg() { return sp.getString("default", null); }

    void setDefaultPkg(String pkg) { sp.edit().putString("default", pkg).apply(); }

    /** 车机上点开后直接跳转，默认开。关掉则先显示按钮页。 */
    boolean autoJump() { return sp.getBoolean("auto", true); }

    void setAutoJump(boolean on) { sp.edit().putBoolean("auto", on).apply(); }

    /** 跳转后在车机上显示返回按钮，默认开；没有悬浮窗权限时不生效。 */
    boolean floatButton() { return sp.getBoolean("float", true); }

    void setFloatButton(boolean on) { sp.edit().putBoolean("float", on).apply(); }

    Launcher.Mode mode(String pkg) {
        try {
            return Launcher.Mode.valueOf(sp.getString("mode:" + pkg, Launcher.Mode.AUTO.name()));
        } catch (IllegalArgumentException e) {
            return Launcher.Mode.AUTO;
        }
    }

    void setMode(String pkg, Launcher.Mode m) { sp.edit().putString("mode:" + pkg, m.name()).apply(); }

    /** 已用 root 加进 CarWith 名单的应用。 */
    Map<String, AppType> rootApps(Context c) {
        Map<String, AppType> apps = new TreeMap<>();
        for (String pkg : sp.getStringSet("root", Collections.emptySet())) {
            // 1.8 没有类型，按应用自己的声明补上。
            String type = sp.getString("type:" + pkg, null);
            apps.put(pkg, type == null ? AppType.guess(c, pkg) : AppType.valueOf(type));
        }
        return apps;
    }

    void setRootApps(Map<String, AppType> apps) {
        SharedPreferences.Editor e = sp.edit().putStringSet("root", new HashSet<>(apps.keySet()));
        apps.forEach((pkg, type) -> e.putString("type:" + pkg, type.name()));
        e.apply();
    }
}
