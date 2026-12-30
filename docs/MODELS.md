# مدل‌های گفتار | Speech models

در هر دو برنامه فارسی آماده است. در «گفتار ← مدیریت و دانلود زبان‌ها» بسته را انتخاب کن. برای انتقال آفلاین، فایل فشردهٔ همان بسته را از [نسخهٔ مشخص مدل‌ها](https://huggingface.co/TelegramMessenger/TinyASR/tree/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models) بگیر و با «ورود فایل» انتخاب کن. آن را از حالت فشرده خارج نکن. برای انگلیسی `en-fa.tzf.gz` و برای تشخیص خودکار `tinylid.bin.gz` لازم است. اگر فایلی خراب شده، همان بسته را دوباره نصب کن.

## Optional downloads

Both platforms share [packs.json](../android/assets/packs.json). Each entry specifies the pack ID, model language codes, compressed size and SHA-256. The URL is `base` + ID + `.tzf.gz` for speech packs or `tinylid.bin.gz` under the same base for TinyLID. To import offline, select the matching pack, then **Import file** and the original `.gz`. Importing a different revision or a recompressed file fails verification.

Downloads go to an app-private directory on Android and `%APPDATA%\FloatingMic\models` on Windows. Incomplete downloads use a separate file. Installation checks the length and SHA-256 before replacing the previous model. The engine checks the digest again on load. If a file appears installed but fails to open, reinstall it. Persian always uses the bundled `fa.tzf` even when a multilingual pack also supplies `fa`.

TinyLID selects one language per message. It considers installed candidates and maps regional variants to their base language where possible. Its coverage differs from the speech catalog. Choose a specific language manually for a regional script or a short message. Each TinyASR session uses one language.

## Building from source

Both builds use four files in `android/assets/`. The [Windows release workflow](../.github/workflows/windows-release.yml) includes download commands. Decompress `fa.tzf.gz` and `silero_vad.onnx.gz` from the [pinned models directory](https://huggingface.co/TelegramMessenger/TinyASR/tree/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models). Get both WASM binaries from the [pinned engine build](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/web). Verify these SHA-256 values before building:

```
a80a02ad9ebf8d07b44ab748f7117a76406dab060b4db24d919095e4aab18d8e  fa.tzf
f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31  silero_vad.onnx
feaf674f85b66ff80243397f3c10f103d5eef92ffae277490601ea45af2eb0e7  tinyasr.wasm
02f5b68c069a71596817992adfdfeb1657e979b39fdb9463c48ecbef7acf1e1d  tinyasr-relaxed.wasm
```

Maintainers: `node tools/catalog.mjs` regenerates the catalog from upstream metadata and compressed model headers. Review the pinned revision, language codes and digests before committing. See [third-party notices](../THIRD_PARTY_NOTICES.md).
