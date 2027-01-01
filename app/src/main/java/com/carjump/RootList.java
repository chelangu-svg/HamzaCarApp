package com.carjump;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 用 root 把应用加进 CarWith 自己的名单，实际工作由 assets 里的脚本完成。 */
final class RootList {
    private static final String SCRIPT = "carwith-root.sh";
    static List<String> su = Arrays.asList("su", "-c");

    private RootList() { }

    /** 让名单里只留这些应用，空的就全部还原。会等用户授权，要放在后台线程。成功返回 null，否则返回原因。 */
    static String apply(Context c, Map<String, AppType> apps) {
        StringBuilder args = new StringBuilder(apps.isEmpty() ? "off" : "set");
        apps.forEach((pkg, type) -> args.append(' ').append(pkg).append('=').append(type.name().toLowerCase(Locale.ROOT)));
        String[] said = new String[1];
        return run(c, args.toString(), said);
    }

    /** 车机屏幕和画面的尺寸，用来排查显示不满。 */
    static String diag(Context c) {
        String[] said = new String[1];
        String error = run(c, "diag", said);
        return error == null ? said[0] : error;
    }

    private static String run(Context c, String args, String[] output) {
        try {
            File script = new File(c.getFilesDir(), SCRIPT);
            try (InputStream in = c.getAssets().open(SCRIPT); OutputStream out = Files.newOutputStream(script.toPath())) {
                copy(in, out);
            }
            List<String> cmd = new ArrayList<>(su);
            cmd.add("sh " + script + " " + args);
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            p.getOutputStream().close();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            copy(p.getInputStream(), out);
            String said = out.toString("UTF-8").trim();
            output[0] = said;
            if (p.waitFor() == 0) return null;
            int at = said.lastIndexOf("失败：");
            if (at >= 0) return said.substring(at + 3);
            return "没有拿到 Root 权限。请在 Root 管理器里允许 HamzaCarApp。" + (said.isEmpty() ? "" : "\n\n" + said);
        } catch (IOException e) {
            return "这台手机没有 Root，或 Root 管理器没有允许 HamzaCarApp。";
        } catch (InterruptedException e) {
            return "被中断了，请再试一次。";
        }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
    }
}
