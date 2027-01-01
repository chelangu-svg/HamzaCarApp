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
@Config(sdk = {33, 34, 36}, qualifiers = "w960dp-h480dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class JumpTest {
    static final String MAPS = "com.google.android.apps.maps", AMAP = "com.autonavi.minimap";
    Context app;
    int car;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        AppListActivity.recentJumps.clear();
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

    /** 车机页上的大按钮，没有时为 null。 */
    static View tile(Activity a, String label) {
        java.util.ArrayList<View> found = new java.util.ArrayList<>();
        a.getWindow().getDecorView().findViewsWithText(found, label, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        return found.isEmpty() ? null : found.get(0);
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
    public void asksForNothingElse() throws Exception {
        assertArrayEquals(new String[]{"android.permission.INTERNET", "android.permission.REQUEST_INSTALL_PACKAGES",
                "android.permission.SYSTEM_ALERT_WINDOW", "android.permission.FOREGROUND_SERVICE", "android.permission.FOREGROUND_SERVICE_SPECIAL_USE"},
                app.getPackageManager().getPackageInfo(app.getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions);
    }

    @Test
    public void autoJumpCanBeTurnedOff() throws Exception {
        new Prefs(app).setDefaultPkg(MAPS);
        new Prefs(app).setAutoJump(false);
        ActivityController<CarActivity> c = onCar();
        idle(5000);
        assertNull(next(c.get()));
        tile(c.get(), "打开谷歌地图").performClick();
        assertNotNull(next(c.get()));
        c.pause().stop();
        assertFalse("手动点开的，按返回要能回到按钮页", c.get().isFinishing());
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
        new Prefs(app).setDefaultPkg(MAPS);
        new Prefs(app).setAutoJump(false);
        Activity a = onCar().get();
        assertEquals(car, Launcher.displayId(a));
        tile(a, "打开谷歌地图").performClick();
        ShadowActivity.IntentForResult r = next(a);
        assertEquals(MAPS, r.intent.getComponent().getPackageName());
        assertEquals(car, launchDisplay(r));
        assertNotEquals(0, r.intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Test
    public void usesCarVersionOnCarOnly() throws Exception {
        new Prefs(app).setDefaultPkg(AMAP);
        new Prefs(app).setAutoJump(false);
        Activity a = onCar().get();
        tile(a, "打开高德地图").performClick();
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

    void allowJump() { Settings.Global.putInt(app.getContentResolver(), CarWith.SWITCH_KEY, 2); }

    /** 跳转一次，返回显示着按钮的服务。 */
    FloatButton floatAfterJump() {
        allowJump();
        ShadowSettings.setCanDrawOverlays(true);
        new Prefs(app).setDefaultPkg(AMAP);
        parked = onCar();
        idle(650);
        assertNotNull(next(parked.get()));
        Intent i = shadowOf((android.app.Application) app).getNextStartedService();
        assertEquals(FloatButton.class.getName(), i.getComponent().getClassName());
        FloatButton f = Robolectric.buildService(FloatButton.class, i).create().startCommand(0, 1).get();
        assertNotNull(JumpLog.report(app, new Prefs(app)), f.button);
        while (nextFrom(f) != null) { } // 清掉跳转本身的记录
        return f;
    }

    ActivityController<CarActivity> parked;

    Intent nextFrom(Context c) { return shadowOf((android.app.Application) app).getNextStartedActivity(); }

    @Test
    public void floatButtonSendsTargetBackToPhone() {
        FloatButton f = floatAfterJump();
        f.button.performClick();
        Intent i = nextFrom(f);
        assertEquals(AMAP, i.getComponent().getPackageName());
        assertEquals("要用打开时的同一个入口", AMAP + ".Car", i.getComponent().getClassName());
        assertEquals(0, i.getIntExtra("displayId", -1));
        assertFalse(shadowOf(f).isStoppedBySelf());
        idle(FloatButton.LINGER_MS + 100);
        assertTrue(shadowOf(f).isStoppedBySelf());
    }

    @Test
    public void floatButtonOpensPageOnLongPressOrSecondTap() {
        FloatButton f = floatAfterJump();
        f.button.performLongClick();
        Intent i = nextFrom(f);
        assertEquals(CarActivity.class.getName(), i.getComponent().getClassName());
        assertTrue(i.getBooleanExtra(AppListActivity.NO_JUMP, false));
        f = floatAfterJump();
        f.button.performClick();
        nextFrom(f);
        f.button.performClick();
        assertEquals(CarActivity.class.getName(), nextFrom(f).getComponent().getClassName());
    }

    /** 同样的像素尺寸，DPI 差很多，按钮占屏比例也要一样大。 */
    @Test
    public void carPageIsBigAtAnyDpi() {
        new Prefs(app).setDefaultPkg(MAPS);
        new Prefs(app).setAutoJump(false);
        for (String q : new String[]{"w960dp-h480dp-land-xhdpi", "w1920dp-h960dp-land-mdpi", "w1280dp-h480dp-land-hdpi", "w480dp-h800dp-port-xhdpi"}) {
            car = ShadowDisplayManager.addDisplay(q);
            Activity a = onCar().get();
            idle(100);
            View root = a.getWindow().getDecorView();
            int shortSide = Math.min(root.getWidth(), root.getHeight());
            ViewGroup t = (ViewGroup) tile(a, "打开谷歌地图");
            assertTrue(q + " 图标太小", t.getChildAt(0).getHeight() >= shortSide * 0.22f);
            assertTrue(q + " 字太小", ((TextView) t.getChildAt(1)).getTextSize() >= shortSide * 0.07f);
            View home = tile(a, "返回主页");
            assertTrue(q + " 按钮太小", Math.min(home.getHeight(), home.getWidth()) >= shortSide * 0.35f);
            assertTrue(q + " 超出屏幕", t.getChildAt(1).getBottom() <= t.getHeight() && t.getChildAt(0).getTop() >= 0);
        }
    }

    @Test
    public void homeTileLeavesAndMovesCoveredAppAway() {
        new Prefs(app).setDefaultPkg(MAPS);
        new Prefs(app).setAutoJump(false);
        Activity a = onCar().get();
        tile(a, "返回主页").performClick();
        assertTrue(a.isFinishing());
        assertNull("下面没压着应用，不用移", next(a));

        Intent maps = app.getPackageManager().getLaunchIntentForPackage(MAPS);
        a = Robolectric.buildActivity(CarActivity.class, new Intent(Launcher.UCAR_ACTION).putExtra(AppListActivity.NO_JUMP, true)
                .putExtra(AppListActivity.BELOW, maps), android.app.ActivityOptions.makeBasic().setLaunchDisplayId(car).toBundle()).setup().get();
        tile(a, "返回主页").performClick();
        ShadowActivity.IntentForResult r = next(a);
        assertEquals(MAPS, r.intent.getComponent().getPackageName());
        assertTrue(a.isFinishing());
    }

    @Test
    public void noJumpPageDoesNotJump() throws Exception {
        allowJump();
        new Prefs(app).setDefaultPkg(MAPS);
        Activity a = Robolectric.buildActivity(CarActivity.class, new Intent(Launcher.UCAR_ACTION).putExtra(AppListActivity.NO_JUMP, true),
                android.app.ActivityOptions.makeBasic().setLaunchDisplayId(car).toBundle()).setup().get();
        idle(3000);
        assertNull(next(a));
        assertNotNull(tile(a, "打开谷歌地图"));
    }

    @Test
    public void floatButtonCanBeDragged() {
        FloatButton f = floatAfterJump();
        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) f.button.getLayoutParams();
        int x = lp.x, y = lp.y;
        touch(f.button, MotionEvent.ACTION_DOWN, 30, 30);
        touch(f.button, MotionEvent.ACTION_MOVE, 330, 130);
        touch(f.button, MotionEvent.ACTION_UP, 330, 130);
        lp = (WindowManager.LayoutParams) f.button.getLayoutParams();
        assertEquals(x + 300, lp.x);
        assertEquals(y + 100, lp.y);
        assertNull("拖动不能当成点击", nextFrom(f));
    }

    @Test
    @Config(sdk = 34)
    public void floatButtonLooksRight() throws Exception {
        View v = floatAfterJump().button;
        int size = v.getLayoutParams().width;
        v.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, size, size);
        Bitmap b = Bitmap.createBitmap(size * 2, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0xFFE8EAED);
        v.draw(c);
        c.translate(size, 0);
        c.drawColor(0xFFE8EAED);
        Paint dark = new Paint();
        dark.setColor(0xFF202124);
        c.drawRect(0, 0, size, size, dark);
        v.draw(c);
        try (OutputStream o = new FileOutputStream("build/shots/float.png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    void touch(View v, int action, float x, float y) {
        MotionEvent e = MotionEvent.obtain(0, 10, action, x, y, 0);
        v.dispatchTouchEvent(e);
        idle(1);
    }

    @Test
    public void staysBehindWithFloatButtonAndJumpsAgainNextTime() {
        floatAfterJump();
        idle(900);
        CarActivity a = parked.get();
        // 系统不让退后时要关闭自己，两种都不能挡在前面。
        assertTrue(a.isFinishing() || shadowOf(a).isTaskMovedToBack());
        if (a.isFinishing()) return;
        parked.pause().stop();
        assertFalse(a.isFinishing());
        parked.restart().start().resume();
        idle(650);
        assertNotNull("再点开要重新跳转", next(a));
    }

    @Test
    public void noFloatButtonWithoutPermissionOrWhenOff() {
        allowJump();
        new Prefs(app).setDefaultPkg(MAPS);
        ShadowSettings.setCanDrawOverlays(false);
        onCar();
        idle(1600);
        assertNull(shadowOf((android.app.Application) app).getNextStartedService());
        ShadowSettings.setCanDrawOverlays(true);
        new Prefs(app).setFloatButton(false);
        onCar();
        idle(1600);
        assertNull(shadowOf((android.app.Application) app).getNextStartedService());
    }

    @Test
    public void jumpsThenGetsOutOfTheWay() {
        allowJump();
        new Prefs(app).setDefaultPkg(MAPS);
        Activity a = onCar().get();
        idle(500);
        assertNull("画面还没稳定，不能跳", next(a));
        idle(200);
        ShadowActivity.IntentForResult r = next(a);
        assertEquals(MAPS, r.intent.getComponent().getPackageName());
        assertEquals(car, launchDisplay(r));
        assertFalse(a.isFinishing());
        idle(900);
        assertTrue("即使没被盖住，也要自己让开", a.isFinishing());
    }

    @Test
    public void leavesAtOnceWhenCovered() {
        allowJump();
        new Prefs(app).setDefaultPkg(MAPS);
        ActivityController<CarActivity> c = onCar();
        idle(650);
        assertNotNull(next(c.get()));
        c.pause();
        assertTrue(c.get().isFinishing());
    }

    @Test
    public void waitsForCarWithToSettleTheScreen() {
        allowJump();
        new Prefs(app).setDefaultPkg(MAPS);
        ActivityController<CarActivity> c = onCar();
        for (int i = 0; i < 3; i++) {
            idle(400);
            assertNull("画面刚变过，要重新等", next(c.get()));
            android.content.res.Configuration cfg = new android.content.res.Configuration(c.get().getResources().getConfiguration());
            cfg.densityDpi += 40;
            c.get().onConfigurationChanged(cfg);
        }
        idle(900);
        assertNotNull("但不能一直等下去", next(c.get()));
    }

    @Test
    public void tappingOpenAlsoLeaves() throws Exception {
        allowJump();
        new Prefs(app).setDefaultPkg(MAPS);
        new Prefs(app).setAutoJump(false);
        Activity a = onCar().get();
        tile(a, "打开谷歌地图").performClick();
        assertNotNull(next(a));
        idle(900);
        assertTrue(a.isFinishing());
    }

    @Test
    public void stopsWhenRelaunchedOverAndOver() throws Exception {
        allowJump();
        new Prefs(app).setDefaultPkg(MAPS);
        for (int i = 0; i < 3; i++) {
            Activity a = onCar().get();
            idle(1600);
            assertNotNull(next(a));
        }
        Activity a = onCar().get();
        idle(1600);
        assertNull(next(a));
        assertFalse(a.isFinishing());
        assertNotNull(tile(a, "打开谷歌地图"));
    }

    @Test
    public void logTellsWhatHappened() {
        allowJump();
        new Prefs(app).setDefaultPkg(MAPS);
        onCar();
        idle(1600);
        String r = JumpLog.report(app, new Prefs(app));
        for (String s : new String[]{"在车机上打开", "打开 " + MAPS, "关闭自己", "屏幕" + car, "dpi", "已开启"}) assertTrue(s + "\n" + r, r.contains(s));
    }

    @Test
    public void showsButtonsWhenJumpDoesNotHappen() throws Exception {
        new Prefs(app).setDefaultPkg(MAPS);
        Activity a = onCar().get();
        assertNull(tile(a, "返回主页"));
        idle(5000);
        assertNotNull(tile(a, "打开谷歌地图"));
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
    public void asksForTargetWhenUninstalled() throws Exception {
        new Prefs(app).setDefaultPkg("gone.app");
        Activity a = onCar().get();
        idle(5000);
        assertNull(next(a));
        assertNull(tile(a, "打开"));
        assertNotNull(tile(a, "返回主页"));
    }

    @Test
    public void readsSwitch() {
        assertFalse(CarWith.jumpAllowed(app));
        Settings.Global.putInt(app.getContentResolver(), CarWith.SWITCH_KEY, 2);
        assertTrue(CarWith.jumpAllowed(app));
    }

    @Test
    public void screenshotCar() throws Exception {
        shoot(onCar().get(), "car-empty");
        new Prefs(app).setDefaultPkg(MAPS);
        allowJump();
        new Prefs(app).setAutoJump(false);
        shoot(onCar().get(), "car");
        RuntimeEnvironment.setQualifiers("+night");
        shoot(onCar().get(), "car-dark");
        RuntimeEnvironment.setQualifiers("+notnight");
        new Prefs(app).setAutoJump(true);
        shoot(onCar().get(), "jump");
    }

    @Test
    @Config(sdk = 36, qualifiers = "w400dp-h860dp-port-xhdpi")
    public void screenshotPhone() throws Exception { shootPhone(""); }

    @Test
    @Config(sdk = 36, qualifiers = "w400dp-h860dp-port-night-xhdpi")
    public void screenshotPhoneDark() throws Exception { shootPhone("-dark"); }

    static Pager pager(Activity a) {
        return (Pager) ((ViewGroup) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0);
    }

    /** 从 x1 滑到 x2；{@code up} 为 false 时手指停在原处不松开。 */
    static void swipe(Activity a, float x1, float x2, float dy, int ms, boolean up) {
        View v = a.getWindow().getDecorView();
        long t = android.os.SystemClock.uptimeMillis();
        float y = v.getHeight() * 0.9f - 200;
        for (int i = 0; i <= 10; i++) {
            MotionEvent e = MotionEvent.obtain(t, t + ms * i / 10, i == 0 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_MOVE,
                    x1 + (x2 - x1) * i / 10, y + dy * i / 10, 0);
            v.dispatchTouchEvent(e);
        }
        if (up) v.dispatchTouchEvent(MotionEvent.obtain(t, t + ms, MotionEvent.ACTION_UP, x2, y + dy, 0));
    }

    @Test
    public void tabsSlideSmoothly() {
        PhoneActivity a = Robolectric.setupActivity(PhoneActivity.class);
        idle(50);
        Pager p = pager(a);
        float w = p.getWidth();
        assertTrue(w > 0);
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16));
        a.phone.open(1);
        float last = w;
        int between = 0;
        for (int i = 0; i < 40; i++) {
            idle(16);
            float x = p.getChildAt(1).getTranslationX();
            assertTrue("只能往一个方向走", x <= last);
            if (x > 1 && x < w - 1) between++;
            last = x;
        }
        assertTrue("途中应有很多帧，实际 " + between, between > 8);
        idle(600);
        assertEquals(0, p.getChildAt(1).getTranslationX(), 0.5f);
        assertEquals(View.INVISIBLE, p.getChildAt(0).getVisibility());
    }

    @Test
    public void openingPickerMidSwipeIsSafe() {
        PhoneActivity a = Robolectric.setupActivity(PhoneActivity.class);
        idle(50);
        swipe(a, 700, 380, 0, 600, false);
        a.phone.pick();
        idle(600);
        assertNotNull("要停在选应用页", grid(a.getWindow().getDecorView()));
        a.onBackPressed();
        idle(600);
        assertEquals(0, a.phone.tab);
    }

    static android.app.AlertDialog typeDialog() { return (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog(); }

    /** 在类型弹窗里选第 i 个，-1 是用自动分好的那个。 */
    static void pickType(int i) {
        android.widget.ListView list = typeDialog().getListView();
        int at = i < 0 ? list.getCheckedItemPosition() : i;
        list.performItemClick(list.getAdapter().getView(at, null, list), at, at);
        idle(100);
    }

    static void category(String pkg, int category) throws Exception {
        shadowOf(app().getPackageManager()).getInternalMutablePackageInfo(pkg).applicationInfo.category = category;
    }

    static android.app.Application app() { return org.robolectric.RuntimeEnvironment.getApplication(); }

    @Test
    public void guessesTypeAndKeepsVideoParked() throws Exception {
        assertEquals(AppType.OTHER, AppType.guess(app, MAPS));
        IntentFilter geo = new IntentFilter(Intent.ACTION_VIEW);
        geo.addDataScheme("geo");
        add(MAPS, MAPS + ".Geo", "谷歌地图", geo);
        assertEquals("能打开坐标的是地图", AppType.MAP, AppType.guess(app, MAPS));
        category(MAPS, ApplicationInfo.CATEGORY_AUDIO);
        assertEquals("应用自己的声明优先", AppType.MUSIC, AppType.guess(app, MAPS));

        PhoneActivity a = Robolectric.setupActivity(PhoneActivity.class);
        a.phone.open(4);
        idle(600);
        click(a, MAPS);
        assertEquals(4, typeDialog().getListView().getCount());
        assertEquals(1, typeDialog().getListView().getCheckedItemPosition());
        typeDialog().dismiss();
        category(MAPS, ApplicationInfo.CATEGORY_VIDEO);
        click(a, MAPS);
        assertEquals("视频应用只能是视频", 1, typeDialog().getListView().getCount());
    }

    /** 点选应用、保存，等后台脚本跑完，返回弹窗里的报错，没有报错时为 null。 */
    static String saveRoot(PhoneActivity a, String... pkgs) throws Exception {
        org.robolectric.shadows.ShadowDialog.reset();
        a.phone.open(4);
        idle(600);
        for (String p : pkgs) {
            click(a, p);
            if (new Prefs(app()).rootApps(app()).containsKey(p)) typeDialog().getButton(android.content.DialogInterface.BUTTON_NEUTRAL).performClick();
            else pickType(-1);
            idle(50);
        }
        org.robolectric.shadows.ShadowDialog.reset();
        java.util.ArrayList<View> found = new java.util.ArrayList<>();
        a.getWindow().getDecorView().findViewsWithText(found, "保存", View.FIND_VIEWS_WITH_TEXT);
        android.widget.TextView save = null;
        for (View v : found) if ("保存".contentEquals(((android.widget.TextView) v).getText())) save = (android.widget.TextView) v;
        save.performClick();
        assertFalse("保存时不能重复点", save.isEnabled());
        android.app.AlertDialog d = null;
        for (int i = 0; i < 200 && save.isAttachedToWindow() && d == null; i++) {
            Thread.sleep(25);
            idle(20);
            d = (android.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        }
        return d == null ? null : shadowOf(d).getMessage().toString();
    }

    /** 用真正的脚本，只把 CarWith 的缓存换成临时目录。 */
    @Test
    public void rootListIsWrittenAndRestored() throws Exception {
        java.util.List<String> su = RootList.su;
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("carwith"), cache = dir.resolve("c");
        java.nio.file.Files.createDirectory(cache);
        String key = "4a4703f7413fb79316824c1c93f7b585";
        String original = "{\"code\":\"200\",\"data\":{\"appWhiteList\":[{\"packageName\":\"com.example.old\"}]}}";
        java.nio.file.Path list = cache.resolve(key + ".0");
        java.nio.file.Files.write(cache.resolve("journal"), ("libcore.io.DiskLruCache\n1\n1\n1\n\nCLEAN " + key + " 9\n").getBytes());
        PhoneActivity a = Robolectric.setupActivity(PhoneActivity.class);
        try {
            RootList.su = java.util.Arrays.asList("env", "T_CACHE=" + cache, "T_DIR=" + dir.resolve("d"), "sh", "-c");
            String error = saveRoot(a, MAPS);
            assertTrue(error, error.startsWith("没找到 CarWith 的名单缓存"));
            assertTrue("失败时不能记成已加入", new Prefs(app).rootApps(app).isEmpty());

            java.nio.file.Files.write(list, original.getBytes());
            a.onBackPressed();
            assertNull(saveRoot(a, MAPS));
            assertEquals(java.util.Collections.singletonMap(MAPS, AppType.OTHER), new Prefs(app).rootApps(app));
            String now = new String(java.nio.file.Files.readAllBytes(list));
            org.json.JSONArray apps = new org.json.JSONObject(now).getJSONObject("data").getJSONArray("appWhiteList");
            assertEquals(2, apps.length());
            assertEquals(MAPS, apps.getJSONObject(0).getString("packageName"));
            assertEquals("不能是视频类，否则行车时不让用", 17, apps.getJSONObject(0).getInt("appCategory"));
            assertTrue(new String(java.nio.file.Files.readAllBytes(cache.resolve("journal"))).contains("CLEAN " + key + " " + now.length() + "\n"));

            assertNull("再点一次是取消", saveRoot(a, MAPS));
            assertTrue(new Prefs(app).rootApps(app).isEmpty());
            assertEquals(original, new String(java.nio.file.Files.readAllBytes(list)));
        } finally {
            RootList.su = su;
        }
    }

    @Test
    public void explainsWhenThereIsNoRoot() throws Exception {
        java.util.List<String> su = RootList.su;
        PhoneActivity a = Robolectric.setupActivity(PhoneActivity.class);
        try {
            RootList.su = java.util.Arrays.asList("/no/such/su", "-c");
            assertTrue(saveRoot(a, MAPS).contains("没有 Root"));
            a.onBackPressed();
            RootList.su = java.util.Arrays.asList("sh", "-c", "echo Permission denied; exit 1");
            assertTrue(saveRoot(a, MAPS).contains("没有拿到 Root 权限"));
            assertTrue(new Prefs(app).rootApps(app).isEmpty());
        } finally {
            RootList.su = su;
        }
    }

    @Test
    public void swipingChangesPage() {
        PhoneActivity a = Robolectric.setupActivity(PhoneActivity.class);
        idle(50);
        float w = pager(a).getWidth();
        swipe(a, w * 0.9f, w * 0.2f, 0, 600, true);
        idle(600);
        assertEquals(1, a.phone.tab);
        swipe(a, w * 0.6f, w * 0.5f, 0, 2000, true);
        idle(600);
        assertEquals("拖一点点要弹回来", 1, a.phone.tab);
        assertEquals(0, pager(a).getChildAt(1).getTranslationX(), 0.5f);
        swipe(a, w * 0.5f, w * 0.45f, -300, 300, true);
        idle(600);
        assertEquals("上下滚动不能翻页", 1, a.phone.tab);
        swipe(a, w * 0.2f, w * 0.9f, 0, 600, true);
        idle(600);
        assertEquals(0, a.phone.tab);
        swipe(a, w * 0.2f, w * 0.9f, 0, 600, true);
        idle(600);
        assertEquals("第一页再往右滑不动", 0, a.phone.tab);
    }

    void shootPhone(String suffix) throws Exception {
        PackageInfo cw = new PackageInfo();
        cw.packageName = CarWith.PKG;
        cw.versionName = "4.0.23";
        shadowOf(app.getPackageManager()).installPackage(cw);
        PhoneActivity a = Robolectric.setupActivity(PhoneActivity.class);
        shoot(a, "phone-empty" + suffix);
        new Prefs(app).setDefaultPkg(MAPS);
        Settings.Global.putInt(app.getContentResolver(), CarWith.SWITCH_KEY, 2);
        idle(100);
        swipe(a, 700, 380, 0, 600, false);
        shoot(a, "phone-sliding" + suffix);
        a.phone.open(0);
        a.phone.refresh();
        idle(600);
        String[] names = {"home", "settings", "about", "picker"};
        for (int i = 0; i < 4; i++) {
            a.phone.open(i);
            idle(600);
            if (i == 3) loaded(a);
            shoot(a, "phone-" + names[i] + suffix);
            if (i == 3) {
                a.phone.open(4);
                idle(600);
                click(a, MAPS);
                pickType(0);
                shoot(a, "phone-root" + suffix);
            }
            if (i == 2) {
                View page = pager(a).getChildAt(2);
                page.scrollTo(0, 150);
                shoot(a, "phone-scrolled" + suffix);
            }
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
        int[] done = {-1};
        PixelCopy.request(a.getWindow(), b, r -> done[0] = r, new android.os.Handler(android.os.Looper.getMainLooper()));
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(PixelCopy.SUCCESS, done[0]);
        save(b, name);
    }

    static void save(Bitmap b, String name) throws Exception {
        new File("build/shots").mkdirs();
        try (OutputStream o = new FileOutputStream("build/shots/" + name + ".png")) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }
}
