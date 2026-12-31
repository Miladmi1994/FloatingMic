package ir.milad.floatingmic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Voice punctuation commands + conservative sentence-tone detection,
 * Persian and English, applied after {@link EmojiCommands}.
 *
 * Punctuation commands (both languages work in either dictation mode):
 *   علامت سوال/سؤال/پرسش ؟   علامت تعجب !   نقطه . (end/standalone only)
 *   ویرگول ،   نقطه ویرگول ؛   دو نقطه :   سه نقطه …   پرانتز باز/بسته ( )
 *   گیومه باز/بسته « »   گیومه (toggle)   خط تیره —   خط جدید \n
 *   پاراگراف جدید \n\n
 *   question mark ?   exclamation point/mark !   period/full stop .
 *   comma ,   semicolon ;   colon :   ellipsis …   open/close
 *   parenthesis/bracket/quote   quote (toggle)   dash —   hyphen -
 *   new line \n   new paragraph \n\n
 *
 * The command words are never written; closing punctuation attaches to
 * the previous word (no space before, one space after where a word
 * follows), opening punctuation takes a space before and none after.
 * Bare «نقطه»/period only convert at the end of the dictation (or
 * before further punctuation commands), so «نقطه نظر» and "period of
 * time" stay ordinary words; a command followed by «را» (noun use,
 * «علامت سوال را گذاشتم») is left alone too.
 *
 * Tone detection runs on the FINAL transcript only (a partial would
 * gain a ؟ mid-sentence): a confidently interrogative last sentence
 * (آیا/مگه/چرا/چطور/کجا/چقدر/…, English wh-/aux-start) gets ؟/? and a
 * confidently exclamatory one (چه …ه، عجب، وای، آفرین، wow, what a …)
 * gets ! — only when it has no terminal punctuation already, so an
 * explicit command or ASR punctuation is never doubled or overridden.
 *
 * Pure Java (no Android imports), unit-tested on the JVM.
 */
final class PunctuationCommands {

    private PunctuationCommands() {}

    /** Full transcript pipeline: emoji, punctuation, then (final) tone. */
    static String process(String text, boolean isFinal) {
        String t = applyCommands(EmojiCommands.apply(text == null ? "" : text));
        return isFinal ? applyTone(t) : t;
    }

    // ---------- command table ----------

    private static final int CLOSE = 0;    // ؟ ! . ، ؛ : … ) » ” ]  attach left
    private static final int OPEN = 1;     // ( « “ [  space before, none after
    private static final int DASH = 2;     // — with spaces both sides
    private static final int HYPHEN = 3;   // - attached both sides
    private static final int NEWLINE = 4;
    private static final int PARAGRAPH = 5;
    private static final int TOGGLE_FA_QUOTE = 6;  // گیومه -> « or »
    private static final int TOGGLE_PAREN = 7;     // پرانتز -> ( or )
    private static final int TOGGLE_EN_QUOTE = 8;  // quote -> “ or ”

    private static final class Cmd {
        final String[] words;
        final int kind;
        final String out;
        final boolean endOnly; // bare نقطه / period: end or before commands
        Cmd(String phrase, int kind, String out) {
            this(phrase, kind, out, false);
        }
        Cmd(String phrase, int kind, String out, boolean endOnly) {
            this.words = phrase.split(" ");
            this.kind = kind;
            this.out = out;
            this.endOnly = endOnly;
        }
    }

    private static final List<Cmd> COMMANDS = new ArrayList<>();
    private static int maxCmdWords = 1;

    private static void cmd(String phrase, int kind, String out) {
        COMMANDS.add(new Cmd(phrase, kind, out));
        maxCmdWords = Math.max(maxCmdWords, phrase.split(" ").length);
    }

    private static void cmdEndOnly(String phrase, String out) {
        COMMANDS.add(new Cmd(phrase, CLOSE, out, true));
    }

