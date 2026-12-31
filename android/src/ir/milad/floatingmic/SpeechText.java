package ir.milad.floatingmic;

/**
 * Pure-Java speech-text cleanups (unit-tested on the JVM):
 *
 * 1) Elongated / stretched-word writing heuristic. When a speaker
 *    stretches a word («سلاااام», «خووووب», "soooo", "loooove") the ASR
 *    often writes the stretched letter/syllable out. We fold it back to
 *    the normal spelling:
 *      - a run of 3+ identical letters collapses to one
 *        (سلاااام -> سلام, hellooo -> hello, yessss -> yes);
 *      - kashida/tatweel (ـ) stretching is removed (ســـلام -> سلام);
 *      - a 2-3 letter syllable repeated 3+ times in one token folds to
 *        two repeats (بابابابا -> بابا), which keeps natural doubles
 *        like ماما / دادا / ههه (laughter) intact;
 *      - laughter tokens (هههه, خخخ, hahaha) are kept, capped.
 *    Runs of exactly two letters are never touched (الله, book, see),
 *    numbers/emoji/punctuation pass through, and spaced repetitions
 *    («نه نه نه») are ordinary speech and stay.
 *
 * 2) Customizable auto-stop voice command (default «تمام»): when the
 *    transcript ENDS with the command as whole word(s), the command is
 *    stripped and recording should stop. A command in the middle of a
 *    sentence («تمام شد», "تمام کارها") never triggers.
 */
final class SpeechText {

    private SpeechText() {}

    // ---------- elongated-word normalization ----------

    static String normalizeElongated(String text) {
        if (text == null || text.isEmpty()) return text == null ? "" : text;
        StringBuilder out = new StringBuilder(text.length());
        int i = 0, n = text.length();
        while (i < n) {
            int cp = text.codePointAt(i);
            if (Character.isLetter(cp) || cp == 0x0640) { // letter or tatweel
                int j = i;
                while (j < n) {
                    int c = text.codePointAt(j);
                    if (!Character.isLetter(c) && !isMark(c)) break;
                    j += Character.charCount(c);
                }
                out.append(normalizeWord(text.substring(i, j)));
                i = j;
            } else {
                out.appendCodePoint(cp);
                i += Character.charCount(cp);
            }
        }
        // Some decoders split a sustained vowel into single-letter tokens.
        // Require three isolated vowels; keep ordinary repeated words intact.
        java.util.regex.Matcher vowels = SPLIT_VOWEL.matcher(out);
        if (!vowels.find()) return out.toString();
        StringBuffer joined = new StringBuffer();
        do {
            String vowel = vowels.group(1);
            int start = vowels.start();
            boolean attached = start > 0 && Character.isLetter(out.charAt(start-1));
            boolean repeated = attached && foldChar(out.charAt(start-1)) == foldChar(vowel.charAt(0));
            vowels.appendReplacement(joined, (attached ? "" : " ") + (repeated ? "" : vowel));
        } while (vowels.find());
        return vowels.appendTail(joined).toString();
    }

    private static final java.util.regex.Pattern SPLIT_VOWEL = java.util.regex.Pattern.compile(
            "[ \\t]+([ای])(?:[ \\t]+\\1){2,}(?![\\p{L}\\p{N}])");

    private static String normalizeWord(String word) {
        // Drop tatweel stretching entirely.
        String w = word.replace("ـ", "");
        if (w.length() < 3) return w;
        if (isLaughter(w)) return capLaughter(w);

        // Collapse runs of 3+ identical letters to a single letter.
        StringBuilder sb = new StringBuilder(w.length());
        int i = 0;
        while (i < w.length()) {
            char c = w.charAt(i);
            int j = i + 1;
            while (j < w.length() && isMark(w.charAt(j))) j++;
            int firstEnd = j, run = 1;
            while (j < w.length() && foldChar(w.charAt(j)) == foldChar(c)) {
                run++;
                j++;
                while (j < w.length() && isMark(w.charAt(j))) j++;
            }
            sb.append(w, i, run >= 3 ? firstEnd : j);
            i = j;
        }
        w = sb.toString();

        // Fold a short syllable repeated 3+ times (whole token) to two.
        for (int unit = 2; unit <= 3; unit++) {
            if (w.length() >= unit * 3 && w.length() % unit == 0) {
                String u = w.substring(0, unit);
                boolean all = true;
                for (int k = unit; k < w.length(); k += unit) {
                    if (!w.substring(k, k + unit).equals(u)) { all = false; break; }
                }
                if (all) return u + u;
            }
        }
        // Stretched final syllable: سلامامام -> سلام (tail unit x3+).
        for (int unit = 2; unit <= 3; unit++) {
            if (w.length() > unit * 3) {
                String u = w.substring(w.length() - unit);
                int repeats = 0, k = w.length();
                while (k >= unit && w.substring(k - unit, k).equals(u)) {
                    repeats++;
                    k -= unit;
                }
                // Only when the repeated tail is not the whole word and
                // the head already ends with the unit once (سلام + ام ام).
                if (repeats >= 3 && k > 0) {
                    return w.substring(0, k + unit);
                }
            }
        }
        return w;
    }

