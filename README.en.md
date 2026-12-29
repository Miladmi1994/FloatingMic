# 🎙 FloatingMic | میکروفون شناور

[فارسی](README.md) · [Security & permissions](SECURITY.md) · [Privacy](PRIVACY.md) · [Models](docs/MODELS.md)

![FloatingMic](docs/header.png)

**Speak, and it types at your cursor, live — Persian and English, fully offline.**

FloatingMic turns Persian and English speech into text on your own phone/PC with the
open-source [TinyASR](https://github.com/dkaraush/tinyasr) models and types it **live,
as you speak**, into whatever app you are typing in — any app, without opening
FloatingMic, and without internet. On Android, Settings → Updates checks GitHub on request and offers the APK matching your installed speech models.

## Download

From this repo's [Releases](https://github.com/Miladmi1994/FloatingMic/releases):

**Android v3.2 and v3.3 can upgrade directly to v3.4.** For v3.0 and v3.1, record your settings before uninstalling because the signing key changed in v3.2.

- **Android 8+, Persian only** — `FloatingMic-3.4-fa-only.apk`
- **Android 8+, Persian + English** — `FloatingMic-3.4-fa-en.apk`
- **Windows** — `FloatingMic-Windows-1.5.0.zip` (no installer; unzip, run `FloatingMic.exe`)

Verify the file hash against that release's `SHA256SUMS` — how, in
[SECURITY.md](SECURITY.md). Stop installation if Play Protect flags the app as harmful.

## Features

- **Persian + English** speech-to-text, fully offline on-device
- **Live typing** while you speak; model corrections are applied in place
- **Continuous typing on Android:** keep speaking after sending or clearing the same focused editor. Change this under Dictation.
- Small collapsible floating button/bar at the screen edge, two themes:
  **edge tab** and **dynamic island**
- Types wherever your cursor is; selected text is replaced; two modes:
  **replace to end of text** (default) and **insert in text**
- **Voice emoji with counts:** "three laughing emojis" → 😂😂😂 · «دو تا قلب» ← ❤️❤️
- **Voice punctuation:** "are you coming question mark" → are you coming? · «میای علامت سوال» ← میای؟
- Automatic question/exclamation tone detection for confident sentences
- Separate app-language and dictation-language settings (Persian/English)
- Battery-light: no animation, timer, or model in memory while idle
- Private by design: dictation fully offline, no account, no ads, no trackers — [PRIVACY.md](PRIVACY.md)
- **v3.0:** Material You settings, edge-button size/side/opacity, voice stop command, stretched-word cleanup ("soooo" → so), auto-copy to clipboard, notification modes, manual update check

## Screenshots

| Android | | |
|---|---|---|
| ![1](docs/screenshots/screenshot-1.png) | ![2](docs/screenshots/screenshot-2.png) | ![3](docs/screenshots/screenshot-3.png) |

![Windows UI](docs/screenshots/windows-ui.png)

## Install (Android)

1. Install the APK (allow "install from unknown source" for your file manager/browser).
2. Open the app and complete the three in-app steps: microphone + notification
   permission, "display over other apps", and enabling "text insertion" in
   Accessibility. If the accessibility toggle is greyed out: Settings → Apps →
   FloatingMic → ⋮ → "Allow restricted settings", then retry step 3.
3. Pick app language and dictation language, choose a theme, tap "Start floating button".
4. In any app, tap a text field, tap the edge tab, and speak.

Why each permission is needed, in full: [SECURITY.md](SECURITY.md).

## Windows

Unzip, open the `FloatingMic` folder, run `FloatingMic.exe`. A slim bar sits at the
screen edge and a tray icon appears. Global hotkeys: **Ctrl+Shift+Space** or **F9**.
To remove, delete the folder. Keep the `resources` folder next to the exe; make a
shortcut instead of moving the exe alone.

## Build from source

The speech models (~35 MB each) and TinyASR binaries are not in git; fetch them from
the official source and place them per [docs/MODELS.md](docs/MODELS.md) (SHA-256 of
every file is listed there).

```bash
# Android — plain Java, no Gradle; JDK 17 + Android SDK (platform 34, build-tools 34)
cd android && ./build.sh        # output: ../FloatingMic-3.0-fa-en.apk (debug-signed; VARIANT=fa for Persian-only)
cd android && ./run-tests.sh    # JVM unit tests for the logic

# Windows — Electron; source in windows/, models in windows/model/
cd windows && node --test "test/*.test.js" # tests
```

Windows packaging is manual for now: `windows/` source plus `model/` go into
`resources/app/` of an Electron distribution (34.5.8, win32-x64), shipped as
`FloatingMic.exe`.

## License

**GPL-3.0-or-later** — because the TinyASR models and engine are GPL-3.0.
Full text: [LICENSE](LICENSE) · third-party parts: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
