package ir.milad.floatingmic;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persisted UI choices: theme (4 = edge tab, 2 = dynamic island), edge
 * side, tab Y, app (UI) language, dictation (model) language and the
 * insertion mode for a cursor moved back from the end (default:
 * replace from the cursor to the end; see InsertLogic modes).
 * The two languages are independent: the interface can be Persian while
 * dictating English, or the other way round. Both default to Persian,
 * so existing installs keep behaving exactly as before.
 */
final class ThemePrefs {

    static final int THEME_EDGE = 4;    // black/white edge tab, red dot while recording
    static final int THEME_ISLAND = 2;  // dynamic-island capsule, waveform + timer

    static final String LANG_FA = "fa";
    static final String LANG_EN = "en";

    private static final String FILE = "floating_mic";
    private static final String KEY_THEME = "theme";
    private static final String KEY_EDGE_RIGHT = "edge_right";
    private static final String KEY_TAB_Y_DP = "tab_y_dp";
    private static final String KEY_UI_LANG = "ui_lang";
    private static final String KEY_MODEL_LANG = "model_lang";
    private static final String KEY_INSERT_MODE = "insert_mode";
    private static final String KEY_NOTIF_MODE = "notif_mode";
    private static final String KEY_EDGE_SIZE = "edge_size";
    private static final String KEY_FLAT_TAB = "flat_tab";
    private static final String KEY_EDGE_OPACITY = "edge_opacity";
    private static final String KEY_AUTO_STOP = "auto_stop";
    private static final String KEY_AUTO_STOP_CMD = "auto_stop_cmd";
    private static final String KEY_COPY_CLIPBOARD = "copy_clipboard";
    private static final String KEY_ELONGATED = "elongated_fix";
    private static final String KEY_ENGLISH_TERMS = "english_terms";
    private static final String KEY_ENGLISH_TERMS_CUSTOM = "english_terms_custom";
    private static final String KEY_ONLY_IN_TEXT_FIELD = "only_in_text_field";


    // Notification modes (foreground service notice).
    static final int NOTIF_NORMAL = 0;
    static final int NOTIF_MINIMAL = 1;
    static final int NOTIF_HIDDEN = 2; // as hidden as Android allows

    // Edge-tab sizes.
    static final int EDGE_SMALL = 0;
    static final int EDGE_MEDIUM = 1;
    static final int EDGE_LARGE = 2;

    static final String DEFAULT_AUTO_STOP_CMD = "تمام";
    static final int DEFAULT_EDGE_OPACITY = 80; // percent

    private ThemePrefs() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static int theme(Context c) {
        int t = prefs(c).getInt(KEY_THEME, THEME_EDGE);
        return t == THEME_ISLAND ? THEME_ISLAND : THEME_EDGE;
    }

    static void setTheme(Context c, int theme) {
        prefs(c).edit().putInt(KEY_THEME,
                theme == THEME_ISLAND ? THEME_ISLAND : THEME_EDGE).apply();
    }

    static boolean edgeRight(Context c) {
        return prefs(c).getBoolean(KEY_EDGE_RIGHT, true);
    }

    static int tabYDp(Context c) {
        return prefs(c).getInt(KEY_TAB_Y_DP, 240);
    }

    static void setTabPosition(Context c, boolean edgeRight, int yDp) {
        prefs(c).edit()
                .putBoolean(KEY_EDGE_RIGHT, edgeRight)
                .putInt(KEY_TAB_Y_DP, yDp)
                .apply();
    }

    /** Normalize any stored/foreign value to a supported language code. */
    static String normalizeLang(String lang) {
        return LANG_EN.equals(lang) ? LANG_EN : LANG_FA;
    }

    /** Interface language: "fa" (RTL) or "en" (LTR). */
    static String uiLang(Context c) {
        return normalizeLang(prefs(c).getString(KEY_UI_LANG, LANG_FA));
    }

    static void setUiLang(Context c, String lang) {
        prefs(c).edit().putString(KEY_UI_LANG, normalizeLang(lang)).apply();
    }

    /** Only pass language codes from installed packs to the engine. */
    static String modelLang(Context c) {
        String lang = prefs(c).getString(KEY_MODEL_LANG, LANG_FA);
        return LanguagePacks.find(c, lang) != null ? lang : LANG_FA;
    }

    static void setModelLang(Context c, String lang) {
        if (LANG_FA.equals(lang) || LanguagePacks.find(c, lang) != null)
            prefs(c).edit().putString(KEY_MODEL_LANG, lang).apply();
    }

    /**
     * Insertion mode when the cursor sits before the end of the text:
     * InsertLogic.MODE_REPLACE_TO_END (default) or MODE_INSERT.
     * A non-empty selection is replaced in both modes.
     */
    static int insertMode(Context c) {
        int m = prefs(c).getInt(KEY_INSERT_MODE, InsertLogic.MODE_REPLACE_TO_END);
        return m >= 0 && m <= InsertLogic.MODE_APPEND ? m : InsertLogic.MODE_REPLACE_TO_END;
    }

    static void setInsertMode(Context c, int mode) {
        prefs(c).edit().putInt(KEY_INSERT_MODE,
                mode >= 0 && mode <= InsertLogic.MODE_APPEND ? mode : InsertLogic.MODE_REPLACE_TO_END).apply();
    }


