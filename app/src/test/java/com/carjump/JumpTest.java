package com.carjump;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.display.DisplayManager;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;

import java.io.*;
import java.time.Duration;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {29, 34, 36}, qualifiers = "w960dp-h480dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class JumpTest {
    static final String MAPS = "com.google.android.apps.maps", AMAP = "com.autonavi.minimap";
    Context app;
    int car;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        install(MAPS, "谷歌地图", 0xFF34A853, false);
        install(AMAP, "高德地图", 0xFF2979FF, true);
        install("tv.danmaku.bili", "哔哩哔哩", 0xFFFB7299, false);
        install("com.tencent.mm", "微信", 0xFF07C160, false);
        install("com.android.chrome", "Chrome", 0xFFFBBC05, false);
        install("com.tencent.qqmusic", "QQ音乐", 0xFFFFDC00, false);
        car = ShadowDisplayManager.addDisplay("w960dp-h480dp-land-xhdpi");
    }

    void install(String pkg, String label, int color, boolean ucar) {
        ShadowPackageManager pm = shadowOf(app.getPackageManager());
        PackageInfo p = new PackageInfo();
        p.packageName = pkg;
        p.applicationInfo = new ApplicationInfo();
        p.applicationInfo.packageName = pkg;
        p.applicationInfo.name = label;
        p.applicationInfo.nonLocalizedLabel = label;
        pm.installPackage(p);
        IntentFilter f = new IntentFilter(Intent.ACTION_MAIN);
        f.addCategory(Intent.CATEGORY_LAUNCHER);
        add(pkg, pkg + ".Main", label, f);
        // 示意图标：色块加一个定位针。
        Drawable d = new Drawable() {
            @Override public void draw(Canvas c) {
                Rect r = getBounds();
                float w = r.width() / 100f;
                c.save();
                c.translate(r.left, r.top);
                c.scale(w, w);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(color);
                c.drawRoundRect(0, 0, 100, 100, 26, 26, p);
                p.setColor(Color.WHITE);
                Path pin = new Path();
                pin.moveTo(29, 50);
                pin.lineTo(50, 80);
                pin.lineTo(71, 50);
                pin.close();
                c.drawPath(pin, p);
                c.drawCircle(50, 42, 22, p);
                p.setColor(color);
                c.drawCircle(50, 42, 9, p);
                c.restore();
            }
            @Override public void setAlpha(int a) { }
            @Override public void setColorFilter(ColorFilter f) { }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
        pm.addActivityIcon(new ComponentName(pkg, pkg + ".Main"), d);
        pm.setApplicationIcon(pkg, d);
        if (ucar) {
            IntentFilter u = new IntentFilter(Launcher.UCAR_ACTION);
            u.addCategory(Launcher.UCAR_CATEGORY);
            u.addCategory(Intent.CATEGORY_DEFAULT);
            add(pkg, pkg + ".Car", label, u);
        }
    }

    void add(String pkg, String cls, String label, IntentFilter f) {
        ShadowPackageManager pm = shadowOf(app.getPackageManager());
        ActivityInfo a = pm.addActivityIfNotPresent(new ComponentName(pkg, cls));
        a.exported = true;
        a.nonLocalizedLabel = label;
        pm.addOrUpdateActivity(a);
        pm.addIntentFilterForActivity(new ComponentName(pkg, cls), f);
    }

    ActivityController<CarActivity> onCar() {
        return Robolectric.buildActivity(CarActivity.class, new Intent(Launcher.UCAR_ACTION),
                android.app.ActivityOptions.makeBasic().setLaunchDisplayId(car).toBundle()).setup();
    }

    static GridView grid(View v) {
        if (v instanceof GridView) return (GridView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            GridView g = grid(((ViewGroup) v).getChildAt(i));
            if (g != null) return g;
        }
        return null;
    }

    /** 列表在后台线程加载，等它完成。 */
    static GridView loaded(Activity a) throws Exception {
        GridView g = grid(a.getWindow().getDecorView());
        for (int i = 0; i < 100 && g.getAdapter().getCount() == 0; i++) {
            Thread.sleep(20);
            shadowOf(android.os.Looper.getMainLooper()).idle();
        }
        return g;
    }

    static void click(Activity a, String pkg) throws Exception {
        GridView g = loaded(a);
        for (int i = 0; i < g.getAdapter().getCount(); i++)
            if (((AppGrid.App) g.getAdapter().getItem(i)).pkg.equals(pkg)) {
                g.performItemClick(null, i, i);
                return;
            }
        fail(pkg + " not listed");
    }

    ShadowActivity.IntentForResult next(Activity a) { return shadowOf(a).getNextStartedActivityForResult(); }

    static int launchDisplay(ShadowActivity.IntentForResult r) {
        return r.options == null ? -1 : r.options.getInt("android.activity.launchDisplayId", -1);
    }

    @Test
    public void carwithCanFindOurEntry() {
        Intent i = new Intent(Launcher.UCAR_ACTION).addCategory(Launcher.UCAR_CATEGORY).setPackage(app.getPackageName());
        assertEquals(1, app.getPackageManager().queryIntentActivities(i, 0).size());
        assertNotNull(app.getPackageManager().getLaunchIntentForPackage(app.getPackageName()));
    }

    @Test
    public void onlyAsksForUpdatePermissions() throws Exception {
        assertArrayEquals(new String[]{"android.permission.INTERNET", "android.permission.REQUEST_INSTALL_PACKAGES"},
                app.getPackageManager().getPackageInfo(app.getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions);
    }

    @Test
    public void autoJumpCanBeTurnedOff() throws Exception {
        new Prefs(app).setDefaultPkg(MAPS);
        new Prefs(app).setAutoJump(false);
        ActivityController<CarActivity> c = onCar();
        idle(5000);
        assertNull(next(c.get()));
        click(c.get(), MAPS);
        assertNotNull(next(c.get()));
        c.pause().stop();
        assertFalse("手动点开的，按返回要能回到列表", c.get().isFinishing());
    }

    @Test
    public void comparesVersions() {
        assertTrue(Updater.isNewer("1.10", "1.9"));
        assertTrue(Updater.isNewer("2.0", "1.9.9"));
        assertFalse(Updater.isNewer("1.1.0", "1.1"));
        assertFalse(Updater.isNewer("1.0", "1.1"));
    }

    @Test
    public void buildsDownloadUrlFromOwnRepo() throws Exception {
        Updater.Release r = Updater.parse("{\"tag_name\":\"v1.2\",\"assets\":[{\"name\":\"SHA256SUMS\",\"size\":9},"
                + "{\"name\":\"HamzaCarApp-1.2.apk\",\"size\":77,\"browser_download_url\":\"https://evil.example/x.apk\"}]}");
        assertEquals("1.2", r.version);
        assertEquals("https://github.com/" + BuildConfig.REPO + "/releases/download/v1.2/HamzaCarApp-1.2.apk", r.apk);
        assertEquals(77, r.size);
        try {
            Updater.parse("{\"tag_name\":\"v1/../../x\",\"assets\":[{\"name\":\"a.apk\",\"size\":1}]}");
            fail();
        } catch (org.json.JSONException expected) { }
    }

    @Test
    public void rejectsForeignUpdates() {
        Signature[] me = {new Signature("aa")}, other = {new Signature("bb")};
        assertNull(Updater.problem("p", me, 1, "p", me, 2));
        assertNotNull(Updater.problem("p", me, 1, "q", me, 2));
        assertNotNull(Updater.problem("p", me, 1, "p", other, 2));
        assertNotNull(Updater.problem("p", me, 1, "p", null, 2));
        assertNotNull(Updater.problem("p", me, 2, "p", me, 1));
    }

    @Test
    public void backLeavesPickerThenTabThenApp() {
        PhoneActivity p = Robolectric.setupActivity(PhoneActivity.class);
        p.phone.open(1);
        p.phone.pick();
        p.onBackPressed();
        assertEquals(1, p.phone.tab);
        p.onBackPressed();
        assertEquals(0, p.phone.tab);
        assertFalse(p.isFinishing());
        p.onBackPressed();
        assertTrue(p.isFinishing());
    }

    @Test
    public void clickOpensAppOnCarDisplay() throws Exception {
        Activity a = onCar().get();
        assertEquals(car, Launcher.displayId(a));
        click(a, MAPS);
        ShadowActivity.IntentForResult r = next(a);
        assertEquals(MAPS, r.intent.getComponent().getPackageName());
        assertEquals(car, launchDisplay(r));
        assertNotEquals(0, r.intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Test
    public void usesCarVersionOnCarOnly() throws Exception {
        Activity a = onCar().get();
        click(a, AMAP);
        assertEquals(AMAP + ".Car", next(a).intent.getComponent().getClassName());
        Activity p = Robolectric.setupActivity(PhoneActivity.class);
        assertNull(Launcher.launch(p, AMAP, Launcher.Mode.AUTO));
        assertEquals(AMAP + ".Main", next(p).intent.getComponent().getClassName());
    }

    @Test
    public void compatModeLeavesDisplayToSystem() {
        new Prefs(app).setMode(MAPS, Launcher.Mode.COMPAT);
        Activity a = onCar().get();
        assertNull(Launcher.launch(a, MAPS, new Prefs(app).mode(MAPS)));
        assertEquals(-1, launchDisplay(next(a)));
    }

    public static class Blocking extends CarActivity {
        Intent started;
        @Override public void startActivity(Intent i, android.os.Bundle o) {
            if (o != null) throw new SecurityException("display denied");
            started = i;
        }
        @Override public void startActivity(Intent i) { startActivity(i, null); }
    }

    @Test
    public void fallsBackWhenDisplayDenied() {
        Blocking a = Robolectric.buildActivity(Blocking.class, null,
                android.app.ActivityOptions.makeBasic().setLaunchDisplayId(car).toBundle()).get();
        assertNull(Launcher.launch(a, MAPS, Launcher.Mode.AUTO));
        assertEquals(MAPS, a.started.getComponent().getPackageName());
    }

    static void idle(long ms) { shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }

    @Test
    public void jumpsStraightAwayOnCar() {
        new Prefs(app).setDefaultPkg(MAPS);
        ActivityController<CarActivity> c = onCar();
        idle(300);
        ShadowActivity.IntentForResult r = next(c.get());
        assertEquals(MAPS, r.intent.getComponent().getPackageName());
        assertEquals(car, launchDisplay(r));
        assertFalse(c.get().isFinishing());
        c.pause().stop();
        assertTrue("被目标应用盖住后要关掉自己，下次点开才会再跳", c.get().isFinishing());
    }

    @Test
    public void showsListWhenJumpDoesNotHappen() throws Exception {
        new Prefs(app).setDefaultPkg(MAPS);
        Activity a = onCar().get();
        assertNull(grid(a.getWindow().getDecorView()));
        idle(5000);
        assertTrue(loaded(a).getAdapter().getCount() > 0);
        next(a);
        assertNull("不应反复跳转", next(a));
    }

    @Test
    public void tapOnPhoneChoosesInsteadOfOpening() throws Exception {
        ActivityController<PhoneActivity> p = Robolectric.buildActivity(PhoneActivity.class).setup();
        p.get().phone.pick();
        click(p.get(), MAPS);
        idle(5000);
        assertNull(next(p.get()));
        assertEquals(MAPS, new Prefs(app).defaultPkg());
        p.pause().stop();
        assertFalse(p.get().isFinishing());
    }

    @Test
    public void listsAppsWhenTargetUninstalled() throws Exception {
        new Prefs(app).setDefaultPkg("gone.app");
        Activity a = onCar().get();
        idle(5000);
        assertNull(next(a));
        assertTrue(loaded(a).getAdapter().getCount() > 0);
    }

    @Test
    public void readsSwitch() {
        assertFalse(CarWith.jumpAllowed(app));
        Settings.Global.putInt(app.getContentResolver(), CarWith.SWITCH_KEY, 2);
        assertTrue(CarWith.jumpAllowed(app));
    }

    @Test
    public void screenshotCar() throws Exception {
        Activity a = onCar().get();
        loaded(a);
        shoot(a, "list");
        new Prefs(app).setDefaultPkg(MAPS);
        shoot(onCar().get(), "jump");
    }

    @Test
    @Config(sdk = 36, qualifiers = "w400dp-h860dp-port-xhdpi")
    public void screenshotPhone() throws Exception { shootPhone(""); }

    @Test
    @Config(sdk = 36, qualifiers = "w400dp-h860dp-port-night-xhdpi")
    public void screenshotPhoneDark() throws Exception { shootPhone("-dark"); }

    void shootPhone(String suffix) throws Exception {
        PackageInfo cw = new PackageInfo();
        cw.packageName = CarWith.PKG;
        cw.versionName = "4.0.23";
        shadowOf(app.getPackageManager()).installPackage(cw);
        PhoneActivity a = Robolectric.setupActivity(PhoneActivity.class);
        shoot(a, "phone-empty" + suffix);
        new Prefs(app).setDefaultPkg(MAPS);
        Settings.Global.putInt(app.getContentResolver(), CarWith.SWITCH_KEY, 2);
        String[] names = {"home", "settings", "about", "picker"};
        for (int i = 0; i < 4; i++) {
            a.phone.open(i);
            if (i == 3) loaded(a);
            shoot(a, "phone-" + names[i] + suffix);
        }
        Drawable d = app.getDrawable(R.mipmap.ic_launcher);
        Bitmap b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, 512, 512);
        d.draw(new Canvas(b));
        save(b, "icon");
    }

    void shoot(Activity a, String name) throws Exception {
        shadowOf(android.os.Looper.getMainLooper()).idle();
        View v = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        save(b, name);
    }

    static void save(Bitmap b, String name) throws Exception {
        new File("build/shots").mkdirs();
        try (OutputStream o = new FileOutputStream("build/shots/" + name + ".png")) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }
}
