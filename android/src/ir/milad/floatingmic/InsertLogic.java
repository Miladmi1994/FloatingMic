package ir.milad.floatingmic;

import java.util.HashSet;
import java.util.Set;

/**
 * Pure text-insertion math for the accessibility inserter (no Android
 * imports, unit-tested on the JVM — see android/test + run-tests.sh).
 *
 * Rules:
 *  - Non-empty selection: replace only the selection, keep text before/after
 *    (in both insertion modes).
 *  - Empty selection (cursor) moved back from the end, default mode
 *    {@link #MODE_REPLACE_TO_END}: dictation replaces cursor -> end of
 *    text. In {@link #MODE_INSERT} it inserts between, keeping the tail.
 *    A cursor already at the end behaves the same in both modes.
 *  - Live partials in replace-to-end mode keep the tail visible until
 *    the first stable (committed) text arrives, so a provisional guess
 *    never deletes the tail; cancel/empty-final always restore the
 *    original text and selection.
 *  - Absent selection (-1/-1): append at the end. Reversed (RTL),
 *    out-of-range or surrogate-splitting selections are normalized,
 *    never silently turned into an append.
 *  - A separating space is added only between two word characters, so
 *    dictating mid-word or inserting emoji never gains stray spaces.
 *  - Placeholder/hint text is not user text: an explicit visible hint, a
 *    hint-equal placeholder, or a known messenger placeholder at a
 *    collapsed cursor at the start of the field is treated as empty.
 *    Real text (caret in/at the end or an explicit selection) is kept.
 */
final class InsertLogic {

    /** Cursor moved back: dictation replaces from the cursor to the end. */
    static final int MODE_REPLACE_TO_END = 0;
    /** Cursor moved back: dictation inserts at the cursor, tail kept. */
    static final int MODE_INSERT = 1;
    static final int MODE_APPEND = 2;

    private InsertLogic() {}

    static final class Result {
        final String newText;
        final int cursor;    // selection start after insertion
        final int cursorEnd; // selection end after insertion (== cursor normally)
        Result(String newText, int cursor) {
            this(newText, cursor, cursor);
        }
        Result(String newText, int cursor, int cursorEnd) {
            this.newText = newText;
            this.cursor = cursor;
            this.cursorEnd = cursorEnd;
        }
    }

    private static final Set<String> KNOWN_PLACEHOLDERS = new HashSet<>();
    static {
        KNOWN_PLACEHOLDERS.add("Message");
        KNOWN_PLACEHOLDERS.add("پیام");
        KNOWN_PLACEHOLDERS.add("Type a message");
        KNOWN_PLACEHOLDERS.add("پیام بنویسید");
        KNOWN_PLACEHOLDERS.add("نوشتن پیام");
    }

    /** Effective user text of a field, with placeholder text stripped. */
    static String effectiveText(String text, String hint, boolean showingHint,
                                int selStart) {
        return effectiveText(text, hint, showingHint, selStart, selStart);
    }

    static String effectiveText(String text, String hint, boolean showingHint,
                                int selStart, int selEnd) {
        if (text == null || showingHint) return "";
        // Some messenger fields expose their placeholder through getText()
        // with isShowingHintText() false and a collapsed cursor at 0.
        // Keep real text (caret at the end/middle or an explicit selection).
        boolean collapsedAtStart = selStart <= 0 && selEnd <= Math.max(0, selStart);
        if (collapsedAtStart) {
            if (hint != null && !hint.isEmpty() && text.equals(hint)) return "";
            if (KNOWN_PLACEHOLDERS.contains(text.trim())) return "";
        }
        return text;
    }

    /**
     * Effective text during a live dictation update. When the session
     * expects an empty field before writing (e.g. right after a
     * send/clear rebase in continuous typing), a placeholder exposed
     * through {@code getText()} with the caret at its end (Telegram on
     * Samsung/One UI) must still be treated as empty so it never leaks
     * as a {@code "Message "} prefix on the next message.
     */
    static String liveFieldText(String rawText, String hint, boolean showingHint,
                                int selStart, int selEnd,
                                boolean expectingEmptyBeforeWrite) {
        if (expectingEmptyBeforeWrite
                && (showingHint || isBlankFieldText(rawText, hint))) {
            return "";
        }
        return effectiveText(rawText, hint, showingHint, selStart, selEnd);
    }

