# امنیت و مجوزها | Security & permissions

<div dir="rtl">

## خلاصه

‏تبدیل گفتار در میکروفون شناور کاملاً آفلاین و روی خود دستگاه است؛ صدا و متن
هیچ‌جا ارسال نمی‌شوند. برنامه مجوز نصب بسته نمی‌خواهد. حساب کاربری، تبلیغ، تحلیل‌گر و ردیاب هم
ندارد. سورس کامل همین‌جاست و تحت GPL-3.0 منتشر شده؛ هر ادعایی در این صفحه را
می‌توانید در کد بررسی کنید.

## هر مجوز اندروید چرا لازم است؟

| مجوز | چرا |
|---|---|
| `INTERNET` | بررسی دستی نسخه در گیت‌هاب. دانلود با انتخاب کاربر به مدیر دانلود اندروید یا مرورگر سپرده می‌شود. |
| `RECORD_AUDIO` (میکروفون) | فقط وقتی خودتان ضبط را شروع می‌کنید فعال می‌شود؛ صدا روی همان گوشی به متن تبدیل می‌شود و هیچ فایل صوتی ذخیره نمی‌شود. |
| `SYSTEM_ALERT_WINDOW` (نمایش روی برنامه‌های دیگر) | برای دکمه/زبانهٔ شناور کنار صفحه، تا در هر برنامه‌ای در دسترس باشد. بدون آن دکمه‌ای روی بقیه برنامه‌ها نمی‌نشیند. |
| دسترسی‌پذیری (`InsertAccessibilityService`) | اختیاری؛ برای درج گفتار، متن و محل انتخاب در کادر فعال را موقتاً روی دستگاه پردازش می‌کند. با روشن بودن کپی، متن در کلیپ‌بورد هم قرار می‌گیرد. |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` | تا وقتی دکمه شناور روشن است سرویس ضبط زنده بماند و اندروید وسط دیکته آن را نکشد. |
| `POST_NOTIFICATIONS` (اعلان) | نمایش وضعیت ضبط در حین کار (الزام اندروید برای سرویس پیش‌زمینه). |

‏در ویندوز معادل این‌ها دسترسی میکروفون ویندوز و تایپ‌کردن در برنامه مقصد است؛
برنامه هیچ اتصال شبکه‌ای برقرار نمی‌کند.

## چرا هنگام نصب هشدار می‌بینم؟

- **Play Protect:** اگر پیام «Harmful app blocked» را دیدید، نصب را متوقف کنید. این هشدار با مجوز نصب از منبع ناشناس فرق دارد. تطبیق هش فقط یکسان بودن فایل را نشان می‌دهد. توسعه‌دهنده می‌تواند برای بررسی همان APK امضاشده [درخواست بازبینی](https://developers.google.com/android/play-protect/appeals) بدهد.
- ‏**«Allow restricted settings» خاکستری:** محدودیت خود اندروید برای برنامه‌های
  سایدلودشده است؛ مسیر فعال‌سازی‌اش در README آمده.
- ‏**SmartScreen ویندوز («Windows protected your PC»):** فایل exe امضای دیجیتال
  تجاری (code signing) ندارد، چون گواهی‌اش هزینه و فرایند سازمانی می‌خواهد.
  روی **More info ← Run anyway** بزنید — فقط اگر فایل را از همین مخزن گرفته‌اید
  و هشش درست است.

## امضا (Signing)

- ‏**APK ریلیز** با کلید خصوصی توسعه‌دهنده امضا می‌شود؛ کلید داخل مخزن نیست و
  هرگز منتشر نمی‌شود. اثر انگشت گواهی امضای ریلیز (برای بررسی با `apksigner`):

```
v3.2 SHA-256: 807df3baf0df05b9135c3d1215a447f0d7d1adeea9e30a62cd019e0cb2a27482
v3.1 SHA-256: 0d3080029b1c77ada6051606f20383c51b3a7c3c8958e4bffced2113db6179a2
```

کلید امضا در نسخهٔ ۳٫۲ تغییر کرده است. برای مهاجرت از نسخه‌های قدیمی، ابتدا تنظیمات را یادداشت و نسخهٔ قبلی را حذف کنید. اثر انگشت را با نسخهٔ مربوط به همان فایل مقایسه کنید.

- ‏**بیلد از سورس** (`android/build.sh`) به‌صورت پیش‌فرض با کلید دیباگ استاندارد
  اندروید امضا می‌شود؛ آن بیلد برای توسعه است، نه توزیع.
- ‏**ویندوز:** exe فعلاً بدون امضای دیجیتال است؛ به همین دلیل بررسی هش مهم است.

## بررسی هش فایل دانلودی (SHA-256)

‏هر ریلیز یک فایل `SHA256SUMS` دارد. فایل دانلودی و `SHA256SUMS` را در یک پوشه
بگذارید و:

```bash
# لینوکس / مک
sha256sum -c SHA256SUMS

