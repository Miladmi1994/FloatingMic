# FloatingMic for Windows x64

Extract the whole ZIP to a writable folder. Run `FloatingMic.exe` on Windows 10/11 with the Microsoft Edge WebView2 Evergreen Runtime installed. Click the tray icon to open settings, right-click for the menu, or launch with `--settings`. F9 and Ctrl+Shift+Space toggle dictation. Existing settings are preserved in `%APPDATA%\FloatingMic\settings.json`.

The Rust host uses Tao, Wry and Win32 UI Automation. It maps `web/` into WebView2 as `https://floatingmic.local` so the Web Worker, AudioWorklet, WASM engine, glossary and models work offline. A worker thread handles UI Automation, Unicode SendInput and cancellation. Standard writable Win32 and WinForms EDIT controls also support direct selection and replacement. Some custom, elevated or protected editors block insertion. Clipboard fallback requires Copy to clipboard. Only the updater starts PowerShell; it checks the GitHub release asset digest before installation.

FloatingMic 3.7 and later can update from Settings using the release ZIP. To upgrade manually, quit the old copy and extract 3.8.3 into a fresh folder. Existing preferences and language packs stay in `%APPDATA%\FloatingMic`. Install English (`en-fa`) or other packs from Dictation → Manage language packs. The Rust host verifies downloads and imports against `android/assets/packs.json` and stores them in `%APPDATA%\FloatingMic\models`. TinyLID chooses one installed language per message, with Persian as fallback.

The Home tab controls the floating microphone. By default the 34 px button follows the upper-left corner of the focused editable control via UI Automation. Dragging adjusts the offset from that corner across fields. Restore the default position clears this offset and the separate fallback position used outside fields. The field-only switch hides the button in place with a short fade when focus leaves a supported field. Change the model and glossary under Dictation, and the UI language and updates under Settings.

Settings supports two global shortcuts. Click a slot and press a function key or a combination with Ctrl or Alt. Clear a slot with ×. Conflicting registrations keep the previous bindings. Dictation includes continuous messages for editors that expose a cleared value, a spoken stop command (default `تمام`), stretched-word normalization and optional clipboard copying. Each message is limited to five minutes.

## Build

Quit the running portable copy before packaging. Packaging verifies the ZIP before replacing the previous Windows binaries, web directory and archive in `dist`. Use stable Rust with the Windows x64 MSVC toolchain and Windows SDK, or the Windows x64 GNU toolchain with MinGW-w64 (gcc, ar and windres). Use Python 3.10+ and Node 22+. Populate `android/assets` as in `.github/workflows/windows-release.yml`. From the repository root:

```powershell
cargo test --locked --release --manifest-path windows/native/Cargo.toml
cargo build --locked --release --manifest-path windows/native/Cargo.toml
node --test windows/test/*.test.js
python windows/native/package.py
```

`dist/FloatingMic-Windows.zip` includes the verified Persian model and the x64 WebView2 loader. Keep this DLL beside the executable. Regenerate `app.ico` and `app.rgba` with `python windows/native/icon.py` (Pillow) after changing the Android artwork. The release workflow is manual; omit the tag for an artifact-only build. Set the Cargo package version before publishing a new tag.
