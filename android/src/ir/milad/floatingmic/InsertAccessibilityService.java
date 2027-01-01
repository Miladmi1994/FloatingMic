package ir.milad.floatingmic;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the focused editable field in the foreground app and inserts text
 * into it at the cursor, replacing the current selection if there is one.
 *
 * Insertion mode: a non-empty selection is replaced in both modes;
 * a bare cursor moved back from the end replaces cursor -> end by
 * default (InsertLogic.MODE_REPLACE_TO_END, persisted setting), or
 * inserts in place in MODE_INSERT. Live partials in replace mode keep
 * the tail visible until the first stable (committed) text, and
 * cancel / empty final restore the original text + selection.
 *
 * The field + selection are snapshotted on touch-DOWN on the mic,
 * before the overlay tap / engine window / keyboard can disturb the
 * field, and the last selection seen via accessibility events is
 * tracked continuously as a rescue copy: tapping a floating overlay
 * collapses a selection (or sends the cursor to the end) in many
 * editors, so the frozen snapshot — not the live selection at insert
 * time — is the user's intent. InsertLogic decides which selection
 * wins; placeholder/hint text is never preserved.
 */
public class InsertAccessibilityService extends AccessibilityService {

    private static InsertAccessibilityService instance;

    public static boolean isAvailable() {
        return instance != null;
    }

    /** Immutable snapshot of the focused editable field at a moment in time. */
    public static final class Snapshot {
        final String packageName;
        final int windowId;
        final String viewId;
        final String className;
        final String text;      // effective user text (placeholder stripped)
        final int selStart;
        final int selEnd;
        final Rect bounds;
        final long capturedAtMs; // elapsedRealtime

        Snapshot(int windowId, String pkg, String viewId, String cls, String text,
                 int selStart, int selEnd, Rect bounds) {
            this.windowId = windowId;
            this.packageName = pkg;
            this.viewId = viewId;
            this.className = cls;
            this.text = text;
            this.selStart = selStart;
            this.selEnd = selEnd;
            this.bounds = bounds;
            this.capturedAtMs = SystemClock.elapsedRealtime();
        }

        private Snapshot(Snapshot o, int selStart, int selEnd) {
            this.windowId = o.windowId;
            this.packageName = o.packageName;
            this.viewId = o.viewId;
            this.className = o.className;
            this.text = o.text;
            this.selStart = selStart;
            this.selEnd = selEnd;
            this.bounds = o.bounds;
            this.capturedAtMs = o.capturedAtMs;
        }

        Snapshot withSelection(int[] sel) {
            return new Snapshot(this, sel[0], sel[1]);
        }

        private int[] boundsArray() {
            return bounds == null ? null : new int[]{
                    bounds.left, bounds.top, bounds.right, bounds.bottom};
        }

        boolean sameField(Snapshot other) {
            // No windowId gate: window ids change when the keyboard
            // opens/closes or the app window is recreated, and gating
            // on them discarded the touch-down snapshot (with the
            // user's cursor) exactly when it mattered, turning the
            // dictation into an append at the end. Package + view id /
            // class / bounds / text decide (InsertLogic.sameField).
            if (other == null) return false;
            return InsertLogic.sameField(
                    packageName, viewId, className, boundsArray(), text,
                    other.packageName, other.viewId, other.className,
                    other.boundsArray(), other.text);
        }

        /** Editor identity for a send/clear rebase (no node/window id). */
        boolean sameEditorForRebase(Snapshot other) {
            if (other == null) return false;
            return InsertLogic.sameEditorForRebase(
                    packageName, viewId, className, boundsArray(),
                    other.packageName, other.viewId, other.className,
                    other.boundsArray());
        }
    }

    // Last focused-editable state seen via accessibility events, plus a
    // short freeze window started on mic touch-down so the collapse
    // event caused by the tap itself cannot overwrite the intent.
    private Snapshot tracked;

    static void clearTrackedField() {
        InsertAccessibilityService service = instance;
        if (service != null) service.tracked = null;
    }
    private long suspendTrackingUntilMs = 0;
    private static final long TRACKED_MAX_AGE_MS = 10 * 60 * 1000L;

    /** Freeze event tracking for {@code ms} (mic touch-down). */
    public static void suspendTracking(long ms) {
        InsertAccessibilityService s = instance;
        if (s != null) {
            s.suspendTrackingUntilMs = SystemClock.elapsedRealtime() + ms;
        }
    }

