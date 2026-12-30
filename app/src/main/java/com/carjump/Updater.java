package com.carjump;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.net.Uri;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;

/** 查询 GitHub 最新版，在应用内下载，核对签名后交给系统安装界面。只在用户点击时联网。 */
final class Updater {
    static final class Release {
        final String version, apk;
        final long size;
        Release(String version, String apk, long size) { this.version = version; this.apk = apk; this.size = size; }
    }

    private static final long MAX_APK = 100L << 20;

    private final AppListActivity a;
    private String note = "当前版本 " + BuildConfig.VERSION_NAME, action = "检查";
    private boolean busy;
    private Release found;
    private File ready;
    private TextView[] views;

    Updater(AppListActivity a) { this.a = a; }

    void bind(TextView[] noteAndAction) {
        views = noteAndAction;
        set(note, action);
    }

    private void set(String note, String action) {
        this.note = note;
        this.action = action;
        if (views == null) return;
        views[0].setText(note);
        views[1].setText(busy ? action : action + " ›");
    }

    private void post(Runnable r) { a.main.post(r); }

    void click() {
        if (busy) return;
        if (ready != null) install();
        else if (found != null) download();
        else check();
    }

    private void check() {
        busy = true;
        set("正在连接 GitHub", "检查中…");
        run(() -> {
            Release r = latest();
            post(() -> {
                busy = false;
                if (r == null) set("还没有发布任何版本", "检查");
                else if (!isNewer(r.version, BuildConfig.VERSION_NAME)) set("已是最新版本 " + BuildConfig.VERSION_NAME, "检查");
                else {
                    found = r;
                    set("有新版本 " + r.version + "，当前 " + BuildConfig.VERSION_NAME, "下载");
                }
            });
        }, "检查失败，请确认手机能访问 GitHub 后重试", "检查");
    }

    private void download() {
        busy = true;
        set("正在下载 " + found.version, "0%");
        run(() -> {
            File f = new File(a.getCacheDir(), "update.apk");
            fetch(found, f);
            String problem = verify(a, f);
            post(() -> {
                busy = false;
                if (problem != null) {
                    f.delete();
                    set(problem, "重试");
                } else {
                    ready = f;
                    set("新版本 " + found.version + " 已下载", "安装");
                    install();
                }
            });
        }, "下载失败，请检查网络后重试", "重试");
    }

    private interface Job { void run() throws Exception; }

    private void run(Job job, String failure, String retry) {
        a.io.execute(() -> {
            try {
                job.run();
            } catch (Exception e) {
                post(() -> { busy = false; set(failure, retry); });
            }
        });
    }

