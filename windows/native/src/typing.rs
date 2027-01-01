use crate::{Event, Proxy};
use serde_json::{json, Value};
use std::{sync::mpsc, thread, time::Duration};
use unicode_segmentation::UnicodeSegmentation;
use windows::Win32::{
    Foundation::{E_FAIL, HWND, LPARAM, WPARAM},
    System::Com::*,
    UI::{
        Accessibility::*,
        Controls::{EM_GETSEL, EM_REPLACESEL, EM_SETSEL},
        Input::KeyboardAndMouse::*,
        WindowsAndMessaging::*,
    },
};

pub enum Job {
    Watch(bool),
    Hover,
    Start(String, bool, bool, bool),
    Edit(Value),
    Copy,
}

fn editable(ui: &IUIAutomation) -> windows::core::Result<Option<windows::Win32::Foundation::RECT>> {
    unsafe {
        let e = ui.GetFocusedElement()?;
        if e.CurrentIsPassword()?.as_bool()
            || !e.CurrentIsEnabled()?.as_bool()
            || e.CurrentIsOffscreen()?.as_bool()
            || e.CurrentProcessId()? as u32 == std::process::id()
        {
            return Ok(None);
        }
        let kind = e.CurrentControlType()?;
        let role = e.CurrentAriaRole().unwrap_or_default().to_string();
        let text_role = matches!(role.as_str(), "textbox" | "searchbox");
        if kind != UIA_EditControlTypeId && kind != UIA_DocumentControlTypeId && !text_role {
            return Ok(None);
        }
        if let Ok(p) = e.GetCurrentPatternAs::<IUIAutomationValuePattern>(UIA_ValuePatternId) {
            if p.CurrentIsReadOnly()?.as_bool() {
                return Ok(None);
            }
        } else if kind == UIA_DocumentControlTypeId && !text_role {
            let pattern = e.GetCurrentPatternAs::<IUIAutomationTextPattern2>(UIA_TextPattern2Id)?;
            let mut caret = windows::core::BOOL(0);
            pattern.GetCaretRange(&mut caret)?;
            if !caret.as_bool() {
                return Ok(None);
            }
        }
        let rect = e.CurrentBoundingRectangle()?;
        Ok((rect.right > rect.left && rect.bottom > rect.top).then_some(rect))
    }
}

#[derive(Clone, Debug, Default, PartialEq)]
struct FieldText {
    before: String,
    selected: String,
    after: String,
}

// Classic Win32 and WinForms EDIT controls may expose no TextPattern.
// Restrict the fallback to the actual focused, writable native control.
fn native_edit(e: &IUIAutomationElement) -> Option<HWND> {
    unsafe {
        let h = e.CurrentNativeWindowHandle().ok()?;
        let mut info = GUITHREADINFO {
            cbSize: std::mem::size_of::<GUITHREADINFO>() as u32,
            ..Default::default()
        };
        GetGUIThreadInfo(0, &mut info).ok()?;
        if h.0.is_null()
            || h != info.hwndFocus
            || e.CurrentIsPassword().ok()?.as_bool()
            || GetWindowLongW(h, GWL_STYLE) & (ES_PASSWORD | ES_READONLY | WS_DISABLED.0 as i32)
                != 0
        {
            return None;
        }
        let mut buf = [0; 256];
        let n = GetClassNameW(h, &mut buf);
        let class = String::from_utf16_lossy(&buf[..n as usize]).to_ascii_lowercase();
        (class == "edit" || class.starts_with("windowsforms10.edit.")).then_some(h)
    }
}

fn edit_message(h: HWND, msg: u32, w: usize, l: isize) -> windows::core::Result<usize> {
    let mut value = 0;
    unsafe {
        if SendMessageTimeoutW(
            h,
            msg,
            WPARAM(w),
            LPARAM(l),
            SMTO_ABORTIFHUNG,
            200,
            Some(&mut value),
        )
        .0 == 0
        {
            return Err(E_FAIL.into());
        }
    }
    Ok(value)
}