    static int[] fieldSelection(String text, CharSequence hint, int start, int end) {
        return normalizeSelection(text, start, end);
    }

    static boolean isValidSelection(int selStart, int selEnd, int textLength) {
        return selStart >= 0 && selEnd >= selStart && selEnd <= textLength;
    }

    /**
     * Normalize a raw accessibility selection against the field text.
     *
     * Real editors report selections this code used to reject as
     * "invalid" and silently turn into append-at-end:
     *  - reversed start/end (selecting RTL text right-to-left, or
     *    dragging the end handle past the start);
     *  - indices slightly past the text length (hint text counted in
     *    the indices but stripped from the text, trailing newline
     *    trimmed by the app, rich-text spans);
     *  - one side -1 with the other side set (cursor known, range not);
     *  - a boundary inside a surrogate pair (emoji).
     * Those are clamped/swapped/snapped instead. Only a selection with
     * no usable side at all stays {-1,-1} (caller appends at the end).
     */
    static int[] normalizeSelection(String text, int selStart, int selEnd) {
        int len = text == null ? 0 : text.length();
        if (selStart < 0 && selEnd < 0) return new int[]{-1, -1};
        if (selStart < 0) selStart = selEnd;
        if (selEnd < 0) selEnd = selStart;
        if (selEnd < selStart) {
            int t = selStart;
            selStart = selEnd;
            selEnd = t;
        }
        selStart = Math.max(0, Math.min(selStart, len));
        selEnd = Math.max(selStart, Math.min(selEnd, len));
        if (text != null) {
            // Never split a surrogate pair: a range grows to cover the
            // whole emoji, a bare cursor snaps past it.
            if (selStart > 0 && selStart < len
                    && Character.isHighSurrogate(text.charAt(selStart - 1))
                    && Character.isLowSurrogate(text.charAt(selStart))) {
                if (selEnd > selStart) selStart--;
                else selStart = selEnd = selStart + 1;
            }
            if (selEnd > selStart && selEnd > 0 && selEnd < len
                    && Character.isHighSurrogate(text.charAt(selEnd - 1))
                    && Character.isLowSurrogate(text.charAt(selEnd))) {
                selEnd++;
            }
        }
        return new int[]{selStart, selEnd};
    }

    private static boolean usable(int[] sel) {
        return sel != null && sel[0] >= 0;
    }

    /**
     * Choose which selection to honour.
     *
     * The snapshot taken when recording started is the user's intent; the
     * live selection at insert time may have collapsed (tapping the overlay,
     * app re-layout). Prefer, in order:
     *  1. live selection, if the field text changed since the snapshot
     *     (user edited meanwhile) and the live selection is valid;
     *  2. snapshot selection, if the text is unchanged since the snapshot;
     *  3. live selection if valid;
     *  4. snapshot selection clamped to the current text;
     *  5. end of text.
     *
     * @return {selStart, selEnd}
     */
    static int[] chooseSelection(String currentText,
                                 int liveStart, int liveEnd,
                                 String snapshotText, int snapStart, int snapEnd) {
        int len = currentText == null ? 0 : currentText.length();
        int[] live = normalizeSelection(currentText, liveStart, liveEnd);
        int[] snap = snapshotText == null ? new int[]{-1, -1}
                : normalizeSelection(snapshotText, snapStart, snapEnd);
        boolean unchanged = snapshotText != null && snapshotText.equals(currentText);

        if (!unchanged && usable(live) && snapshotText != null) {
            return live;
        }
        if (unchanged && usable(snap)) {
            return snap;
        }
        if (usable(live)) {
            return live;
        }
        if (usable(snap)) {
            return normalizeSelection(currentText, snap[0], snap[1]);
        }
        return new int[]{len, len};
    }

