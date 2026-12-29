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
                    if (!Character.isLetter(c) && c != 0x0640) break;
                    j += Character.charCount(c);
                }
                out.append(normalizeWord(text.substring(i, j)));
                i = j;
            } else {
                out.appendCodePoint(cp);
                i += Character.charCount(cp);
            }
        }
        return out.toString();
    }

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
            while (j < w.length() && w.charAt(j) == c) j++;
            int run = j - i;
            if (run >= 3) {
                sb.append(c);
            } else {
                for (int k = 0; k < run; k++) sb.append(c);
            }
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
        String c = command.trim().replaceAll("\\s+", " ");
        c = c.replaceAll("^[\\p{Punct}،؛؟«»…]+|[\\p{Punct}،؛؟«»…]+$", "").trim();
        return c.length() > 40 ? c.substring(0, 40).trim() : c;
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

        String trimmed = t.replaceAll("[\\s\\p{Punct}،؛؟…]+$", "");
        String foldText = fold(trimmed);
        String foldCmd = fold(cmd);
        if (!foldText.endsWith(foldCmd)) return new StopResult(false, t);
        int start = foldText.length() - foldCmd.length();
        // Must start at a word boundary (or be the whole transcript).
        if (start > 0) {
            char before = foldText.charAt(start - 1);
            if (Character.isLetterOrDigit(before)) return new StopResult(false, t);
        }
        // fold() is length-preserving except ZWNJ->space, so indices align.
        String stripped = trimmed.substring(0, Math.min(start, trimmed.length()))
                .replaceAll("[\\s،,؛;]+$", "").trim();
        return new StopResult(true, stripped);
    }

    /** Length-preserving fold for comparison: ي->ی, ك->ک, ZWNJ->space, lower. */
    private static String fold(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == 'ي') c = 'ی';
            else if (c == 'ك') c = 'ک';
            else if (c == '\u200c') c = ' ';
            sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }
}