fn snapshot(e: &IUIAutomationElement) -> windows::core::Result<FieldText> {
    if let Some(h) = native_edit(e) {
        let len = edit_message(h, WM_GETTEXTLENGTH, 0, 0)?;
        if len >= 65535 {
            return Err(E_FAIL.into());
        }
        let mut buf = vec![0u16; len + 2];
        if edit_message(h, WM_GETTEXT, buf.len(), buf.as_mut_ptr() as isize)? != len {
            return Err(E_FAIL.into());
        }
        let sel = edit_message(h, EM_GETSEL, 0, 0)?;
        let (a, b) = (sel & 65535, (sel >> 16) & 65535);
        if a > b || b > len {
            return Err(E_FAIL.into());
        }
        let decode =
            |s: &[u16]| String::from_utf16(s).map_err(|_| windows::core::Error::from(E_FAIL));
        return Ok(FieldText {
            before: decode(&buf[..a])?,
            selected: decode(&buf[a..b])?,
            after: decode(&buf[b..len])?,
        });
    }
    unsafe {
        let p = e.GetCurrentPatternAs::<IUIAutomationTextPattern>(UIA_TextPatternId)?;
        let range = p.GetSelection()?.GetElement(0)?;
        let before = p.DocumentRange()?;
        let after = p.DocumentRange()?;
        before.MoveEndpointByRange(
            TextPatternRangeEndpoint_End,
            &range,
            TextPatternRangeEndpoint_Start,
        )?;
        after.MoveEndpointByRange(
            TextPatternRangeEndpoint_Start,
            &range,
            TextPatternRangeEndpoint_End,
        )?;
        let read = |r: &IUIAutomationTextRange| -> windows::core::Result<String> {
            let text = r.GetText(65537)?.to_string();
            if text.len() > 65536 {
                return Err(windows::core::Error::from(
                    windows::Win32::Foundation::E_INVALIDARG,
                ));
            }
            Ok(text.replace("\r\n", "\n").replace('\r', "\n"))
        };
        Ok(FieldText {
            before: read(&before)?,
            selected: read(&range)?,
            after: read(&after)?,
        })
    }
}

impl FieldText {
    fn region(&self, mode: &str) -> Self {
        let mut r = self.clone();
        if mode == "append" {
            r.before.push_str(&r.selected);
            r.before.push_str(&r.after);
            r.selected.clear();
            r.after.clear();
        } else if mode == "replace" && r.selected.is_empty() {
            r.selected = std::mem::take(&mut r.after);
        }
        r
    }
    fn render(&self, mode: &str, text: &str) -> String {
        if !self.selected.is_empty() && mode != "append" {
            return text.into();
        }
        let r = self.region(mode);
        let left = r.before.ends_with(char::is_alphanumeric);
        let right = r.after.starts_with(char::is_alphanumeric);
        if left && !right && text.starts_with(char::is_alphanumeric) {
            format!(" {text}")
        } else if !left && right && text.ends_with(char::is_alphanumeric) {
            format!("{text} ")
        } else {
            text.into()
        }
    }
    fn restore_selection(&self, field: &IUIAutomationElement) -> windows::core::Result<()> {
        if let Some(h) = native_edit(field) {
            let start = self.before.encode_utf16().count();
            edit_message(
                h,
                EM_SETSEL,
                start,
                (start + self.selected.encode_utf16().count()) as isize,
            )?;
            return Ok(());
        }
        unsafe {
            let p = field.GetCurrentPatternAs::<IUIAutomationTextPattern>(UIA_TextPatternId)?;
            // Providers count TextUnit_Character differently for surrogate pairs,
            // combining marks and CRLF. Validate both boundaries before Select.
            let normalized = |r: &IUIAutomationTextRange| -> windows::core::Result<String> {
                Ok(r.GetText(-1)?
                    .to_string()
                    .replace("\r\n", "\n")
                    .replace('\r', "\n"))
            };
            for start in character_counts(&self.before) {
                let r = p.DocumentRange()?;
                r.MoveEndpointByUnit(TextPatternRangeEndpoint_Start, TextUnit_Character, start)?;
                let prefix = p.DocumentRange()?;
                prefix.MoveEndpointByRange(
                    TextPatternRangeEndpoint_End,
                    &r,
                    TextPatternRangeEndpoint_Start,
                )?;
                if normalized(&prefix)? != self.before {
                    continue;
                }
                for len in character_counts(&self.selected) {
                    let selection = r.Clone()?;
                    selection.MoveEndpointByRange(
                        TextPatternRangeEndpoint_End,
                        &r,
                        TextPatternRangeEndpoint_Start,
                    )?;
                    selection.MoveEndpointByUnit(
                        TextPatternRangeEndpoint_End,
                        TextUnit_Character,
                        len,
                    )?;
                    if normalized(&selection)? == self.selected {
                        selection.Select()?;
                        return Ok(());
                    }
                }
            }
            Err(E_FAIL.into())
        }
    }
}

