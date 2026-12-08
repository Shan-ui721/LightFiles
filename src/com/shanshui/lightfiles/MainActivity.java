package com.shanshui.lightfiles;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends Activity {

    private WebView webView;
    private static final String ROOT = "/storage/emulated/0";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.TRANSPARENT);
        webView.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF08101E, 0xFF100A1C, 0xFF06100C}));
        setContentView(webView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setTextZoom(100);

        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());
        webView.addJavascriptInterface(new Bridge(), "Native");
        webView.loadUrl("file:///android_asset/index.html");
    }

    /* ---------------- 权限 ---------------- */

    private boolean hasAllFiles() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                return Environment.isExternalStorageManager();
            }
            return checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) {
            return false;
        }
    }

    private void askAllFiles() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } else {
                requestPermissions(
                        new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE,
                                android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 4001);
            }
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            } catch (Exception e2) {
                toast("请在系统设置里手动开启权限");
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] p, int[] r) {
        if (req == 4001) {
            eval("window.__perm&&window.__perm()");
            return;
        }
        super.onRequestPermissionsResult(req, p, r);
    }

    /* ---------------- 文件操作 ---------------- */

    private static final String[] EXCL = new String[]{
            "Android/data", "Android/obb"
    };

    private String list(String path) {
        JSONObject out = new JSONObject();
        try {
            if (path == null || path.length() == 0) path = ROOT;
            File dir = new File(path);
            if (!dir.exists() || !dir.isDirectory()) {
                out.put("error", "not_dir");
                return out.toString();
            }
            out.put("path", dir.getAbsolutePath());
            String par = dir.getParent();
            out.put("parent", par == null ? dir.getAbsolutePath() : par);

            File[] fs = dir.listFiles();
            List<File> list = new ArrayList<>();
            if (fs != null) {
                for (File f : fs) {
                    // 隐藏 Android/data、Android/obb（系统限制，指进去也是空的）
                    String abs = f.getAbsolutePath();
                    boolean skip = false;
                    for (String ex : EXCL) {
                        if (abs.endsWith("/" + ex)) { skip = true; break; }
                    }
                    if (!skip) list.add(f);
                }
            }
            Collections.sort(list, new Comparator<File>() {
                public int compare(File a, File b) {
                    if (a.isDirectory() != b.isDirectory())
                        return a.isDirectory() ? -1 : 1;
                    return a.getName().compareToIgnoreCase(b.getName());
                }
            });

            JSONArray arr = new JSONArray();
            int count = 0;
            for (File f : list) {
                if (count++ >= 800) break;
                JSONObject o = new JSONObject();
                o.put("n", f.getName());
                o.put("d", f.isDirectory());
                o.put("s", f.isDirectory() ? 0 : f.length());
                o.put("t", f.lastModified());
                o.put("h", f.isHidden());
                o.put("p", f.getAbsolutePath());
                o.put("r", f.canRead());
                o.put("w", f.canWrite());
                arr.put(o);
            }
            out.put("items", arr);
        } catch (Exception e) {
            try { out.put("error", "list_failed"); } catch (Exception e2) { }
        }
        return out.toString();
    }

    private boolean del(String path) {
        try {
            File f = new File(path);
            if (!f.exists()) return false;
            return deleteRec(f);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean deleteRec(File f) {
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File c : fs) if (!deleteRec(c)) return false;
        }
        return f.delete();
    }

    private boolean rename(String src, String name) {
        try {
            File a = new File(src);
            File b = new File(a.getParentFile(), name);
            if (b.exists()) return false;
            return a.renameTo(b);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean mkdir(String parent, String name) {
        try {
            File d = new File(parent, name);
            if (d.exists()) return false;
            return d.mkdirs();
        } catch (Exception e) {
            return false;
        }
    }

    private boolean copyTo(String src, String dstDir) {
        try {
            File s = new File(src);
            File d = new File(dstDir, s.getName());
            if (d.exists()) {
                String base = s.getName();
                int dot = base.lastIndexOf('.');
                String stem = dot > 0 ? base.substring(0, dot) : base;
                String ext = dot > 0 ? base.substring(dot) : "";
                int n = 1;
                while (d.exists()) {
                    d = new File(dstDir, stem + " (" + n + ")" + ext);
                    n++;
                    if (n > 200) return false;
                }
            }
            return copyRec(s, d);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean copyRec(File s, File d) {
        try {
            if (s.isDirectory()) {
                if (!d.mkdirs()) return false;
                File[] fs = s.listFiles();
                if (fs != null) for (File c : fs) if (!copyRec(c, new File(d, c.getName()))) return false;
                return true;
            }
            java.io.FileInputStream in = new java.io.FileInputStream(s);
            java.io.FileOutputStream out = new java.io.FileOutputStream(d);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            out.close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean moveTo(String src, String dstDir) {
        try {
            File s = new File(src);
            File d = new File(dstDir, s.getName());
            if (d.exists()) return false;
            if (s.renameTo(d)) return true;
            if (copyRec(s, d)) { deleteRec(s); return true; }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private void openFile(String path) {
        try {
            File f = new File(path);
            String mime = guessMime(f.getName());
            Intent i = new Intent(Intent.ACTION_VIEW);
            Uri u = Uri.fromFile(f);
            i.setDataAndType(u, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            toast("没有能打开它的应用");
        }
    }

    private static String guessMime(String n) {
        String l = n.toLowerCase();
        if (l.endsWith(".mp4") || l.endsWith(".mkv")) return "video/*";
        if (l.endsWith(".mp3") || l.endsWith(".flac") || l.endsWith(".ogg")) return "audio/*";
        if (l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".png")
                || l.endsWith(".webp") || l.endsWith(".gif")) return "image/*";
        if (l.endsWith(".pdf")) return "application/pdf";
        if (l.endsWith(".txt") || l.endsWith(".log") || l.endsWith(".md")) return "text/plain";
        if (l.endsWith(".json")) return "application/json";
        if (l.endsWith(".apk")) return "application/vnd.android.package-archive";
        if (l.endsWith(".html") || l.endsWith(".htm")) return "text/html";
        if (l.endsWith(".zip")) return "application/zip";
        if (l.endsWith(".jar")) return "application/java-archive";
        return "*/*";
    }

    private String storage() {
        JSONObject o = new JSONObject();
        try {
            StatFs st = new StatFs(ROOT);
            long total = st.getTotalBytes();
            long free = st.getAvailableBytes();
            o.put("total", total);
            o.put("free", free);
            o.put("used", total - free);
        } catch (Exception e) {
            try { o.put("error", "stat_failed"); } catch (Exception e2) { }
        }
        return o.toString();
    }

    private String detail(String path) {
        JSONObject o = new JSONObject();
        try {
            File f = new File(path);
            if (!f.exists()) { o.put("error", "missing"); return o.toString(); }
            o.put("n", f.getName());
            o.put("p", f.getAbsolutePath());
            o.put("d", f.isDirectory());
            o.put("t", f.lastModified());
            o.put("sz", f.isDirectory() ? dirSize(f, 4) : f.length());
            o.put("r", f.canRead());
            o.put("w", f.canWrite());
            if (f.isDirectory()) {
                File[] fs = f.listFiles();
                o.put("cnt", fs == null ? 0 : fs.length);
            }
        } catch (Exception e) {
            try { o.put("error", "detail_failed"); } catch (Exception e2) { }
        }
        return o.toString();
    }

    /** 目录大小，最多下钻 depth 层，避免卡死 */
    private long dirSize(File d, int depth) {
        if (depth <= 0) return 0;
        long t = 0;
        File[] fs = d.listFiles();
        if (fs == null) return 0;
        if (fs.length > 300) return 0;
        for (File f : fs) {
            if (f.isDirectory()) t += dirSize(f, depth - 1);
            else t += f.length();
        }
        return t;
    }

    /* ---------------- 工具 ---------------- */

    private void eval(String js) {
        try { webView.evaluateJavascript(js, null); } catch (Exception e) { }
    }

    private void toast(final String m) {
        runOnUiThread(new Runnable() {
            public void run() {
                Toast.makeText(MainActivity.this, m, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onBackPressed() {
        eval("window.__back&&window.__back()");
    }

    /* ---------------- JS 桥 ---------------- */

    public class Bridge {

        @JavascriptInterface
        public boolean hasPerm() { return hasAllFiles(); }

        @JavascriptInterface
        public void askPerm() {
            runOnUiThread(new Runnable() { public void run() { askAllFiles(); } });
        }

        @JavascriptInterface
        public String root() { return ROOT; }

        @JavascriptInterface
        public String list(String path) { return MainActivity.this.list(path); }

        @JavascriptInterface
        public String detail(String path) { return MainActivity.this.detail(path); }

        @JavascriptInterface
        public String storage() { return MainActivity.this.storage(); }

        @JavascriptInterface
        public boolean del(String path) { return MainActivity.this.del(path); }

        @JavascriptInterface
        public boolean rename(String src, String name) { return MainActivity.this.rename(src, name); }

        @JavascriptInterface
        public boolean mkdir(String parent, String name) { return MainActivity.this.mkdir(parent, name); }

        @JavascriptInterface
        public boolean copyTo(String src, String dstDir) { return MainActivity.this.copyTo(src, dstDir); }

        @JavascriptInterface
        public boolean moveTo(String src, String dstDir) { return MainActivity.this.moveTo(src, dstDir); }

        @JavascriptInterface
        public void open(String path) {
            final String p = path;
            runOnUiThread(new Runnable() { public void run() { openFile(p); } });
        }

        @JavascriptInterface
        public void exit() {
            runOnUiThread(new Runnable() {
                public void run() { finish(); }
            });
        }

        @JavascriptInterface
        public void toast(String m) { MainActivity.this.toast(m); }
    }
}