    static int notifMode(Context c) {
        int m = prefs(c).getInt(KEY_NOTIF_MODE, NOTIF_NORMAL);
        return (m == NOTIF_MINIMAL || m == NOTIF_HIDDEN) ? m : NOTIF_NORMAL;
    }

    static void setNotifMode(Context c, int mode) {
        prefs(c).edit().putInt(KEY_NOTIF_MODE,
                (mode == NOTIF_MINIMAL || mode == NOTIF_HIDDEN)
                        ? mode : NOTIF_NORMAL).apply();
    }

    static int edgeSize(Context c) {
        int s = prefs(c).getInt(KEY_EDGE_SIZE, EDGE_MEDIUM);
        return (s == EDGE_SMALL || s == EDGE_LARGE) ? s : EDGE_MEDIUM;
    }

    static void setEdgeSize(Context c, int size) {
        prefs(c).edit().putInt(KEY_EDGE_SIZE,
                (size == EDGE_SMALL || size == EDGE_LARGE)
                        ? size : EDGE_MEDIUM).apply();
    }

    /** Fully flat tab: flush rectangle, square corners, no stroke/logo depth. */
    static boolean flatTab(Context c) {
        return prefs(c).getBoolean(KEY_FLAT_TAB, false);
    }

    static void setFlatTab(Context c, boolean flat) {
        prefs(c).edit().putBoolean(KEY_FLAT_TAB, flat).apply();
    }

    /** Edge-button opacity percent, 20..100, default 80. */
    static int edgeOpacity(Context c) {
        return clampOpacity(prefs(c).getInt(KEY_EDGE_OPACITY, DEFAULT_EDGE_OPACITY));
    }

    static int clampOpacity(int percent) {
        return Math.max(20, Math.min(100, percent));
    }

    static void setEdgeOpacity(Context c, int percent) {
        prefs(c).edit().putInt(KEY_EDGE_OPACITY, clampOpacity(percent)).apply();
    }

    static boolean continuous(Context c) { return prefs(c).getBoolean("continuous", true); }

    static boolean wifiOnly(Context c) { return prefs(c).getBoolean("wifiOnly",false); }
    static void setWifiOnly(Context c,boolean on) { prefs(c).edit().putBoolean("wifiOnly",on).apply(); }
    static boolean spokenNumbers(Context c) { return prefs(c).getBoolean("spokenNumbers",true); }
    static void setSpokenNumbers(Context c,boolean on) { prefs(c).edit().putBoolean("spokenNumbers",on).apply(); }
    static String voiceEdits(Context c) { return prefs(c).getString("voiceEdits",""); }
    static void setVoiceEdits(Context c,String value) { prefs(c).edit().putString("voiceEdits",value).apply(); }

    static void setContinuous(Context c, boolean on) {
        prefs(c).edit().putBoolean("continuous", on).apply();
    }

    static boolean autoStopEnabled(Context c) {
        return prefs(c).getBoolean(KEY_AUTO_STOP, true);
    }

    static void setAutoStopEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_AUTO_STOP, on).apply();
    }

    static String autoStopCommand(Context c) {
        String cmd = SpeechText.normalizeCommand(
                prefs(c).getString(KEY_AUTO_STOP_CMD, DEFAULT_AUTO_STOP_CMD));
        return cmd.isEmpty() ? DEFAULT_AUTO_STOP_CMD : cmd;
    }

    static void setAutoStopCommand(Context c, String cmd) {
        String n = SpeechText.normalizeCommand(cmd);
        prefs(c).edit().putString(KEY_AUTO_STOP_CMD,
                n.isEmpty() ? DEFAULT_AUTO_STOP_CMD : n).apply();
    }

    /** Copy final text to clipboard too (and as no-field fallback). Default on. */
    static boolean copyClipboard(Context c) {
        return prefs(c).getBoolean(KEY_COPY_CLIPBOARD, true);
    }

    static void setCopyClipboard(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_COPY_CLIPBOARD, on).apply();
    }

    /** Fold stretched words (سلاااام -> سلام). Default on. */
    static boolean elongatedFix(Context c) {
        return prefs(c).getBoolean(KEY_ELONGATED, true);
    }

    static void setElongatedFix(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_ELONGATED, on).apply();
    }

    /** Convert domain-specific English terms spoken in Persian to English. Default on. */
    static boolean englishTerms(Context c) {
        return prefs(c).getBoolean(KEY_ENGLISH_TERMS, true);
    }

    static void setEnglishTerms(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_ENGLISH_TERMS, on).apply();
    }

    static String englishTermsCustom(Context c) {
        return prefs(c).getString(KEY_ENGLISH_TERMS_CUSTOM, "");
    }

    static void setEnglishTermsCustom(Context c, String rules) {
        prefs(c).edit().putString(KEY_ENGLISH_TERMS_CUSTOM, rules == null ? "" : rules.trim()).apply();
    }

    /** Show floating button only when a text field is focused. Default off. */
    static boolean onlyInTextField(Context c) {
        return prefs(c).getBoolean(KEY_ONLY_IN_TEXT_FIELD, false);
    }

    static void setOnlyInTextField(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_ONLY_IN_TEXT_FIELD, on).apply();
    }

}