fn foreground() -> isize {
    unsafe { GetForegroundWindow().0 as isize }
}

fn key(vk: VIRTUAL_KEY, scan: u16, flags: KEYBD_EVENT_FLAGS) -> INPUT {
    INPUT {
        r#type: INPUT_KEYBOARD,
        Anonymous: INPUT_0 {
            ki: KEYBDINPUT {
                wVk: vk,
                wScan: scan,
                dwFlags: flags,
                ..Default::default()
            },
        },
    }
}

fn inject(target: isize, input: &[INPUT]) -> bool {
    if input.is_empty() {
        return true;
    }
    target != 0
        && foreground() == target
        && unsafe { SendInput(input, std::mem::size_of::<INPUT>() as i32) as usize == input.len() }
}

fn character_counts(s: &str) -> Vec<i32> {
    let mut counts = vec![
        s.chars().count() as i32,
        s.encode_utf16().count() as i32,
        s.graphemes(true).count() as i32,
    ];
    counts.dedup();
    counts
}

fn build_events(n: usize, text: &str) -> Vec<INPUT> {
    let mut events = Vec::new();
    for _ in 0..n {
        events.push(key(VK_BACK, 0, KEYBD_EVENT_FLAGS(0)));
        events.push(key(VK_BACK, 0, KEYEVENTF_KEYUP));
    }
    // Unicode input avoids replacing the user's clipboard on every partial.
    // Send Shift+Enter for '\n' so modern editors and chat apps insert a
    // line break without submitting the message or dropping the newline.
    for c in text
        .replace("\r\n", "\n")
        .replace('\r', "\n")
        .encode_utf16()
    {
        if c == b'\n' as u16 {
            events.push(key(VK_SHIFT, 0, KEYBD_EVENT_FLAGS(0)));
            events.push(key(VK_RETURN, 0, KEYBD_EVENT_FLAGS(0)));
            events.push(key(VK_RETURN, 0, KEYEVENTF_KEYUP));
            events.push(key(VK_SHIFT, 0, KEYEVENTF_KEYUP));
        } else {
            events.push(key(VIRTUAL_KEY(0), c, KEYEVENTF_UNICODE));
            events.push(key(VIRTUAL_KEY(0), c, KEYEVENTF_UNICODE | KEYEVENTF_KEYUP));
        }
    }
    events
}

fn send(target: isize, n: usize, text: &str) -> bool {
    inject(target, &build_events(n, text))
}

#[derive(Default)]
struct Session {
    field: Option<IUIAutomationElement>,
    continuous: bool,
    copy: bool,
    saw_text: bool,
    cleared: bool,
    target: isize,
    mode: String,
    base: Option<FieldText>,
    displayed: String,
    mirror: String,
    started: bool,
    prev_expected: Option<FieldText>,
}

