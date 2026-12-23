package com.hoshinocapsule;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * 云更新：采用标准 JSONObject 解析更新清单，支持 Accept-Encoding: identity 精确总字节数与实时百分比进度、
 * 3 次断流自动重连、更新日志（notes）、SHA-256 完整性校验、原子临时文件写入及独立后台守护式 Root 静默自更新。
 */
final class UpdateChecker {
    private static final String TAG = IslandModule.TAG;
    private static final int MAX_DOWNLOAD_ATTEMPTS = 3;
    private static final int MAX_JSON_ATTEMPTS = 2;
    static final String VERSION_URL = "https://stats.anrui33.cc.cd/update";
    static final String MSG_STAGED_SELF_UPDATE = "STAGED_ROOT_SELF_UPDATE";
    static final String MSG_CANCELLED = "DOWNLOAD_CANCELLED";

    static final class DownloadHandle {
        private volatile boolean cancelled = false;
        private volatile Thread workerThread;
        private volatile HttpURLConnection activeConn;
        private volatile File tempFile;

        void attachThread(Thread t) {
            this.workerThread = t;
        }

        void attachTempFile(File f) {
            this.tempFile = f;
        }

        void attachConn(HttpURLConnection c) {
            this.activeConn = c;
            if (cancelled && c != null) {
                disconnectAsync(c);
            }
        }

        void clearConn() {
            this.activeConn = null;
        }

        void cancel() {
            if (cancelled) return;
            cancelled = true;
            HttpURLConnection c = activeConn;
            if (c != null) {
                disconnectAsync(c);
            }
            Thread t = workerThread;
            if (t != null) {
                try {
                    t.interrupt();
                } catch (Throwable ignored) {
                }
            }
            final File f = tempFile;
            if (f != null) {
                Thread cleaner = new Thread(() -> {
                    try {
                        f.delete();
                    } catch (Throwable ignored) {
                    }
                }, "HoshiNoCapsule-clean-part");
                cleaner.setDaemon(true);
                cleaner.start();
            }
        }

        boolean isCancelled() {
            return cancelled;
        }

        private static void disconnectAsync(final HttpURLConnection c) {
            Thread killer = new Thread(() -> {
                try {
                    c.disconnect();
                } catch (Throwable ignored) {
                }
            }, "HoshiNoCapsule-cancel-dl");
            killer.setDaemon(true);
            killer.start();
        }
    }

    private static final class FatalVerifyException extends Exception {
        FatalVerifyException(String msg) {
            super(msg);
        }
    }

    static final class Result {
        final String message;
        final boolean hasUpdate;
        final int versionCode;
        final String versionName;
        final String url;
        final String notes;
        final String sha256;

        Result(String message, boolean hasUpdate, int versionCode,
               String versionName, String url, String notes, String sha256) {
            this.message = message;
            this.hasUpdate = hasUpdate;
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.url = url;
            this.notes = notes;
            this.sha256 = sha256;
        }
    }

    interface Callback {
        void onResult(Result result);
    }