    // ---------------------------------------------------------------- 网络

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(20_000);
        c.setRequestProperty("User-Agent", "HamzaCarApp");
        return c;
    }

    private static Release latest() throws IOException, JSONException {
        HttpURLConnection c = open("https://api.github.com/repos/" + BuildConfig.REPO + "/releases/latest");
        try {
            int code = c.getResponseCode();
            if (code == 404) return null;
            if (code != 200) throw new IOException("HTTP " + code);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            try (InputStream in = c.getInputStream()) {
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
            return parse(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } finally {
            c.disconnect();
        }
    }

    /** 下载地址由仓库名、标签和文件名拼出，不直接用服务器返回的网址。 */
    static Release parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        String tag = o.getString("tag_name");
        JSONArray assets = o.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject f = assets.getJSONObject(i);
            String name = f.getString("name");
            if (!name.endsWith(".apk") || !tag.matches("[A-Za-z0-9._-]+") || !name.matches("[A-Za-z0-9._-]+")) continue;
            return new Release(tag.replaceFirst("^v", ""),
                    "https://github.com/" + BuildConfig.REPO + "/releases/download/" + tag + "/" + name, f.getLong("size"));
        }
        throw new JSONException("no apk");
    }

    private void fetch(Release r, File to) throws IOException {
        if (r.size <= 0 || r.size > MAX_APK) throw new IOException("size " + r.size);
        HttpURLConnection c = open(r.apk);
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[16384];
            long done = 0;
            int shown = 0;
            for (int n; (n = in.read(buf)) > 0; ) {
                done += n;
                if (done > r.size) throw new IOException("too long");
                out.write(buf, 0, n);
                int percent = (int) (done * 100 / r.size);
                if (percent != shown) {
                    shown = percent;
                    post(() -> { if (busy) set("正在下载 " + r.version, percent + "%"); });
                }
            }
            if (done != r.size) throw new IOException("incomplete");
        } finally {
            c.disconnect();
        }
    }

    /** 逐段按数字比较，1.10 比 1.9 新，1.1 与 1.1.0 相同。 */
    static boolean isNewer(String candidate, String current) {
        String[] x = candidate.split("[.-]"), y = current.split("[.-]");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int d = Integer.compare(part(x, i), part(y, i));
            if (d != 0) return d > 0;
        }
        return false;
    }

    private static int part(String[] v, int i) {
        try {
            return i < v.length ? Integer.parseInt(v[i]) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ---------------------------------------------------------------- 核对和安装

    /** 包名、签名必须与当前应用一致，版本不能更旧。没问题返回 null。 */
    static String verify(Context c, File apk) throws PackageManager.NameNotFoundException {
        PackageManager pm = c.getPackageManager();
        // Android 10 读安装包时，只有带上旧的 GET_SIGNATURES 才会解析签名。
        int flags = PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_SIGNATURES;
        PackageInfo mine = pm.getPackageInfo(c.getPackageName(), flags);
        PackageInfo theirs = pm.getPackageArchiveInfo(apk.getPath(), flags);
        if (theirs == null) return "下载的文件不完整，请重试";
        return problem(mine.packageName, signers(mine), mine.getLongVersionCode(),
                theirs.packageName, signers(theirs), theirs.getLongVersionCode());
    }

    static String problem(String pkg, Signature[] sig, long code, String newPkg, Signature[] newSig, long newCode) {
        if (!pkg.equals(newPkg)) return "下载的不是本应用，已删除";
        if (sig == null || newSig == null || sig.length == 0
                || !new HashSet<>(Arrays.asList(sig)).equals(new HashSet<>(Arrays.asList(newSig)))) {
            return "签名不一致，已删除";
        }
        return newCode < code ? "下载的版本更旧，已删除" : null;
    }

    private static Signature[] signers(PackageInfo p) {
        SigningInfo s = p.signingInfo;
        return s == null ? null : s.getApkContentsSigners();
    }

    private void install() {
        if (!a.getPackageManager().canRequestPackageInstalls()) {
            set("请允许本应用安装更新，返回后再点安装", "安装");
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        busy = true;
        set("正在打开安装界面", "请稍候");
        File f = ready;
        run(() -> {
            PackageInstaller pi = a.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(a.getPackageName());
            int id = pi.createSession(p);
            try (PackageInstaller.Session s = pi.openSession(id)) {
                try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite("apk", 0, f.length())) {
                    byte[] buf = new byte[65536];
                    for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                    s.fsync(out);
                }
                // 系统要往这个 Intent 里填结果，所以必须可变；目标是写死的本应用接收器。
                int flags = PendingIntent.FLAG_UPDATE_CURRENT
                        | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                s.commit(PendingIntent.getBroadcast(a, id, new Intent(a, Result.class), flags).getIntentSender());
            }
            post(() -> { busy = false; set("在系统界面确认安装", "安装"); });
        }, "没能打开安装界面，请重试", "安装");
    }

    public static final class Result extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else if (status != PackageInstaller.STATUS_SUCCESS && status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                Toast.makeText(c, "安装失败：" + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), Toast.LENGTH_LONG).show();
            }
        }
    }
}
