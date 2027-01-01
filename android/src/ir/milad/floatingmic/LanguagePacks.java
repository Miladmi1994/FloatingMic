package ir.milad.floatingmic;

import android.content.Context;
import java.io.*;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** The app ships the approved catalog. Model data stays in private storage. */
final class LanguagePacks {
    private static List<LanguagePacks> catalog;
    private static volatile LanguagePacks running;
    final String id, url, hash;
    final List<String> languages = new ArrayList<>();
    final long size;
    final File file, part;
    volatile int stop;
    private volatile java.nio.file.attribute.FileTime checked;
    private volatile boolean valid;

    private LanguagePacks(Context c, String base, JSONObject pack) throws JSONException {
        this(c.getNoBackupFilesDir(),base,pack);
    }

    LanguagePacks(File dir, String base, JSONObject pack) throws JSONException {
        id = pack.getString("id");
        url = base + id + (id.equals("tinylid") ? ".bin.gz" : ".tzf.gz");
        size = pack.getLong("size");
        hash = pack.getString("sha256");
        JSONArray codes = pack.getJSONArray("langs");
        for (int j = 0; j < codes.length(); j++) languages.add(codes.getString(j));
        file = new File(dir, hash + ".tzf.gz");
        part = new File(dir, hash + ".part");
    }

