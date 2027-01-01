package ir.milad.floatingmic;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;

/** Only requested by the update button. Never accepts a download host from JSON. */
final class ReleaseCheck {
    private static final String REPO = "Miladmi1994/FloatingMic";
    static final String RELEASES = "https://github.com/" + REPO + "/releases";
    final String tag, download;
    final boolean newer;
    final String hash;
    final long size;

    ReleaseCheck(JSONObject release, String current, boolean faOnly) throws Exception {
        tag = release.getString("tag_name");
        if (release.optBoolean("draft") || release.optBoolean("prerelease")
                || !tag.matches("[vV]?[0-9]{1,6}(\\.[0-9]{1,6}){1,3}")) throw new IOException();
        newer = UpdateLogic.isNewer(tag, current);
        JSONArray assets = release.getJSONArray("assets");
        String[] names = new String[assets.length()];
        for (int i = 0; i < names.length; i++) {
            JSONObject asset = assets.getJSONObject(i);
            if ("uploaded".equals(asset.optString("state")) && asset.optLong("size") > 0)
                names[i] = asset.getString("name");
        }
        String file = UpdateLogic.releaseAsset(tag, names, faOnly);
        JSONObject match = null;
        for (int i = 0; file != null && i < names.length; i++) if (file.equals(names[i])) match = assets.getJSONObject(i);
        size = match == null ? 0 : match.optLong("size");
        String digest = match == null ? "" : match.optString("digest");
        hash = digest.matches("sha256:[a-f0-9]{64}") ? digest.substring(7) : null;
        download = hash == null || size < 100000 || size > 150000000 ? null : RELEASES + "/download/" + tag + "/" + file;
    }

    static ReleaseCheck fetch(String current, boolean faOnly) throws Exception {
        URL url = new URL("https://api.github.com/repos/" + REPO + "/releases?per_page=20");
        HttpsURLConnection http = (HttpsURLConnection) url.openConnection();
        http.setInstanceFollowRedirects(false);
        http.setConnectTimeout(9000);
        http.setReadTimeout(12000);
        http.setRequestProperty("User-Agent", "FloatingMic-Android");
        http.setRequestProperty("Accept", "application/vnd.github+json");
        try {
            if (http.getResponseCode() != 200) throw new IOException();
            try (InputStream in = http.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                for (int count; (count = in.read(chunk)) != -1;) {
                    if (bytes.size() + count > 2 * 1024 * 1024) throw new IOException();
                    bytes.write(chunk, 0, count);
                }
                JSONArray releases = new JSONArray(bytes.toString("UTF-8"));
                ReleaseCheck bestWithApk = null;
                ReleaseCheck bestAny = null;
                for (int i = 0; i < releases.length(); i++) {
                    JSONObject obj = releases.optJSONObject(i);
                    if (obj == null || obj.optBoolean("draft") || obj.optBoolean("prerelease")) continue;
                    ReleaseCheck rc;
                    try { rc = new ReleaseCheck(obj, current, faOnly); }
                    catch (Exception ignored) { continue; }
                    if (bestAny == null || UpdateLogic.isNewer(rc.tag, bestAny.tag)) bestAny = rc;
                    if (rc.download != null && (bestWithApk == null || UpdateLogic.isNewer(rc.tag, bestWithApk.tag))) {
                        bestWithApk = rc;
                    }
                }
                if (bestWithApk != null) return bestWithApk;
                if (bestAny != null) return bestAny;
                throw new IOException();
            }
        } finally { http.disconnect(); }
    }
}
