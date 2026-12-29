package ir.milad.floatingmic;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * In-app update check/download from GitHub Releases.
 *
 * Source URL is configurable in settings (default:
 * https://api.github.com/repos/Miladmi1994/FloatingMic/releases/latest).
 * The matching APK asset is picked by build variant: the Persian-only
 * build looks for a "fa-only"/"-fa" asset, the Persian+English build
 * for "fa-en"; if neither matches, the first .apk asset is used.
 * A direct .apk URL is also accepted as the source.
 *
 * This is the ONLY network use in the app and it runs only when the
 * user taps "Check for updates" — dictation itself stays offline.
 * Download goes to the app cache and hands off to the system installer
 * through {@link ApkProvider}; no silent install is attempted.
 */
final class UpdateManager {

    interface CheckCallback {
        void onResult(boolean newer, String version, String apkUrl, String assetName);
        void onError(String message);
    }

    interface DownloadCallback {
        void onProgress(int percent);
        void onDone(File apk);
        void onError(String message);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private UpdateManager() {}

    static String currentVersion(Context c) {
        try {
            String v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            return v == null ? "0" : v;
        } catch (Exception e) {
            return "0";
        }
    }

    static boolean isNewer(String candidate, String current) {
        return UpdateLogic.isNewer(candidate, current);
    }

    static String pickAsset(String[] names, boolean persianOnly) {
        return UpdateLogic.pickAsset(names, persianOnly);
    }

    static void check(Context context, String url, CheckCallback cb) {
        final Context app = context.getApplicationContext();
        final boolean persianOnly = !ThemePrefs.hasEnglishModel(app);
        final String current = currentVersion(app);
        new Thread(() -> {
            try {
                if (url.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
                    String name = url.substring(url.lastIndexOf('/') + 1);
                    MAIN.post(() -> cb.onResult(true, "", url, name));
                    return;
                }
                HttpURLConnection conn = open(url);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                int code = conn.getResponseCode();
                if (code != 200) throw new Exception("HTTP " + code);
                StringBuilder body = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(
                        conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) body.append(line);
                }
                JSONObject json = new JSONObject(body.toString());
                String tag = json.optString("tag_name", "");
                String version = tag.replaceFirst("^[vV]", "");
                JSONArray assets = json.optJSONArray("assets");
                String[] names = new String[assets == null ? 0 : assets.length()];
                java.util.Map<String, String> urls = new java.util.HashMap<>();
                for (int i = 0; i < names.length; i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null) continue;
                    names[i] = a.optString("name", "");
                    urls.put(names[i], a.optString("browser_download_url", ""));
                }
                String picked = pickAsset(names, persianOnly);
                String apkUrl = picked == null ? null : urls.get(picked);
                boolean newer = isNewer(version, current);
                MAIN.post(() -> cb.onResult(newer, version, apkUrl, picked));
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                MAIN.post(() -> cb.onError(msg));
            }
        }, "floating-mic-update-check").start();
    }

    static void download(Context context, String apkUrl, DownloadCallback cb) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                HttpURLConnection conn = open(apkUrl);
                int code = conn.getResponseCode();
                if (code != 200) throw new Exception("HTTP " + code);
                long total = conn.getContentLengthLong();
                File out = new File(app.getCacheDir(), "FloatingMic-update.apk");
                long done = 0;
                int lastPercent = -1;
                try (InputStream in = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            int percent = (int) (done * 100 / total);
                            if (percent != lastPercent) {
                                lastPercent = percent;
                                final int p = percent;
                                MAIN.post(() -> cb.onProgress(p));
                            }
                        }
                    }
                }
                if (done == 0) throw new Exception("empty download");
                MAIN.post(() -> cb.onDone(out));
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                MAIN.post(() -> cb.onError(msg));
            }
        }, "floating-mic-update-download").start();
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(60000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "FloatingMic-Android");
        return conn;
    }

    /**
     * Hand the downloaded APK to the system installer. Returns false if
     * the "install unknown apps" permission must be granted first (the
     * settings screen is opened in that case).
     */
    static boolean install(Context context, File apk) {
        if (Build.VERSION.SDK_INT >= 26
                && !context.getPackageManager().canRequestPackageInstalls()) {
            Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + context.getPackageName()));
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(settings);
            return false;
        }
        Uri uri = ApkProvider.uriFor(context, apk);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return true;
    }
}
