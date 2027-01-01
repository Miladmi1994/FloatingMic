use crate::{home, Event, Proxy};
use flate2::read::GzDecoder;
use serde::Deserialize;
use serde_json::{json, Value};
use sha2::{Digest, Sha256};
use std::{
    fs::{self, File, OpenOptions},
    io::{Read, Write},
    path::{Path, PathBuf},
    sync::{
        atomic::{AtomicU8, Ordering},
        LazyLock, Mutex,
    },
    time::Duration,
};

#[derive(Deserialize)]
struct Catalog {
    base: String,
    packs: Vec<Pack>,
}
#[derive(Deserialize)]
struct Pack {
    id: String,
    langs: Vec<String>,
    size: u64,
    sha256: String,
}
static CATALOG: LazyLock<Catalog> = LazyLock::new(|| {
    serde_json::from_str(include_str!("../../../android/assets/packs.json")).unwrap()
});
// 0 = idle, 1 = in progress, 2 = pause, 3 = cancel.
static STATE: AtomicU8 = AtomicU8::new(0);
type Stamp = (std::time::SystemTime, u64);
static HEALTH: LazyLock<Mutex<std::collections::HashMap<PathBuf, (Stamp, bool)>>> =
    LazyLock::new(Default::default);
fn stamp(path: &Path) -> Option<Stamp> {
    let m = path.metadata().ok()?;
    Some((m.modified().ok()?, m.len()))
}
type Result<T> = std::result::Result<T, Box<dyn std::error::Error>>;
fn directory() -> PathBuf {
    home().join("models")
}
fn on_wifi() -> bool {
    windows::Networking::Connectivity::NetworkInformation::GetInternetConnectionProfile()
        .and_then(|profile| profile.IsWlanConnectionProfile())
        .unwrap_or(false)
}
fn select_file(owner: isize) -> Option<PathBuf> {
    use windows::{
        core::{w, PWSTR},
        Win32::{
            Foundation::HWND,
            System::Com::{CoInitializeEx, CoUninitialize, COINIT_APARTMENTTHREADED},
            UI::Controls::Dialogs::*,
        },
    };
    let com = unsafe { CoInitializeEx(None, COINIT_APARTMENTTHREADED).is_ok() };
    let picked = (|| {
        let mut name = [0u16; 32768];
        let mut dlg = OPENFILENAMEW {
            lStructSize: std::mem::size_of::<OPENFILENAMEW>() as u32,
            hwndOwner: HWND(owner as _),
            lpstrFilter: w!("TinyASR / TinyLID\0*.gz\0\0"),
            lpstrFile: PWSTR(name.as_mut_ptr()),
            nMaxFile: name.len() as u32,
            Flags: OFN_FILEMUSTEXIST | OFN_PATHMUSTEXIST | OFN_NOCHANGEDIR | OFN_EXPLORER,
            ..Default::default()
        };
        if !unsafe { GetOpenFileNameW(&mut dlg) }.as_bool() {
            return None;
        }
        Some(PathBuf::from(
            String::from_utf16(&name[..name.iter().position(|&c| c == 0)?]).ok()?,
        ))
    })();
    if com {
        unsafe {
            CoUninitialize();
        }
    }
    picked
}
impl Pack {
    fn path(&self) -> PathBuf {
        directory().join(format!("{}.tzf.gz", self.sha256))
    }
    fn installed(&self) -> bool {
        let path = self.path();
        stamp(&path).is_some_and(|time| HEALTH.lock().unwrap().get(&path) == Some(&(time, true)))
    }
    fn inspect(&self, path: &Path, force: bool) -> bool {
        let Some(time) = stamp(path) else {
            HEALTH.lock().unwrap().remove(path);
            return false;
        };
        if !force {
            if let Some((prev, ok)) = HEALTH.lock().unwrap().get(path) {
                if *prev == time {
                    return *ok;
                }
            }
        }
        let ok = self.verify(path).is_ok() && stamp(path) == Some(time);
        HEALTH.lock().unwrap().insert(path.to_owned(), (time, ok));
        ok
    }
    fn verify(&self, path: &Path) -> Result<()> {
        let mut input = File::open(path)?;
        let mut sha = Sha256::new();
        if input.metadata()?.len() != self.size
            || std::io::copy(&mut input, &mut sha)? != self.size
            || format!("{:x}", sha.finalize()) != self.sha256
        {
            return Err("Invalid model digest".into());
        }
        Ok(())
    }
    fn download(&self, part: &Path, wifi: bool, progress: impl Fn(u64)) -> Result<()> {
        let mut n = fs::metadata(part).map_or(0, |m| m.len());
        if n >= self.size {
            fs::remove_file(part)?;
            n = 0;
        }
        let config = ureq::Agent::config_builder()
            .https_only(true)
            .max_redirects(0)
            .timeout_connect(Some(Duration::from_secs(15)))
            .timeout_recv_response(Some(Duration::from_secs(30)))
            .timeout_global(Some(Duration::from_secs(900)))
            .timeout_recv_body(Some(Duration::from_secs(40)))
            .build();
        let agent = ureq::Agent::new_with_config(config);
        let suffix = if self.id == "tinylid" {
            "bin.gz"
        } else {
            "tzf.gz"
        };
        let mut url = url::Url::parse(&format!("{}{}.{suffix}", CATALOG.base, self.id))?;
        for _ in 0..6 {
            if STATE.load(Ordering::Acquire) != 1 {
                return Ok(());
            }
            if wifi && !on_wifi() {
                return Err("Wi-Fi required".into());
            }
            let host = url.host_str().unwrap_or_default();
            if url.scheme() != "https"
                || !(host == "huggingface.co"
                    || host.ends_with(".huggingface.co")
                    || host.ends_with(".hf.co"))
            {
                return Err("Unexpected model host".into());
            }
            let mut req = agent
                .get(url.as_str())
                .header("Accept-Encoding", "identity");
            if n > 0 {
                req = req.header("Range", format!("bytes={n}-"));
            }
            let mut r = req.call()?;
            if r.status().is_redirection() {
                url = url.join(
                    r.headers()
                        .get("location")
                        .ok_or("Invalid redirect")?
                        .to_str()?,
                )?;
                continue;
            }
            let range = format!("bytes {n}-{}/{}", self.size - 1, self.size);
            if r.status() == 200 {
                n = 0;
            } else if r.status() != 206
                || r.headers()
                    .get("content-range")
                    .is_none_or(|v| v != range.as_str())
            {
                return Err("Invalid range".into());
            }
            let mut file = OpenOptions::new()
                .create(true)
                .write(true)
                .append(n > 0)
                .truncate(n == 0)
                .open(part)?;
            let mut input = r.body_mut().as_reader();
            let mut buf = [0; 65536];
            let mut last = 0;
            while STATE.load(Ordering::Acquire) == 1 {
                let len = input.read(&mut buf)?;
                if len == 0 {
                    break;
                }
                n += len as u64;
                if n > self.size {
                    return Err("Oversized model".into());
                }
                file.write_all(&buf[..len])?;
                let pct = n * 100 / self.size;
                if pct > last {
                    if wifi && !on_wifi() {
                        return Err("Wi-Fi required".into());
                    }
                    progress(pct);
                    last = pct;
                }
            }
            drop(file);
            if STATE.load(Ordering::Acquire) != 1 {
                return Ok(());
            }
            if n != self.size {
                return Err("Short download".into());
            }
            if let Err(e) = self.verify(part) {
                let _ = fs::remove_file(part);
                return Err(e);
            }
            if STATE.load(Ordering::Acquire) == 1 {
                fs::rename(part, self.path())?;
            }
            return Ok(());
        }
        Err("Too many redirects".into())
    }
}
fn model(lang: &str) -> Option<&'static Pack> {
    CATALOG
        .packs
        .iter()
        .find(|p| p.langs.iter().any(|l| l == lang) && p.installed())
}
pub fn available(lang: &str) -> bool {
    lang == "fa" || model(lang).is_some()
}
pub fn check_selected(lang: &str) {
    if lang != "fa" {
        for p in &CATALOG.packs {
            if p.langs.iter().any(|l| l == lang) && p.inspect(&p.path(), false) {
                break;
            }
        }
    }
}
pub fn list() -> Value {
    Value::Array(CATALOG.packs.iter().map(|p| {
        let path=p.path();
        let installed=p.inspect(&path,false);
        json!({"id":p.id,"langs":p.langs,"size":p.size,"installed":installed,"damaged":!installed && path.exists(),"partial":path.with_extension("part").exists()})
    }).collect())
}
pub fn load(id: &str) -> Option<Vec<u8>> {
    let p = CATALOG.packs.iter().find(|p| p.id == id)?;
    if !p.inspect(&p.path(), true) {
        return None;
    }
    let mut bytes = Vec::new();
    GzDecoder::new(File::open(p.path()).ok()?)
        .take(96 * 1024 * 1024)
        .read_to_end(&mut bytes)
        .ok()?;
    let valid = if id == "tinylid" {
        bytes.starts_with(b"TLID")
    } else {
        bytes.starts_with(b"TZF")
    };
    (valid && bytes.len() < 96 * 1024 * 1024).then_some(bytes)
}
pub fn id_for(lang: &str) -> Option<&'static str> {
    model(lang).map(|p| p.id.as_str())
}
pub fn handle(cmd: &str, data: &Value, id: Value, proxy: Proxy, wifi: bool, owner: isize) {
    let reply = move |v: Value| {
        let _ = proxy.send_event(Event::Reply(true, v));
    };
    if matches!(cmd, "pausePack" | "cancelPack") {
        let _ = STATE.compare_exchange(
            1,
            if cmd == "pausePack" { 2 } else { 3 },
            Ordering::AcqRel,
            Ordering::Acquire,
        );
        reply(json!({"id":id}));
        return;
    }
    let Some(p) = CATALOG.packs.iter().find(|p| data == p.id.as_str()) else {
        reply(json!({"id":id,"error":"Unknown model"}));
        return;
    };
    if STATE
        .compare_exchange(0, 1, Ordering::AcqRel, Ordering::Acquire)
        .is_err()
    {
        reply(json!({"id":id,"error":"Busy"}));
        return;
    }
    let remove = cmd == "removePack";
    let import = cmd == "importPack";
    std::thread::spawn(move || {
        let part = p.path().with_extension("part");
        let result = (|| -> Result<()> {
            fs::create_dir_all(directory())?;
            if remove {
                for file in [&part, &p.path()] {
                    if file.exists() {
                        fs::remove_file(file)?;
                    }
                }
                return Ok(());
            }
            if import {
                let Some(source) = select_file(owner) else {
                    STATE.store(2, Ordering::Release);
                    return Ok(());
                };
                p.verify(&source)?;
                let dst = p.path().with_extension("import");
                let result = (|| -> Result<()> {
                    std::io::copy(
                        &mut File::open(source)?.take(p.size + 1),
                        &mut File::create(&dst)?,
                    )?;
                    p.verify(&dst)?;
                    if STATE.load(Ordering::Acquire) == 1 {
                        fs::rename(&dst, p.path())?;
                        let _ = fs::remove_file(&part);
                    }
                    Ok(())
                })();
                let _ = fs::remove_file(dst);
                return result;
            }
            p.download(&part, wifi, |pct| {
                reply(json!({"event":"PackProgress","data":pct}))
            })
        })();
        let state = STATE.load(Ordering::Acquire);
        if state == 3 {
            let _ = fs::remove_file(&part);
        }
        if state == 1 && result.is_ok() {
            p.inspect(&p.path(), true);
        }
        STATE.store(0, Ordering::Release);
        if result.is_err() && state == 1 {
            reply(json!({"id":id,"error":"Model transfer failed"}));
        } else {
            reply(json!({"id":id,"data":state==1}));
        }
    });
}

#[test]
fn same_length_corruption() {
    let path = std::env::temp_dir().join(format!("fm-check-{}", std::process::id()));
    let p = Pack {
        id: "test".into(),
        langs: vec![],
        size: 4,
        sha256: format!("{:x}", Sha256::digest(b"good")),
    };
    fs::write(&path, b"good").unwrap();
    assert!(p.inspect(&path, false));
    fs::write(&path, b"goof").unwrap();
    assert!(!p.inspect(&path, true));
    assert!(!p.inspect(&path, false));
    fs::remove_file(&path).unwrap();
    assert!(!p.inspect(&path, false));
}
#[test]
fn only_known_packs() {
    assert_eq!(CATALOG.packs.len(), 38);
    assert!(available("fa"));
    assert!(load("../settings.json").is_none());
    assert!(CATALOG
        .packs
        .iter()
        .all(|p| p.sha256.len() == 64 && !p.langs.is_empty()));
}