    static {
        // Persian (normalized forms: سؤال -> سوال)
        cmd("علامت سوال", CLOSE, "؟");
        cmd("علامت پرسش", CLOSE, "؟");
        cmd("علامت تعجب", CLOSE, "!");
        cmd("علامت نقطه", CLOSE, ".");
        cmd("نقطه ویرگول", CLOSE, "؛");
        cmd("دو نقطه", CLOSE, ":");
        cmd("سه نقطه", CLOSE, "…");
        cmd("ویرگول", CLOSE, "،");
        cmdEndOnly("نقطه", ".");
        cmd("پرانتز باز", OPEN, "(");
        cmd("پرانتز بسته", CLOSE, ")");
        cmd("کروشه باز", OPEN, "[");
        cmd("کروشه بسته", CLOSE, "]");
        cmd("گیومه باز", OPEN, "«");
        cmd("گیومه بسته", CLOSE, "»");
        cmd("گیومه", TOGGLE_FA_QUOTE, "");
        cmd("پرانتز", TOGGLE_PAREN, "");
        cmd("خط تیره", DASH, "—");
        cmd("پاراگراف جدید", PARAGRAPH, "\n\n");
        cmd("خط جدید", NEWLINE, "\n");
        cmd("سطر جدید", NEWLINE, "\n");
        cmd("خط بعدی", NEWLINE, "\n");

        // English
        cmd("question mark", CLOSE, "?");
        cmd("exclamation point", CLOSE, "!");
        cmd("exclamation mark", CLOSE, "!");
        cmd("full stop", CLOSE, ".");
        cmdEndOnly("period", ".");
        cmd("comma", CLOSE, ",");
        cmd("semicolon", CLOSE, ";");
        cmd("colon", CLOSE, ":");
        cmd("ellipsis", CLOSE, "…");
        cmd("open parenthesis", OPEN, "(");
        cmd("close parenthesis", CLOSE, ")");
        cmd("open bracket", OPEN, "[");
        cmd("close bracket", CLOSE, "]");
        cmd("open quote", OPEN, "“");
        cmd("close quote", CLOSE, "”");
        cmd("quote", TOGGLE_EN_QUOTE, "");
        cmd("hyphen", HYPHEN, "-");
        cmd("new paragraph", PARAGRAPH, "\n\n");
        cmd("new line", NEWLINE, "\n");
        cmd("line break", NEWLINE, "\n");
        // bare "dash" is conditional (verb use: "dash to the store"),
        // handled in matchAt, not in the table.
    }

    // ---------- tokenizing ----------

    private static final Pattern WORD = Pattern.compile("[\\p{L}]+|[\\p{N}]+");

    private static final class Tok {
        final int start, end;
        final String norm;
        Tok(int s, int e, String n) { start = s; end = e; norm = n; }
    }

