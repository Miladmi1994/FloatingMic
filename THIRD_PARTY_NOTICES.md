# Third-party notices | اجزای ثالث

FloatingMic itself is licensed under **GPL-3.0-or-later** (see [LICENSE](LICENSE)).
It bundles / builds on the following third-party components in its releases.
The model and engine binaries are not stored in this git repository
(see [docs/MODELS.md](docs/MODELS.md)); they are included in the release
APK / Windows zip.

| Component | What it is | License | Source |
|---|---|---|---|
| TinyASR engine + `fa` / `en-ru-uk` models | On-device speech recognition (WASM build + quantized INT4 models) | GPL-3.0-or-later, with an additional permission for app stores | https://github.com/dkaraush/tinyasr · https://huggingface.co/TelegramMessenger/TinyASR |
| Silero VAD (`silero_vad.onnx`) | Voice activity detection, distributed with TinyASR | MIT | https://github.com/snakers4/silero-vad |
| Electron (Windows build only) | Desktop app runtime | MIT (Chromium parts under their own licenses; `LICENSES.chromium.html` ships in the Windows zip) | https://www.electronjs.org |

Because TinyASR is GPL-3.0, FloatingMic as a whole is distributed under
GPL-3.0-or-later: if you redistribute the app or a modified version, the
corresponding source must be available under the same license.
