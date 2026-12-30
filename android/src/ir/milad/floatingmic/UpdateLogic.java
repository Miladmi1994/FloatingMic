package ir.milad.floatingmic;

/** Pure update helpers (version compare + release-asset choice), JVM-tested. */
final class UpdateLogic {

    private UpdateLogic() {}

    static boolean isNewer(String candidate, String current) {
        int[] a = parseVersion(candidate);
        int[] b = parseVersion(current);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static int[] parseVersion(String v) {
        if (v == null) return new int[]{0};
        String s = v.trim().replaceFirst("^[vV]", "");
        int cut = s.length();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isDigit(c) && c != '.') { cut = i; break; }
        }
        s = s.substring(0, cut);
        String[] parts = s.split("\\.");
        int[] out = new int[Math.max(1, parts.length)];
        for (int i = 0; i < parts.length; i++) {
            try { out[i] = Integer.parseInt(parts[i]); } catch (Exception e) { out[i] = 0; }
        }
        return out;
    }

    /** Pick the APK asset for this build variant, or null. */
    static String pickAsset(String[] names, boolean persianOnly) {
        String fallback = null;
        for (String name : names) {
            if (name == null) continue;
            String lower = name.toLowerCase(java.util.Locale.ROOT);
            if (!lower.endsWith(".apk")) continue;
            if (lower.equals("floatingmic.apk")) fallback = name;
            boolean faEn = lower.contains("fa-en") || lower.contains("fa_en")
                    || lower.contains("fa+en");
            boolean faOnly = lower.contains("fa-only") || lower.contains("fa_only")
                    || (lower.contains("-fa") && !faEn);
            if (persianOnly && faOnly) return name;
            if (!persianOnly && faEn) return name;
        }
        return fallback;
    }

    static String releaseAsset(String tag, String[] names, boolean persianOnly) {
        if (tag == null || !tag.matches("[vV]?[0-9]{1,6}(\\.[0-9]{1,6}){1,3}")) return null;
        String version = tag.replaceFirst("^[vV]", "");
        String expected = "FloatingMic-" + version + (persianOnly ? "-fa-only.apk" : "-fa-en.apk");
        for (String name : names) if (("FloatingMic-" + version + ".apk").equals(name)) return name;
        for (String name : names) {
            if (expected.equals(name)) return name;
            if (persianOnly && ("FloatingMic-" + version + "-fa.apk").equals(name)) return name;
        }
        return null;
    }
}
