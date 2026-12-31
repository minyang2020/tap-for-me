package com.tapforme.assistant;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * In-app update: asks the public GitHub Releases API for the newest release of this project,
 * downloads its APK into app-private storage, checks that it is the same app signed with the same
 * key and newer than the installed version, and hands it to the system installer. Nothing is
 * installed silently; the user still confirms in the system dialog.
 */
public class UpdateManager {
    public static final String REPO = "minyang2020/tap-for-me";
    public static final String API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String UA = "TapForMe-Android";

    public static class Info {
        public boolean ok = false;
        public boolean available = false;
        public String error = "";
        public String tag = "";
        public String name = "";
        public String notes = "";
        public String assetName = "";
        public String downloadUrl = "";
        public long assetSize = 0;
        public String currentVersion = "";
        public String currentVersionName = "";

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("ok", ok).put("available", available).put("error", error).put("tag", tag)
                        .put("name", name).put("notes", notes).put("assetName", assetName)
                        .put("assetSize", assetSize).put("currentVersion", currentVersion);
            } catch (Exception ignored) {}
            return o;
        }
    }

    public interface Progress {
        void onProgress(long done, long total);
    }

    public static String currentVersionName(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    public static Info check(Context ctx) {
        Info r = new Info();
        r.currentVersionName = currentVersionName(ctx);
        HttpURLConnection c = null;
        try {
            c = openFollowing(API_LATEST, 10000, 15000, "application/vnd.github+json");
            int code = c.getResponseCode();
            if (code == 404) {
                r.error = "项目还没有发布版本";
                return r;
            }
            if (code == 403 || code == 429) {
                r.error = "GitHub 暂时限制了访问，请过一会儿再试";
                return r;
            }
            if (code != 200) {
                r.error = "GitHub 返回了 " + code;
                return r;
            }
            String body = readAll(c.getInputStream());
            JSONObject o = new JSONObject(body);
            r.tag = o.optString("tag_name", "").trim();
            r.name = o.optString("name", "").trim();
            if (r.name.isEmpty()) r.name = r.tag;
            r.notes = o.optString("body", "").trim();
            JSONArray assets = o.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    String n = a.optString("name", "");
                    if (n.toLowerCase(Locale.ROOT).endsWith(".apk")) {
                        r.assetName = n;
                        r.downloadUrl = a.optString("browser_download_url", "");
                        r.assetSize = a.optLong("size", 0);
                        break;
                    }
                }
            }
            if (r.downloadUrl.isEmpty()) {
                r.error = "这个版本还没有上传安装包";
                return r;
            }
            r.available = compare(parseVersion(r.tag), parseVersion(r.currentVersionName)) > 0;
            r.ok = true;
            return r;
        } catch (UnknownHostException e) {
            r.error = "网络连不上，请检查网络后再试";
            return r;
        } catch (SocketTimeoutException e) {
            r.error = "网络有点慢，请稍后再试";
            return r;
        } catch (Exception e) {
            r.error = "检查更新没成功（" + e.getClass().getSimpleName() + "）";
            return r;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Download the release APK to files/updates. Returns the finished .apk file. */
    public static File download(Context ctx, Info info, Progress cb) throws IOException {
        File dir = new File(ctx.getFilesDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("不能创建更新目录");
        File part = new File(dir, "download.part");
        File out = new File(dir, "TapForMe-" + safeTag(info.tag) + ".apk");
        HttpURLConnection c = openFollowing(info.downloadUrl, 15000, 30000, "application/octet-stream");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("下载地址返回了 " + code);
            long total = c.getContentLengthLong();
            if (total <= 0 && info.assetSize > 0) total = info.assetSize;
            try (InputStream in = c.getInputStream(); FileOutputStream fo = new FileOutputStream(part)) {
                byte[] buf = new byte[16384];
                long done = 0;
                int n;
                while ((n = in.read(buf)) > 0) {
                    fo.write(buf, 0, n);
                    done += n;
                    if (cb != null) cb.onProgress(done, total);
                }
                fo.flush();
            }
            if (part.length() < 1024) throw new IOException("下载的文件不完整，请再试一次");
            if (info.assetSize > 0 && part.length() != info.assetSize) {
                throw new IOException("下载的文件大小不对，请再试一次");
            }
            if (out.exists()) out.delete();
            if (!part.renameTo(out)) {
                // Fall back to a plain copy if rename is not supported on this storage.
                try (InputStream in = new java.io.FileInputStream(part); FileOutputStream fo = new FileOutputStream(out)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
                }
                part.delete();
            }
            return out;
        } finally {
            c.disconnect();
        }
    }

    /** Returns null when the APK is safe to install, otherwise a short reason for the user. */
    public static String verifyApk(Context ctx, File apk) {
        try {
            PackageManager pm = ctx.getPackageManager();
            PackageInfo archive = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (archive == null) return "下载的安装包读不出来，请重新下载。";
            if (!ctx.getPackageName().equals(archive.packageName)) {
                return "这个安装包不是「帮我点手机」，已经停止安装。";
            }
            PackageInfo current = pm.getPackageInfo(ctx.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (current.signingInfo == null || archive.signingInfo == null) {
                return "没法核对安装包签名，已经停止安装。";
            }
            Signature[] a = current.signingInfo.getApkContentsSigners();
            Signature[] b = archive.signingInfo.getApkContentsSigners();
            if (a == null || b == null || a.length == 0 || b.length == 0) {
                return "没法核对安装包签名，已经停止安装。";
            }
            if (!signaturesDigest(a).equals(signaturesDigest(b))) {
                return "安装包的签名和现在这个版本不一样，不能直接覆盖。请到 GitHub 下载正式安装包。";
            }
            if (archive.getLongVersionCode() <= current.getLongVersionCode()) {
                return "这个安装包不比现在的版本新，不需要安装。";
            }
            return null;
        } catch (Exception e) {
            return "安装包检查没通过（" + e.getClass().getSimpleName() + "）";
        }
    }

    public static Intent installIntent(Context ctx, File apk) {
        Uri uri = ApkProvider.uriFor(ctx, apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    private static String signaturesDigest(Signature[] sigs) throws Exception {
        List<String> parts = new ArrayList<>();
        for (Signature s : sigs) parts.add(s.toCharsString());
        Collections.sort(parts);
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        for (String p : parts) md.update(p.getBytes(StandardCharsets.UTF_8));
        byte[] d = md.digest();
        StringBuilder sb = new StringBuilder();
        for (byte x : d) sb.append(String.format(Locale.ROOT, "%02x", x));
        return sb.toString();
    }

    private static int[] parseVersion(String s) {
        int[] v = new int[]{0, 0, 0};
        if (s == null) return v;
        String t = s.trim();
        if (t.startsWith("v") || t.startsWith("V")) t = t.substring(1);
        StringBuilder num = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if (ch >= '0' && ch <= '9') num.append(ch);
            else if (ch == '.') num.append('.');
            else break;
        }
        String[] parts = num.toString().split("\\.");
        for (int i = 0; i < v.length && i < parts.length; i++) {
            try { v[i] = Integer.parseInt(parts[i]); } catch (Exception ignored) {}
        }
        return v;
    }

    private static int compare(int[] a, int[] b) {
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) return a[i] < b[i] ? -1 : 1;
        }
        return 0;
    }

    private static String safeTag(String tag) {
        String t = tag == null ? "" : tag.replaceAll("[^A-Za-z0-9._-]", "_");
        return t.isEmpty() ? "latest" : t;
    }

    private static HttpURLConnection openFollowing(String url, int connectMs, int readMs, String accept) throws IOException {
        String current = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(current).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(connectMs);
            c.setReadTimeout(readMs);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", accept);
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null || loc.isEmpty()) throw new IOException("重定向地址为空");
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return c;
        }
        throw new IOException("重定向次数太多");
    }

    private static String readAll(InputStream in) throws IOException {
        try (InputStream is = in) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        }
    }
}
