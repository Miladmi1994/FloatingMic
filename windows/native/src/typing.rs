use crate::{Event, Proxy};
use serde_json::{json, Value};
use std::{sync::mpsc, thread, time::Duration};
use unicode_segmentation::UnicodeSegmentation;
use windows::Win32::{
    System::Com::*,
    UI::{Accessibility::*, Input::KeyboardAndMouse::*, WindowsAndMessaging::*},
};

pub enum Job {
    Watch(bool),
    Hover,
    Start(bool, bool, bool, bool),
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

fn selection(ui: &IUIAutomation) -> windows::core::Result<String> {
    unsafe {
        let e = ui.GetFocusedElement()?;
        let p = e.GetCurrentPatternAs::<IUIAutomationTextPattern>(UIA_TextPatternId)?;
        let range = p.GetSelection()?.GetElement(0)?;
        Ok(range.GetText(-1)?.to_string())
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

fn select_tail(target: isize) -> bool {
    let keys = [VK_CONTROL, VK_SHIFT, VK_END];
    let mut events = Vec::new();
    for k in keys {
        events.push(key(k, 0, KEYBD_EVENT_FLAGS(0)))
    }
    for k in keys.into_iter().rev() {
        events.push(key(k, 0, KEYEVENTF_KEYUP))
    }
    inject(target, &events)
}

fn send(target: isize, n: usize, text: &str) -> bool {
    let mut events = Vec::new();
    for _ in 0..n {
        events.push(key(VK_BACK, 0, KEYBD_EVENT_FLAGS(0)));
        events.push(key(VK_BACK, 0, KEYEVENTF_KEYUP));
    }
    // Unicode input avoids replacing the user's clipboard on every partial.
    for c in text
        .replace("\r\n", "\n")
        .replace('\n', "\r")
        .encode_utf16()
    {
        events.push(key(VIRTUAL_KEY(0), c, KEYEVENTF_UNICODE));
        events.push(key(VIRTUAL_KEY(0), c, KEYEVENTF_UNICODE | KEYEVENTF_KEYUP));
    }
    inject(target, &events)
}

#[derive(Default)]
struct Session {
    field: Option<IUIAutomationElement>,
    continuous: bool,
    copy: bool,
    saw_text: bool,
    cleared: bool,
    target: isize,
    replace: bool,
    original: String,
    mirror: String,
    started: bool,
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
        unsafe {
            let Ok(current) = ui.GetFocusedElement() else {
                return false;
            };
            if !ui
                .CompareElements(field, &current)
                .is_ok_and(|v| v.as_bool())
            {
                return false;
            }
            let value = field
                .GetCurrentPatternAs::<IUIAutomationValuePattern>(UIA_ValuePatternId)
                .and_then(|p| p.CurrentValue())
                .or_else(|_| {
                    field
                        .GetCurrentPatternAs::<IUIAutomationTextPattern>(UIA_TextPatternId)?
                        .DocumentRange()?
                        .GetText(128)
                });
            let Ok(value) = value else { return false };
            if !value
                .to_string()
                .trim_matches([' ', '\n', '\r', '\u{200b}'])
                .is_empty()
            {
                self.saw_text = true;
                return false;
            }
            if !self.saw_text || self.mirror.is_empty() {
                return false;
            }
        }
        self.cleared = true;
        self.mirror.clear();
        self.original.clear();
        self.started = false;
        self.saw_text = false;
        true
    }
    fn same_field(&self, ui: &IUIAutomation) -> bool {
        if self.cleared {
            return false;
        }
        if let Some(field) = &self.field {
            unsafe {
                let Ok(current) = ui.GetFocusedElement() else {
                    return false;
                };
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
    fn apply(&mut self, ui: &IUIAutomation, n: usize, text: &str) -> bool {
        if !self.same_field(ui) {
            return false;
        }
        let (back, next) = edit(&self.mirror, n, text);
        if back == 0 && text.is_empty() {
            return true;
        }
        if !self.started && self.replace {
            if !select_tail(self.target) {
                return false;
            }
            thread::sleep(Duration::from_millis(45));
            // Fail closed when the editor cannot expose the selected tail:
            // replacing it would make cancellation destructive.
            let Ok(original) = selection(ui) else {
                return false;
            };
            self.original = original;
        }
        if !send(self.target, back, text) {
            return false;
        }
        self.started = true;
        self.mirror = next;
        true
    }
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
                Ok(Job::Start(replace, only_text, continuous, copy)) => {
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
                        session = Session {
                            field: unsafe { ui.GetFocusedElement().ok() },
                            continuous,
                            copy,
                            target,
                            replace,
                            original: selection(&ui).unwrap_or_default(),
                            ..Default::default()
                        };
                    } else {
                        session = Session::default()
                    }
                }
                Ok(Job::Edit(req)) => {
                    let cmd = req["cmd"].as_str().unwrap_or_default();
                    let data = &req["data"];
                    if cmd == "nextMessage" {
                        session.cleared = false;
                        let _ = proxy
                            .send_event(Event::Reply(false, json!({"id":req["id"],"data":true})));
                        continue;
                    }
                    if session.check_clear(&ui) {
                        let _ =
                            proxy.send_event(Event::Reply(false, json!({"event":"NextMessage"})));
                    }
                    let text = data.as_str().unwrap_or_default();
                    let ok = match cmd {
                        "liveType" => session.apply(
                            &ui,
                            data["backspaces"].as_u64().unwrap_or(0) as usize,
                            data["insert"].as_str().unwrap_or_default(),
                        ),
                        "liveCancel" => {
                            let ok = !session.started
                                || session.same_field(&ui)
                                    && send(
                                        session.target,
                                        session.mirror.graphemes(true).count(),
                                        &session.original,
                                    );
                            if !ok && !session.original.is_empty() {
                                let _ = clipboard_win::set_clipboard_string(&session.original);
                            }
                            ok
                        }
                        _ => {
                            let ok = cmd == "liveEnd"
                                || (cmd == "pasteText" && session.apply(&ui, 0, text));
                            if !text.is_empty() && !session.cleared {
                                last = text.into();
                                if !ok || session.copy {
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
                        json!({"id":req["id"],"data":{"ok":ok,"typed":ok,"pasted":ok}}),
                    ));
                }
            }
        }
    });
    tx
}

#[test]
fn clamps_corrections_to_the_dictation() {
    assert_eq!(edit("متن👩‍💻", 1, "!"), (1, "متن!".into()));
    assert_eq!(edit("abc", 999, ""), (3, String::new()));
}
