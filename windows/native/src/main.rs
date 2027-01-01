#![windows_subsystem = "windows"]
mod button;
mod packs;
mod typing;
use std::time::{Duration, Instant};
use tao::event::{ElementState, MouseButton as Mouse};
mod update;
use global_hotkey::{
    hotkey::{HotKey, Modifiers},
    GlobalHotKeyEvent, GlobalHotKeyManager, HotKeyState,
};
use serde_json::{json, Value};
use std::{fs, path::PathBuf};
use tao::{
    dpi::{LogicalSize, PhysicalPosition},
    event::{Event as Tao, WindowEvent},
    event_loop::{ControlFlow, EventLoopBuilder, EventLoopProxy},
    platform::windows::{WindowBuilderExtWindows, WindowExtWindows},
    window::{Icon, Window, WindowBuilder},
};
use tray_icon::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
use typing::Job;
use webview2_com::Microsoft::Web::WebView2::Win32::{
    ICoreWebView2_3, COREWEBVIEW2_HOST_RESOURCE_ACCESS_KIND_DENY,
};
use windows::{
    core::{w, Interface, HSTRING},
    Win32::{
        Foundation::{HWND, POINT, RECT},
        Graphics::{Dwm::*, Gdi::*},
        UI::{
            Input::KeyboardAndMouse::{GetCapture, ReleaseCapture, SetCapture},
            WindowsAndMessaging::*,
        },
    },
};
use wry::{
    PermissionKind, PermissionResponse, WebView, WebViewBuilder, WebViewBuilderExtWindows,
    WebViewExtWindows,
};