    /**
     * Selection to dictate into, given the field as it is NOW and the
     * snapshot frozen when the user tapped the mic (touch-down, before
     * the overlay/engine/keyboard could disturb the field).
     *
     * Tapping a floating overlay collapses a selection / sends the
     * cursor to the end in many editors, and the text can change
     * cosmetically at the same moment (trailing space trimmed, hint
     * swapped). The snapshot is the user's intent, so it wins whenever
     * it still describes this text; the live selection only wins when
     * it shows the user genuinely did something new (a fresh non-empty
     * selection, or a cursor parked mid-text after an edit).
     */
    static int[] chooseDictationSelection(String currentText,
                                          int liveStart, int liveEnd,
                                          String snapshotText,
                                          int snapStart, int snapEnd) {
        String current = currentText == null ? "" : currentText;
        int len = current.length();
        int[] live = normalizeSelection(current, liveStart, liveEnd);
        if (snapshotText == null) {
            return usable(live) ? live : new int[]{len, len};
        }
        int[] snap = normalizeSelection(snapshotText, snapStart, snapEnd);
        if (!usable(snap)) {
            return usable(live) ? live : new int[]{len, len};
        }
        if (snapshotText.equals(current)) {
            return snap; // intent, even if the tap collapsed it live
        }
        // Text changed since the snapshot.
        if (usable(live) && live[1] > live[0]) {
            return live; // a fresh selection the user made meanwhile
        }
        if (snap[1] > snap[0]) {
            // Keep the selected range if the same substring still sits
            // at the same offsets (cosmetic change elsewhere).
            int[] clamped = normalizeSelection(current, snap[0], snap[1]);
            if (clamped[1] - clamped[0] == snap[1] - snap[0]
                    && current.regionMatches(clamped[0], snapshotText,
                            snap[0], snap[1] - snap[0])) {
                return clamped;
            }
            return usable(live) ? live : new int[]{len, len};
        }
        // Bare cursor in the snapshot.
        if (usable(live) && live[0] < len) {
            return live; // user re-parked the cursor mid-text
        }
        // Live cursor collapsed to the end (or vanished) while the
        // snapshot cursor sat mid-text and the text before it is
        // unchanged: that is the overlay-tap artifact, honour intent.
        if (snap[0] < snapshotText.length() && snap[0] <= len
                && current.regionMatches(0, snapshotText, 0, snap[0])) {
            return new int[]{snap[0], snap[0]};
        }
        return usable(live) ? live : new int[]{len, len};
    }

    /**
     * Merge an on-demand capture with the continuously tracked
     * selection (accessibility selection/focus events) for the same
     * field. The capture is normally the truth; the tracked selection
     * only rescues the case where the capture already shows the
     * tap artifact — collapsed at the very end / no selection — while
     * tracking last saw a real selection or a mid-text cursor in the
     * identical text (selection collapsed before we could capture,
     * e.g. while expanding the overlay).
     *
     * @return selection to use with {@code currentText}
     */
    static int[] mergeCaptureSelection(String currentText,
                                       int curStart, int curEnd,
                                       String trackedText,
                                       int trackedStart, int trackedEnd) {
        String current = currentText == null ? "" : currentText;
        int len = current.length();
        int[] cur = normalizeSelection(current, curStart, curEnd);
        if (trackedText == null || !trackedText.equals(current)) {
            return usable(cur) ? cur : new int[]{len, len};
        }
        int[] tracked = normalizeSelection(trackedText, trackedStart, trackedEnd);
        if (!usable(tracked)) {
            return usable(cur) ? cur : new int[]{len, len};
        }
        boolean curIsTapArtifact = !usable(cur)
                || (cur[0] == len && cur[1] == len);
        boolean trackedIsIntent = tracked[1] > tracked[0] || tracked[0] < len;
        if (curIsTapArtifact && trackedIsIntent) return tracked;
        return usable(cur) ? cur : tracked;
    }

