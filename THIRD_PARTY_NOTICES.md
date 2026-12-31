# Third-party notices | اجزای ثالث

FloatingMic itself is licensed under **GPL-3.0-or-later** (see [LICENSE](LICENSE)).
It bundles / builds on the following third-party components in its releases.
Both packages include the Persian model, WASM engine and VAD. Other speech
models and TinyLID are user-initiated downloads from the upstream repository.
See [model sources and checksums](https://github.com/Miladmi1994/FloatingMic/blob/v3.8.1/docs/MODELS.md).

| Component | What it is | License | Source |
|---|---|---|---|
| TinyASR engine + `fa` model | On-device speech recognition | GPL-3.0-or-later, with an additional permission for app stores | https://github.com/dkaraush/tinyasr · https://huggingface.co/TelegramMessenger/TinyASR |
| Silero VAD (`silero_vad.onnx`) | Voice activity detection, distributed with TinyASR | MIT | https://github.com/snakers4/silero-vad |
| Vazirmatn | Interface font, copyright 2015 The Vazirmatn Project Authors | SIL OFL 1.1 (`vazirmatn_ofl.txt`) | https://github.com/rastikerdar/vazirmatn |
| Tao and Wry | Native windows and WebView2 integration | MIT or Apache-2.0 | https://github.com/tauri-apps/tao · https://github.com/tauri-apps/wry |
| Microsoft WebView2Loader.dll | Windows x64 runtime loader | Microsoft WebView2 SDK terms | https://www.nuget.org/packages/Microsoft.Web.WebView2 |

Because TinyASR is GPL-3.0, FloatingMic as a whole is distributed under
GPL-3.0-or-later: if you redistribute the app or a modified version, the
corresponding source must be available under the same license.