fn edit(mirror: &str, n: usize, text: &str) -> (usize, String) {
    let count = mirror.graphemes(true).count();
    let back = n.min(count);
    let mut next: String = mirror.graphemes(true).take(count - back).collect();
    next.push_str(text);
    (back, next)
}

impl Session {
    fn check_clear(&mut self, ui: &IUIAutomation) -> bool {
        if !self.continuous || !self.started || self.cleared || foreground() != self.target {
            return false;
        }
        let Some(field) = &self.field else {
            return false;
        };
        if !self.same_field(ui) {
            return false;
        }
        let Ok(value) = snapshot(field) else {
            return false;
        };
        if [&value.before, &value.selected, &value.after]
            .iter()
            .any(|s| !s.trim_matches([' ', '\n', '\r', '\u{200b}']).is_empty())
        {
            self.saw_text = true;
            return false;
        }
        if !self.saw_text || self.mirror.is_empty() {
            return false;
        }
        self.cleared = true;
        self.mirror.clear();
        self.base = Some(value);
        self.displayed.clear();
        self.started = false;
        self.saw_text = false;
        self.prev_expected = None;
        true
    }
    fn same_field(&self, ui: &IUIAutomation) -> bool {
        if self.cleared || self.target == 0 || foreground() != self.target || self.field.is_none() {
            return false;
        }
        if let Some(field) = &self.field {
            unsafe {
                let Ok(current) = ui.GetFocusedElement() else {
                    return false;
                };
                if !current.CurrentIsPassword().is_ok_and(|v| !v.as_bool()) {
                    return false;
                }
                if !ui
                    .CompareElements(field, &current)
                    .is_ok_and(|v| v.as_bool())
                {
                    return false;
                }
            }
        }
        true
    }
    fn matches(&self, ui: &IUIAutomation, expected: &FieldText) -> bool {
        self.same_field(ui)
            && self.field.as_ref().and_then(|e| snapshot(e).ok()).as_ref() == Some(expected)
    }
    fn apply(&mut self, ui: &IUIAutomation, n: usize, text: &str) -> bool {
        let (_, next) = edit(&self.mirror, n, text);
        let Some(base) = self.base.as_ref() else {
            return false;
        };
        let region = base.region(&self.mode);
        let mut expected = region.clone();
        if self.started {
            expected.before.push_str(&self.displayed);
            expected.selected.clear();
        } else {
            if next.is_empty() {
                return true;
            }
            if !self.matches(ui, base) {
                return false;
            }
            if region != *base {
                let field = self.field.as_ref().unwrap();
                if region.restore_selection(field).is_err() {
                    return false;
                }
            }
        }
        if !self.matches(ui, &expected) {
            return false;
        }
        let field = self.field.as_ref().unwrap();
        let native = native_edit(field);
        let display = if next.is_empty() {
            region.selected.clone()
        } else if native.is_some() {
            base.render(&self.mode, &next)
                .replace("\r\n", "\n")
                .replace('\n', "\r\n")
        } else {
            base.render(&self.mode, &next)
        };
        let (back, suffix) = correction(&self.displayed, &display);
        // Backspace can delete a UTF-16 unit, a scalar or a grapheme. Select
        // only the exact suffix to correct, including emoji and line endings.
        if back != 0 {
            let keep = display.len() - suffix.len();
            expected.before.truncate(region.before.len() + keep);
            expected.selected = self.displayed[keep..].to_owned();
            if expected.restore_selection(field).is_err() || !self.matches(ui, &expected) {
                return false;
            }
        }
        if let Some(h) = native {
            if suffix.contains('\0') {
                return false;
            }
            let replacement: Vec<u16> = suffix.encode_utf16().chain([0]).collect();
            if edit_message(h, EM_REPLACESEL, 1, replacement.as_ptr() as isize).is_err() {
                return false;
            }
            let written = FieldText {
                before: region.before.clone() + &display,
                selected: String::new(),
                after: region.after.clone(),
            };
            if !self.matches(ui, &written) {
                return false;
            }
            self.prev_expected = None;
        } else {
            let pre_send_expected = expected.clone();
            if !send(
                self.target,
                usize::from(back != 0 && suffix.is_empty()),
                suffix,
            ) {
                return false;
            }
            let written = FieldText {
                before: region.before.clone() + &display,
                selected: String::new(),
                after: region.after.clone(),
            };
            let mut matched = false;
            for _ in 0..6 {
                thread::sleep(Duration::from_millis(10));
                if self.matches(ui, &written) {
                    matched = true;
                    break;
                }
            }
            self.prev_expected = if matched {
                None
            } else {
                Some(pre_send_expected)
            };
        }
        self.started = !next.is_empty();
        self.saw_text = self.started;
        self.mirror = next;
        self.displayed = display;
        if !self.started {
            thread::sleep(Duration::from_millis(40));
            let restored = FieldText {
                before: region.before + &self.displayed,
                selected: String::new(),
                after: region.after,
            };
            self.displayed.clear();
            if !self.matches(ui, &restored) {
                return false;
            }
            return base.restore_selection(field).is_ok() && self.matches(ui, base);
        }
        true
    }
}

