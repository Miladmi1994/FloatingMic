use crate::{Event, Proxy};
use serde_json::{json, Value};
use std::{
    fs,
    io::{BufRead, BufReader, Read},
    os::windows::process::CommandExt,
    process::{Child, Command, Stdio},
    sync::{Arc, Mutex},
    thread,
};

fn cleanup_staging() {
    let Some(root) = std::env::current_exe()
        .ok()
        .and_then(|p| p.parent().map(|d| d.to_path_buf()))
    else {
        return;
    };
    if let Ok(entries) = fs::read_dir(root) {
        for entry in entries.flatten() {
            if entry
                .file_name()
                .to_str()
                .is_some_and(|n| n.starts_with(".update-"))
            {
                let _ = fs::remove_dir_all(entry.path());
            }
        }
    }
}

fn version(tag: &str) -> Option<[u32; 3]> {
    let mut parts = [0; 3];
    for (i, v) in tag.trim_start_matches('v').split('.').enumerate() {
        *parts.get_mut(i)? = v.parse().ok()?;
    }
    Some(parts)
}
fn newer(tag: &str) -> bool {
    version(tag) > version(env!("CARGO_PKG_VERSION"))
}
fn shell() -> Command {
    let mut c = Command::new("powershell.exe");
    c.creation_flags(0x08000000).args([
        "-NoProfile",
        "-NonInteractive",
        "-Command",
        include_str!("../update.ps1"),
    ]);
    c
}
#[derive(Default)]
struct State {
    child: Option<Child>,
    asset: Value,
    ready: bool,
    canceled: bool,
}
#[derive(Default)]
pub struct Updater(Arc<Mutex<State>>);
impl Updater {
    pub fn handle(&mut self, cmd: &str, id: Value, p: Proxy) {
        let st = self.0.clone();
        let proxy = p.clone();
        let reply = move |msg: Value| {
            let _ = proxy.send_event(Event::Reply(true, msg));
        };
        let mut state = st.lock().unwrap();
        if cmd == "cancelUpdate" {
            state.canceled = true;
            if let Some(c) = state.child.as_mut() {
                let _ = c.kill();
            }
            reply(json!({"id":id}));
            return;
        }
        if state.child.is_some()
            || (cmd != "checkUpdate" && state.asset.is_null())
            || (cmd == "installUpdate" && !state.ready)
        {
            reply(json!({"id":id,"error":"Update unavailable or busy"}));
            return;
        }
        if cmd == "checkUpdate" || cmd == "downloadUpdate" {
            cleanup_staging();
        }
        let mut c = shell();
        c.env("FM_ACTION", cmd)
            .env("FM_URL", state.asset["url"].as_str().unwrap_or_default())
            .env(
                "FM_HASH",
                state.asset["digest"].as_str().unwrap_or_default(),
            )
            .env("FM_PID", std::process::id().to_string())
            .env("FM_EXE", std::env::current_exe().unwrap());
        if cmd == "installUpdate" {
            match c.spawn() {
                Ok(_) => {
                    let _ = p.send_event(Event::Exit);
                }
                Err(e) => reply(json!({"id":id,"error":e.to_string()})),
            }
            return;
        }
        let mut child = match c.stdout(Stdio::piped()).stderr(Stdio::piped()).spawn() {
            Ok(c) => c,
            Err(e) => {
                reply(json!({"id":id,"error":e.to_string()}));
                return;
            }
        };
        let stdout = child.stdout.take().unwrap();
        let mut stderr = child.stderr.take().unwrap();
        state.ready = false;
        state.canceled = false;
        state.child = Some(child);
        let check = cmd == "checkUpdate";
        if check {
            state.asset = Value::Null;
        }
        drop(state);
        thread::spawn(move || {
            let mut info = Value::Null;
            for line in BufReader::new(stdout).lines().map_while(Result::ok) {
                if let Ok(msg) = serde_json::from_str::<Value>(&line) {
                    if check {
                        info = msg
                    } else {
                        reply(json!({"event":"UpdateProgress","data":msg}))
                    }
                }
            }
            let mut err = String::new();
            let _ = stderr.read_to_string(&mut err);
            let mut state = st.lock().unwrap();
            let success = state
                .child
                .take()
                .unwrap()
                .wait()
                .is_ok_and(|s| s.success());
            let canceled = state.canceled;
            if canceled {
                cleanup_staging();
            }
            if !success || canceled || (check && info.is_null()) {
                let error = if canceled {
                    "Cancelled"
                } else if err.is_empty() {
                    "Update failed"
                } else {
                    err.trim()
                };
                reply(json!({"id":id,"error":error}));
                return;
            }
            if check {
                let available =
                    newer(info["tag"].as_str().unwrap_or_default()) && info["url"].is_string();
                if available {
                    state.asset = info.clone()
                }
                reply(
                    json!({"id":id,"data":{"hasUpdate":available,"tag":info["tag"],"size":info["size"],"downloadUrl":info["url"]}}),
                );
            } else {
                state.ready = true;
                reply(json!({"id":id,"data":{"ok":true}}))
            }
        });
    }
}
#[test]
fn compare_releases() {
    assert_eq!(version("v3.5"), version("3.5.0"));
    assert!(version("v3.10") > version("3.9"));
    assert_eq!(version("v3.5-beta"), None);
}
