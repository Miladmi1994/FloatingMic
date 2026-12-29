# امنیت و مجوزها | Security & permissions

<div dir="rtl">

## خلاصه

‏تبدیل گفتار در میکروفون شناور کاملاً آفلاین و روی خود دستگاه است؛ صدا و متن
هیچ‌جا ارسال نمی‌شوند. تنها استفاده از اینترنت در اندروید، بررسی **دستی**
به‌روزرسانی از GitHub Releases است — فقط وقتی خودتان دکمه‌اش را بزنید
(`INTERNET` و `REQUEST_INSTALL_PACKAGES` در `android/AndroidManifest.xml` فقط برای همین‌اند). حساب کاربری، تبلیغ، تحلیل‌گر و ردیاب هم
ندارد. سورس کامل همین‌جاست و تحت GPL-3.0 منتشر شده؛ هر ادعایی در این صفحه را
می‌توانید در کد بررسی کنید.

## هر مجوز اندروید چرا لازم است؟

| مجوز | چرا |
|---|---|
| `RECORD_AUDIO` (میکروفون) | فقط وقتی خودتان ضبط را شروع می‌کنید فعال می‌شود؛ صدا روی همان گوشی به متن تبدیل می‌شود و هیچ فایل صوتی ذخیره نمی‌شود. |
| `SYSTEM_ALERT_WINDOW` (نمایش روی برنامه‌های دیگر) | برای دکمه/زبانهٔ شناور کنار صفحه، تا در هر برنامه‌ای در دسترس باشد. بدون آن دکمه‌ای روی بقیه برنامه‌ها نمی‌نشیند. |
| دسترسی‌پذیری — «درج متن» (`InsertAccessibilityService`) | حساس‌ترین مجوز برنامه است و شفاف می‌گوییم: فقط برای درج متن تبدیل‌شده در کادر متنی فعال و خواندن جای کرسر/متن انتخاب‌شده استفاده می‌شود تا تایپ زنده و اصلاح‌ها سر جای درست بنشینند. محتوای صفحه خواندهٔ معنایی، ذخیره یا ارسال نمی‌شود. فعال‌سازی‌اش کاملاً دستی و با انتخاب خودتان است؛ بدون آن متن نهایی فقط در حافظه (clipboard) کپی می‌شود. |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` | تا وقتی دکمه شناور روشن است سرویس ضبط زنده بماند و اندروید وسط دیکته آن را نکشد. |
| `POST_NOTIFICATIONS` (اعلان) | نمایش وضعیت ضبط در حین کار (الزام اندروید برای سرویس پیش‌زمینه). |
| `INTERNET` + `REQUEST_INSTALL_PACKAGES` | فقط بررسی دستی به‌روزرسانی از GitHub Releases و بازکردن نصب‌کنندهٔ سیستم برای APK دانلودشده؛ گفتار هرگز از اینترنت استفاده نمی‌کند و نصب خودکار/بی‌صدا انجام نمی‌شود. |

‏در ویندوز معادل این‌ها دسترسی میکروفون ویندوز و تایپ‌کردن در برنامه مقصد است؛
برنامه هیچ اتصال شبکه‌ای برقرار نمی‌کند.

## چرا هنگام نصب هشدار می‌بینم؟

- ‏**«نصب از منبع ناشناس» / Play Protect (اندروید):** APK بیرون از گوگل‌پلی و
  مستقیم از گیت‌هاب نصب می‌شود و امضایش امضای یک توسعه‌دهنده مستقل است، نه یک
  ناشر شناخته‌شده در پلی. Play Protect به‌طور پیش‌فرض به هر APK سایدلودشده‌ای —
  مخصوصاً برنامه‌ای که دسترسی‌پذیری + نمایش روی برنامه‌ها + میکروفون می‌خواهد —
  با دیدهٔ تردید نگاه می‌کند. این هشدار دربارهٔ «شناخته‌نشده بودن منبع» است، نه
  تشخیص بدافزار؛ ولی جدی‌اش بگیرید: فقط از همین مخزن دانلود کنید و هش SHA-256 را
  بررسی کنید (پایین). اگر Play Protect گزینهٔ «نصب به هر حال / Install anyway» داد
  و هش درست بود، می‌توانید ادامه دهید.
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
Signer certificate SHA-256: 0d3080029b1c77ada6051606f20383c51b3a7c3c8958e4bffced2113db6179a2
```

‏اگر APKای با اثر انگشت دیگری دیدید، از ما نیست — حتی اگر اسم و آیکونش همین باشد.
به‌روزرسانی‌ها هم با همان کلید امضا می‌شوند؛ اندروید خودش نصب روی نسخه قبلی با
کلید متفاوت را رد می‌کند.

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
sent anywhere. The only internet use on Android is the **manual** update check
from GitHub Releases — only when you tap its button (`INTERNET` and
`REQUEST_INSTALL_PACKAGES` in `android/AndroidManifest.xml` exist solely for that). No account, ads, analytics, or
trackers. The full source is here under GPL-3.0; every claim on this page can be
checked in the code.

## Why each Android permission?

| Permission | Why |
|---|---|
| `RECORD_AUDIO` | Active only while you record; audio is transcribed on the phone and no audio file is stored. |
| `SYSTEM_ALERT_WINDOW` (display over other apps) | For the floating edge button, so it is reachable inside every app. |
| Accessibility — "text insertion" (`InsertAccessibilityService`) | The most sensitive permission, stated plainly: used only to insert transcribed text into the focused field and read cursor/selection position so live typing and corrections land in the right place. Screen content is not collected, stored, or sent. You enable it manually; without it, the final text is only copied to the clipboard. |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` | Keeps the recording service alive while the floating button is on. |
| `POST_NOTIFICATIONS` | Shows recording status (required by Android for foreground services). |
| `INTERNET` + `REQUEST_INSTALL_PACKAGES` | Only the manual update check from GitHub Releases and handing the downloaded APK to the system installer; dictation never uses the internet and no silent install is attempted. |

On Windows the equivalents are Windows microphone access and typing into the target
app; the app makes no network connections.

## Why the install warnings?

- **"Unknown source" / Play Protect (Android):** the APK is sideloaded from GitHub
  and signed by an independent developer, not a known Play publisher. Play Protect
  treats any sideloaded APK — especially one asking for accessibility + overlay +
  microphone — with suspicion by default. The warning is about an unrecognized
  source, not a malware detection; still, take it seriously: download only from this
  repo and verify the SHA-256 hash (below). If Play Protect offers "Install anyway"
  and the hash matches, you can proceed.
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
Signer certificate SHA-256: 0d3080029b1c77ada6051606f20383c51b3a7c3c8958e4bffced2113db6179a2
```

An APK with a different fingerprint is not ours, whatever its name/icon. Updates use
the same key; Android itself refuses to install an update signed with a different key.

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