fn correction<'a>(old: &str, new: &'a str) -> (usize, &'a str) {
    let common = old
        .graphemes(true)
        .zip(new.graphemes(true))
        .take_while(|(a, b)| a == b)
        .count();
    let offset = new
        .graphemes(true)
        .take(common)
        .map(str::len)
        .sum::<usize>();
    (old.graphemes(true).count() - common, &new[offset..])
}

pub fn spawn(proxy: Proxy, overlay: isize, prefs: isize) -> mpsc::Sender<Job> {
    let (tx, rx) = mpsc::channel();
    thread::spawn(move || {
        let ui: IUIAutomation = unsafe {
            CoInitializeEx(None, COINIT_MULTITHREADED).unwrap();
            CoCreateInstance(&CUIAutomation, None, CLSCTX_INPROC_SERVER).unwrap()
        };
        let mut watch = false;
        let mut visible = None;
        let mut last = String::new();
        let mut candidate = 0;
        let mut session = Session::default();
        loop {
            let job = if watch || (session.continuous && session.started) {
                rx.recv_timeout(Duration::from_millis(180))
            } else {
                rx.recv().map_err(|_| mpsc::RecvTimeoutError::Disconnected)
            };
            match job {
                Err(mpsc::RecvTimeoutError::Disconnected) => break,
                Err(mpsc::RecvTimeoutError::Timeout) => {
                    if session.check_clear(&ui) {
                        let _ =
                            proxy.send_event(Event::Reply(false, json!({"event":"NextMessage"})));
                    }
                    if !watch {
                        continue;
                    }
                    let fg = foreground();
                    let now = if fg == overlay || fg == prefs || fg == 0 {
                        None
                    } else {
                        editable(&ui).unwrap_or_default()
                    };
                    if now != visible {
                        visible = now;
                        let _ = proxy.send_event(Event::Focus(now));
                    }
                }
                Ok(Job::Watch(v)) => {
                    watch = v;
                    if !v {
                        visible = None;
                        let _ = proxy.send_event(Event::Focus(None));
                    }
                }
                Ok(Job::Hover) => {
                    if foreground() != overlay {
                        candidate = foreground()
                    }
                }
                Ok(Job::Copy) => {
                    if !last.is_empty() {
                        let _ = clipboard_win::set_clipboard_string(&last);
                    }
                }
                Ok(Job::Start(mode, only_text, continuous, copy)) => {
                    let mut target = foreground();
                    if target == overlay {
                        target = candidate;
                        if target != 0 {
                            unsafe {
                                let _ = SetForegroundWindow(windows::Win32::Foundation::HWND(
                                    target as _,
                                ));
                            }
                        }
                    }
                    if target != 0
                        && target == foreground()
                        && target != prefs
                        && target != overlay
                        && (!only_text || editable(&ui).unwrap_or_default().is_some())
                    {
                        let field = unsafe {
                            ui.GetFocusedElement()
                                .ok()
                                .filter(|e| e.CurrentIsPassword().is_ok_and(|b| !b.as_bool()))
                        };
                        session = Session {
                            base: field.as_ref().and_then(|f| snapshot(f).ok()),
                            field,
                            continuous,
                            copy,
                            target,
                            mode,
                            ..Default::default()
                        };
                    } else {
                        session = Session {
                            copy,
                            ..Default::default()
                        }
                    }
                }
                Ok(Job::Edit(req)) => {
                    let cmd = req["cmd"].as_str().unwrap_or_default();
                    let data = &req["data"];
                    if cmd == "nextMessage" {
                        if session.cleared {
                            session.cleared = false;
                        }
                        let _ = proxy
                            .send_event(Event::Reply(false, json!({"id":req["id"],"data":true})));
                        continue;
                    }
                    if session.check_clear(&ui) {
                        let _ =
                            proxy.send_event(Event::Reply(false, json!({"event":"NextMessage"})));
                    }
                    let text = data.as_str().unwrap_or_default();
                    let send_pending = cmd == "liveType"
                        && !session.cleared
                        && session
                            .prev_expected
                            .as_ref()
                            .is_some_and(|prev| session.matches(&ui, prev));
                    let retry = cmd == "liveType"
                        && !session.cleared
                        && session.base.is_some()
                        && (!session.same_field(&ui) || send_pending);
                    let ok = match cmd {
                        "liveType" if retry => false,
                        "liveType" => session.apply(
                            &ui,
                            data["backspaces"].as_u64().unwrap_or(0) as usize,
                            data["insert"].as_str().unwrap_or_default(),
                        ),
                        "liveCancel" => !session.started || session.apply(&ui, usize::MAX, ""),
                        _ => {
                            let ok = cmd == "liveEnd"
                                || (cmd == "pasteText" && session.apply(&ui, 0, text));
                            if !text.is_empty() && !session.cleared {
                                last = text.into();
                                if session.copy {
                                    let _ = clipboard_win::set_clipboard_string(text);
                                }
                            }
                            ok
                        }
                    };
                    if cmd != "liveType" {
                        session = Session::default()
                    }
                    let _ = proxy.send_event(Event::Reply(
                        false,
                        json!({"id":req["id"],"data":{"ok":ok,"typed":ok,"pasted":ok,"retry":retry}}),
                    ));
                }
            }
        }
    });
    tx
}