    static synchronized List<LanguagePacks> all(Context c) {
        if (catalog == null) {
            List<LanguagePacks> result = new ArrayList<>();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getAssets().open("packs.json"), "UTF-8"))) {
                StringBuilder text = new StringBuilder();
                for (String line; (line = in.readLine()) != null;) text.append(line);
                JSONObject doc = new JSONObject(text.toString());
                JSONArray packs = doc.getJSONArray("packs");
                for (int i = 0; i < packs.length(); i++)
                    result.add(new LanguagePacks(c, doc.getString("base"), packs.getJSONObject(i)));
            } catch (Exception e) { throw new IllegalStateException("Invalid catalog", e); }
            catalog = Collections.unmodifiableList(result);
        }
        return catalog;
    }

    private java.nio.file.attribute.FileTime stamp() {
        try { return file.isFile() && file.length()==size ? Files.getLastModifiedTime(file.toPath()) : null; }
        catch (IOException e) { return null; }
    }
    boolean installed() {
        java.nio.file.attribute.FileTime time=checked;
        return time!=null && valid && time.equals(stamp());
    }
    boolean damaged() { return file.exists() && (file.length()!=size || checked!=null && !installed()); }

    // Called by the verification / download worker, never by row rendering.
    boolean verify(boolean force) {
        java.nio.file.attribute.FileTime before=stamp();
        if (!force && Objects.equals(before,checked)) return installed();
        boolean ok=false;
        try { ok=before!=null && hash.equals(digest(file)) && before.equals(stamp()); }
        catch (Exception ignored) { }
        valid=ok;
        checked=before;
        return ok;
    }

    static void refresh(Context context, Runnable done) {
        Context app=context.getApplicationContext();
        new Thread(() -> {
            for(LanguagePacks pack:all(app)) pack.verify(false);
            new android.os.Handler(android.os.Looper.getMainLooper()).post(done);
        }, "pack-check").start();
    }

    static LanguagePacks find(Context c, String code) {
        if (!"fa".equals(code)) for (LanguagePacks pack : all(c))
            if (pack.languages.contains(code) && pack.installed()) return pack;
        return null;
    }

    static String label(String code, boolean fa) {
        if (code.equals("auto")) return fa ? "تشخیص خودکار زبان (آزمایشی)" : "Auto-detect language (beta)";
        String root = code.split("[-_]")[0];
        Locale lang = new Locale(root);
        String title = lang.getDisplayLanguage(fa ? new Locale("fa") : Locale.ENGLISH);
        return title + " · " + code;
    }

    static String digest(File file) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) != -1;) sha.update(b, 0, n);
        }
        StringBuilder out = new StringBuilder();
        for (byte b : sha.digest()) out.append(String.format(Locale.ROOT, "%02x", b & 255));
        return out.toString();
    }

    InputStream open() throws Exception {
        if (!verify(true)) throw new IOException("Damaged model. Download again.");
        return new GZIPInputStream(new FileInputStream(file), 65536) {
            private long remaining = 96L * 1024 * 1024;
            @Override public int read(byte[] b, int off, int len) throws IOException {
                int n = super.read(b,off,len);
                if (n>0 && (remaining-=n)<0) throw new IOException("Oversized model");
                return n;
            }
        };
    }

    interface Progress { void show(int percent); }

    synchronized boolean remove() {
        if (running == this) return false;
        checked=null;
        return (!part.exists() || part.delete()) && (!file.exists() || file.delete());
    }

    synchronized boolean start() {
        synchronized (LanguagePacks.class) {
            if (running != null) return false;
            stop = 0;
            running = this;
            return true;
        }
    }

    static boolean networkAllowed(Context c) {
        if (!ThemePrefs.wifiOnly(c)) return true;
        android.net.ConnectivityManager manager = c.getSystemService(android.net.ConnectivityManager.class);
        if (manager == null) return false;
        android.net.NetworkCapabilities caps = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return caps!=null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI);
    }

    static void moveReplace(File src, File dst) throws IOException {
        try {
            Files.move(src.toPath(), dst.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    void install(Context c, android.net.Uri local, Progress progress) throws Exception {
        try {
            if (local!=null) {
                File temp = new File(file.getParentFile(), hash+".import");
                try {
                    try (InputStream in = c.getContentResolver().openInputStream(local);
                         OutputStream out = new FileOutputStream(temp)) {
                        byte[] bytes = new byte[65536];
                        long length = 0;
                        for (int n; stop==0 && (n=in.read(bytes))!=-1;) {
                            length+=n;
                            if (length>size) throw new IOException();
                            out.write(bytes,0,n);
                        }
                    }
                    if (stop!=0) return;
                    if (temp.length()!=size || !hash.equals(digest(temp))) throw new IOException();
                    if (stop==0) {
                        moveReplace(temp, file);
                        valid=true;checked=stamp();
                        part.delete();
                    }
                } finally { temp.delete(); }
                return;
            }
            if (part.length() >= size && !part.delete()) throw new IOException();
            long offset = part.length();
            URL source = new URL(url);
            for (int hop = 0; hop < 6 && stop == 0; hop++) {
                if (!networkAllowed(c)) throw new IOException();
                String host = source.getHost().toLowerCase(Locale.ROOT);
                if (!"https".equals(source.getProtocol()) || !(host.equals("huggingface.co")
                        || host.endsWith(".huggingface.co") || host.endsWith(".hf.co"))) throw new IOException();
                HttpsURLConnection conn = (HttpsURLConnection) source.openConnection();
                try {
                    conn.setInstanceFollowRedirects(false);
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(25000);
                    conn.setRequestProperty("Accept-Encoding", "identity");
                    if (offset > 0) conn.setRequestProperty("Range", "bytes=" + offset + "-");
                    int status = conn.getResponseCode();
                    if (status >= 300 && status < 400) {
                        source = new URL(source, conn.getHeaderField("Location"));
                        continue;
                    }
                    if (status == 200) offset = 0;
                    else if (status != 206 || !("bytes " + offset + "-" + (size-1) + "/" + size)
                            .equals(conn.getHeaderField("Content-Range"))) throw new IOException();
                    try (InputStream in = conn.getInputStream(); OutputStream out = new FileOutputStream(part, offset > 0)) {
                        byte[] b = new byte[65536];
                        int last = -1;
                        for (int n; stop == 0 && (n = in.read(b)) != -1;) {
                            offset += n;
                            if (offset > size) throw new IOException();
                            out.write(b, 0, n);
                            int pct = (int)(100 * offset / size);
                            if (pct != last) {
                                if (!networkAllowed(c)) throw new IOException();
                                progress.show(last = pct);
                            }
                        }
                    }
                } finally { conn.disconnect(); }
                if (stop != 0) return;
                if (part.length() != size) throw new IOException();
                if (!hash.equals(digest(part))) { part.delete(); throw new IOException(); }
                if (stop == 0) {
                    moveReplace(part, file);
                    valid=true;checked=stamp();
                }
                return;
            }
            if (stop == 0) throw new IOException();
        } finally {
            if (stop == 2 && local==null) part.delete();
            running = null;
        }
    }
}
