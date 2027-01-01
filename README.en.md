# FloatingMic 3.8.3

[فارسی](README.md) · [Releases](https://github.com/Miladmi1994/FloatingMic/releases/tag/v3.8.3) · [Security](SECURITY.md) · [Privacy](PRIVACY.md)

Focus a supported text field, press the floating microphone and speak. FloatingMic types and corrects text as you speak. Persian works offline on first launch. Speech recognition always runs on your device.

## Install or upgrade from 3.7

- [Android 8+](https://github.com/Miladmi1994/FloatingMic/releases/download/v3.8.3/FloatingMic-3.8.3.apk): use Check for updates in the app or install over the signed 3.8.2 APK to keep settings. Grant microphone and overlay access and enable the accessibility service for direct insertion. Start the floating button. Tap to start or finish; hold during recording to cancel.
- [Windows 10/11 x64](https://github.com/Miladmi1994/FloatingMic/releases/download/v3.8.3/FloatingMic-Windows.zip): quit the previous tray app, extract the complete ZIP to a fresh writable folder and run `FloatingMic.exe`. Requires Microsoft Edge WebView2. Use F9 or Ctrl+Shift+Space to toggle recording. Click the tray icon for settings.

Update from Settings in 3.7 or install manually. Installed language packs and preferences are preserved. Check [SHA256SUMS](https://github.com/Miladmi1994/FloatingMic/releases/download/v3.8.3/SHA256SUMS). The Windows executable is unsigned. Stop if a security product reports malware.

## Add a language

Under **Dictation → Manage language packs**, search for English (`en-fa`) or another language, download the pack, then choose the dictation language. Downloads come directly from [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR). You can pause, resume, cancel, reinstall, remove, restrict downloads to Wi-Fi or import the [matching official compressed file](docs/MODELS.md). The interface language is independent.

For automatic selection, install another speech pack and `tinylid`, then choose Auto-detect. It selects one installed language per message and falls back to Persian. Short or mixed-language speech may be misidentified. Manual selection supports more variants.

## Dictation controls

- Move the sample cursor into a sentence under Dictation. **Replace to end** overwrites the tail. **Insert** preserves it. Both replace an explicit selection. **Append** always writes at the end. All three look the same at an empty selection at the end.
- Continuous typing starts a new message when the same focused editor empties after you send or clear text. Each message has a five-minute limit. Editors that recreate the field may require a restart.
- Persian and English support spoken numbers, emoji counts and punctuation. Try “three laughing emojis”, “question mark” or “one hundred and twenty five dollars”. Review important numbers before sending. The Persian glossary supports custom lines such as `پروژه من=FloatingMic`.
- Change the default stop phrase `تمام` to a phrase of your choice. Say it last and pause. Voice editing is opt-in. Pause suspends text insertion while the microphone stays active; Next inserts a newline. The app never sends messages for you.
- Clipboard copying is configurable. Some custom or elevated editors block insertion; with copying enabled you can paste the result manually.

## Development

Prepare the [model and engine assets](docs/MODELS.md). Android uses JDK 17 and Android SDK platform/build-tools 34: `bash android/run-tests.sh` and `bash android/build.sh` (debug signing by default). See [native Windows build instructions](windows/native/README.md) for Rust, WebView2 and packaging. Run shared tests with Node 22+: `node --test windows/test/*.test.js`.

[GPL-3.0-or-later](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md)