    interface ProgressCallback {
        void onProgress(long downloadedBytes, long totalBytes, String stageText);
    }

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "HoshiNoCapsule-update");
        t.setDaemon(true);
        return t;
    });

    private UpdateChecker() {}

    static int currentVersionCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) {
                return (int) pi.getLongVersionCode();
            }
            return pi.versionCode;
        } catch (Throwable t) {
            return IslandModule.VERSION_CODE;
        }
    }

    /**
     * 后台自动清理已覆盖安装完毕的残留缓存安装包（update.apk / update.apk.part）：
     * - forceNow = true（刚完成静默自更新重启进入主页）：立即删除；
     * - forceNow = false（常规启动）：解析缓存包 versionCode，若已安装（<= 当前版本）或超 30 分钟则安全清理，绝不误删系统安装器正在读取的新包。
     */
    static void cleanupInstalledCache(Context ctx, final boolean forceNow) {
        if (ctx == null) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        WORK.execute(() -> {
            try {
                File cacheDir = app.getCacheDir();
                if (cacheDir == null) return;
                long nowMs = System.currentTimeMillis();

                File part = new File(cacheDir, ApkProvider.APK_NAME + ".part");
                if (part.exists() && (forceNow || (nowMs - part.lastModified() > 120_000L))) {
                    part.delete();
                }

                File out = new File(cacheDir, ApkProvider.APK_NAME);
                if (!out.exists()) return;
                if (forceNow || (nowMs - out.lastModified() > 30L * 60_000L)) {
                    out.delete();
                    return;
                }
                PackageInfo archiveInfo = app.getPackageManager()
                        .getPackageArchiveInfo(out.getAbsolutePath(), 0);
                if (archiveInfo == null) {
                    out.delete();
                    return;
                }
                int archiveCode = Build.VERSION.SDK_INT >= 28
                        ? (int) archiveInfo.getLongVersionCode()
                        : archiveInfo.versionCode;
                if (archiveCode <= currentVersionCode(app)) {
                    out.delete();
                }
            } catch (Throwable ignored) {
            }
        });
    }

    /** 后台检查版本信息，结果在主线程回调。 */
    static void check(Context ctx, Callback cb) {
        if (VERSION_URL.contains("REPLACE_WITH_YOUR")) {
            if (cb != null) {
                cb.onResult(new Result("未配置更新地址", false, 0, "", "", "", ""));
            }
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        final Handler main = new Handler(Looper.getMainLooper());
        WORK.execute(() -> {
            Result res;
            try {
                JSONObject obj = fetchUpdateJson();
                int newCode = obj.optInt("versionCode", 0);
                String newName = obj.optString("versionName", String.valueOf(newCode));
                String url = obj.optString("url", "").trim();
                String notes = obj.optString("notes", "").trim();
                String sha256 = obj.optString("sha256", "").trim();
                boolean has = newCode > currentVersionCode(app);
                String msg = has ? ("发现新版本 v" + newName) : "当前已是最新版本（v" + IslandModule.VERSION_NAME + "）";
                res = new Result(msg, has, newCode, newName, url, notes, sha256);
            } catch (Throwable t) {
                Log.i(TAG, "update check err: " + t);
                res = new Result("检查更新失败：" + t.getMessage(), false, 0, "", "", "", "");
            }
            final Result finalRes = res;
            main.post(() -> {
                if (cb != null) cb.onResult(finalRes);
            });
        });
    }

    /** 下载新版本 APK 到缓存（支持精确百分比、随时取消下载与最多 3 次断流自动重试），校验通过后启动安装。 */
    static DownloadHandle download(Context ctx, Result cachedInfo, ProgressCallback progressCb, Callback cb) {
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        final Handler main = new Handler(Looper.getMainLooper());
        final DownloadHandle handle = new DownloadHandle();
        WORK.execute(() -> {
            handle.attachThread(Thread.currentThread());
            File tmp = new File(app.getCacheDir(), ApkProvider.APK_NAME + ".part");
            File out = new File(app.getCacheDir(), ApkProvider.APK_NAME);
            handle.attachTempFile(tmp);
            try {
                if (handle.isCancelled()) {
                    postCancelled(main, cb);
                    return;
                }
                postProgress(main, progressCb, 0L, -1L, "正在连接云更新服务器…");
                String url = (cachedInfo != null && cachedInfo.url != null) ? cachedInfo.url : "";
                String expectedSha = (cachedInfo != null && cachedInfo.sha256 != null) ? cachedInfo.sha256 : "";
                int newCode = cachedInfo != null ? cachedInfo.versionCode : 0;
                String newName = cachedInfo != null ? cachedInfo.versionName : "";
                if (url.isEmpty()) {
                    JSONObject obj = fetchUpdateJson(handle);
                    url = obj.optString("url", "").trim();
                    expectedSha = obj.optString("sha256", "").trim();
                    newCode = obj.optInt("versionCode", 0);
                    newName = obj.optString("versionName", String.valueOf(newCode));
                }
                if (handle.isCancelled()) {
                    postCancelled(main, cb);
                    return;
                }
                if (url.isEmpty()) {
                    throw new IllegalStateException("服务器版本清单缺少下载地址 url");
                }

                Throwable lastErr = null;
                long verifiedTotal = 0L;
                for (int attempt = 1; attempt <= MAX_DOWNLOAD_ATTEMPTS; attempt++) {
                    if (handle.isCancelled()) {
                        break;
                    }
                    HttpURLConnection conn = null;
                    try {
                        if (tmp.exists()) {
                            tmp.delete();
                        }
                        if (attempt > 1) {
                            postProgress(main, progressCb, 0L, -1L,
                                    "网络波动，正在自动重试（" + attempt + "/" + MAX_DOWNLOAD_ATTEMPTS + "）…");
                            Thread.sleep(450L * (attempt - 1));
                            if (handle.isCancelled()) {
                                break;
                            }
                        }
                        conn = openGet(url, 15000, 45000);
                        handle.attachConn(conn);
                        if (handle.isCancelled()) {
                            break;
                        }
                        int status = conn.getResponseCode();
                        if (status != 200) {
                            if (status >= 400 && status < 500 && status != 408 && status != 429) {
                                throw new FatalVerifyException("下载失败（HTTP " + status + "）");
                            }
                            throw new IllegalStateException("下载失败（HTTP " + status + "）");
                        }

                        final long contentLen = Build.VERSION.SDK_INT >= 24
                                ? conn.getContentLengthLong()
                                : (long) conn.getContentLength();
                        postProgress(main, progressCb, 0L, contentLen, null);

                        MessageDigest md = MessageDigest.getInstance("SHA-256");
                        long total = 0L;
                        long lastUiElapsed = 0L;
                        byte[] header = new byte[4];
                        try (InputStream in = conn.getInputStream();
                             FileOutputStream fo = new FileOutputStream(tmp)) {
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                if (handle.isCancelled()) {
                                    break;
                                }
                                if (total < 4) {
                                    int copy = (int) Math.min(4 - total, n);
                                    System.arraycopy(buf, 0, header, (int) total, copy);
                                }
                                fo.write(buf, 0, n);
                                md.update(buf, 0, n);
                                total += n;

                                long now = SystemClock.elapsedRealtime();
                                if (now - lastUiElapsed >= 45L || (contentLen > 0L && total >= contentLen)) {
                                    lastUiElapsed = now;
                                    if (!handle.isCancelled()) {
                                        postProgress(main, progressCb, total, contentLen, null);
                                    }
                                }
                            }
                            if (!handle.isCancelled()) {
                                fo.getFD().sync();
                            }
                        }

                        if (handle.isCancelled()) {
                            tmp.delete();
                            break;
                        }
                        if (contentLen > 0L && total != contentLen) {
                            tmp.delete();
                            throw new IllegalStateException("连接中断，文件未完整下载");
                        }
                        if (total < 1024 || header[0] != 'P' || header[1] != 'K') {
                            tmp.delete();
                            throw new IllegalStateException("下载的文件不是有效的 APK 安装包");
                        }

                        postProgress(main, progressCb, total, total, "正在校验 SHA-256 完整性…");
                        String actualSha = toHex(md.digest());
                        if (!expectedSha.isEmpty() && !expectedSha.equalsIgnoreCase(actualSha)) {
                            tmp.delete();
                            throw new FatalVerifyException("APK SHA-256 校验不一致，已拦截安装");
                        }
                        PackageInfo pkgCheck = app.getPackageManager()
                                .getPackageArchiveInfo(tmp.getAbsolutePath(), 0);
                        if (pkgCheck == null || !IslandModule.PACKAGE.equals(pkgCheck.packageName)) {
                            tmp.delete();
                            throw new FatalVerifyException("下载的安装包包名校验异常，已拦截安装");
                        }

                        verifiedTotal = total;
                        lastErr = null;
                        break;
                    } catch (FatalVerifyException fatal) {
                        throw fatal;
                    } catch (Throwable attemptErr) {
                        if (handle.isCancelled()) {
                            tmp.delete();
                            break;
                        }
                        lastErr = attemptErr;
                        Log.i(TAG, "download attempt " + attempt + " failed: " + attemptErr);
                    } finally {
                        handle.clearConn();
                        if (conn != null) {
                            try {
                                conn.disconnect();
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }

                if (handle.isCancelled()) {
                    tmp.delete();
                    postCancelled(main, cb);
                    return;
                }
                if (lastErr != null) {
                    throw lastErr;
                }

                if (out.exists()) out.delete();
                if (!tmp.renameTo(out)) {
                    throw new IllegalStateException("写入更新缓存文件失败");
                }
                if (handle.isCancelled()) {
                    out.delete();
                    postCancelled(main, cb);
                    return;
                }

                postProgress(main, progressCb, verifiedTotal, verifiedTotal, "校验通过，正在启动安装…");
                install(app, out, newCode, newName, main, cb);
            } catch (Throwable t) {
                tmp.delete();
                if (handle.isCancelled()) {
                    postCancelled(main, cb);
                    return;
                }
                final Result err = new Result("更新失败：" + t.getMessage(), false, 0, "", "", "", "");
                main.post(() -> {
                    if (cb != null) cb.onResult(err);
                });
            } finally {
                Thread.interrupted();
                handle.attachThread(null);
            }
        });
        return handle;
    }

    private static void postCancelled(Handler main, final Callback cb) {
        if (cb == null) return;
        final Result cancelledRes = new Result(MSG_CANCELLED, false, 0, "", "", "", "");
        main.post(() -> cb.onResult(cancelledRes));
    }

    private static void postProgress(Handler main, final ProgressCallback cb,
                                     final long downloaded, final long total, final String stage) {
        if (cb == null) return;
        main.post(() -> cb.onProgress(downloaded, total, stage));
    }

    private static JSONObject fetchUpdateJson() throws Exception {
        return fetchUpdateJson(null);
    }

    private static JSONObject fetchUpdateJson(DownloadHandle handle) throws Exception {
        Exception lastErr = null;
        for (int attempt = 1; attempt <= MAX_JSON_ATTEMPTS; attempt++) {
            if (handle != null && handle.isCancelled()) {
                throw new InterruptedException("已取消下载");
            }
            HttpURLConnection conn = null;
            try {
                if (attempt > 1) {
                    Thread.sleep(300L);
                }
                conn = openGet(VERSION_URL, 8000, 8000);
                if (handle != null) {
                    handle.attachConn(conn);
                }
                int code = conn.getResponseCode();
                if (code != 200) {
                    throw new IllegalStateException("服务器返回 HTTP " + code);
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                try (InputStream in = conn.getInputStream()) {
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        bos.write(buf, 0, n);
                    }
                }
                String body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                return new JSONObject(body);
            } catch (Exception e) {
                lastErr = e;
            } finally {
                if (handle != null) handle.clearConn();
                if (conn != null) {
                    try {
                        conn.disconnect();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        throw lastErr != null ? lastErr : new IllegalStateException("获取更新信息失败");
    }

    private static HttpURLConnection openGet(String url, int connectTimeout, int readTimeout) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(connectTimeout);
        conn.setReadTimeout(readTimeout);
        conn.setRequestProperty("User-Agent", "HoshiNoCapsule/" + IslandModule.VERSION_NAME);
        conn.setRequestProperty("Accept", "application/json, application/octet-stream, */*");
        conn.setRequestProperty("Accept-Encoding", "identity");
        return conn;
    }

    static boolean openSystemInstaller(Context app) {
        try {
            Uri uri = Uri.parse("content://" + ApkProvider.AUTHORITY + "/" + ApkProvider.APK_NAME);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            app.startActivity(i);
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "openSystemInstaller failed: " + t);
            return false;
        }
    }

    private static void install(Context app, File apk, int newCode, String newName,
                                Handler main, Callback cb) {
        if (launchDetachedRootSelfUpdate(apk)) {
            final Result staged = new Result(MSG_STAGED_SELF_UPDATE, true, newCode, newName, "", "", "");
            main.post(() -> {
                if (cb != null) cb.onResult(staged);
            });
            return;
        }
        if (openSystemInstaller(app)) {
            final Result fallback = new Result("已下载并校验通过，请在弹出的系统安装器中确认安装。",
                    true, newCode, newName, "", "", "");
            main.post(() -> {
                if (cb != null) cb.onResult(fallback);
            });
        } else {
            final Result err = new Result("调起系统安装器失败，请手动下载安装。", false, 0, "", "", "", "");
            main.post(() -> {
                if (cb != null) cb.onResult(err);
            });
        }
    }

    private static boolean launchDetachedRootSelfUpdate(File apk) {
        long len = apk.length();
        if (len <= 0) return false;
        final String tmpApk = "/data/local/tmp/hoshi_self_update.apk";
        final String script =
                "cat > " + tmpApk + " && chmod 600 " + tmpApk + " && "
                        + "(nohup sh -c '"
                        + "pm install -S " + len + " -r -d < " + tmpApk + " >/dev/null 2>&1; "
                        + "CODE=$?; "
                        + "rm -f " + tmpApk + "; "
                        + "if [ $CODE -eq 0 ]; then "
                        + "sleep 0.45; "
                        + "am start -n " + IslandModule.PACKAGE + "/.MainActivity --ez just_updated true >/dev/null 2>&1; "
                        + "else "
                        + "am start -f 0x30000000 -n " + IslandModule.PACKAGE + "/.MainActivity --ez root_install_failed true >/dev/null 2>&1; "
                        + "fi"
                        + "' >/dev/null 2>&1 </dev/null &)";
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", script});
            try (FileInputStream fis = new FileInputStream(apk);
                 java.io.OutputStream os = p.getOutputStream()) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = fis.read(buf)) > 0) {
                    os.write(buf, 0, n);
                }
                os.flush();
            }
            int code = p.waitFor();
            Log.i(TAG, "detached root self-update staged -> code=" + code);
            return code == 0;
        } catch (Throwable t) {
            Log.i(TAG, "detached root self-update failed: " + t);
            return false;
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.US, "%02x", b & 0xFF));
        }
        return sb.toString();
    }
}
