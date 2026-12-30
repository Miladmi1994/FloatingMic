package ir.milad.floatingmic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Replaces spoken Persian transliterations of domain-specific English terms
 * with their standard English spelling (e.g. «کامیت» -> "commit", «پوش» -> "push",
 * «فیگما» -> "Figma", «سئو» -> "SEO", «ام‌آرآی» -> "MRI").
 *
 * Ordinary loanwords that are natural in Persian («کنسل», «اوکی», «تلفن») are
 * intentionally omitted so Persian prose stays natural. Users can add custom
 * mappings ("فارسی=English") or exclude built-in ones ("-فارسی").
 *
 * Pure Java (no Android imports) so it is JVM-tested in LogicTest.
 */
final class EnglishTerms {

    private EnglishTerms() {}

    static final Map<String, String> BUILTIN = buildBuiltin();

    private static Map<String, String> buildBuiltin() {
        Map<String, String> m = new LinkedHashMap<>();

        // ---- Software, Git, DevOps, Programming ----
        put(m, "کامیت", "commit");
        put(m, "پوش", "push");
        put(m, "مرج", "merge");
        put(m, "ریبیس", "rebase");
        put(m, "برنچ", "branch");
        put(m, "چک‌اوت", "checkout");
        put(m, "چک اوت", "checkout");
        put(m, "استش", "stash");
        put(m, "پول ریکوئست", "pull request");
        put(m, "کد ریویو", "code review");
        put(m, "ریپو", "repo");
        put(m, "ریپازیتوری", "repository");
        put(m, "گیت", "Git");
        put(m, "گیت‌هاب", "GitHub");
        put(m, "گیت هاب", "GitHub");
        put(m, "گیت‌لب", "GitLab");
        put(m, "گیت لب", "GitLab");
        put(m, "دیباگ", "debug");
        put(m, "دیپلوی", "deploy");
        put(m, "دیپلویمنت", "deployment");
        put(m, "ریلیز", "release");
        put(m, "ریفاکتور", "refactor");
        put(m, "ای‌پی‌آی", "API");
        put(m, "ای پی آی", "API");
        put(m, "اس‌دی‌کی", "SDK");
        put(m, "اس دی کی", "SDK");
        put(m, "اندپوینت", "endpoint");
        put(m, "وب‌هوک", "webhook");
        put(m, "وب هوک", "webhook");
        put(m, "وب‌سوکت", "WebSocket");
        put(m, "بک‌اند", "backend");
        put(m, "بک اند", "backend");
        put(m, "فرانت‌اند", "frontend");
        put(m, "فرانت اند", "frontend");
        put(m, "فول‌استک", "full-stack");
        put(m, "فول استک", "full-stack");
        put(m, "دیتابیس", "database");
        put(m, "کوئری", "query");
        put(m, "اسکیما", "schema");
        put(m, "مایگریشن", "migration");
        put(m, "داکر", "Docker");
        put(m, "کوبرنتیز", "Kubernetes");
        put(m, "کانتینر", "container");
        put(m, "میکروسرویس", "microservice");
        put(m, "دواپس", "DevOps");
        put(m, "سی‌آی‌سی‌دی", "CI/CD");
        put(m, "پایپ‌لاین", "pipeline");
        put(m, "پایتون", "Python");
        put(m, "جاوااسکریپت", "JavaScript");
        put(m, "جاوا اسکریپت", "JavaScript");
        put(m, "تایپ‌اسکریپت", "TypeScript");
        put(m, "تایپ اسکریپت", "TypeScript");
        put(m, "ری‌اکت", "React");
        put(m, "ری اکت", "React");
        put(m, "نکست‌جی‌اس", "Next.js");
        put(m, "نودجی‌اس", "Node.js");
        put(m, "نود جی اس", "Node.js");
        put(m, "انگولار", "Angular");
        put(m, "فلاتر", "Flutter");
        put(m, "کاتلین", "Kotlin");
        put(m, "سوییفت", "Swift");
        put(m, "لاراول", "Laravel");
        put(m, "جنگو", "Django");
        put(m, "اس‌کیو‌ال", "SQL");
        put(m, "پستگرس", "PostgreSQL");
        put(m, "مانگودی‌بی", "MongoDB");
        put(m, "ردیس", "Redis");
        put(m, "انجین‌ایکس", "Nginx");
        put(m, "لینوکس", "Linux");
        put(m, "اوبونتو", "Ubuntu");
        put(m, "وی‌اس‌کد", "VS Code");
        put(m, "اندروید استودیو", "Android Studio");
        put(m, "اکس‌کد", "Xcode");
        put(m, "فایربیس", "Firebase");
        put(m, "ای‌دبلیو‌اس", "AWS");
        put(m, "آژور", "Azure");
        put(m, "جیسون", "JSON");
        put(m, "ایکس‌ام‌ال", "XML");
        put(m, "اچ‌تی‌ام‌ال", "HTML");
        put(m, "سی‌اس‌اس", "CSS");
        put(m, "اس‌وی‌جی", "SVG");
        put(m, "پی‌دی‌اف", "PDF");
        put(m, "اس‌اس‌اچ", "SSH");
        put(m, "اس‌اس‌ال", "SSL");
        put(m, "دی‌ان‌اس", "DNS");
        put(m, "وی‌پی‌ان", "VPN");
        put(m, "فایروال", "firewall");
        put(m, "پرامپت", "prompt");
        put(m, "چت‌جی‌پی‌تی", "ChatGPT");
        put(m, "چت جی پی تی", "ChatGPT");
        put(m, "جمنای", "Gemini");
        put(m, "یونیت تست", "unit test");
        put(m, "باگ", "bug");
        put(m, "هات‌فیکس", "hotfix");
        put(m, "تایم‌اوت", "timeout");

        // ---- Design, Media, Creative ----
        put(m, "فیگما", "Figma");
        put(m, "فتوشاپ", "Photoshop");
        put(m, "ایلاستریتور", "Illustrator");
        put(m, "پریمیر", "Premiere");
        put(m, "افتر افکت", "After Effects");
        put(m, "افترافکت", "After Effects");
        put(m, "بلندر", "Blender");
        put(m, "اتوکد", "AutoCAD");
        put(m, "تری‌دی‌مکس", "3ds Max");
        put(m, "یوآی", "UI");
        put(m, "یو آی", "UI");
        put(m, "یوایکس", "UX");
        put(m, "یو ایکس", "UX");
        put(m, "وایرفریم", "wireframe");
        put(m, "پروتوتایپ", "prototype");
        put(m, "دیزاین سیستم", "design system");
        put(m, "موکاپ", "mockup");
        put(m, "تایپوگرافی", "typography");
        put(m, "برندبوک", "brandbook");
        put(m, "رندر", "render");

        // ---- Business, Marketing, Product, Finance ----
        put(m, "سئو", "SEO");
        put(m, "سی‌آرام", "CRM");
        put(m, "سی آر ام", "CRM");
        put(m, "ای‌آرپی", "ERP");
        put(m, "کی‌پی‌آی", "KPI");
        put(m, "کی پی آی", "KPI");
        put(m, "اوکی‌آر", "OKR");
        put(m, "آراوآی", "ROI");
        put(m, "بی‌توبی", "B2B");
        put(m, "بی‌توسی", "B2C");
        put(m, "ام‌وی‌پی", "MVP");
        put(m, "اسپرینت", "sprint");
        put(m, "اسکرام", "Scrum");
        put(m, "کانبان", "Kanban");
        put(m, "بک‌لاگ", "backlog");
        put(m, "بک لاگ", "backlog");
        put(m, "رودمپ", "roadmap");
        put(m, "پیچ‌دک", "pitch deck");
        put(m, "لندینگ پیج", "landing page");
        put(m, "ایمیل مارکتینگ", "email marketing");
        put(m, "کانتنت مارکتینگ", "content marketing");
        put(m, "گوگل ادز", "Google Ads");
        put(m, "گوگل آنالیتیکس", "Google Analytics");
        put(m, "اکسل", "Excel");
        put(m, "پاورپوینت", "PowerPoint");
        put(m, "نوشن", "Notion");
        put(m, "ترلو", "Trello");
        put(m, "جیرا", "Jira");
        put(m, "اسلک", "Slack");
        put(m, "دیسکورد", "Discord");
        put(m, "لینکدین", "LinkedIn");
        put(m, "بیت‌کوین", "Bitcoin");
        put(m, "اتریوم", "Ethereum");
        put(m, "تتر", "Tether");
        put(m, "بلاک‌چین", "blockchain");
        put(m, "فارکس", "Forex");

        // ---- Medical, Science, Engineering ----
        put(m, "ام‌آرآی", "MRI");
        put(m, "ام آر آی", "MRI");
        put(m, "سی‌تی اسکن", "CT scan");
        put(m, "سی تی اسکن", "CT scan");
        put(m, "ای‌سی‌جی", "ECG");
        put(m, "دی‌ان‌ای", "DNA");
        put(m, "آران‌ای", "RNA");
        put(m, "پی‌سی‌آر", "PCR");
        put(m, "آی‌سی‌یو", "ICU");
        put(m, "سی‌سی‌یو", "CCU");
        put(m, "متلب", "MATLAB");
        put(m, "سالیدورکس", "SolidWorks");
        put(m, "آردوینو", "Arduino");
        put(m, "رزبری پای", "Raspberry Pi");
        put(m, "آی‌او‌تی", "IoT");
        put(m, "پی‌ال‌سی", "PLC");

        return Collections.unmodifiableMap(m);
    }