    /**
     * Is this the same editable field as before? Package must match.
     * A view id on both sides decides alone (ids need
     * flagReportViewIds in the service config). Without ids, class
     * must match and either the bounds overlap or the (non-empty)
     * text is identical — bounds alone are too strict: the keyboard
     * opening, an overlay morph or a re-layout shifts the field, and
     * strict equality used to discard the start snapshot (and with it
     * the user's cursor/selection) exactly when it mattered.
     * Bounds are {left, top, right, bottom} or null.
     */
    static boolean sameField(String pkgA, String viewIdA, String classA,
                             int[] boundsA, String textA,
                             String pkgB, String viewIdB, String classB,
                             int[] boundsB, String textB) {
        if (pkgA == null ? pkgB != null : !pkgA.equals(pkgB)) return false;
        if (viewIdA != null && viewIdB != null) return viewIdA.equals(viewIdB);
        if (classA == null ? classB != null : !classA.equals(classB)) return false;
        if (boundsA != null && boundsB != null
                && boundsA[0] < boundsB[2] && boundsB[0] < boundsA[2]
                && boundsA[1] < boundsB[3] && boundsB[1] < boundsA[3]) {
            return true;
        }
        return textA != null && !textA.isEmpty() && textA.equals(textB);
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c);
    }

    /**
     * Append ignores the selection. Otherwise a non-empty selection wins.
     * A bare cursor expands to the end only for replace-to-end when
     * the caller is ready to display the hypothesis.
     */
    static int[] dictationRange(String baseText, int selStart, int selEnd,
                                int mode, boolean applyReplace) {
        String base = baseText == null ? "" : baseText;
        int[] sel = normalizeSelection(base, selStart, selEnd);
        if (mode == MODE_APPEND || !usable(sel)) return new int[]{base.length(), base.length()};
        if (sel[1] > sel[0]) return sel; // selection replacement, both modes
        if (mode == MODE_REPLACE_TO_END && applyReplace
                && sel[0] < base.length()) {
            return new int[]{sel[0], base.length()};
        }
        return sel;
    }

    /** Insert {@code insert} replacing [selStart, selEnd) of {@code current}. */
    static Result compute(String current, int selStart, int selEnd, String insert) {
        String cur = current == null ? "" : current;
        int[] sel = normalizeSelection(cur, selStart, selEnd);
        boolean bareCursor = !usable(sel) || sel[1] == sel[0];
        return computeRange(cur, selStart, selEnd, insert, bareCursor);
    }

    /** One-shot insert honouring the insertion mode (non-live path). */
    static Result computeMode(String current, int selStart, int selEnd,
                              String insert, int mode) {
        String cur = current == null ? "" : current;
        int[] sel = normalizeSelection(cur, selStart, selEnd);
        boolean bareCursor = !usable(sel) || sel[1] == sel[0];
        int[] range = dictationRange(cur, selStart, selEnd, mode, true);
        return computeRange(cur, range[0], range[1], insert, bareCursor || mode == MODE_APPEND);
    }

    private static Result computeRange(String current, int selStart, int selEnd,
                                       String insert, boolean spacingAsCursor) {
        if (insert == null) insert = "";
        int[] sel = normalizeSelection(current, selStart, selEnd);
        if (!usable(sel)) {
            selStart = selEnd = current.length();
        } else {
            selStart = sel[0];
            selEnd = sel[1];
        }
        String before = current.substring(0, selStart);
        String after = current.substring(selEnd);
        String ins = insert;
        // Separating spaces only for a bare cursor at a word boundary:
        // never when replacing a selection (the user picked the exact
        // region) and never mid-word (word chars on both sides).
        // Replace-to-end from a bare cursor still counts as a cursor
        // for the leading space («سلام| دنیا» + «رفیق» -> «سلام رفیق»,
        // not «سلامرفیق»); its tail is gone, so no trailing space.
        if (spacingAsCursor && !before.isEmpty() && !ins.isEmpty()
                && isWordChar(before.charAt(before.length() - 1))
                && isWordChar(ins.charAt(0))
                && (after.isEmpty() || !isWordChar(after.charAt(0)))) {
            ins = " " + ins;
        }
        if (spacingAsCursor && !after.isEmpty() && !ins.isEmpty()
                && isWordChar(ins.charAt(ins.length() - 1))
                && isWordChar(after.charAt(0))
                && (before.isEmpty() || !isWordChar(before.charAt(before.length() - 1)))) {
            ins = ins + " ";
        }
        return new Result(before + ins + after, before.length() + ins.length());
    }

    // ---------- live streaming (provisional text) ----------

    /**
     * Text of the field while a provisional (partial) transcription is
     * shown: always recomputed from the ORIGINAL base text + selection, so
     * each partial replaces only the provisional region and surrounding
     * text is never clobbered, however the partial is corrected.
     */
    static Result liveUpdate(String baseText, int selStart, int selEnd,
                             String provisional) {
        return liveUpdate(baseText, selStart, selEnd, provisional,
                MODE_INSERT, true);
    }

    /**
     * The overlay passes stable=true from the first visible partial.
     * An empty partial always restores the original text.
     */
    static Result liveUpdate(String baseText, int selStart, int selEnd,
                             String provisional, int mode, boolean stable) {
        String base = baseText == null ? "" : baseText;
        String prov = provisional == null ? "" : provisional;
        int[] sel = normalizeSelection(base, selStart, selEnd);
        boolean bareCursor = !usable(sel) || sel[1] == sel[0];
        if (prov.isEmpty()) return finalResult(base, selStart, selEnd, "", mode);
        int[] range = dictationRange(base, selStart, selEnd, mode, stable);
        return computeRange(base, range[0], range[1], prov, bareCursor || mode == MODE_APPEND);
    }

    /**
     * Final commit of a live dictation. An empty final transcript
     * restores the original text AND the original selection — it must
     * not delete the text the user had selected, nor the tail in
     * replace-to-end mode. A non-empty final replaces the dictated
     * region (selection, or cursor -> end in replace-to-end mode).
     */
    static Result finalResult(String baseText, int selStart, int selEnd,
                              String finalText) {
        return finalResult(baseText, selStart, selEnd, finalText, MODE_INSERT);
    }

    static Result finalResult(String baseText, int selStart, int selEnd,
                              String finalText, int mode) {
        String base = baseText == null ? "" : baseText;
        if (finalText == null || finalText.isEmpty()) {
            int[] sel = normalizeSelection(base, selStart, selEnd);
            if (!usable(sel)) sel = new int[]{base.length(), base.length()};
            return new Result(base, sel[0], sel[1]);
        }
        return liveUpdate(base, selStart, selEnd, finalText, mode, true);
    }

    /**
     * Guard before applying the next partial/final: the field must still
     * show exactly what we last wrote. If the user (or the app) edited it
     * meanwhile, live updating stops instead of clobbering their edit.
     */
    static boolean liveGuardOk(String currentFieldText, String expectedText) {
        return expectedText != null && expectedText.equals(currentFieldText);
    }

    /**
     * Blank-ish field content after a send / manual clear: empty,
     * whitespace/newlines only, the field's own hint exposed as text,
     * or a known messenger placeholder. Selection position is
     * irrelevant here — some editors (Samsung/One UI Telegram) leave
     * the caret at the END of the placeholder after Send, where
     * {@link #effectiveText} deliberately keeps hint-equal text as
     * possibly-typed. This is only consulted in the cleared-field
     * context (we wrote a draft, it is gone), never to decide what
     * existing user text is. Null (no field read) is not blank.
     */
    static boolean isBlankFieldText(String text, String hint) {
        if (text == null) return false;
        String trimmed = trimBlank(text);
        if (trimmed.isEmpty()) return true;
        if (hint != null && trimmed.equals(trimBlank(hint))) return true;
        return KNOWN_PLACEHOLDERS.contains(trimmed);
    }

    private static String trimBlank(String s) {
        int start = 0, end = s.length();
        while (start < end && isBlankChar(s.charAt(start))) start++;
        while (end > start && isBlankChar(s.charAt(end - 1))) end--;
        return s.substring(start, end);
    }

    private static boolean isBlankChar(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c)
                || c == '\u200B' || c == '\u200C' || c == '\u200D'
                || c == '\uFEFF';
    }

    static boolean messageCleared(boolean wrote, boolean sameEditor,
                                  String expected, String current) {
        return messageCleared(wrote, sameEditor, expected, current, null);
    }

    /**
     * The draft we wrote is gone and the field is blank-ish: the
     * message was sent (or cleared by hand — continuous typing
     * covers both). Real remaining text is never "cleared", and a
     * placeholder identical to what we expected is not a clear.
     */
    static boolean messageCleared(boolean wrote, boolean sameEditor,
                                  String expected, String current,
                                  String hint) {
        return wrote && sameEditor && expected != null
                && !trimBlank(expected).isEmpty()
                && !expected.equals(current)
                && isBlankFieldText(current, hint);
    }

    /**
     * Same editor for a continuous-typing rebase, without node or
     * window identity: Samsung/One UI recreates the editor node (and
     * changes the window id) on Send, so identity gates there killed
     * continuous typing while the recording kept running. Package
     * must match and be known; then a matching view id decides, or
     * class + approximately-overlapping bounds when ids are absent.
     * Tradeoff: a blank editor in a different chat of the same app
     * can share the view id — the caller additionally requires that
     * we actually wrote the now-gone draft, the field is focused
     * and blank-ish, so following the user there only happens after
     * a send/clear of our own text, never into existing text.
     * Bounds are {left, top, right, bottom} or null.
     */
    static boolean sameEditorForRebase(String pkgA, String viewIdA,
                                       String classA, int[] boundsA,
                                       String pkgB, String viewIdB,
                                       String classB, int[] boundsB) {
        if (pkgA == null || !pkgA.equals(pkgB)) return false;
        if (viewIdA != null && viewIdB != null) {
            return viewIdA.equals(viewIdB);
        }
        if (classA == null || !classA.equals(classB)) return false;
        return boundsApproxMatch(boundsA, boundsB);
    }

    private static boolean boundsApproxMatch(int[] a, int[] b) {
        if (a == null || b == null || a.length < 4 || b.length < 4) {
            return false;
        }
        int overlapW = Math.min(a[2], b[2]) - Math.max(a[0], b[0]);
        int overlapH = Math.min(a[3], b[3]) - Math.max(a[1], b[1]);
        if (overlapW > 0 && overlapH > 0) return true;
        // Keyboard opening/closing shifts the field vertically; allow
        // a vertical gap up to the taller field height when the
        // horizontal span still mostly overlaps.
        int minW = Math.min(a[2] - a[0], b[2] - b[0]);
        int maxH = Math.max(a[3] - a[1], b[3] - b[1]);
        return overlapW > minW / 2 && overlapH >= -Math.max(maxH, 48);
    }

    /**
     * The part of a cumulative transcript that is not already in the
     * field. After a manual-edit rebase the words dictated so far are
     * committed (the user may have corrected/deleted them by hand), so
     * only the suffix beyond them may be inserted again. An ASR
     * revision of the committed part is ignored the same way: the
     * common prefix is committed, the rest is new.
     */
    static String stripCommitted(String committed, String clean) {
        if (clean == null) return "";
        if (committed == null || committed.isEmpty()) return clean;
        int max = Math.min(committed.length(), clean.length());
        int common = 0;
        while (common < max && committed.charAt(common) == clean.charAt(common)) {
            common++;
        }
        if (common == clean.length()) return ""; // retracted / nothing new
        String suffix = clean.substring(common);
        // The separating space is re-added by the insert spacing rules
        // when (and only when) one belongs there — after a manual
        // Enter it must not reappear at the paragraph start.
        int i = 0;
        while (i < suffix.length()
                && (suffix.charAt(i) == ' ' || suffix.charAt(i) == '\t')) i++;
        return suffix.substring(i);
    }

    /**
     * One live dictation session as pure state (no Android imports).
     *
     * The field text is always recomputed from {@link #baseText} + the
     * dictated region, so partials only ever replace the provisional
     * region. The old guard stopped live typing entirely when the
     * field no longer showed exactly what we last wrote — which is
     * precisely what happens when the user manually deletes/corrects
     * a word or presses Enter mid-dictation, and typing then died for
     * the rest of the session. Instead, an external change REBASES
     * the session: the field as the user left it becomes the new
     * base, their cursor/selection becomes the new dictated region,
     * the transcript so far is committed (never re-inserted, never
     * overwritten), and dictation continues from there in insert
     * mode (a manual edit must never cause the tail after the cursor
     * to be deleted by replace-to-end). A bare cursor move after
     * provisional text is in the field rebases the same way.
     */
    static final class LiveSession {
        String baseText;
        int selStart, selEnd;   // dictated region in baseText
        int mode;               // MODE_*; forced to MODE_INSERT on rebase
        String expectedText;    // what the field should currently show
        boolean wrote;          // our provisional text is in the field
        boolean stableSeen;
        int displaySelEnd;      // region end the field currently displays
        boolean rebased;        // user intervened: cancel must not restore

        private String origBase;
        private int origSelStart, origSelEnd;
        private final int origMode;
        private String committedTranscript = ""; // already in field (post-rebase)
        private String lastFullTranscript = "";  // last cumulative clean applied
        private int lastCursor, lastCursorEnd;   // cursor our last write set
        private boolean selectionHonoured;       // editor applied our selection

        LiveSession(String baseText, int selStart, int selEnd, int mode) {
            this.baseText = baseText == null ? "" : baseText;
            int[] sel = normalizeSelection(this.baseText, selStart, selEnd);
            if (!usable(sel)) sel = new int[]{this.baseText.length(),
                    this.baseText.length()};
            this.selStart = sel[0];
            this.selEnd = sel[1];
            this.mode = mode;
            this.expectedText = this.baseText;
            this.displaySelEnd = sel[1];
            this.origBase = this.baseText;
            this.origSelStart = sel[0];
            this.origSelEnd = sel[1];
            this.origMode = mode;
            this.lastCursor = sel[0];
            this.lastCursorEnd = sel[1];
        }

        /** A planned field write; {@link #commit} after it lands. */
        static final class Plan {
            final Result result;
            final int displaySelEnd;
            final String effective; // transcript part actually inserted
            final boolean rebasedNow;
            Plan(Result result, int displaySelEnd, String effective,
                 boolean rebasedNow) {
                this.result = result;
                this.displaySelEnd = displaySelEnd;
                this.effective = effective;
                this.rebasedNow = rebasedNow;
            }
        }

        /**
         * Plan the next partial/final write given the field as it is
         * NOW (text + live selection). Returns null when there is
         * nothing to write (no speech yet, or nothing new after a
         * manual edit). External edits / cursor moves rebase first.
         */
        Plan plan(String clean, boolean isFinal, boolean stable,
                  String fieldText, int fieldSelStart, int fieldSelEnd) {
            if (clean == null) clean = "";
            if (stable && !clean.isEmpty()) stableSeen = true;
            boolean rebasedNow = false;
            if (fieldText != null && !fieldText.equals(expectedText)) {
                rebase(fieldText, fieldSelStart, fieldSelEnd);
                rebasedNow = true;
            } else if (fieldText != null && wrote) {
                int[] live = normalizeSelection(fieldText,
                        fieldSelStart, fieldSelEnd);
                if (usable(live)) {
                    if (live[0] == lastCursor && live[1] == lastCursorEnd) {
                        selectionHonoured = true;
                    } else if (isUserCursorMove(live, fieldText.length())) {
                        rebase(fieldText, live[0], live[1]);
                        rebasedNow = true;
                    }
                }
            }
            String effective = stripCommitted(committedTranscript, clean);
            if (effective.isEmpty() && !isFinal) {
                if (committedTranscript.isEmpty() && wrote) {
                    // ASR retracted everything: restore the original
                    // text + selection (provisional region cleared).
                    Result r = finalResult(baseText, selStart, selEnd, "", mode);
                    return new Plan(r, selEnd, "", rebasedNow);
                }
                // Nothing dictated yet, or nothing new since the user
                // took over: leave the field exactly as they left it.
                return null;
            }
            Result r = isFinal
                    ? finalResult(baseText, selStart, selEnd, effective, mode)
                    : liveUpdate(baseText, selStart, selEnd, effective,
                            mode, stableSeen);
            int newDisplaySelEnd = (!isFinal && effective.isEmpty())
                    ? selEnd
                    : dictationRange(baseText, selStart, selEnd, mode,
                            isFinal || stableSeen)[1];
            return new Plan(r, newDisplaySelEnd, effective, rebasedNow);
        }

        /** Record a landed write. */
        void commit(Plan plan, String clean) {
            expectedText = plan.result.newText;
            if (!plan.effective.isEmpty()) wrote = true;
            if (plan.result.newText.equals(baseText) && !rebased) {
                wrote = false; // empty partial/final restored the original
            }
            displaySelEnd = plan.displaySelEnd;
            lastFullTranscript = clean == null ? "" : clean;
            lastCursor = plan.result.cursor;
            lastCursorEnd = plan.result.cursorEnd;
        }

        private void rebase(String fieldText, int fieldSelStart,
                            int fieldSelEnd) {
            int[] live = normalizeSelection(fieldText,
                    fieldSelStart, fieldSelEnd);
            if (!usable(live)) {
                // No usable selection: continue where the edit ended.
                Diff d = diff(expectedText, fieldText);
                int pos = d.prefix + d.inserted.length();
                live = new int[]{pos, pos};
            }
            baseText = fieldText;
            selStart = live[0];
            selEnd = live[1];
            expectedText = fieldText;
            displaySelEnd = live[1];
            committedTranscript = lastFullTranscript;
            mode = MODE_INSERT; // never delete a tail the user kept
            rebased = true;
            lastCursor = live[0];
            lastCursorEnd = live[1];
        }

        /**
         * Is a changed live selection the user moving the cursor, or
         * the editor ignoring our ACTION_SET_SELECTION? SET_TEXT
         * leaves the cursor collapsed at the very end, so that exact
         * shape is the artifact — unless this editor has honoured our
         * selection before, in which case any deviation is the user.
         * A range selection or a mid-text cursor can only be the user.
         */
        private boolean isUserCursorMove(int[] live, int fieldLength) {
            if (selectionHonoured) return true;
            if (live[1] > live[0]) return true;
            return live[0] < fieldLength;
        }

        /**
         * What cancel should restore, or null to leave the field
         * alone (the user edited it by hand — restoring the original
         * would erase their correction).
         */
        Result cancelResult() {
            if (rebased) return null;
            return new Result(origBase, origSelStart, origSelEnd);
        }

        /** Message sent/cleared: fresh base for the next message. */
        void resetForNextMessage() {
            baseText = "";
            selStart = selEnd = displaySelEnd = 0;
            origBase = "";
            origSelStart = origSelEnd = 0;
            mode = origMode;
            selectionHonoured = false;
            expectedText = "";
            wrote = false;
            stableSeen = false;
            rebased = false;
            committedTranscript = "";
            lastFullTranscript = "";
            lastCursor = lastCursorEnd = 0;
        }
    }

    /** Minimal changed region between two field texts. */
    static final class Diff {
        final int prefix;      // common prefix length (unchanged head)
        final int suffix;      // common suffix length (unchanged tail)
        final String removed;  // prev[prefix, prev.length-suffix)
        final String inserted; // next[prefix, next.length-suffix)
        Diff(int prefix, int suffix, String removed, String inserted) {
            this.prefix = prefix;
            this.suffix = suffix;
            this.removed = removed;
            this.inserted = inserted;
        }
        boolean isEmpty() {
            return removed.isEmpty() && inserted.isEmpty();
        }
        /** Pure append at the end (the common live-typing case). */
        boolean isAppendOnly(int prevLength) {
            return removed.isEmpty() && prefix == prevLength;
        }
    }

    /**
     * Diff two successive field texts: longest common prefix + suffix.
     * Accessibility has no insert/replace-region action (only SET_TEXT
     * of the whole field, or clipboard PASTE), so the diff cannot be
     * applied piecemeal without clobbering the clipboard on every
     * partial. It is still what decides the write: empty diff = skip
     * the IPC entirely, and the prefix is the stable region a partial
     * must not rewrite (committed words live there).
     * Never splits a surrogate pair at either boundary.
     */
    static Diff diff(String prev, String next) {
        if (prev == null) prev = "";
        if (next == null) next = "";
        int maxPrefix = Math.min(prev.length(), next.length());
        int prefix = 0;
        while (prefix < maxPrefix && prev.charAt(prefix) == next.charAt(prefix)) {
            prefix++;
        }
        if (prefix > 0 && prefix < prev.length() && prefix < next.length()
                && Character.isHighSurrogate(prev.charAt(prefix - 1))) {
            prefix--; // boundary would split an emoji in one of the texts
        }
        int maxSuffix = Math.min(prev.length(), next.length()) - prefix;
        int suffix = 0;
        while (suffix < maxSuffix
                && prev.charAt(prev.length() - 1 - suffix)
                        == next.charAt(next.length() - 1 - suffix)) {
            suffix++;
        }
        if (suffix > 0
                && Character.isLowSurrogate(prev.charAt(prev.length() - suffix))) {
            suffix--;
        }
        return new Diff(prefix, suffix,
                prev.substring(prefix, prev.length() - suffix),
                next.substring(prefix, next.length() - suffix));
    }

    /** Strip the streaming end-of-turn marker («...») from a partial. */
    static String cleanPartial(String text) {
        if (text == null) return "";
        String t = text.trim();
        while (t.endsWith("...") || t.endsWith("…")) {
            t = t.substring(0, t.length() - (t.endsWith("...") ? 3 : 1)).trim();
        }
        return t;
    }
}