#[test]
fn newline_uses_shift_enter_instead_of_unicode() {
    let events = build_events(0, "a\nb");
    assert_eq!(events.len(), 8);
    unsafe {
        assert_eq!(events[2].Anonymous.ki.wVk, VK_SHIFT);
        assert_eq!(events[3].Anonymous.ki.wVk, VK_RETURN);
        assert_eq!(events[4].Anonymous.ki.wVk, VK_RETURN);
        assert_eq!(events[5].Anonymous.ki.wVk, VK_SHIFT);
    }
}

#[test]
fn clamps_corrections_to_the_dictation() {
    assert_eq!(edit("متن👩‍💻", 1, "!"), (1, "متن!".into()));
    assert_eq!(edit("abc", 999, ""), (3, String::new()));
}

#[test]
fn insertion_boundaries_and_cancel() {
    let field = FieldText {
        before: "سلام".into(),
        selected: "".into(),
        after: " دنیا".into(),
    };
    assert_eq!(field.region("replace").selected, " دنیا");
    assert_eq!(field.region("insert").after, " دنیا");
    assert_eq!(field.region("append").before, "سلام دنیا");
    assert_eq!(field.render("append", "من"), " من");
    let selected = FieldText {
        selected: " دوست".into(),
        ..field
    };
    assert_eq!(selected.region("replace"), selected);
    assert_eq!(selected.render("replace", "الف"), "الف");
    assert_eq!(correction("سلام 👩‍💻", "سلام دنیا"), (1, "دنیا"));
}
