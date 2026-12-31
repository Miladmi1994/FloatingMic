package ir.milad.floatingmic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Voice emoji commands, Persian and English, applied to the transcript
 * before insertion. Both languages work in either dictation mode, and
 * can mix in one sentence.
 *
 * Examples:
 *   «سه تا ایموجی خنده»   -> 😂😂😂     "three laughing emojis" -> 😂😂😂
 *   «دو تا قلب»           -> ❤️❤️       "two hearts"            -> ❤️❤️
 *   «ایموجی آتیش»         -> 🔥         "emoji fire" / "fire emoji" -> 🔥
 *   «قلب سه تا»           -> ❤️❤️❤️     "heart three times"     -> ❤️❤️❤️
 *
 * Patterns accepted (count = یک..بیست / one..twenty or digits in any of
 * the three digit sets, capped at {@link #MAX_COUNT}; English names may
 * be plural):
 *   [count] [تا|دونه|times|x] [ایموجی|emoji] NAME [emoji]
 *   ایموجی/emoji NAME [count] [تا|times]
 *   NAME count [تا|times]
 *   NAME alone, only when it is the whole transcript (so ordinary
 *   sentences containing e.g. «قلب» or "heart" are never rewritten).
 *
 * Pure Java (no Android imports) so it is unit-testable on the JVM:
 * see android/test + android/run-tests.sh.
 */
final class EmojiCommands {

    static final int MAX_COUNT = 20;

    private EmojiCommands() {}

    // name (one or more words, space-separated) -> emoji
    private static final Map<String, String> EMOJI = new HashMap<>();
    private static final Map<String, Integer> NUMBERS = new HashMap<>();
    private static int maxNameWords = 1;

    static {
        // laughter / faces
        put("خنده", "😂"); put("قهقهه", "🤣"); put("لبخند", "🙂");
        put("چشمک", "😉"); put("چشمکی", "😉");
        put("تعجب", "😲"); put("حیرت", "😲"); put("شگفت زده", "😲");
        put("گریه", "😭"); put("اشک", "😢"); put("ناراحت", "😔");
        put("خوشحال", "😊"); put("عاشق", "😍"); put("چشم قلبی", "😍");
        put("بوس", "😘"); put("بوسه", "😘"); put("بغل", "🤗");
        put("عصبانی", "😡"); put("خواب", "😴"); put("خواب آلود", "😴");
        put("فکر", "🤔"); put("فکری", "🤔"); put("خسته", "😩");
        put("مریض", "🤒"); put("شیطان", "😈"); put("فرشته", "😇");
        put("زبان", "😛"); put("سکوت", "🤫"); put("خجالت", "🙈");
        put("پولدار", "🤑"); put("دیوانه", "🤪");
        // hands / gestures
        put("لایک", "👍"); put("شست", "👍"); put("شست بالا", "👍");
        put("دیس لایک", "👎"); put("اوکی", "👌"); put("دعا", "🙏");
        put("تشویق", "👏"); put("دست زدن", "👏"); put("دست", "👏");
        put("چشم", "👀"); put("مغز", "🧠");
        // objects / nature
        put("قلب", "❤️"); put("قلب قرمز", "❤️");
        put("آتیش", "🔥"); put("اتیش", "🔥"); put("آتش", "🔥"); put("اتش", "🔥");
        put("گل", "🌹"); put("رز", "🌹"); put("ستاره", "⭐");
        put("ماه", "🌙"); put("خورشید", "☀️"); put("قهوه", "☕");
        put("کیک", "🎂"); put("تولد", "🎂"); put("جشن", "🎉"); put("تبریک", "🎉");
        put("پول", "💰"); put("موشک", "🚀"); put("گربه", "🐱"); put("سگ", "🐶");
        put("قلب شکسته", "💔"); put("برق", "⚡"); put("رنگین کمان", "🌈");

        // English names (plurals are de-pluralized at match time)
        put("laugh", "😂"); put("laughing", "😂"); put("laughter", "😂");
        put("rofl", "🤣"); put("smile", "🙂"); put("smiling", "🙂");
        put("wink", "😉"); put("winking", "😉");
        put("surprised", "😲"); put("wow", "😲"); put("shocked", "😲");
        put("cry", "😭"); put("crying", "😭"); put("tear", "😢");
        put("sad", "😔"); put("happy", "😊"); put("love", "😍");
        put("in love", "😍"); put("heart eyes", "😍");
        put("kiss", "😘"); put("hug", "🤗"); put("angry", "😡"); put("mad", "😡");
        put("sleep", "😴"); put("sleepy", "😴"); put("thinking", "🤔");
        put("think", "🤔"); put("tired", "😩"); put("sick", "🤒");
        put("devil", "😈"); put("angel", "😇"); put("tongue", "😛");
        put("shush", "🤫"); put("quiet", "🤫"); put("shy", "🙈");
        put("thumbs up", "👍"); put("like", "👍");
        put("thumbs down", "👎"); put("dislike", "👎");
        put("ok", "👌"); put("okay", "👌"); put("pray", "🙏"); put("praying", "🙏");
        put("clap", "👏"); put("clapping", "👏"); put("applause", "👏");
        put("eyes", "👀"); put("eye", "👀"); put("brain", "🧠");
        put("heart", "❤️"); put("red heart", "❤️"); put("broken heart", "💔");
        put("fire", "🔥"); put("flame", "🔥");
        put("flower", "🌹"); put("rose", "🌹"); put("star", "⭐");
        put("moon", "🌙"); put("sun", "☀️"); put("coffee", "☕");
        put("cake", "🎂"); put("birthday", "🎂");
        put("party", "🎉"); put("celebration", "🎉"); put("congrats", "🎉");
        put("money", "💰"); put("rocket", "🚀"); put("cat", "🐱"); put("dog", "🐶");
        put("lightning", "⚡"); put("bolt", "⚡"); put("rainbow", "🌈");

        String[] words = {"صفر", "یک", "دو", "سه", "چهار", "پنج", "شش", "هفت",
                "هشت", "نه", "ده", "یازده", "دوازده", "سیزده", "چهارده",
                "پانزده", "شانزده", "هفده", "هجده", "نوزده", "بیست"};
        for (int i = 0; i < words.length; i++) NUMBERS.put(words[i], i);
        NUMBERS.put("یه", 1);
        NUMBERS.put("یکی", 1);
        String[] enWords = {"zero", "one", "two", "three", "four", "five", "six",
                "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen",
                "fourteen", "fifteen", "sixteen", "seventeen", "eighteen",
                "nineteen", "twenty"};
        for (int i = 0; i < enWords.length; i++) NUMBERS.put(enWords[i], i);
    }

    private static void put(String name, String emoji) {
        EMOJI.put(name, emoji);
        maxNameWords = Math.max(maxNameWords, name.split(" ").length);
    }

    private static final Pattern WORD = Pattern.compile("[\\p{L}]+|[\\p{N}]+");

    private static final class Tok {
        final int start, end;
        final String norm; // normalized for matching
        Tok(int s, int e, String n) { start = s; end = e; norm = n; }
    }

    private static String normalize(String w) {
        StringBuilder b = new StringBuilder(w.length());
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            if (c == 'ي') c = 'ی';
            else if (c == 'ك') c = 'ک';
            else if (c == 'ة') c = 'ه';
            else if (c >= '۰' && c <= '۹') c = (char) ('0' + (c - '۰'));
            else if (c >= '٠' && c <= '٩') c = (char) ('0' + (c - '٠'));
            b.append(Character.toLowerCase(c));
        }
        return b.toString();
    }

    private static boolean isEmojiMarker(String w) {
        return w.equals("ایموجی") || w.equals("اموجی") || w.equals("اموژی")
                || w.equals("ایموجیها") || w.equals("اموجیها")
                || w.equals("emoji") || w.equals("emojis");
    }

    private static boolean isCounter(String w) {
        return w.equals("تا") || w.equals("دونه") || w.equals("دانه")
                || w.equals("times") || w.equals("x");
    }

    /** Count value of a token, or -1. Handles «سه‌تا» glued as «سهتا» / «3تا». */
    private static int countOf(Tok t) {
        Integer n = NUMBERS.get(t.norm);
        if (n != null) return n;
        if (t.norm.matches("[0-9]+")) {
            try { return Integer.parseInt(t.norm); } catch (NumberFormatException e) { return -1; }
        }
        for (String suffix : new String[]{"تا", "دونه", "دانه"}) {
            if (t.norm.length() > suffix.length() && t.norm.endsWith(suffix)) {
                String head = t.norm.substring(0, t.norm.length() - suffix.length());
                Integer m = NUMBERS.get(head);
                if (m != null) return m;
                if (head.matches("[0-9]+")) {
                    try { return Integer.parseInt(head); } catch (NumberFormatException e) { return -1; }
                }
            }
        }
        return -1;
    }

    private static boolean gluedCounter(Tok t) {
        // true when the counter word is glued onto the count token (سهتا / 3تا)
        return !NUMBERS.containsKey(t.norm) && !t.norm.matches("[0-9]+") && countOf(t) >= 0;
    }

    /** Longest emoji name starting at token i; returns {wordCount} or null. */
    private static String nameAt(List<Tok> toks, int i, int[] wordsOut) {
        for (int len = Math.min(maxNameWords, toks.size() - i); len >= 1; len--) {
            StringBuilder b = new StringBuilder();
            for (int j = 0; j < len; j++) {
                if (j > 0) b.append(' ');
                b.append(toks.get(i + j).norm);
            }
            String name = b.toString();
            String emoji = EMOJI.get(name);
            if (emoji == null) emoji = EMOJI.get(depluralize(name));
            if (emoji != null) {
                wordsOut[0] = len;
                return emoji;
            }
        }
        return null;
    }

    /** English plural -> singular for the last word: hearts->heart, kisses->kiss. */
    private static String depluralize(String name) {
        int sp = name.lastIndexOf(' ');
        String head = sp < 0 ? "" : name.substring(0, sp + 1);
        String last = sp < 0 ? name : name.substring(sp + 1);
        if (last.length() > 3 && last.endsWith("ies")) {
            last = last.substring(0, last.length() - 3) + "y";
        } else if (last.length() > 2 && last.endsWith("es")) {
            last = last.substring(0, last.length() - 2);
        } else if (last.length() > 1 && last.endsWith("s")) {
            last = last.substring(0, last.length() - 1);
        }
        return head + last;
    }

    private static String repeat(String emoji, int count) {
        int n = Math.max(1, Math.min(MAX_COUNT, count));
        StringBuilder b = new StringBuilder(emoji.length() * n);
        for (int i = 0; i < n; i++) b.append(emoji);
        return b.toString();
    }

    static String apply(String text) {
        if (text == null || text.trim().isEmpty()) return text == null ? "" : text;

        List<Tok> toks = new ArrayList<>();
        Matcher m = WORD.matcher(text);
        while (m.find()) toks.add(new Tok(m.start(), m.end(), normalize(m.group())));
        if (toks.isEmpty()) return text;

        StringBuilder out = new StringBuilder(text.length());
        int copiedUpTo = 0; // offset in original text already emitted
        int i = 0;
        int[] nameWords = new int[1];

        while (i < toks.size()) {
            int spanStartTok = i;
            int j = i;
            int count = -1;
            boolean marker = false;
            String emoji = null;

            // Pattern A: [count] [تا|times] [ایموجی|emoji [ها/های]] NAME [emoji]
            int c = countOf(toks.get(j));
            if (c < 0 && (toks.get(j).norm.equals("a") || toks.get(j).norm.equals("an"))
                    && j + 1 < toks.size() && isEmojiMarker(toks.get(j + 1).norm)) {
                c = 1; // "an emoji heart"
            }
            if (c > 0) {
                count = c;
                j++;
                if (!gluedCounter(toks.get(j - 1)) && j < toks.size()
                        && isCounter(toks.get(j).norm)) j++;
            }
            if (j < toks.size() && isEmojiMarker(toks.get(j).norm)) {
                marker = true;
                j++;
                if (j < toks.size() && (toks.get(j).norm.equals("ها")
                        || toks.get(j).norm.equals("های"))) j++;
            }
            if ((count > 0 || marker) && j < toks.size()) {
                emoji = nameAt(toks, j, nameWords);
                if (emoji != null) {
                    j += nameWords[0];
                    // "three laughing emojis": trailing marker is part of it
                    if (j < toks.size() && isEmojiMarker(toks.get(j).norm)) j++;
                }
            }

            // Pattern B: ایموجی NAME [count] [تا]  (A already covers marker-first
            // with no trailing count; B adds the trailing count)
            if (emoji != null && marker && count < 0 && j < toks.size()) {
                int c2 = countOf(toks.get(j));
                if (c2 > 0) {
                    count = c2;
                    j++;
                    if (j < toks.size() && isCounter(toks.get(j).norm)) j++;
                }
            }

            // Pattern C: NAME count [تا]
            if (emoji == null) {
                j = i;
                String e = nameAt(toks, j, nameWords);
                if (e != null && j + nameWords[0] < toks.size()) {
                    int c3 = countOf(toks.get(j + nameWords[0]));
                    if (c3 > 0) {
                        emoji = e;
                        count = c3;
                        j += nameWords[0] + 1;
                        if (j < toks.size() && isCounter(toks.get(j).norm)) j++;
                    }
                }
            }

            // Pattern E: NAME ایموجی/emoji ("fire emoji")
            if (emoji == null) {
                j = i;
                String e = nameAt(toks, j, nameWords);
                if (e != null && j + nameWords[0] < toks.size()
                        && isEmojiMarker(toks.get(j + nameWords[0]).norm)) {
                    emoji = e;
                    count = 1;
                    j += nameWords[0] + 1;
                }
            }

            // Pattern D: bare NAME as the whole transcript
            if (emoji == null && toks.size() <= maxNameWords) {
                String e = nameAt(toks, 0, nameWords);
                if (e != null && nameWords[0] == toks.size()) {
                    emoji = e;
                    count = 1;
                    spanStartTok = 0;
                    j = toks.size();
                }
            }

            if (emoji == null) {
                i++;
                continue;
            }
            int spanStart = toks.get(spanStartTok).start;
            int spanEnd = toks.get(j - 1).end;
            String phrase = text.substring(spanStart, spanEnd);
            if (BOUNDARY.matcher(phrase).find() || (!marker && count>0
                    && (emoji.equals("🌙") || emoji.equals("👀"))
                    && !isEmojiMarker(toks.get(j-1).norm) && !isCounter(toks.get(j-1).norm)
                    && !gluedCounter(toks.get(i)) && !isCounter(toks.get(i+1).norm))) {
                i++;
                continue;
            }
            out.append(text, copiedUpTo, spanStart);
            out.append(repeat(emoji, count > 0 ? count : 1));
            copiedUpTo = spanEnd;
            i = j;
        }
        out.append(text, copiedUpTo, text.length());

        String result = out.toString();
        // «❤️❤️ و 😂😂» -> «❤️❤️😂😂»: drop a lone «و» between two emoji groups.
        // NB: Java regex matches supplementary code points as one unit, so
        // surrogate-range classes do not match emoji; \\p{So} does.
        result = result.replaceAll(
                "([\\u2600-\\u27BF\\uFE0F]|\\p{So})\\s+(?:و|and)\\s+"
                        + "(?=[\\u2600-\\u27BF]|\\p{So})", "$1");
        // Collapse runs of spaces/tabs left by removed command words.
        result = result.replaceAll("[ \\t]{2,}", " ").trim();
        return result;
    }
    private static final Pattern BOUNDARY = Pattern.compile("[.!?؟؛;…\\r\\n]");
}