type Proxy = EventLoopProxy<Event>;
#[derive(Debug)]
enum Event {
    Request(bool, Value),
    Reply(bool, Value),
    Focus(Option<RECT>),
    Action(String),
    Menu(String),
    Exit,
}
const ICON: &[u8] = include_bytes!("../app.rgba");
fn home() -> PathBuf {
    PathBuf::from(std::env::var_os("APPDATA").unwrap()).join("FloatingMic")
}
fn defaults() -> Value {
    json!({"uiLang":"fa","modelLang":"fa","theme":"edge","edge":"right","enabled":true,"micSize":34,"opacity":95,"onlyInTextField":true,"englishTerms":true,"englishTermsCustom":"","insertMode":"replace","appVersion":env!("CARGO_PKG_VERSION"),
        "shortcuts":["F9","Ctrl+Shift+Space"],"continuous":true,"autoStop":true,"stopCommand":"تمام","elongated":true,"copyClipboard":true,"vertical":50,"spokenNumbers":true,"voiceEdits":"","wifiOnly":false})
}
fn shortcut(text: &str) -> Option<HotKey> {
    let k = text.parse::<HotKey>().ok()?;
    let function = k
        .key
        .to_string()
        .strip_prefix('F')
        .and_then(|v| v.parse::<u8>().ok())
        .is_some_and(|v| (1..=24).contains(&v));
    (function || k.mods.intersects(Modifiers::CONTROL | Modifiers::ALT)).then_some(k)
}
fn shortcuts(v: &Value) -> Option<Vec<HotKey>> {
    let list = v.as_array()?;
    if list.len() != 2 {
        return None;
    }
    let mut result = Vec::new();
    for item in list {
        let text = item.as_str()?;
        if text.is_empty() {
            continue;
        }
        let key = shortcut(text)?;
        if result.contains(&key) {
            return None;
        }
        result.push(key);
    }
    Some(result)
}
fn conflicts(s: &Value, registered: &[HotKey]) -> Value {
    json!(s["shortcuts"]
        .as_array()
        .unwrap()
        .iter()
        .filter(|name| shortcut(name.as_str().unwrap()).is_some_and(|k| !registered.contains(&k)))
        .collect::<Vec<_>>())
}
fn rebind(
    keys: &GlobalHotKeyManager,
    current: &mut Vec<HotKey>,
    next: Vec<HotKey>,
    old: &Value,
    requested: &Value,
) -> bool {
    let mut added = Vec::new();
    for &key in next.iter().filter(|k| !current.contains(k)) {
        if keys.register(key).is_err() {
            if requested
                .as_array()
                .unwrap()
                .iter()
                .enumerate()
                .any(|(i, name)| old[i] == *name && shortcut(name.as_str().unwrap()) == Some(key))
            {
                continue;
            }
            for k in added {
                let _ = keys.unregister(k);
            }
            return false;
        }
        added.push(key);
    }
    for &k in current.iter().filter(|k| !next.contains(k)) {
        let _ = keys.unregister(k);
    }
    current.retain(|k| next.contains(k));
    current.extend(added);
    true
}
fn patch(s: &mut Value, d: &Value) {
    for key in ["fieldOffset", "fallbackPosition"] {
        if let Some(v) = d.get(key) {
            if v.is_null() || pinned(v).is_some() {
                s[key] = v.clone();
            }
        }
    }
    for (k, a, b) in [
        ("uiLang", "fa", "en"),
        ("theme", "edge", "island"),
        ("edge", "right", "left"),
        ("insertMode", "replace", "insert"),
    ] {
        if d[k] == a || d[k] == b {
            s[k] = d[k].clone()
        }
    }
    if let Some(lang) = d["modelLang"]
        .as_str()
        .filter(|lang| packs::available(lang))
    {
        s["modelLang"] = json!(lang);
    }
    if d["insertMode"] == "append" {
        s["insertMode"] = json!("append");
    }
    for k in [
        "onlyInTextField",
        "englishTerms",
        "enabled",
        "continuous",
        "autoStop",
        "elongated",
        "copyClipboard",
        "spokenNumbers",
        "wifiOnly",
    ] {
        if d[k].is_boolean() {
            s[k] = d[k].clone()
        }
    }
    if d["englishTermsCustom"].as_str().is_some_and(|v| v.len() <= 32768) {
        s["englishTermsCustom"] = d["englishTermsCustom"].clone()
    }
    if d["voiceEdits"].as_str().is_some_and(|v| v.len() <= 8192) {
        s["voiceEdits"] = d["voiceEdits"].clone();
    }
    if shortcuts(&d["shortcuts"]).is_some() {
        s["shortcuts"] = d["shortcuts"].clone();
    }
    if let Some(command) = d["stopCommand"].as_str() {
        let cmd = command.trim();
        if cmd.chars().count() <= 40 && cmd.chars().any(char::is_alphanumeric) {
            s["stopCommand"] = json!(cmd);
        }
    }
    for (key, min, max) in [
        ("micSize", 28, 48),
        ("opacity", 20, 100),
        ("vertical", 0, 100),
    ] {
        if let Some(v) = d[key].as_u64() {
            s[key] = json!(v.clamp(min, max));
        }
    }
}
fn view(window: &Window, settings: bool, proxy: Proxy) -> wry::Result<WebView> {
    let page = if settings {
        "settings.html"
    } else {
        "renderer.html"
    };
    let url = format!("https://floatingmic.local/{page}");
    let allowed = url.clone();
    let view = WebViewBuilder::new()
        .with_https_scheme(true)
        .with_asynchronous_custom_protocol("fmpack".into(), move |_, req, reply| {
            std::thread::spawn(move || {
                let bytes = packs::load(req.uri().path().trim_start_matches('/'));
                reply.respond(
                    wry::http::Response::builder()
                        .status(if bytes.is_some() { 200 } else { 404 })
                        .header("Access-Control-Allow-Origin", "https://floatingmic.local")
                        .header("Content-Type", "application/octet-stream")
                        .header("Cache-Control", "no-store")
                        .body(bytes.unwrap_or_default())
                        .unwrap(),
                );
            });
        })
        .with_transparent(!settings)
        .with_focused(false)
        .with_browser_accelerator_keys(false)
        .with_navigation_handler(move |u| u == allowed)
        .with_permission_handler(move |kind| {
            if !settings && matches!(kind, PermissionKind::Microphone) {
                PermissionResponse::Allow
            } else {
                PermissionResponse::Deny
            }
        })
        .with_initialization_script(include_str!("../bridge.js"))
        .with_ipc_handler(move |req| {
            if let Ok(msg) = serde_json::from_str(req.body()) {
                let _ = proxy.send_event(Event::Request(settings, msg));
            }
        })
        .build(window)?;
    let folder = std::env::current_exe()
        .unwrap()
        .parent()
        .unwrap()
        .join("web");
    let base = view.webview();
    let core: ICoreWebView2_3 = base.cast().unwrap();
    unsafe {
        core.SetVirtualHostNameToFolderMapping(
            w!("floatingmic.local"),
            &HSTRING::from(folder.as_os_str()),
            COREWEBVIEW2_HOST_RESOURCE_ACCESS_KIND_DENY,
        )
        .unwrap();
        // An updated portable ZIP replaces web/ in place. Bypass WebView2's
        // persistent cache so the upgraded engine/dictation JS is loaded.
        let _ = base.CallDevToolsProtocolMethod(
            w!("Network.setCacheDisabled"),
            w!(r#"{"cacheDisabled":true}"#),
            None,
        );
    }
    view.load_url(&url)?;
    Ok(view)
}
fn emit(view: &WebView, msg: Value) {
    let _ = view.evaluate_script(&format!("window.fmReceive?.({msg})"));
}
fn actions(fa: bool, enabled: bool, active: bool) -> Value {
    let items: Vec<_> = [
        ("toggle", "Start / stop", "شروع / توقف"),
        ("cancel", "Cancel recording", "لغو ضبط"),
        ("settings", "Settings", "تنظیمات"),
        ("copy", "Copy last transcript", "کپی آخرین متن"),
        ("show", "Show microphone", "نمایش میکروفون"),
        ("hide", "Hide microphone", "مخفی کردن میکروفون"),
        ("quit", "Quit", "خروج"),
    ]
    .into_iter()
    .map(|(id, en, ir)| {
        json!({"id":id,"label":if fa{ir}else{en},
        "disabled":match id {"cancel"=>!active,"show"=>enabled,"hide"=>!enabled,_=>false}})
    })
    .collect();
    json!({"fa":fa,"items":items})
}
fn menu_position(r: RECT, pt: POINT, width: i32, height: i32) -> PhysicalPosition<i32> {
    let x = if pt.x + width > r.right {
        pt.x - width
    } else {
        pt.x
    };
    let y = if pt.y + height > r.bottom {
        pt.y - height
    } else {
        pt.y
    };
    PhysicalPosition::new(
        x.clamp(r.left, (r.right - width).max(r.left)),
        y.clamp(r.top, (r.bottom - height).max(r.top)),
    )
}
fn show_actions(window: &Window, web: &WebView, items: Value) {
    let mut pt = POINT::default();
    let mut info = MONITORINFO {
        cbSize: std::mem::size_of::<MONITORINFO>() as u32,
        ..Default::default()
    };
    let area = unsafe {
        let _ = GetCursorPos(&mut pt);
        if GetMonitorInfoW(MonitorFromPoint(pt, MONITOR_DEFAULTTONEAREST), &mut info).as_bool() {
            info.rcWork
        } else {
            work()
        }
    };
    let size = window.outer_size();
    window.set_outer_position(menu_position(
        area,
        pt,
        size.width as i32,
        size.height as i32,
    ));
    window.set_visible(true);
    window.set_focus();
    let _ = web.focus();
    let _ = web.evaluate_script(&format!("showActions({items})"));
}
fn work() -> RECT {
    let mut rect = RECT::default();
    unsafe {
        let _ = SystemParametersInfoW(
            SPI_GETWORKAREA,
            0,
            Some((&mut rect as *mut RECT).cast()),
            SYSTEM_PARAMETERS_INFO_UPDATE_FLAGS(0),
        );
    }
    rect
}
// Default anchor: the upper-left corner of the focused field, matching the
// mobile overlay. A pinned drag position takes precedence.
fn corner_center(f: RECT, size: i32) -> POINT {
    POINT {
        x: f.left + size * 3 / 34,
        y: f.top,
    }
}
// A layered popup uses per-pixel alpha for rendering and hit testing.
fn configure_popup(win: &Window) -> windows::core::Result<()> {
    unsafe {
        let hwnd = HWND(win.hwnd() as _);
        let disabled = 1i32;
        let _ = DwmSetWindowAttribute(
            hwnd,
            DWMWA_TRANSITIONS_FORCEDISABLED,
            (&disabled as *const i32).cast(),
            4,
        );
        let style = GetWindowLongW(hwnd, GWL_STYLE) as u32;
        let ex = GetWindowLongW(hwnd, GWL_EXSTYLE) as u32;
        SetWindowLongW(
            hwnd,
            GWL_STYLE,
            ((style & !WS_OVERLAPPEDWINDOW.0) | WS_POPUP.0) as i32,
        );
        SetWindowLongW(
            hwnd,
            GWL_EXSTYLE,
            ((ex & !(WS_EX_WINDOWEDGE | WS_EX_CLIENTEDGE | WS_EX_DLGMODALFRAME).0)
                | WS_EX_LAYERED.0
                | WS_EX_TOOLWINDOW.0
                | WS_EX_NOACTIVATE.0) as i32,
        );
        SetWindowPos(
            hwnd,
            None,
            0,
            0,
            0,
            0,
            SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED,
        )
    }
}

// Tao's set_visible rewrites WS_CAPTION and WS_SYSMENU on this popup.
fn show_mic(win: &Window, visible: bool) {
    unsafe {
        let _ = ShowWindow(
            HWND(win.hwnd() as _),
            if visible { SW_SHOWNOACTIVATE } else { SW_HIDE },
        );
    }
}
fn pinned(v: &Value) -> Option<POINT> {
    let [x, y] = serde_json::from_value::<[i32; 2]>(v.clone()).ok()?;
    Some(POINT { x, y })
}
// Frameless Windows 10/11 windows keep invisible resize borders outside the
// client area. Convert desired visible-circle coordinates to outer-window
// coordinates so the drawn microphone lands where the field/drag expects.
fn client_inset(win: &Window) -> (i32, i32) {
    unsafe {
        let hwnd = HWND(win.hwnd() as _);
        let mut outer = RECT::default();
        let mut origin = POINT::default();
        if GetWindowRect(hwnd, &mut outer).is_ok() && ClientToScreen(hwnd, &mut origin).as_bool() {
            (origin.x - outer.left, origin.y - outer.top)
        } else {
            (0, 0)
        }
    }
}
fn place_at(win: &Window, center: POINT, size: i32) {
    let mut info = MONITORINFO {
        cbSize: std::mem::size_of::<MONITORINFO>() as u32,
        ..Default::default()
    };
    let r = unsafe {
        if GetMonitorInfoW(
            MonitorFromPoint(center, MONITOR_DEFAULTTONEAREST),
            &mut info,
        )
        .as_bool()
        {
            info.rcWork
        } else {
            work()
        }
    };
    let x = center
        .x
        .saturating_sub(size / 2)
        .clamp(r.left, (r.right - size).max(r.left));
    let y = center
        .y
        .saturating_sub(size / 2)
        .clamp(r.top, (r.bottom - size).max(r.top));
    let (dx, dy) = client_inset(win);
    win.set_outer_position(PhysicalPosition::new(x - dx, y - dy));
}
fn field_center(s: &Value, f: RECT, size: i32) -> POINT {
    let mut center = corner_center(f, size);
    if let Some(delta) = pinned(&s["fieldOffset"]) {
        center.x = center.x.saturating_add(delta.x);
        center.y = center.y.saturating_add(delta.y);
    }
    center
}
fn save_position(s: &mut Value, field: Option<RECT>, size: i32, point: POINT) {
    if let Some(f) = field {
        let origin = corner_center(f, size);
        s["fieldOffset"] = json!([point.x - origin.x, point.y - origin.y]);
    } else {
        s["fallbackPosition"] = json!([point.x, point.y]);
    }
}
fn layout(win: &Window, s: &Value, field: Option<RECT>) {
    let n = s["micSize"].as_u64().unwrap_or(34) as i32;
    let size = LogicalSize::new(n, n).to_physical::<i32>(win.scale_factor());
    if win.inner_size().width != size.width as u32 {
        win.set_inner_size(size);
    }
    let center = if let Some(f) = field {
        field_center(s, f, size.width)
    } else if let Some(point) = pinned(&s["fallbackPosition"]) {
        point
    } else {
        let r = work();
        POINT {
            x: r.left + (r.right - r.left) * 3 / 4,
            y: r.top + (r.bottom - r.top) * 3 / 4,
        }
    };
    place_at(win, center, size.width);
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    fs::create_dir_all(home())?;
    let file = home().join("settings.json");
    let mut s = defaults();
    if let Ok(data) = fs::read(&file) {
        if let Ok(v) = serde_json::from_slice::<Value>(&data) {
            packs::check_selected(v["modelLang"].as_str().unwrap_or("fa"));
            patch(&mut s, &v)
        }
    }
    std::env::set_var("WEBVIEW2_USER_DATA_FOLDER", home().join("WebView2"));
    let events = EventLoopBuilder::<Event>::with_user_event().build();
    let proxy = events.create_proxy();
    let icon = Icon::from_rgba(ICON.to_vec(), 48, 48)?;
    let bar = WindowBuilder::new()
        .with_title("FloatingMic")
        .with_window_icon(Some(icon.clone()))
        .with_visible(false)
        .with_focusable(false)
        .with_focused(false)
        .with_inner_size(LogicalSize::new(34, 34))
        .with_decorations(false)
        .with_undecorated_shadow(false)
        .with_minimizable(false)
        .with_maximizable(false)
        .with_closable(false)
        .with_always_on_top(true)
        .with_skip_taskbar(true)
        .with_resizable(false)
        .build(&events)?;
    configure_popup(&bar)?;
    let prefs = WindowBuilder::new()
        .with_title("FloatingMic")
        .with_window_icon(Some(icon))
        .with_inner_size(LogicalSize::new(420, 760))
        .with_visible(false)
        .build(&events)?;
    let mut field = None;
    layout(&bar, &s, field);
    // Keep the speech engine alive independently of the visible button.
    let engine = WindowBuilder::new()
        .with_visible(false)
        .with_skip_taskbar(true)
        .with_inner_size(LogicalSize::new(34, 34))
        .build(&events)?;
    let overlay = view(&engine, false, proxy.clone())?;
    let mut settings = None;
    let popup = WindowBuilder::new()
        .with_title("FloatingMic · Menu")
        .with_inner_size(LogicalSize::new(278, 332))
        .with_visible(false)
        .with_focused(false)
        .with_transparent(true)
        .with_decorations(false)
        .with_undecorated_shadow(false)
        .with_always_on_top(true)
        .with_skip_taskbar(true)
        .with_resizable(false)
        .build(&events)?;
    let mut menu_view: Option<WebView> = None;
    let mut ready = false;
    let mut previous = HWND::default();
    let tray = TrayIconBuilder::new()
        .with_tooltip("FloatingMic")
        .with_icon(tray_icon::Icon::from_rgba(ICON.to_vec(), 48, 48)?)
        .build()?;
    let p = proxy.clone();
    TrayIconEvent::set_event_handler(Some(move |e| {
        if let TrayIconEvent::Click {
            button,
            button_state: MouseButtonState::Up,
            ..
        } = e
        {
            match button {
                MouseButton::Left => {
                    let _ = p.send_event(Event::Action("settings".into()));
                }
                MouseButton::Right => {
                    let _ = p.send_event(Event::Menu("open".into()));
                }
                _ => {}
            }
        }
    }));
    let keys = GlobalHotKeyManager::new()?;
    let mut registered: Vec<_> = shortcuts(&s["shortcuts"])
        .unwrap()
        .into_iter()
        .filter(|k| keys.register(*k).is_ok())
        .collect();
    s["shortcutConflict"] = conflicts(&s, &registered);
    let mut listening = false;
    let p = proxy.clone();
    GlobalHotKeyEvent::set_event_handler(Some(move |e: GlobalHotKeyEvent| {
        if e.state() == HotKeyState::Pressed {
            let _ = p.send_event(Event::Action("toggle".into()));
        }
    }));
    let jobs = typing::spawn(proxy.clone(), bar.hwnd(), prefs.hwnd());
    jobs.send(Job::Watch(s["enabled"] == true)).unwrap();
    let mut updater = update::Updater::default();
    if std::env::args().any(|a| a == "--settings") {
        let _ = proxy.send_event(Event::Action("settings".into()));
    }
    let mut active = false;
    let mut dragging = false;
    let mut drag_field = None;
    let mut shown = s["enabled"] == true && s["onlyInTextField"] != true;
    let mut press: Option<(POINT, POINT)> = None;
    let mut state = String::from("idle");
    let mut fade = if shown { 1.0f32 } else { 0.0 };
    let mut last = Instant::now();
    button::draw(&bar, &s, &state, fade)?;
    show_mic(&bar, shown);
    events.run(move |event, _, flow| {
        let _keep_alive = (&engine, &tray);
        let goal = if shown { 1.0 } else { 0.0 };
        let now = Instant::now();
        *flow = ControlFlow::Wait;
        if fade != goal {
            let elapsed = now.duration_since(last);
            if elapsed >= Duration::from_millis(12) {
                let step = elapsed.as_secs_f32() / 0.15;
                fade = if shown {
                    (fade + step).min(1.)
                } else {
                    (fade - step).max(0.)
                };
                last = now;
                let _ = button::draw(&bar, &s, &state, fade);
                if fade == 0. {
                    show_mic(&bar, false);
                }
            }
            if fade != goal {
                *flow = ControlFlow::WaitUntil(last + Duration::from_millis(15));
            }
        }
        let mut changed = false;
        match event {
            Tao::WindowEvent {
                window_id,
                event: WindowEvent::Focused(false),
                ..
            } if window_id == popup.id() => {
                // WebView2 transfers keyboard focus from the parent HWND to
                // its child during activation. Only dismiss on a real switch.
                if unsafe { GetForegroundWindow() } != HWND(popup.hwnd() as _) {
                    popup.set_visible(false);
                }
                return;
            }
            Tao::WindowEvent {
                window_id,
                event: WindowEvent::CloseRequested,
                ..
            } if window_id == popup.id() => {
                popup.set_visible(false);
                return;
            }
            Tao::UserEvent(Event::Menu(command)) => {
                let options = actions(s["uiLang"] == "fa", s["enabled"] == true, active);
                if command == "open" {
                    let foreground = unsafe { GetForegroundWindow() };
                    if foreground != HWND(popup.hwnd() as _) {
                        previous = foreground;
                    }
                    if menu_view.is_none() {
                        let p = proxy.clone();
                        let page = include_str!("../tray.html")
                            .replace("/* MENU_CSS */", include_str!("../../menu.css"))
                            .replace("/* MENU_JS */", include_str!("../../menu.js"));
                        menu_view = WebViewBuilder::new()
                            .with_transparent(true)
                            .with_focused(false)
                            .with_browser_accelerator_keys(false)
                            .with_navigation_handler(|u| u == "about:blank" || u.starts_with("data:"))
                            .with_html(page)
                            .with_ipc_handler(move |r| {
                                let _ = p.send_event(Event::Menu(r.body().clone()));
                            })
                            .build(&popup)
                            .ok();
                    }
                } else if command == "ready" {
                    ready = true;
                } else {
                    let focused = unsafe { GetForegroundWindow() } == HWND(popup.hwnd() as _);
                    popup.set_visible(false);
                    if focused && !previous.0.is_null() {
                        unsafe {
                            let _ = SetForegroundWindow(previous);
                        }
                    }
                    if options["items"]
                        .as_array()
                        .unwrap()
                        .iter()
                        .any(|item| item["id"] == command && item["disabled"] == false)
                    {
                        let _ = proxy.send_event(Event::Action(command));
                    }
                    return;
                }
                if ready {
                    if let Some(web) = &menu_view {
                        show_actions(&popup, web, options);
                    }
                }
                return;
            }
            Tao::WindowEvent {
                event: WindowEvent::CloseRequested,
                window_id,
                ..
            } => {
                if window_id == prefs.id() {
                    listening = false;
                    prefs.set_visible(false)
                } else {
                    s["enabled"] = json!(false);
                    changed = true;
                }
            }
            Tao::UserEvent(Event::Exit) => {
                *flow = ControlFlow::Exit;
                return;
            }
            Tao::WindowEvent {
                window_id,
                event: WindowEvent::CursorEntered { .. },
                ..
            } if window_id == bar.id() => {
                let _ = jobs.send(Job::Hover);
                return;
            }
            Tao::WindowEvent {
                window_id,
                event:
                    WindowEvent::MouseInput {
                        button: Mouse::Right,
                        state: ElementState::Released,
                        ..
                    },
                ..
            } if window_id == bar.id() => {
                let _ = proxy.send_event(Event::Menu("open".into()));
                return;
            }
            Tao::WindowEvent {
                window_id,
                event:
                    WindowEvent::MouseInput {
                        button: Mouse::Left,
                        state: ElementState::Pressed,
                        ..
                    },
                ..
            } if window_id == bar.id() && shown => {
                let mut pt = POINT::default();
                let mut center = POINT::default();
                if unsafe {
                    GetCursorPos(&mut pt).is_ok()
                        && ClientToScreen(HWND(bar.hwnd() as _), &mut center).as_bool()
                } {
                    let r = bar.inner_size().width as i32 / 2;
                    center.x += r;
                    center.y += r;
                    press = Some((pt, center));
                    drag_field = field;
                    unsafe {
                        SetCapture(HWND(bar.hwnd() as _));
                    }
                }
                return;
            }
            Tao::WindowEvent {
                window_id,
                event:
                    ev @ (WindowEvent::CursorMoved { .. }
                    | WindowEvent::MouseInput {
                        button: Mouse::Left,
                        state: ElementState::Released,
                        ..
                    }),
                ..
            } if window_id == bar.id() && press.is_some() => {
                let release = matches!(ev, WindowEvent::MouseInput { .. });
                let hwnd = HWND(bar.hwnd() as _);
                if !release && unsafe { GetCapture() } != hwnd {
                    press = None;
                    dragging = false;
                    return;
                }
                let (start, mut center) = press.unwrap();
                let mut pt = POINT::default();
                if unsafe { GetCursorPos(&mut pt) }.is_ok() {
                    let (dx, dy) = (pt.x - start.x, pt.y - start.y);
                    dragging |= (dx as f64).hypot(dy as f64) >= 5. * bar.scale_factor();
                    if dragging {
                        center.x += dx;
                        center.y += dy;
                        let size = bar.inner_size().width as i32;
                        place_at(&bar, center, size);
                        if release {
                            save_position(&mut s, drag_field, size, center);
                            changed = true;
                        }
                    } else if release && shown && !listening {
                        emit(&overlay, json!({"event":"Toggle"}));
                    }
                }
                if release {
                    press = None;
                    dragging = false;
                    if unsafe { GetCapture() } == hwnd {
                        unsafe {
                            let _ = ReleaseCapture();
                        }
                    }
                }
            }
            Tao::UserEvent(Event::Action(a)) => match a.as_str() {
                "toggle" if !listening => emit(&overlay, json!({"event":"Toggle"})),
                "cancel" => emit(&overlay, json!({"event":"Cancel"})),
                "settings" => {
                    if settings.is_none() {
                        settings = view(&prefs, true, proxy.clone()).ok();
                    }
                    prefs.set_visible(true);
                    prefs.set_minimized(false);
                    prefs.set_focus();
                }
                "copy" => {
                    let _ = jobs.send(Job::Copy);
                }
                "show" | "hide" => {
                    s["enabled"] = json!(a == "show");
                    changed = true;
                }
                "quit" => {
                    *flow = ControlFlow::Exit;
                    return;
                }
                _ => {}
            },
            Tao::UserEvent(Event::Focus(v)) => {
                field = v;
                if !active
                    && press.is_none()
                    && s["enabled"] == true
                    && (field.is_some() || s["onlyInTextField"] != true)
                {
                    layout(&bar, &s, field)
                }
            }
            Tao::WindowEvent {
                window_id,
                event: WindowEvent::Resized(_),
                ..
            } if window_id == bar.id() => {
                let _ = button::draw(&bar, &s, &state, fade);
                return;
            }
            Tao::WindowEvent {
                window_id,
                event: WindowEvent::Focused(false),
                ..
            } if window_id == prefs.id() => {
                listening = false;
                return;
            }
            Tao::WindowEvent {
                window_id,
                event: WindowEvent::ScaleFactorChanged { .. },
                ..
            } if window_id == bar.id() => layout(&bar, &s, field),
            Tao::UserEvent(Event::Reply(is_settings, msg)) => {
                if let Some(v) = if is_settings {
                    settings.as_ref()
                } else {
                    Some(&overlay)
                } {
                    emit(v, msg)
                }
                return;
            }
            Tao::UserEvent(Event::Request(is_settings, req)) => {
                let cmd = req["cmd"].as_str().unwrap_or_default();
                let d = &req["data"];
                let mut result = Value::Null;
                match cmd {
                    "getSettings" => result = s.clone(),
                    "listPacks" => {
                        let p = proxy.clone();
                        std::thread::spawn(move || {
                            let _ = p.send_event(Event::Reply(
                                is_settings,
                                json!({"id":req["id"],"data":packs::list()}),
                            ));
                        });
                        return;
                    }
                    "modelId" if !is_settings => {
                        result = json!(packs::id_for(d.as_str().unwrap_or_default()))
                    }
                    "importPack" | "downloadPack" | "removePack" | "pausePack" | "cancelPack"
                        if is_settings =>
                    {
                        if cmd == "removePack"
                            && packs::id_for(s["modelLang"].as_str().unwrap_or("fa"))
                                .is_some_and(|id| d == id)
                            && s["modelLang"] != "fa"
                        {
                            if let Some(v) = &settings {
                                emit(v, json!({"id":req["id"],"error":"Active model"}));
                            }
                            return;
                        }
                        packs::handle(
                            cmd,
                            d,
                            req["id"].clone(),
                            proxy.clone(),
                            s["wifiOnly"] == true,
                            prefs.hwnd(),
                        );
                        return;
                    }
                    "captureShortcut" if is_settings => listening = d == true,
                    "updateSettings" if is_settings => {
                        if !d["shortcuts"].is_null() {
                            listening = false;
                            if !shortcuts(&d["shortcuts"]).is_some_and(|v| {
                                rebind(&keys, &mut registered, v, &s["shortcuts"], &d["shortcuts"])
                            }) {
                                if let Some(v) = &settings {
                                    emit(v, json!({"id":req["id"],"error":"shortcutConflict"}));
                                }
                                return;
                            }
                            s["shortcutConflict"] = conflicts(d, &registered);
                        }
                        patch(&mut s, d);
                        changed = true;
                        result = s.clone()
                    }
                    "downloadUpdate" | "checkUpdate" | "installUpdate" | "cancelUpdate"
                        if is_settings =>
                    {
                        updater.handle(cmd, req["id"].clone(), proxy.clone());
                        return;
                    }
                    _ if is_settings => return,
                    "setState" => {
                        state = d.as_str().unwrap_or("idle").to_owned();
                        let _ = button::draw(&bar, &s, &state, fade);
                        active = d == "recording" || d == "transcribing";
                        if d == "recording" {
                            let _ = jobs.send(Job::Start(
                                s["insertMode"].as_str().unwrap_or("replace").to_owned(),
                                s["onlyInTextField"] == true,
                                s["continuous"] == true,
                                s["copyClipboard"] == true,
                            ));
                        } else if !active
                            && s["enabled"] == true
                            && (field.is_some() || s["onlyInTextField"] != true)
                        {
                            layout(&bar, &s, field)
                        }
                    }
                    "setHovered" => {
                        if d == true {
                            let _ = jobs.send(Job::Hover);
                        }
                    }
                    "nextMessage" | "liveType" | "liveCancel" | "liveEnd" | "liveAbandon"
                    | "pasteText" => {
                        let _ = jobs.send(Job::Edit(req));
                        return;
                    }
                    "toggleLanguage" => {
                        let l = if s["modelLang"] == "fa" && packs::available("en") {
                            "en"
                        } else {
                            "fa"
                        };
                        s["modelLang"] = json!(l);
                        changed = true
                    }
                    "toggleTheme" => {
                        s["theme"] = json!(if s["theme"] == "edge" {
                            "island"
                        } else {
                            "edge"
                        });
                        changed = true
                    }
                    "toggleInsertMode" => {
                        s["insertMode"] = json!(match s["insertMode"].as_str() {
                            Some("replace") => "insert",
                            Some("insert") => "append",
                            _ => "replace",
                        });
                        changed = true
                    }
                    "showMenu" => {
                        let _ = proxy.send_event(Event::Menu("open".into()));
                    }
                    _ => {}
                }
                if let Some(v) = if is_settings {
                    settings.as_ref()
                } else {
                    Some(&overlay)
                } {
                    emit(v, json!({"id":req["id"],"data":result}))
                }
            }
            _ => return,
        }
        let want = dragging
            || active
            || (s["enabled"] == true && (field.is_some() || s["onlyInTextField"] != true));
        if changed {
            let tmp = file.with_extension("json.tmp");
            let content = s.to_string();
            if fs::write(&tmp, &content).is_ok() {
                if fs::rename(&tmp, &file).is_err() {
                    let _ = fs::remove_file(&tmp);
                    let _ = fs::write(&file, &content);
                }
            }
            let _ = jobs.send(Job::Watch(s["enabled"] == true));
            if want && !dragging {
                layout(&bar, &s, field);
            }
            let _ = button::draw(&bar, &s, &state, fade);
            for (event, data) in [
                ("Language", &s),
                ("SettingsUpdated", &s),
                ("Theme", &s["theme"]),
                ("Edge", &s["edge"]),
                ("InsertMode", &s["insertMode"]),
            ] {
                emit(&overlay, json!({"event":event,"data":data}))
            }
            if let Some(v) = &settings {
                emit(v, json!({"event":"SettingsUpdated","data":s}))
            }
        }
        if want != shown {
            shown = want;
            last = Instant::now();
            if shown {
                show_mic(&bar, true);
            } else {
                press = None;
                dragging = false;
                let hwnd = HWND(bar.hwnd() as _);
                if unsafe { GetCapture() } == hwnd {
                    unsafe {
                        let _ = ReleaseCapture();
                    }
                }
                if fade == 0. {
                    show_mic(&bar, false);
                }
            }
            *flow = ControlFlow::WaitUntil(last + Duration::from_millis(15));
        }
    })
}

#[test]
fn menu_actions_and_monitor_edges() {
    let fa = actions(true, true, false);
    let en = actions(false, false, true);
    for (i, id) in [
        "toggle", "cancel", "settings", "copy", "show", "hide", "quit",
    ]
    .iter()
    .enumerate()
    {
        assert_eq!(fa["items"][i]["id"], *id);
        assert_eq!(en["items"][i]["id"], *id);
        assert_ne!(fa["items"][i]["label"], en["items"][i]["label"]);
    }
    assert_eq!(fa["items"][1]["disabled"], true);
    assert_eq!(en["items"][1]["disabled"], false);
    let area = RECT {
        left: -1024,
        top: 0,
        right: 0,
        bottom: 768,
    };
    assert_eq!(
        menu_position(area, POINT { x: -10, y: 750 }, 278, 332),
        PhysicalPosition::new(-288, 418)
    );
    assert_eq!(
        menu_position(area, POINT { x: -1000, y: 10 }, 278, 332),
        PhysicalPosition::new(-1000, 10)
    );
}
#[test]
fn manual_position_roundtrip() {
    let mut s = defaults();
    patch(&mut s, &json!({"micPosition":[306,596]}));
    let chat = RECT {
        left: 314,
        top: 611,
        right: 989,
        bottom: 632,
    };
    let telegram = RECT {
        left: 754,
        top: 641,
        right: 1001,
        bottom: 669,
    };
    assert_eq!(field_center(&s, telegram, 28), POINT { x: 756, y: 641 });
    save_position(&mut s, Some(chat), 28, POINT { x: 306, y: 596 });
    save_position(&mut s, None, 28, POINT { x: 100, y: 100 });
    let mut loaded = defaults();
    patch(&mut loaded, &s);
    assert_eq!(
        field_center(&loaded, telegram, 28),
        POINT { x: 746, y: 626 }
    );
    patch(&mut loaded, &json!({"fieldOffset":null}));
    assert_eq!(field_center(&loaded, chat, 28), POINT { x: 316, y: 611 });
}
#[test]
fn shortcut_validation() {
    assert!(shortcuts(&defaults()["shortcuts"]).is_some());
    assert!(shortcuts(&json!(["Ctrl+Alt+KeyM", ""])).is_some());
    assert!(shortcuts(&json!(["KeyM", ""])).is_none());
    assert!(shortcuts(&json!(["F9", "F9"])).is_none());
}
#[test]
fn default_position_is_the_upper_left_corner_of_the_field() {
    let f = RECT {
        left: 100,
        top: 100,
        right: 300,
        bottom: 240,
    };
    assert_eq!(corner_center(f, 34), POINT { x: 103, y: 100 });
    assert_eq!(corner_center(f, 28), POINT { x: 102, y: 100 });
}
#[test]
fn settings_are_whitelisted() {
    let mut s = defaults();
    patch(
        &mut s,
        &json!({"theme":"unknown","uiLang":"en","appVersion":"0","englishTermsCustom":"الف=A"}),
    );
    assert_eq!(s["theme"], "edge");
    assert_eq!(s["uiLang"], "en");
    assert_eq!(s["appVersion"], env!("CARGO_PKG_VERSION"));
    assert_eq!(s["englishTermsCustom"], "الف=A");
}