    /** Resume event tracking now (overlay expanded/dragged, dictation over). */
    public static void resumeTracking() {
        InsertAccessibilityService s = instance;
        if (s != null) s.suspendTrackingUntilMs = 0;
    }

    /** Snapshot the currently focused editable field, or null if none. */
    public static Snapshot captureSnapshot() {
        InsertAccessibilityService s = instance;
        if (s == null) return null;
        try {
            return s.snapshot();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Snapshot for a dictation about to start: the on-demand capture,
     * rescued by the tracked selection when the capture already shows
     * the tap artifact (collapsed at the end) in the identical field
     * text. Call on mic touch-down, before anything else happens.
     */
    public static Snapshot captureDictationSnapshot() {
        InsertAccessibilityService s = instance;
        if (s == null) return null;
        try {
            Snapshot raw = s.snapshot();
            Snapshot t = s.tracked;
            boolean trackedFresh = t != null
                    && SystemClock.elapsedRealtime() - t.capturedAtMs
                            <= TRACKED_MAX_AGE_MS;
            if (!trackedFresh) return raw;
            // Raw capture failed: the tracked copy is only intent if
            // it is recent — a minutes-old snapshot would resurrect a
            // cursor the user has long since moved away from.
            if (raw == null) {
                return SystemClock.elapsedRealtime() - t.capturedAtMs <= 60_000
                        ? t : null;
            }
            if (!raw.sameField(t)) return raw;
            int[] sel = InsertLogic.mergeCaptureSelection(
                    raw.text, raw.selStart, raw.selEnd,
                    t.text, t.selStart, t.selEnd);
            return raw.withSelection(sel);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Insert at the cursor / replace the selection.
     *
     * @param atStart  snapshot taken when recording started (may be null)
     * @param atFinish snapshot taken when recording finished (may be null)
     * @return true if the text was inserted into a focused editable field.
     */
    public static boolean tryInsert(String text, Snapshot atStart,
                                    Snapshot atFinish, int mode) {
        InsertAccessibilityService s = instance;
        if (s == null || text == null || text.isEmpty()) return false;
        try {
            return s.insert(text, atStart, atFinish, mode);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean tryInsert(String text) {
        return tryInsert(text, null, null, InsertLogic.MODE_REPLACE_TO_END);
    }


    // ---------- live streaming provisional text ----------

    /**
     * State of one live dictation. The pure session math lives in
     * InsertLogic.LiveSession: partials recompute the field from the
     * frozen base + selection, and a manual edit / Enter / cursor
     * move mid-dictation rebases the session onto the field as the
     * user left it instead of killing live typing.
     */
    private static final class Live {
        Snapshot field;
        InsertLogic.LiveSession session;
        boolean broken;      // live updating stopped (write failure)
        Runnable nextMessage;
        boolean continued;
        // Cached field node (owned copy): partial updates refresh this
        // instead of walking the whole window tree (findTarget BFS) and
        // re-snapshotting on every partial. Falls back to BFS when the
        // cached node no longer refreshes / is not the editable field.
        AccessibilityNodeInfo node;
    }

    private void recycleLiveNode(Live l) {
        if (l != null && l.node != null) {
            try { l.node.recycle(); } catch (Exception ignored) {}
            l.node = null;
        }
    }

    private Live live;

    /** Begin live dictation into the focused field. False = no field. */
    public static boolean beginLive(Snapshot atStart, int mode, Runnable nextMessage) {
        InsertAccessibilityService s = instance;
        if (s == null) return false;
        try {
            if (!s.beginLiveInternal(atStart, mode)) return false;
            s.live.nextMessage = nextMessage;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isLiveActive() {
        InsertAccessibilityService s = instance;
        return s != null && s.live != null && !s.live.broken;
    }


    /** True if provisional text is sitting in the field (even if live broke). */
    public static boolean hasLiveProvisional() {
        InsertAccessibilityService s = instance;
        return s != null && s.live != null && s.live.session.wrote;
    }

    /**
     * Show/update provisional text in place. A visible hypothesis activates
     * the chosen insertion mode. False means the write could not be made.
     */
    public static boolean updateLive(String provisional, boolean stable) {
        InsertAccessibilityService s = instance;
        if (s == null) return false;
        try {
            return s.updateLiveInternal(provisional, false, stable);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Finalize: replace the provisional region with the final text
     * (empty final removes the provisional text). Clears live state.
     */
    public static boolean finishLive(String finalText) {
        InsertAccessibilityService s = instance;
        if (s == null) return false;
        try {
            boolean ok = s.updateLiveInternal(finalText, true, true);
            s.recycleLiveNode(s.live);
            s.live = null;
            resumeTracking(); // final cursor position becomes new intent
            return ok;
        } catch (Exception e) {
            s.recycleLiveNode(s.live);
            s.live = null;
            resumeTracking();
            return false;
        }
    }

    /** Cancel: remove provisional text, restore original text + selection. */
    public static void cancelLive() {
        InsertAccessibilityService s = instance;
        if (s == null) return;
        try {
            s.cancelLiveInternal();
        } catch (Exception ignored) {
        }
        s.recycleLiveNode(s.live);
        s.live = null;
        resumeTracking();
    }

    private boolean beginLiveInternal(Snapshot atStart, int mode) {
        recycleLiveNode(live);
        live = null;
        Target t = acquireTarget();
        if (t == null) return false;
        try {
            Snapshot now = snapshotOf(t.node);
            // A snapshot for a different field is ignored for
            // selection purposes, but live dictation still begins on
            // the field that is actually focused — refusing to begin
            // (the old behaviour on any text/field mismatch) dropped
            // the session to a clipboard/append fallback and lost
            // the cursor. A same-field snapshot whose text changed
            // meanwhile is handled by chooseDictationSelection.
            Snapshot snap = atStart != null && atStart.sameField(now)
                    ? atStart : null;
            // The touch-down snapshot is the intent: it wins over a
            // live selection the overlay tap may have collapsed to the
            // end while the original text stayed unchanged.
            int[] sel = InsertLogic.chooseDictationSelection(
                    now.text, now.selStart, now.selEnd,
                    snap == null ? null : snap.text,
                    snap == null ? -1 : snap.selStart,
                    snap == null ? -1 : snap.selEnd);
            Live l = new Live();
            l.field = now;
            l.session = new InsertLogic.LiveSession(
                    now.text, sel[0], sel[1], mode);
            l.broken = false;
            l.node = AccessibilityNodeInfo.obtain(t.node);
            live = l;
            return true;
        } finally {
            t.recycleAll();
        }
    }

    // Messengers usually expose Send as an empty editor, not a send
    // event. The rebase gates used to demand the identical cached
    // node, the same window and a field reading exactly "" — on
    // Samsung/One UI the editor node is recreated on Send (and the
    // placeholder can come back with the caret at its end), so the
    // rebase never fired: the recording kept running, speech was
    // discarded, and stop fell back to the clipboard. Identity is
    // now package + view id / class+bounds, blank-ish covers
    // whitespace and placeholder text, and a session marked broken
    // by the send race (a partial landing after Send, before the
    // clear was seen) recovers here. Safety is kept by requiring
    // that we actually wrote the now-gone draft and that the
    // focused field is blank-ish: dictation never jumps into a
    // field holding someone else's text or another app. A blank
    // editor in a different chat of the same app can share the
    // view id; following there is accepted only in this
    // after-our-send/clear state (continuous typing semantics).
    private boolean rebaseEmpty(Live l, AccessibilityNodeInfo node) {
        if (l.nextMessage == null || !l.session.wrote) return false;
        Snapshot now = snapshotOf(node);
        CharSequence raw = node.getText();
        CharSequence hint = node.getHintText();
        boolean sameEditor = node.equals(l.node)
                || l.field.sameEditorForRebase(now);
        if (!InsertLogic.messageCleared(l.session.wrote, sameEditor,
                l.session.expectedText,
                raw == null ? null : raw.toString(),
                hint == null ? null : hint.toString())) return false;
        if (node != l.node) {
            // Adopt the recreated editor; the caller may recycle its
            // own copy right after we return.
            recycleLiveNode(l);
            l.node = AccessibilityNodeInfo.obtain(node);
        }
        l.field = new Snapshot(now.windowId, now.packageName, now.viewId,
                now.className, "", 0, 0, now.bounds);
        l.session.resetForNextMessage();
        l.continued = true;
        l.broken = false;
        tracked = null;
        l.nextMessage.run();
        return true;
    }

    private boolean isBlankNode(AccessibilityNodeInfo node) {
        CharSequence raw = node.getText();
        CharSequence hint = node.getHintText();
        return InsertLogic.isBlankFieldText(
                raw == null ? null : raw.toString(),
                hint == null ? null : hint.toString());
    }

    /**
     * Try to rebase onto a sent/cleared field: cached node first,
     * then the currently focused editor (the cached node may be a
     * dead pre-Send copy). A cached node still showing real text
     * means no send happened yet — don't go hunting other fields.
     */
    private boolean tryRebaseCleared(Live l) {
        if (l.nextMessage == null || !l.session.wrote) return false;
        boolean cachedUsable = false;
        if (l.node != null) {
            try {
                cachedUsable = l.node.refresh() && isDictationField(l.node)
                        && eqPkg(l.node, l.field);
            } catch (Exception ignored) {
                cachedUsable = false;
            }
        }
        if (cachedUsable) {
            if (rebaseEmpty(l, l.node)) return true;
            if (!isBlankNode(l.node)) return false;
            // Blank but identity failed on the cached copy: the
            // focused editor below may be its recreated twin.
        }
        Target t = acquireTarget();
        if (t == null) return false;
        try {
            return rebaseEmpty(l, t.node);
        } finally {
            t.recycleAll();
        }
    }

    // Some editors omit TEXT_CHANGED on send, so the recording tick
    // polls this. Broken sessions are included: the send race marks
    // the session broken before the clear is seen, and this poll is
    // what brings continuous typing back.
    static void checkForClear(boolean finishing) {
        InsertAccessibilityService s = instance;
        Live l = s == null ? null : s.live;
        if (l == null || l.nextMessage == null) return;
        try {
            s.tryRebaseCleared(l);
        } catch (RuntimeException ignored) {
            // The window was removed during refresh.
        } finally {
            if (finishing) l.nextMessage = null;
        }
    }

    private boolean updateLiveInternal(String text, boolean isFinal, boolean stable) {
        Live l = live;
        if (l == null) return false;
        // A broken live session stops partials, but the final commit
        // gets one recovery pass (focus/window hiccup, or a manual
        // edit the session rebases onto) so the final text still
        // lands at the cursor instead of falling back to clipboard.
        // One partial exception: if the break was the send race (a
        // partial landing after Send), a cleared field rebases the
        // session for the next message and this stale partial is
        // discarded with the sent one.
        if (l.broken && !isFinal) return tryRebaseCleared(l);
        String clean = text == null ? "" : text;

        AccessibilityNodeInfo target = null;
        Target acquired = null;
        // Fast path: refresh the cached node (1 IPC) instead of a BFS
        // tree walk + full snapshot per partial.
        if (l.node != null) {
            try {
                if (l.node.refresh() && isDictationField(l.node)
                        && eqPkg(l.node, l.field)) {
                    target = l.node;
                }
            } catch (Exception ignored) {
                target = null;
            }
        }
        if (target == null) {
            // Cached node dead or unfocused — on Samsung/One UI it
            // is recreated on Send. Re-acquire the focused editor:
            // a cleared same editor rebases (continuous typing),
            // an unchanged same field is adopted and dictation
            // continues; anything else waits for the next partial
            // instead of breaking the session on a transient loss.
            acquired = acquireTarget();
            if (acquired == null) return false;
            target = acquired.node;
            if (!isFinal && rebaseEmpty(l, target)) {
                acquired.recycleAll();
                return true;
            }
            if (l.continued) {
                // Already rebased once: only the cleared-field path
                // above may move the session to a new editor node.
                acquired.recycleAll();
                return false;
            }
            Snapshot nowSnap = snapshotOf(target);
            if (!l.field.sameField(nowSnap)) {
                acquired.recycleAll();
                l.broken = true;
                return false;
            }
            recycleLiveNode(l);
            l.node = AccessibilityNodeInfo.obtain(target);
        }
        boolean ok = false;
        try {
            int fieldSelStart = target.getTextSelectionStart();
            int fieldSelEnd = target.getTextSelectionEnd();
            boolean expectingEmpty = !l.session.wrote && l.session.expectedText.isEmpty();
            CharSequence rawCs = target.getText();
            CharSequence hintCs = target.getHintText();
            String nowText = InsertLogic.liveFieldText(
                    rawCs == null ? null : rawCs.toString(),
                    hintCs == null ? null : hintCs.toString(),
                    target.isShowingHintText(), fieldSelStart, fieldSelEnd,
                    expectingEmpty);
            if (expectingEmpty && nowText.isEmpty()) {
                fieldSelStart = 0;
                fieldSelEnd = 0;
            }
            // Message sent mid-dictation (field cleared): continuous
            // mode rebases onto the empty field for the next message.
            if (!isFinal && rebaseEmpty(l, target)) {
                return true;
            }
            // Plan against the field as it is NOW. A manual delete /
            // correction / Enter / cursor move since our last write
            // rebases the session (see LiveSession) instead of the
            // old guard that killed live typing for the session.
            InsertLogic.LiveSession.Plan plan = l.session.plan(
                    clean, isFinal, stable, nowText,
                    fieldSelStart, fieldSelEnd);
            if (plan == null) return true; // nothing new to write
            InsertLogic.Result r = plan.result;
            if (r.newText.equals(nowText)) {
                ok = true; // already showing exactly this
                if (isFinal) setSelection(target, r.cursor, r.cursorEnd);
            } else {
                Bundle args = new Bundle();
                args.putCharSequence(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        r.newText);
                if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                    // SET_TEXT leaves the cursor at the end in most
                    // editors; put it back at the dictated region's end
                    // (or restore the original selection on empty final).
                    setSelection(target, r.cursor, r.cursorEnd);
                    // Partials trust SET_TEXT's result (the next partial
                    // re-reads the field anyway); only the final write
                    // pays for a verify refresh + paste fallback.
                    ok = !isFinal || verifyText(target, r.newText);
                    if (ok && isFinal) {
                        // Verify refresh / editor re-layout may have
                        // moved the cursor again; set it once more.
                        setSelection(target, r.cursor, r.cursorEnd);
                    }
                    if (!ok && isFinal) {
                        String after = effectiveTextOf(target,
                                target.getTextSelectionStart(), target.getTextSelectionEnd());
                        ok = !after.equals(nowText); // changed somehow; don't retry
                    }
                }
                if (!ok && isFinal) {
                    // Last resort for the final text: select the provisional
                    // region and paste over it.
                    ok = pasteOverProvisional(target, l, r,
                            plan.effective.isEmpty() && !l.session.rebased);
                }
            }
            if (ok) {
                l.session.commit(plan, clean);
                l.broken = false;
            } else {
                l.broken = true;
            }
            return ok;
        } finally {
            if (acquired != null) acquired.recycleAll();
        }
    }

    private boolean eqPkg(AccessibilityNodeInfo node, Snapshot field) {
        CharSequence pkg = node.getPackageName();
        String p = pkg == null ? null : pkg.toString();
        return field.packageName == null ? p == null
                : field.packageName.equals(p);
    }

    private boolean pasteOverProvisional(AccessibilityNodeInfo node, Live l,
                                         InsertLogic.Result r,
                                         boolean emptyFinal) {
        if (!ThemePrefs.copyClipboard(this)) return false;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return false;
        int provStart = l.session.mode == InsertLogic.MODE_APPEND ? l.session.baseText.length() : l.session.selStart;
        // Region currently shown: what we last wrote (displaySelEnd),
        // or — nothing written yet — the final range itself, so paste
        // still replaces cursor -> end in replace-to-end mode.
        int rangeEnd = l.session.wrote ? l.session.displaySelEnd
                : InsertLogic.dictationRange(l.session.baseText, l.session.selStart, l.session.selEnd,
                        l.session.mode, true)[1];
        int provEnd = l.session.expectedText.length()
                - (l.session.baseText.length() - rangeEnd);
        if (provEnd < provStart) provEnd = provStart;
        if (!selectForPaste(node, provStart, provEnd, l.session.expectedText)) return false;
        // Segment to paste over the provisional region: the dictated
        // text normally; on an empty final it is the originally
        // selected text / replaced tail, so paste restores it instead
        // of deleting it.
        String segment;
        if (emptyFinal) {
            int finalRangeEnd = InsertLogic.dictationRange(
                    l.session.baseText, l.session.selStart, l.session.selEnd, l.session.mode, true)[1];
            segment = l.session.baseText.substring(
                    Math.min(provStart, l.session.baseText.length()),
                    Math.min(finalRangeEnd, l.session.baseText.length()));
        } else {
            int segEnd = Math.max(r.cursor, r.cursorEnd);
            segment = r.newText.substring(
                    Math.min(provStart, r.newText.length()),
                    Math.min(segEnd, r.newText.length()));
        }
        cm.setPrimaryClip(ClipData.newPlainText("floating-mic", segment));
        return node.performAction(AccessibilityNodeInfo.ACTION_PASTE);
    }

    private void cancelLiveInternal() {
        Live l = live;
        if (l == null) return;
        // Cached node first (the field we have been writing to), else
        // re-acquire. Restore runs even when nothing was written yet:
        // the tap may have collapsed the user's selection, and cancel
        // should hand it back untouched.
        AccessibilityNodeInfo target = null;
        Target acquired = null;
        if (l.node != null) {
            try {
                if (l.node.refresh() && isDictationField(l.node)
                        && eqPkg(l.node, l.field)) {
                    target = l.node;
                }
            } catch (Exception ignored) {
                target = null;
            }
        }
        if (target == null) {
            acquired = acquireTarget();
            if (acquired == null) return;
            target = acquired.node;
        }
        try {
            Snapshot now = snapshotOf(target);
            // Only restore if the field still shows exactly what we
            // last wrote (or the untouched original). After a manual
            // edit the session rebased and cancelResult() is null:
            // the field is the user's, leave it exactly as they left it.
            InsertLogic.Result restore = l.session.cancelResult();
            if (restore == null || !l.field.sameField(now)
                    || !InsertLogic.liveGuardOk(now.text, l.session.expectedText)) {
                return;
            }
            if (l.session.wrote) {
                Bundle args = new Bundle();
                args.putCharSequence(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        restore.newText);
                if (!target.performAction(
                        AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                    return;
                }
            }
            setSelection(target, restore.cursor, restore.cursorEnd);
        } finally {
            if (acquired != null) acquired.recycleAll();
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Track the last focused editable field + cursor/selection.
        // This is the rescue copy for when tapping the overlay has
        // already collapsed the selection before we can capture it.
        // Cheap: the event source node is already populated, getters
        // are local; no tree walk. Ignored while a dictation is live
        // (our own SET_TEXT/selection writes generate these events)
        // and during the short freeze after mic touch-down (the tap's
        // own collapse event must not overwrite the intent).
        try {
            if (!OverlayService.isRunning() || event.isPassword()) { tracked = null; return; }
            if (live != null) {
                Live l = live;
                // Send/clear detection only; our own writes are
                // non-blank and fail the cleared check. No window-id
                // or node-identity gate: One UI recreates both on
                // Send. A recreated editor also surfaces as a fresh
                // FOCUSED event, so accept that too. Broken sessions
                // included (send race recovery).
                int type = event.getEventType();
                if (l.nextMessage != null && l.session.wrote
                        && (type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
                            || type == AccessibilityEvent.TYPE_VIEW_FOCUSED)) {
                    AccessibilityNodeInfo source = event.getSource();
                    if (source != null) try {
                        if (source.refresh() && isDictationField(source))
                            rebaseEmpty(l, source);
                    } finally { source.recycle(); }
                }
                return;
            }
            if (SystemClock.elapsedRealtime() < suspendTrackingUntilMs) return;
            int type = event.getEventType();
            if (type != AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED
                    && type != AccessibilityEvent.TYPE_VIEW_FOCUSED
                    && type != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
                    && type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                return;
            }
            CharSequence pkg = event.getPackageName();
            if (pkg != null && pkg.toString().equals(getPackageName())) return;
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                Target t = acquireTarget();
                boolean hasField = t != null;
                if (t != null) t.recycleAll();
                OverlayService.onEditableFocusChanged(hasField);
                return;
            }
            AccessibilityNodeInfo source = event.getSource();
            if (source == null) return;
            try {
                if (source.isPassword()) {
                    tracked = null;
                    OverlayService.onEditableFocusChanged(false);
                    return;
                }
                if (!isDictationField(source)) {
                    if (type == AccessibilityEvent.TYPE_VIEW_FOCUSED) {
                        OverlayService.onEditableFocusChanged(false);
                    }
                    return;
                }
                CharSequence nodePkg = source.getPackageName();
                if (nodePkg != null
                        && nodePkg.toString().equals(getPackageName())) return;
                tracked = snapshotOf(source);
                // Some providers update the event offsets before the cached node.
                if (type == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED
                        && event.getFromIndex() >= 0 && event.getToIndex() >= 0
                        && event.getFromIndex() <= tracked.text.length() && event.getToIndex() <= tracked.text.length()) {
                    tracked = tracked.withSelection(InsertLogic.normalizeSelection(tracked.text,
                            event.getFromIndex(), event.getToIndex()));
                }
                OverlayService.onEditableFocusChanged(true);
            } finally {
                source.recycle();
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onInterrupt() {
    }

    private Snapshot snapshot() {
        Target t = acquireTarget();
        if (t == null) return null;
        try {
            return snapshotOf(t.node);
        } finally {
            t.recycleAll();
        }
    }

    private Snapshot snapshotOf(AccessibilityNodeInfo node) {
        int rawStart = node.getTextSelectionStart();
        int rawEnd = node.getTextSelectionEnd();
        String text = effectiveTextOf(node, rawStart, rawEnd);
        // Normalize once, here: reversed RTL selections, indices past
        // the (hint-stripped) text and surrogate-splitting boundaries
        // must never reach the insert math as "invalid -> append".
        int[] sel = InsertLogic.fieldSelection(text, node.getHintText(), rawStart, rawEnd);
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        CharSequence pkg = node.getPackageName();
        CharSequence cls = node.getClassName();
        return new Snapshot(
                node.getWindowId(),
                pkg == null ? null : pkg.toString(),
                node.getViewIdResourceName(),
                cls == null ? null : cls.toString(),
                text, sel[0], sel[1], bounds);
    }

    private String effectiveTextOf(AccessibilityNodeInfo node, int selStart, int selEnd) {
        CharSequence cs = node.getText();
        CharSequence hint = node.getHintText();
        return InsertLogic.effectiveText(
                cs == null ? null : cs.toString(),
                hint == null ? null : hint.toString(),
                node.isShowingHintText(), selStart, selEnd);
    }

    private boolean insert(String text, Snapshot atStart, Snapshot atFinish,
                           int mode) {
        Target t = acquireTarget();
        if (t == null) return false;
        try {
            return insertInto(t.node, text, atStart, atFinish, mode);
        } finally {
            t.recycleAll();
        }
    }

    /** A target node plus the window roots that must outlive its use. */
    private static final class Target {
        final AccessibilityNodeInfo node;
        final List<AccessibilityNodeInfo> roots = new ArrayList<>();

        Target(AccessibilityNodeInfo node) {
            this.node = node;
        }

        void recycleAll() {
            try { node.recycle(); } catch (Exception ignored) {}
            for (AccessibilityNodeInfo root : roots) {
                try { root.recycle(); } catch (Exception ignored) {}
            }
            roots.clear();
        }
    }

    private boolean isOwnPackage(AccessibilityNodeInfo node) {
        CharSequence pkg = node.getPackageName();
        return pkg != null && pkg.toString().equals(getPackageName());
    }

    /**
     * Find the editable field to dictate into. The active window is
     * tried first; if it yields nothing (or our own overlay), every
     * interactive window is scanned, application windows before the
     * rest — after an overlay tap the "active" window can be the
     * overlay or the keyboard while the real field sits in the app
     * window behind it.
     */
    private Target acquireTarget() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) {
            AccessibilityNodeInfo target = findTarget(root);
            if (target != null && !isOwnPackage(target)) {
                Target t = new Target(target);
                t.roots.add(root);
                return t;
            }
            if (target != null) target.recycle();
            root.recycle();
        }
        List<AccessibilityWindowInfo> windows;
        try {
            windows = getWindows();
        } catch (Exception e) {
            return null;
        }
        if (windows == null) return null;
        Target found = null;
        // Pass 0: application windows. Pass 1: anything but the IME.
        for (int pass = 0; pass < 2 && found == null; pass++) {
            for (AccessibilityWindowInfo window : windows) {
                if (found != null) break;
                int type = window.getType();
                if (pass == 0 && type != AccessibilityWindowInfo.TYPE_APPLICATION) {
                    continue;
                }
                if (pass == 1 && type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                    continue;
                }
                AccessibilityNodeInfo wRoot = window.getRoot();
                if (wRoot == null) continue;
                AccessibilityNodeInfo target = findTarget(wRoot);
                if (target != null && !isOwnPackage(target)) {
                    found = new Target(target);
                    found.roots.add(wRoot);
                } else {
                    if (target != null) target.recycle();
                    wRoot.recycle();
                }
            }
        }
        for (AccessibilityWindowInfo window : windows) {
            try { window.recycle(); } catch (Exception ignored) {}
        }
        return found;
    }

    private boolean isDictationField(AccessibilityNodeInfo node) {
        return node.isFocused() && node.isEditable() && node.isEnabled()
                && node.isVisibleToUser() && !node.isPassword();
    }

    private AccessibilityNodeInfo findTarget(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focused == null) return null;
        if (isDictationField(focused)) return focused;
        // Some editors (Compose/custom) report input focus on a
        // container while the editable child carries the text and
        // selection. Giving up here lost the snapshot entirely and
        // dictation fell back to appending at the end, so search the
        // focused subtree (bounded) for the focused editable node.
        AccessibilityNodeInfo found = findFocusedEditable(focused, 0);
        focused.recycle();
        return found;
    }

    private AccessibilityNodeInfo findFocusedEditable(
            AccessibilityNodeInfo node, int depth) {
        if (depth > 6) return null;
        int count = Math.min(node.getChildCount(), 32);
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            if (isDictationField(child)) return child;
            AccessibilityNodeInfo found = findFocusedEditable(child, depth + 1);
            child.recycle();
            if (found != null) return found;
        }
        return null;
    }

    private boolean insertInto(AccessibilityNodeInfo node, String text,
                               Snapshot atStart, Snapshot atFinish, int mode) {
        Snapshot live = snapshotOf(node);
        String current = live.text;
        // No early refusal on a snapshot mismatch: the snapshot only
        // supplies the intended selection when it is the same field
        // (chooseDictationSelection handles changed text); refusing
        // here turned the insert into a clipboard-only append.

        // The touch-down snapshot is the user's intent (cursor parked
        // back / text selected); the finish snapshot only substitutes
        // when the start one is missing or for a different field. A
        // selection collapsed by the overlay tap or during recording
        // must not turn this into an append at the end.
        Snapshot snap = null;
        if (atStart != null && atStart.sameField(live)) {
            snap = atStart;
        } else if (atFinish != null && atFinish.sameField(live)) {
            snap = atFinish;
        }

        int[] sel = InsertLogic.chooseDictationSelection(
                current, live.selStart, live.selEnd,
                snap == null ? null : snap.text,
                snap == null ? -1 : snap.selStart,
                snap == null ? -1 : snap.selEnd);
        // Selection replaced in both modes; a bare cursor before the
        // end replaces cursor -> end unless insert mode is selected.
        int[] range = InsertLogic.dictationRange(current, sel[0], sel[1], mode, true);
        InsertLogic.Result result = InsertLogic.computeMode(
                current, sel[0], sel[1], text, mode);

        // 1) ACTION_SET_TEXT with the fully computed text (selection
        //    replaced / cursor insertion, before+after preserved), then
        //    verify by re-reading: some custom editors report success
        //    without actually applying it.
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                result.newText);
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            setSelection(node, result.cursor, result.cursor);
            if (verifyText(node, result.newText)) {
                setSelection(node, result.cursor, result.cursor);
                return true;
            }
            // Unverified: fall through to paste only if the field still
            // shows the old text (paste would double-insert otherwise).
            String now = effectiveTextOf(node, node.getTextSelectionStart(), node.getTextSelectionEnd());
            if (!now.equals(current)) return true; // something changed; don't double up
        }

        // 2) Fallback: restore the exact selection, then clipboard + paste.
        //    Paste natively replaces a selection / inserts at the cursor.
        if (!ThemePrefs.copyClipboard(this)) return false;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            if (!selectForPaste(node, range[0], range[1], current)) return false;
            cm.setPrimaryClip(ClipData.newPlainText("floating-mic",
                    result.newText.substring(range[0], result.cursor)));
            if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) return true;
        }
        return false;
    }

    private boolean verifyText(AccessibilityNodeInfo node, String expected) {
        try {
            // If the node cannot be refreshed we cannot disprove the
            // SET_TEXT, so trust its reported success (no double insert).
            if (!node.refresh()) return true;
            if (expected.isEmpty() && isBlankNode(node)) return true;
            String now = effectiveTextOf(node, node.getTextSelectionStart(), node.getTextSelectionEnd());
            return expected.equals(now);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean selectForPaste(AccessibilityNodeInfo node, int start, int end, String expected) {
        setSelection(node, start, end);
        if (!node.refresh() || !isDictationField(node)) return false;
        Snapshot now = snapshotOf(node);
        return expected.equals(now.text) && start == now.selStart && end == now.selEnd;
    }

    private void setSelection(AccessibilityNodeInfo node, int start, int end) {
        Bundle sel = new Bundle();
        sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start);
        sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end);
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel);
    }
}