    private static String normalize(String w) {
        StringBuilder b = new StringBuilder(w.length());
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            if (c == 'ي') c = 'ی';
            else if (c == 'ك') c = 'ک';
            else if (c == 'ة') c = 'ه';
            else if (c == 'ؤ') c = 'و';   // سؤال -> سوال
            else if (c == 'ئ') c = 'ی';
            else if (c == 'أ' || c == 'إ') c = 'ا';
            b.append(Character.toLowerCase(c));
        }
        return b.toString();
    }

    private static List<Tok> tokenize(String text) {
        List<Tok> toks = new ArrayList<>();
        Matcher m = WORD.matcher(text);
        while (m.find()) toks.add(new Tok(m.start(), m.end(), normalize(m.group())));
        return toks;
    }

    /** Phrase words must be separated only by spaces / ZWNJ, no punctuation. */
    private static boolean adjacent(String text, List<Tok> toks, int i, int words) {
        for (int j = i; j < i + words - 1; j++) {
            String sep = text.substring(toks.get(j).end, toks.get(j + 1).start);
            for (int k = 0; k < sep.length(); k++) {
                char c = sep.charAt(k);
                if (c != ' ' && c != '\t' && c != '‌') return false;
            }
        }
        return true;
    }

    private static final Set<String> NOUN_FOLLOWERS = new HashSet<>();
    private static final Set<String> DASH_VERB_FOLLOWERS = new HashSet<>();
    static {
        // «علامت سوال را…», «گیومه ها…»: the phrase is a noun, not a command.
        for (String w : new String[]{"را", "رو", "ها", "های"}) NOUN_FOLLOWERS.add(w);
        for (String w : new String[]{"to", "for", "of", "in", "on", "through", "off"}) {
            DASH_VERB_FOLLOWERS.add(w);
        }
    }

    /** Longest command starting at token i, or null. wordsOut[0] = token count. */
    private static Cmd matchAt(String text, List<Tok> toks, int i, int[] wordsOut) {
        Cmd best = null;
        int bestWords = 0;
        for (Cmd c : COMMANDS) {
            int n = c.words.length;
            if (n <= bestWords || i + n > toks.size()) continue;
            boolean ok = true;
            for (int j = 0; j < n; j++) {
                if (!c.words[j].equals(toks.get(i + j).norm)) { ok = false; break; }
            }
            if (!ok || !adjacent(text, toks, i, n)) continue;
            // Bare نقطه/period: end of dictation, before a command
            // tail, or right before another command («نقطه خط جدید…»).
            if (c.endOnly && i + n < toks.size()
                    && !restIsCommands(text, toks, i + n)
                    && !startsWithCommand(text, toks, i + n)) continue;
            best = c;
            bestWords = n;
        }
        // Conditional bare "dash": not a verb ("dash to…") and not a noun
        // after an article ("a dash of salt").
        if (best == null && toks.get(i).norm.equals("dash")) {
            String next = i + 1 < toks.size() ? toks.get(i + 1).norm : "";
            String prev = i > 0 ? toks.get(i - 1).norm : "";
            if (!DASH_VERB_FOLLOWERS.contains(next)
                    && !prev.equals("a") && !prev.equals("an") && !prev.equals("the")) {
                best = new Cmd("dash", DASH, "—");
                bestWords = 1;
            }
        }
        if (best == null) return null;
        // Noun-use guards: fa command + را/ها, or en single-word command
        // right after an article ("the comma is…").
        String after = i + bestWords < toks.size() ? toks.get(i + bestWords).norm : "";
        if (NOUN_FOLLOWERS.contains(after)) return null;
        if (toks.get(i).norm.equals("colon") && (after.equals("cancer")
                || after.equals("surgery") || after.equals("cleansing"))) return null;
        // «دو نقطه روی صفحه بود»: counted dots, not a colon command.
        if ((toks.get(i).norm.equals("دو") || toks.get(i).norm.equals("سه"))
                && bestWords == 2
                && (after.equals("روی") || after.equals("در")
                || after.equals("از"))) return null;
        if (bestWords == 1 && i > 0) {
            String prev = toks.get(i - 1).norm;
            String w = toks.get(i).norm;
            boolean enSingle = w.equals("comma") || w.equals("colon")
                    || w.equals("semicolon") || w.equals("ellipsis")
                    || w.equals("quote") || w.equals("hyphen");
            if (enSingle && (prev.equals("the") || prev.equals("a") || prev.equals("an"))) {
                return null;
            }
        }
        wordsOut[0] = bestWords;
        return best;
    }

    /** True when a punctuation command starts at token i. */
    private static boolean startsWithCommand(String text, List<Tok> toks, int i) {
        if (i >= toks.size()) return false;
        if (toks.get(i).norm.equals("dash")) return true;
        for (Cmd cand : COMMANDS) {
            int n = cand.words.length;
            if (i + n > toks.size()) continue;
            boolean ok = true;
            for (int j = 0; j < n; j++) {
                if (!cand.words[j].equals(toks.get(i + j).norm)) { ok = false; break; }
            }
            if (ok && adjacent(text, toks, i, n)) return true;
        }
        return false;
    }

    /** True when every remaining token belongs to a punctuation command. */
    private static boolean restIsCommands(String text, List<Tok> toks, int from) {
        int i = from;
        int[] w = new int[1];
        while (i < toks.size()) {
            // End-only commands in the tail count without recursing forever:
            // «نقطه نقطه» / «نقطه خط جدید» are both command tails.
            Cmd c = null;
            for (Cmd cand : COMMANDS) {
                int n = cand.words.length;
                if (i + n > toks.size()) continue;
                boolean ok = true;
                for (int j = 0; j < n; j++) {
                    if (!cand.words[j].equals(toks.get(i + j).norm)) { ok = false; break; }
                }
                if (ok && adjacent(text, toks, i, n)
                        && (c == null || n > w[0])) { c = cand; w[0] = n; }
            }
            if (c == null) return false;
            i += w[0];
        }
        return true;
    }

    // ---------- applying commands with spacing rules ----------

    static String applyCommands(String text) {
        if (text == null || text.trim().isEmpty()) return text == null ? "" : text;
        List<Tok> toks = tokenize(text);
        if (toks.isEmpty()) return text;

        StringBuilder out = new StringBuilder(text.length());
        int copiedUpTo = 0;
        boolean needSpace = false;     // closing punct/dash: space before next word
        boolean suppressSpace = false; // opening punct/newline: no space after
        char lastClose = 0;            // last closing punct we emitted
        int i = 0;
        int[] words = new int[1];

        while (i < toks.size()) {
            Cmd c = matchAt(text, toks, i, words);
            if (c == null) { i++; continue; }
            int spanStart = toks.get(i).start;
            int spanEnd = toks.get(i + words[0] - 1).end;
            appendOrdinary(out, text.substring(copiedUpTo, spanStart),
                    needSpace, suppressSpace, lastClose);
            needSpace = false;
            suppressSpace = false;
            lastClose = 0;

            int kind = c.kind;
            String punct = c.out;
            if (kind == TOGGLE_FA_QUOTE) {
                boolean open = countChar(out, '«') > countChar(out, '»');
                kind = open ? CLOSE : OPEN;
                punct = open ? "»" : "«";
            } else if (kind == TOGGLE_PAREN) {
                boolean open = countChar(out, '(') > countChar(out, ')');
                kind = open ? CLOSE : OPEN;
                punct = open ? ")" : "(";
            } else if (kind == TOGGLE_EN_QUOTE) {
                boolean open = countChar(out, '“') > countChar(out, '”');
                kind = open ? CLOSE : OPEN;
                punct = open ? "”" : "“";
            }

            switch (kind) {
                case CLOSE: {
                    rtrimSpaces(out);
                    // Explicit command replaces ASR terminal punctuation
                    // («سلام. علامت سوال» -> «سلام؟»), never doubles it.
                    // A repeated command («علامت تعجب علامت تعجب») still
                    // stacks, because then the last char came from us and
                    // the span between commands held no ordinary text.
                    if (out.length() > 0 && isTerminal(out.charAt(out.length() - 1))
                            && punct.length() == 1 && isTerminal(punct.charAt(0))
                            && !spanWasBareCommandGap(text, copiedUpTo, spanStart)) {
                        out.setLength(out.length() - 1);
                    }
                    out.append(punct);
                    needSpace = true;
                    lastClose = punct.charAt(0);
                    break;
                }
                case OPEN: {
                    if (out.length() > 0) {
                        char last = out.charAt(out.length() - 1);
                        if (Character.isLetterOrDigit(last) || isTerminal(last)
                                || last == '»' || last == ')' || last == '”') {
                            out.append(' ');
                        }
                    }
                    out.append(punct);
                    suppressSpace = true;
                    break;
                }
                case DASH: {
                    rtrimSpaces(out);
                    if (out.length() > 0
                            && out.charAt(out.length() - 1) != '\n') {
                        out.append(' ');
                    }
                    out.append('—');
                    needSpace = true;
                    lastClose = '—';
                    break;
                }
                case HYPHEN: {
                    rtrimSpaces(out);
                    out.append('-');
                    suppressSpace = true;
                    break;
                }
                case NEWLINE:
                case PARAGRAPH: {
                    rtrimSpaces(out);
                    out.append(punct);
                    suppressSpace = true;
                    break;
                }
                default:
                    break;
            }
            copiedUpTo = spanEnd;
            i += words[0];
        }
        appendOrdinary(out, text.substring(copiedUpTo),
                needSpace, suppressSpace, lastClose);

        String result = out.toString();
        // Collapse space runs left by removed command words (newlines kept).
        result = result.replaceAll("[ \\t]{2,}", " ");
        result = result.replaceAll(" +\\n", "\n").replaceAll("\\n +", "\n");
        // Trim stray spaces at the edges; a dictated trailing newline stays.
        int s = 0, e = result.length();
        while (s < e && (result.charAt(s) == ' ' || result.charAt(s) == '\t')) s++;
        while (e > s && (result.charAt(e - 1) == ' ' || result.charAt(e - 1) == '\t')) e--;
        return result.substring(s, e);
    }

    /** Gap between previous command and this one held only spaces. */
    private static boolean spanWasBareCommandGap(String text, int from, int to) {
        if (from <= 0) return false; // nothing emitted by us yet
        for (int k = from; k < to; k++) {
            char c = text.charAt(k);
            if (c != ' ' && c != '\t') return false;
        }
        return true;
    }

    private static void appendOrdinary(StringBuilder out, String segment,
                                       boolean needSpace, boolean suppressSpace,
                                       char lastClose) {
        if (segment.isEmpty()) return;
        String seg = segment;
        if (suppressSpace) {
            int k = 0;
            while (k < seg.length() && (seg.charAt(k) == ' ' || seg.charAt(k) == '\t')) k++;
            seg = seg.substring(k);
        }
        if (seg.isEmpty()) return;
        // ASR punctuation right after a command word («علامت سوال؟» /
        // «علامت سوال.») would double the mark we just emitted: drop one.
        if (lastClose != 0 && isTerminal(lastClose) && isTerminal(seg.charAt(0))) {
            seg = seg.substring(1);
            if (seg.isEmpty()) return;
        }
        if (needSpace && out.length() > 0) {
            char last = out.charAt(out.length() - 1);
            char first = seg.charAt(0);
            if (last != ' ' && last != '\n' && last != '(' && last != '«'
                    && last != '“' && (Character.isLetterOrDigit(first)
                    || first == '(' || first == '«' || first == '“')) {
                out.append(' ');
            }
        }
        out.append(seg);
    }

    private static void rtrimSpaces(StringBuilder out) {
        int e = out.length();
        while (e > 0 && (out.charAt(e - 1) == ' ' || out.charAt(e - 1) == '\t')) e--;
        out.setLength(e);
    }

    private static int countChar(CharSequence s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++;
        return n;
    }

    private static boolean isTerminal(char c) {
        return c == '؟' || c == '?' || c == '!' || c == '.' || c == '،'
                || c == ',' || c == '؛' || c == ';' || c == ':' || c == '…';
    }

    // ---------- sentence tone (final transcript only) ----------

    static String applyTone(String text) {
        if (text == null) return "";
        String t = text;
        // Split off a trailing suffix (spaces, closing quotes/parens,
        // emoji) so the mark lands before it: «آفرین ❤️» -> «آفرین! ❤️».
        int coreEnd = t.length();
        while (coreEnd > 0) {
            char c = t.charAt(coreEnd - 1);
            if (c == ' ' || c == '\t' || c == '»' || c == '”' || c == '’'
                    || c == ')' || c == ']' || c == '️' || c == '‍'
                    || Character.isLowSurrogate(c)
                    || (c >= '☀' && c <= '➿')) {
                coreEnd--;
                if (Character.isLowSurrogate(c) && coreEnd > 0
                        && Character.isHighSurrogate(t.charAt(coreEnd - 1))) {
                    coreEnd--;
                }
            } else break;
        }
        String core = t.substring(0, coreEnd);
        String suffix = t.substring(coreEnd);
        if (core.trim().isEmpty()) return t;
        char last = core.charAt(core.length() - 1);
        if (isTerminal(last) || last == '\n') return t; // explicit/ASR mark wins

        // Judge only the last sentence.
        int segStart = 0;
        for (int k = core.length() - 1; k >= 0; k--) {
            char c = core.charAt(k);
            if (c == '.' || c == '؟' || c == '?' || c == '!' || c == '…'
                    || c == '\n') { segStart = k + 1; break; }
        }
        String segment = core.substring(segStart).trim();
        if (segment.isEmpty()) return t;
        List<Tok> toks = tokenize(segment);
        if (toks.isEmpty()) return t;
        List<String> w = new ArrayList<>();
        for (Tok tok : toks) w.add(tok.norm);
        boolean fa = hasFaLetters(segment);

        char mark = 0;
        if (isInterrogative(w)) mark = fa ? '؟' : '?';
        else if (isExclamatory(w)) mark = '!';
        if (mark == 0) return t;
        return core + mark + suffix;
    }

    private static boolean hasFaLetters(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '؀' && c <= 'ۿ') return true;
        }
        return false;
    }

    private static boolean has(List<String> w, String... words) {
        for (String x : w) for (String y : words) if (x.equals(y)) return true;
        return false;
    }

    private static int indexOf(List<String> w, String word) {
        for (int i = 0; i < w.size(); i++) if (w.get(i).equals(word)) return i;
        return -1;
    }

    private static boolean startsWith(List<String> w, String... words) {
        if (w.size() < words.length) return false;
        for (int i = 0; i < words.length; i++) {
            if (!w.get(i).equals(words[i])) return false;
        }
        return true;
    }

    /** «می‌دونم چرا…» is a statement; the question word is embedded. */
    private static boolean embeddedBefore(List<String> w, int idx) {
        String[] singles = {"میدونم", "نمیدونم", "دانم", "فهمیدم", "گفت",
                "گفتند", "پرسید", "پرسیدم", "دونستم", "یادمه"};
        for (int i = 0; i < idx; i++) {
            for (String s : singles) if (w.get(i).equals(s)) return true;
            if (i + 1 < idx) {
                String pair = w.get(i) + " " + w.get(i + 1);
                if (pair.equals("می دونم") || pair.equals("نمی دونم")
                        || pair.equals("می دانم") || pair.equals("نمی دانم")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isInterrogative(List<String> w) {
        // ---- Persian ----
        int aya = indexOf(w, "آیا");
        if (aya < 0) aya = indexOf(w, "ایا");
        if (aya >= 0 && !(aya > 0 && w.get(aya - 1).equals("که"))
                && !embeddedBefore(w, aya)) return true;
        if (has(w, "مگه")) return true;
        int magar = indexOf(w, "مگر");
        if (magar >= 0) {
            String next = magar + 1 < w.size() ? w.get(magar + 1) : "";
            if (!next.equals("اینکه") && !next.equals("انکه")
                    && !next.equals("این")) return true;
        }
        // چه خبر / چه کسی / چه وقت … (before the چه…ه exclamation rule)
        if (startsWith(w, "چه", "خبر") || startsWith(w, "چه", "خبرا")
                || startsWith(w, "چه", "خبره")
                || startsWith(w, "چه", "کسی") || startsWith(w, "چه", "چیزی")
                || startsWith(w, "چه", "وقت") || startsWith(w, "چه", "زمانی")
                || startsWith(w, "چه", "جوری") || startsWith(w, "چه", "طور")
                || startsWith(w, "چه", "شده")) return true;
        String[] qwords = {"چرا", "چطور", "چگونه", "کجا", "چقدر", "کدام",
                "کدوم", "کجاست", "چطوری", "چطوره", "چنده", "کیه", "چیه"};
        for (String q : qwords) {
            int idx = indexOf(w, q);
            if (idx < 0) continue;
            if (idx > 0 && w.get(idx - 1).equals("هر")) continue; // هر چقدر…
            if (q.equals("چرا") && idx + 1 < w.size()
                    && w.get(idx + 1).equals("که")) continue;     // چرا که = because
            if (embeddedBefore(w, idx)) continue;
            return true;
        }
        // چی: start, end, or before a verb («چی شد», «این چی بود»); هر چی no.
        int chi = indexOf(w, "چی");
        if (chi >= 0 && !(chi > 0 && w.get(chi - 1).equals("هر"))
                && !embeddedBefore(w, chi)) {
            if (chi == 0 || chi == w.size() - 1) return true;
            String next = w.get(chi + 1);
            if (next.equals("شد") || next.equals("شده") || next.equals("بود")
                    || next.equals("هست") || next.equals("گفتی")
                    || next.equals("میگی") || next.equals("میخوای")
                    || next.equals("می خوای")) return true;
        }
        // کی: start («کی میاد») or before a verb («این کی بود»); هر کی no.
        int ki = indexOf(w, "کی");
        if (ki >= 0 && !(ki > 0 && w.get(ki - 1).equals("هر"))
                && !embeddedBefore(w, ki)) {
            if (ki == 0) return true;
            if (ki + 1 < w.size()) {
                String next = w.get(ki + 1);
                if (next.equals("بود") || next.equals("هست")
                        || next.equals("میاد") || next.equals("اومد")
                        || next.equals("گفت") || next.equals("میگه")
                        || next.equals("شد")) return true;
            }
        }

        // ---- English ----
        String first = w.get(0);
        if (first.equals("what") && w.size() > 1
                && (w.get(1).equals("a") || w.get(1).equals("an"))) {
            return false; // "what a …" is exclamatory, handled there
        }
        if (first.equals("how") && isHowExclamatory(w)) return false;
        if (first.equals("what") || first.equals("when") || first.equals("where")
                || first.equals("why") || first.equals("who")
                || first.equals("whom") || first.equals("whose")
                || first.equals("which") || first.equals("how")) return true;
        boolean auxAny = first.equals("is") || first.equals("are")
                || first.equals("was") || first.equals("were")
                || first.equals("am") || first.equals("can")
                || first.equals("could") || first.equals("will")
                || first.equals("would") || first.equals("shall")
                || first.equals("should") || first.equals("may")
                || first.equals("might");
        if (auxAny && w.size() > 1) return true;
        boolean auxPronoun = first.equals("do") || first.equals("does")
                || first.equals("did") || first.equals("have")
                || first.equals("has") || first.equals("had");
        if (auxPronoun && w.size() > 1 && isPronoun(w.get(1))) return true;
        return false;
    }

    private static boolean isPronoun(String w) {
        return w.equals("i") || w.equals("you") || w.equals("he")
                || w.equals("she") || w.equals("it") || w.equals("we")
                || w.equals("they") || w.equals("there")
                || w.equals("this") || w.equals("that");
    }

    private static final Set<String> EN_ADJECTIVES = new HashSet<>();
    static {
        for (String a : new String[]{"beautiful", "amazing", "great", "nice",
                "cool", "wonderful", "lovely", "pretty", "big", "small",
                "hot", "cold", "fast", "slow", "good", "bad", "awesome",
                "fantastic", "incredible", "sweet", "cute", "funny",
                "interesting", "exciting", "perfect", "brilliant"}) {
            EN_ADJECTIVES.add(a);
        }
    }

    /** "how beautiful" (no aux) exclaims; "how are you" asks. */
    private static boolean isHowExclamatory(List<String> w) {
        return w.size() >= 2 && EN_ADJECTIVES.contains(w.get(1))
                && (w.size() == 2 || !isAux(w.get(2)));
    }

    private static boolean isAux(String w) {
        return w.equals("is") || w.equals("are") || w.equals("was")
                || w.equals("were") || w.equals("do") || w.equals("does")
                || w.equals("did") || w.equals("can") || w.equals("could")
                || w.equals("will") || w.equals("would");
    }

    private static boolean isExclamatory(List<String> w) {
        String first = w.get(0);
        // Persian
        if (startsWith(w, "وای", "فای")) return false;
        if (first.equals("عجب") || first.equals("وای")
                || startsWith(w, "ای", "وای") || startsWith(w, "ای", "خدا")
                || startsWith(w, "به", "به") || first.equals("ایول")
                || first.equals("هورا") || startsWith(w, "آخ", "جون")
                || startsWith(w, "اخ", "جون") || startsWith(w, "زنده", "باد")
                || first.equals("ماشالا") || first.equals("ماشاالله")
                || first.equals("ماشاءالله")) return true;
        if (first.equals("آفرین") || first.equals("افرین")) {
            // «آفرین گفت» is a statement about someone saying it.
            return !(w.size() > 1 && (w.get(1).equals("گفت")
                    || w.get(1).equals("گفتند")));
        }
        if (w.get(w.size() - 1).equals("آفرین")) return true;
        // چه …ه («چه قشنگه», «چه هواییه»); چه خبره/چه کاره ask, not exclaim.
        if (first.equals("چه") && w.size() >= 2) {
            String last = w.get(w.size() - 1);
            if (last.matches("خوبه|عالیه|قشنگه|هواییه|زیباست|زیبائه|بده|محشره|جالبه")) return true;
            if (w.size() <= 4 && (last.equals("شد") || last.equals("بود"))) {
                String second = w.get(1);
                if (second.equals("خوب") || second.equals("عالی")
                        || second.equals("قشنگ") || second.equals("زیبا")
                        || second.equals("بد")) return true;
            }
        }
        // English
        if (first.equals("wow") || first.equals("yay")
                || first.equals("hooray") || first.equals("bravo")
                || startsWith(w, "oh", "my", "god")
                || first.equals("congratulations")) return true;
        if (first.equals("what") && w.size() > 1
                && (w.get(1).equals("a") || w.get(1).equals("an"))) return true;
        if (first.equals("how") && isHowExclamatory(w)) return true;
        if (w.size() == 1 && (first.equals("awesome")
                || first.equals("amazing") || first.equals("incredible"))) {
            return true;
        }
        return false;
    }
}