    private static void put(Map<String, String> m, String fa, String en) {
        String key = normalizePhrase(fa);
        if (!key.isEmpty()) m.put(key, en);
    }

    /**
     * Apply built-in + custom English term replacements to Persian text.
     *
     * @param text        input text
     * @param customRules optional newline-separated rules:
     *                    {@code فارسی=English} to add/override, or {@code -فارسی} to disable a built-in term.
     */
    static String apply(String text, String customRules) {
        if (text == null || text.isEmpty()) return text == null ? "" : text;

        Map<String, String> dict = BUILTIN;
        Set<String> excluded = Collections.emptySet();
        int maxWords = 3;

        if (customRules != null && !customRules.trim().isEmpty()) {
            dict = new HashMap<>(BUILTIN);
            excluded = new HashSet<>();
            String[] lines = customRules.split("\\r?\\n");
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("-")) {
                    String k = normalizePhrase(line.substring(1));
                    if (!k.isEmpty()) excluded.add(k);
                    continue;
                }
                int sep = line.indexOf('=');
                if (sep < 0) sep = line.indexOf("->");
                if (sep <= 0) continue;
                int valStart = line.charAt(sep) == '=' ? sep + 1 : sep + 2;
                String k = normalizePhrase(line.substring(0, sep));
                String v = line.substring(valStart).trim();
                if (!k.isEmpty() && !v.isEmpty()) {
                    dict.put(k, v);
                    excluded.remove(k);
                    int words = countSpaces(k) + 1;
                    if (words > maxWords) maxWords = words;
                }
            }
        }

        List<String> words = new ArrayList<>();
        List<String> normWords = new ArrayList<>();
        List<String> seps = new ArrayList<>();
        tokenize(text, words, normWords, seps);
        if (words.isEmpty()) return text;

        StringBuilder out = new StringBuilder(text.length());
        out.append(seps.get(0));
        int n = words.size();
        int i = 0;
        while (i < n) {
            String matched = null;
            int matchedLen = 0;
            int maxTry = Math.min(maxWords, n - i);
            for (int len = maxTry; len >= 1; len--) {
                if (len > 1 && !onlySpacesBetween(seps, i, len)) continue;
                String phrase = joinNorm(normWords, i, len);
                if (!excluded.contains(phrase)) {
                    String hit = dict.get(phrase);
                    if (hit != null) {
                        matched = hit;
                        matchedLen = len;
                        break;
                    }
                }
            }
            if (matched != null) {
                out.append(matched);
                i += matchedLen;
                out.append(seps.get(i));
            } else {
                out.append(words.get(i));
                i++;
                out.append(seps.get(i));
            }
        }
        return out.toString();
    }

    private static boolean onlySpacesBetween(List<String> seps, int startWord, int len) {
        for (int k = startWord + 1; k < startWord + len; k++) {
            String s = seps.get(k);
            for (int j = 0; j < s.length(); j++) {
                char c = s.charAt(j);
                if (c != ' ' && c != '\t' && c != '\u200c') return false;
            }
        }
        return true;
    }

    private static String joinNorm(List<String> normWords, int start, int len) {
        if (len == 1) return normWords.get(start);
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < len; k++) {
            if (k > 0) sb.append(' ');
            sb.append(normWords.get(start + k));
        }
        return sb.toString();
    }

    private static int countSpaces(String s) {
        int c = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ' ') c++;
        return c;
    }

    private static void tokenize(String text, List<String> words,
                                 List<String> normWords, List<String> seps) {
        int i = 0, n = text.length();
        StringBuilder sep = new StringBuilder();
        while (i < n) {
            int cp = text.codePointAt(i);
            if (isWordChar(cp)) {
                seps.add(sep.toString());
                sep.setLength(0);
                int start = i;
                while (i < n) {
                    int c = text.codePointAt(i);
                    if (!isWordChar(c) && c != '\u200c') break;
                    i += Character.charCount(c);
                }
                int end = i;
                while (end > start && text.charAt(end - 1) == '\u200c') end--;
                String w = text.substring(start, end);
                words.add(w);
                normWords.add(normalizeWord(w));
                if (end < i) sep.append(text, end, i);
            } else {
                sep.appendCodePoint(cp);
                i += Character.charCount(cp);
            }
        }
        seps.add(sep.toString());
    }

    private static boolean isWordChar(int cp) {
        return Character.isLetterOrDigit(cp) || cp == 0x0640
                || Character.getType(cp) == Character.NON_SPACING_MARK;
    }

    static String normalizePhrase(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        boolean prevSpace = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK || c == 'ـ') continue;
            if (Character.isWhitespace(c) || c == '\u200c') {
                if (!prevSpace) { sb.append(' '); prevSpace = true; }
            } else {
                sb.append(foldChar(c));
                prevSpace = false;
            }
        }
        int len = sb.length();
        if (len > 0 && sb.charAt(len - 1) == ' ') sb.setLength(len - 1);
        return sb.toString();
    }

    private static String normalizeWord(String w) {
        return normalizePhrase(w);
    }

    private static char foldChar(char c) {
        if (c == 'ي' || c == 'ى') return 'ی';
        if (c == 'ك') return 'ک';
        if (c == 'أ' || c == 'إ' || c == 'ٱ' || c == 'آ') return 'ا';
        if (c == 'ة') return 'ه';
        return Character.toLowerCase(c);
    }
}
