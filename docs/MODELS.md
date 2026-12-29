# مدل‌های گفتار | Speech models

<div dir="rtl">

‏مدل‌ها و باینری‌های موتور داخل مخزن گیت نیستند (هر مدل ~۳۵ مگابایت و متعلق به
پروژهٔ ثالث است). ریلیزهای آماده (APK و زیپ ویندوز) همه را داخل خودشان دارند؛
این صفحه فقط برای ساخت از سورس است.

## منبع رسمی

- ‏موتور و مدل‌ها: [TinyASR](https://github.com/dkaraush/tinyasr) ·
  [Hugging Face: TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR)
  — مجوز GPL-3.0-or-later (با اجازهٔ اضافه برای فروشگاه‌های برنامه)
- ‏مدل فارسی: بستهٔ `fa` · مدل انگلیسی: بستهٔ `en-ru-uk` (با کد زبان `en` استفاده می‌شود)
- ‏تشخیص فعالیت صدا: Silero VAD (`silero_vad.onnx`، مجوز MIT) — همراه TinyASR توزیع می‌شود
- ‏موتور WebAssembly: `tinyasr.wasm` و `tinyasr-relaxed.wasm` از بیلد TinyASR

## کجا بگذارم؟

‏**اندروید** — در `android/assets/` (کنار `engine.html` که در مخزن هست):

```
android/assets/fa.tzf
android/assets/en.tzf.gz        ← مدل انگلیسی فشرده داخل APK می‌رود
android/assets/silero_vad.onnx
android/assets/tinyasr.wasm
android/assets/tinyasr-relaxed.wasm
```

‏**ویندوز** — در `windows/model/` (مدل انگلیسی این‌جا بازشده است، بدون `.gz`):

```
windows/model/fa.tzf
windows/model/en.tzf
windows/model/silero_vad.onnx
windows/model/tinyasr.wasm
windows/model/tinyasr-relaxed.wasm
```

## هش SHA-256 فایل‌های استفاده‌شده در ریلیز فعلی

‏اگر فایل دانلودی‌تان این هش‌ها را ندارد، یا نسخهٔ دیگری از مدل است یا فایل خراب/
دست‌کاری شده؛ از منبع رسمی دوباره بگیرید.

</div>

The models and engine binaries are not in git (~35 MB each, third-party). Ready-made
releases (APK, Windows zip) bundle everything; this page is only for building from
source.

**Official source:** [TinyASR](https://github.com/dkaraush/tinyasr) ·
[Hugging Face: TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR)
(GPL-3.0-or-later, with an additional app-store permission). Persian = `fa` pack;
English = `en-ru-uk` pack used with language code `en`; VAD = Silero
(`silero_vad.onnx`, MIT), distributed with TinyASR; engine = `tinyasr.wasm` /
`tinyasr-relaxed.wasm` from the TinyASR build.

**Placement:** Android → `android/assets/` (`fa.tzf`, `en.tzf.gz` gzipped,
`silero_vad.onnx`, both `.wasm`); Windows → `windows/model/` (same, but English
uncompressed as `en.tzf`).

**SHA-256 of the files used in the current release:**

```
a80a02ad9ebf8d07b44ab748f7117a76406dab060b4db24d919095e4aab18d8e  fa.tzf
5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53  en.tzf.gz
78ab8bfdf294829dcc804ec9403283bb9ce4e69483ea59812c49ea5934b7ee69  en.tzf
f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31  silero_vad.onnx
feaf674f85b66ff80243397f3c10f103d5eef92ffae277490601ea45af2eb0e7  tinyasr.wasm
02f5b68c069a71596817992adfdfeb1657e979b39fdb9463c48ecbef7acf1e1d  tinyasr-relaxed.wasm
```
