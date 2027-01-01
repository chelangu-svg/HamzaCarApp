package com.carjump;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

/** 应用在 CarWith 里的类型。CarWith 只让视频类在停车时使用。 */
enum AppType {
    MAP("地图"), MUSIC("音乐"), VIDEO("视频（停车时才能用）"), OTHER("其他");

    final String label;

    AppType(String label) { this.label = label; }

    /** 显示在图标下面的短名字。 */
    String brief() { return this == VIDEO ? "视频" : label; }

    /** 按应用自己的声明猜一个。 */
    static AppType guess(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        switch (category(pm, pkg)) {
            case ApplicationInfo.CATEGORY_VIDEO:
            case ApplicationInfo.CATEGORY_GAME:
                return VIDEO;
            case ApplicationInfo.CATEGORY_MAPS:
                return MAP;
            case ApplicationInfo.CATEGORY_AUDIO:
                return MUSIC;
        }
        if (!pm.queryIntentActivities(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")).setPackage(pkg), 0).isEmpty()) return MAP;
        if (!pm.queryIntentServices(new Intent("android.media.browse.MediaBrowserService").setPackage(pkg), 0).isEmpty()) return MUSIC;
        return OTHER;
    }

    /** 声明自己是视频或游戏的应用，不能改成行车时也能用的类型。 */
    static boolean parkedOnly(Context c, String pkg) {
        int is = category(c.getPackageManager(), pkg);
        return is == ApplicationInfo.CATEGORY_VIDEO || is == ApplicationInfo.CATEGORY_GAME;
    }

    private static int category(PackageManager pm, String pkg) {
        try {
            return pm.getApplicationInfo(pkg, 0).category;
        } catch (PackageManager.NameNotFoundException e) {
            return ApplicationInfo.CATEGORY_UNDEFINED;
        }
    }
}