    private static boolean isLaughter(String w) {
        String lower = w.toLowerCase(java.util.Locale.ROOT);
        if (lower.matches("(ha)+h?") || lower.matches("(he)+h?")) return true;
        // ههه… / خخخ… single-letter laughter runs.
        char c = w.charAt(0);
        if (c == 'ه' || c == 'خ') {
            for (int i = 1; i < w.length(); i++) if (w.charAt(i) != c) return false;
            return w.length() >= 3;
        }
        return false;
    }

    private static String capLaughter(String w) {
        // Keep the laugh, just don't let a long stretch flood the text.
        return w.length() > 6 ? w.substring(0, 6) : w;
    }

    // ---------- auto-stop voice command ----------

    static final class StopResult {
        final boolean triggered;
        final String text; // transcript with the command stripped

        StopResult(boolean triggered, String text) {
            this.triggered = triggered;
            this.text = text;
        }
    }

    /** Normalize a user-typed command: trim, collapse spaces, no punctuation. */
    static String normalizeCommand(String command) {
        if (command == null) return "";
        String c = command.replaceAll("[\\s\\p{Z}\\u200b-\\u200f]+", " ").trim()
                .replaceAll("^[\\p{P} ]+|[\\p{P} ]+$", "");
        if (c.codePointCount(0, c.length()) > 40) return "";
        return WORD.matcher(c.replace("ـ", "")).find() ? c : "";
    }

    /**
     * If {@code text} ends with {@code command} as whole word(s)
     * (trailing punctuation/space allowed), strip it and report
     * triggered. Matching is case-insensitive and ignores Arabic/Persian
     * ي/ك variants and ZWNJ-vs-space differences.
     */
    static StopResult checkAutoStop(String text, String command) {
        String t = text == null ? "" : text;
        String cmd = normalizeCommand(command);
        if (cmd.isEmpty() || t.trim().isEmpty()) return new StopResult(false, t);

        // Work backwards in the original string. Folding can change lengths;
        // never use offsets from the normalized text to cut the transcript.
        String key = commandKey(cmd.substring(0, commandEnd(cmd)));
        if (key.isEmpty()) return new StopResult(false, t);
        int end = commandEnd(t);
        String suffix = "";
        while (end > 0 && suffix.length() < key.length()) {
            while (end > 0 && (separator(t.charAt(end - 1)) || isMark(t.charAt(end - 1)))) end--;
            int start = end;
            while (start > 0 && !separator(t.charAt(start - 1))) start--;
            if (start == end) break;
            String part = commandKey(t.substring(start, end));
            if (part.isEmpty()) break;
            suffix = suffix.isEmpty() ? part : part + " " + suffix;
            if (suffix.equals(key)) {
                String prefix = t.substring(0, start).replaceAll("[\\s\\p{Z}\\p{Cf}،,؛;«“]+$", "").trim();
                return new StopResult(true, prefix);
            }
            end = start;
        }
        return new StopResult(false, t);
    }

    private static int commandEnd(String text) {
        int end=text.length();
        while (end>0) {
            int cp=text.codePointBefore(end), type=Character.getType(cp);
            if (type!=Character.OTHER_SYMBOL && type!=Character.MODIFIER_SYMBOL && cp!=0xfe0f
                    && !(cp<=0xffff && separator((char)cp))) break;
            end-=Character.charCount(cp);
        }
        return end;
    }

    private static final java.util.regex.Pattern WORD = java.util.regex.Pattern.compile("[\\p{L}\\p{N}]");

    private static boolean isMark(int c) {
        return Character.getType(c) == Character.NON_SPACING_MARK;
    }

    private static boolean separator(char c) {
        int type = Character.getType(c);
        return Character.isWhitespace(c) || Character.isSpaceChar(c) || type == Character.FORMAT
                || (type >= Character.DASH_PUNCTUATION && type <= Character.OTHER_PUNCTUATION)
                || type == Character.INITIAL_QUOTE_PUNCTUATION || type == Character.FINAL_QUOTE_PUNCTUATION;
    }

    private static char foldChar(char c) {
        if (c == 'ي' || c == 'ى') return 'ی';
        if (c == 'ك') return 'ک';
        if (c == 'أ' || c == 'إ' || c == 'ٱ') return 'ا';
        if (Character.isDigit(c)) return (char) ('0' + Character.digit(c, 10));
        return Character.toLowerCase(c);
    }

    private static String commandKey(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (isMark(c) || c == 'ـ') continue;
            if (separator(c)) {
                if (sb.length() > 0 && sb.charAt(sb.length()-1) != ' ') sb.append(' ');
            } else sb.append(foldChar(c));
        }
        String normalized = normalizeElongated(sb.toString().trim());
        // Common spoken Persian equivalents, only for command comparison.
        if (normalized.equals("تموم")) return "تمام";
        return normalized.replaceAll("(?<!\\S)تموم(?!\\S)", "تمام");
    }

    /** Tracks the current partial and its quiet period, independent of Android timers. */
    static final class StopGate {
        private String candidate;
        private long since;

        void reset() { candidate = null; }

        StopResult offer(String text, String command, long now) {
            StopResult result = checkAutoStop(text, command);
            if (!result.triggered) reset();
            else if (!text.equals(candidate)) {
                candidate = text;
                since = now;
            }
            return result;
        }

        long remaining(String command, long now, long lastVoice) {
            if (candidate == null || !checkAutoStop(candidate, command).triggered) return -1;
            long age = now - since;
            // Limit extra waiting in constant background noise.
            return Math.max(0, Math.max(850 - age, Math.min(520 - (now-lastVoice), 2400 - age)));
        }
    }
}
