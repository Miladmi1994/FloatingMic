# امنیت و مجوزها | Security and permissions

فایل‌ها را از [انتشار رسمی](https://github.com/Miladmi1994/FloatingMic/releases/tag/v3.8.3) بگیر و SHA-256 را با `SHA256SUMS` همان انتشار مقایسه کن. یکسان بودن هش فقط یکسان بودن فایل را نشان می‌دهد. اگر Play Protect یا Defender برنامه را آسیب‌زا تشخیص داد، نصب را متوقف کن. نام هشدار، نسخه و هش فایل را بدون اطلاعات خصوصی گزارش بده. گواهی انتشار اندروید از ۳٫۲ ثابت مانده است. فایل ویندوز ۳٫۸٫۳ امضای Authenticode ندارد و ممکن است SmartScreen هشدار بدهد.

## مجوزها

- میکروفون و سرویس پیش‌زمینه برای دیکته و اعلان برای نمایش وضعیت ضبط استفاده می‌شوند. مجوز نمایش روی برنامه‌ها دکمه را در دسترس قرار می‌دهد.
- دسترسی‌پذیری اختیاری است و اجازهٔ خواندن و تغییر متن و انتخاب کادر فعال را می‌دهد. هنگام روشن بودن دکمه، کادر فعال برای درج متن بررسی می‌شود. کادرهایی که خود را به عنوان رمز معرفی می‌کنند نادیده گرفته می‌شوند. کپی در کلیپ‌بورد را از «گفتار» می‌توانی خاموش کنی.
- اینترنت برای دانلود انتخابی مدل از Hugging Face و بررسی و دریافت به‌روزرسانی از GitHub است. وضعیت شبکه برای محدودیت Wi-Fi بررسی می‌شود. `REQUEST_INSTALL_PACKAGES` برای بازکردن نصب‌کنندهٔ اندروید به درخواست کاربر است. نصب با تأیید کاربر انجام می‌شود.

## Android permissions

- `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`: microphone capture during dictation, the foreground service and status notification.
- `SYSTEM_ALERT_WINDOW`: the floating control. The optional `InsertAccessibilityService` can read and modify focused editor content and selection. Enable it only if you trust the app. Disable it from Android Accessibility settings. Fields marked as passwords are excluded.
- `INTERNET`: user-initiated model downloads and release checks/downloads. `ACCESS_NETWORK_STATE`: Wi-Fi checks for model downloads. `REQUEST_INSTALL_PACKAGES`: request an update through the system installer, subject to user confirmation.

## Files, signatures and warnings

Compare the output with the matching entry in the release's `SHA256SUMS`. Stop on mismatch. A matching digest identifies the file and cannot rule out malware.

```powershell
Get-FileHash .\FloatingMic-Windows.zip -Algorithm SHA256
Get-FileHash .\FloatingMic-3.8.3.apk -Algorithm SHA256
```

With Android SDK build tools, use `apksigner verify --print-certs FloatingMic-3.8.3.apk` to check the signer separately. Release certificate SHA-256 fingerprints:

```
v3.2 through v3.8.3: 807df3baf0df05b9135c3d1215a447f0d7d1adeea9e30a62cd019e0cb2a27482
v3.1: 0d3080029b1c77ada6051606f20383c51b3a7c3c8958e4bffced2113db6179a2
```

The signing key changed in 3.2. Before removing a pre-3.2 installation, record your settings. Local builds are debug-signed by default. The 3.8.3 Android updater checks the release digest, size, package name, version and current signer before offering the APK to Android. Windows uses PowerShell for the requested update and verifies GitHub's SHA-256 before extracting the archive. The Windows executable is unsigned. UI Automation and Win32 input provide direct insertion on Windows.

Optional model downloads follow HTTPS redirects on allowed Hugging Face domains. Both apps check size and SHA-256 against the bundled [catalog](android/assets/packs.json) for downloads and imports. Keep the application directory writable only by trusted users.

Stop installation when a security product reports a harmful application. A reputation warning may appear for a new or unsigned build. See [Play Protect developer guidance](https://developers.google.com/android/play-protect/warning-dev-guidance) and [SmartScreen reputation](https://learn.microsoft.com/en-us/windows/apps/package-and-deploy/smartscreen-reputation). Keep protections enabled.

## Reporting

Open a [repository issue](https://github.com/Miladmi1994/FloatingMic/issues) with the version, operating system, warning and file hash. Leave exploit details, personal text and recordings out of public reports. Use the support contact on the Cafe Bazaar listing for private details.