# ویندوز (PowerShell) — خروجی را با خط مربوطه در SHA256SUMS مقایسه کنید
Get-FileHash .\FloatingMic-Windows-1.5.0.zip -Algorithm SHA256
Get-FileHash .\FloatingMic-3.0-fa-only.apk -Algorithm SHA256
Get-FileHash .\FloatingMic-3.0-fa-en.apk -Algorithm SHA256
```

‏خروجی باید `OK` باشد / دقیقاً با هش ثبت‌شده یکی باشد. اگر نبود، فایل را اجرا
نکنید و از همین مخزن دوباره دانلود کنید.

## گزارش مشکل امنیتی

‏اگر آسیب‌پذیری پیدا کردید، یک Issue در همین مخزن باز کنید (بدون جزئیات سوءاستفادهٔ
قابل‌اجرا اگر مسئله جدی است، اول فقط کلی بگویید تا هماهنگ کنیم). قول زمان پاسخ
نمی‌دهیم؛ پروژه تک‌نفره است، ولی گزارش‌های امنیتی در اولویت‌اند.

</div>

---

## Summary (EN)

FloatingMic's dictation is fully offline and on-device; audio and text are never
sent anywhere. Android builds request no package installation permission. No account, ads, analytics, or
trackers. The full source is here under GPL-3.0; every claim on this page can be
checked in the code.

## Why each Android permission?

| Permission | Why |
|---|---|
| `INTERNET` | Manual GitHub release checks. Downloads are handed to Android Download Manager or the browser on request. |
| `RECORD_AUDIO` | Active only while you record; audio is transcribed on the phone and no audio file is stored. |
| `SYSTEM_ALERT_WINDOW` (display over other apps) | For the floating edge button, so it is reachable inside every app. |
| Accessibility (`InsertAccessibilityService`) | Optional. Processes focused text and selection temporarily on-device to insert speech. Clipboard copying is configurable under Dictation. |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` | Keeps the recording service alive while the floating button is on. |
| `POST_NOTIFICATIONS` | Shows recording status (required by Android for foreground services). |

On Windows the equivalents are Windows microphone access and typing into the target
app; the app makes no network connections.

## Why the install warnings?

- **Play Protect:** stop installation for “Harmful app blocked”. This warning differs from unknown-source permission. A matching hash only establishes file identity. The developer can [request review](https://developers.google.com/android/play-protect/appeals) of the exact signed APK.
- **Greyed-out accessibility / "Allow restricted settings":** an Android restriction
  for sideloaded apps; the steps are in the README.
- **Windows SmartScreen ("Windows protected your PC"):** the exe has no commercial
  code-signing certificate (they cost money and require an organization process).
  Click **More info → Run anyway** — only if the file came from this repo and its
  hash matches.

## Signing

- **Release APK** is signed with the developer's private key, which is not in this
  repo and is never published. Release signing certificate fingerprint:

```
v3.2 SHA-256: 807df3baf0df05b9135c3d1215a447f0d7d1adeea9e30a62cd019e0cb2a27482
v3.1 SHA-256: 0d3080029b1c77ada6051606f20383c51b3a7c3c8958e4bffced2113db6179a2
```

The signing key changed in v3.2. Record your settings and uninstall earlier builds before installing v3.2. Compare each APK with the fingerprint for its release.

- **Building from source** (`android/build.sh`) debug-signs by default — for
  development, not distribution.
- **Windows:** the exe is currently unsigned, which is why hash verification matters.

## Verify the download hash (SHA-256)

Each release ships a `SHA256SUMS` file. Put the download and `SHA256SUMS` in one
folder, then:

```bash
# Linux / macOS
sha256sum -c SHA256SUMS

# Windows (PowerShell) — compare with the matching line in SHA256SUMS
Get-FileHash .\FloatingMic-Windows-1.5.0.zip -Algorithm SHA256
Get-FileHash .\FloatingMic-3.0-fa-only.apk -Algorithm SHA256
Get-FileHash .\FloatingMic-3.0-fa-en.apk -Algorithm SHA256
```

The result must be `OK` / an exact match. If not, do not run the file; re-download
from this repo.

## Reporting a security issue

Open an Issue in this repo (for a serious issue, keep exploit details out of the
first message so we can coordinate). No response-time promise — this is a one-person
project — but security reports come first.
