## میکروفون شناور ۳٫۷ برای اندروید و ویندوز

**فارسی داخل هر دو برنامه است.** برای انگلیسی در «گفتار ← مدیریت و دانلود زبان‌ها» بستهٔ `en-fa` را بگیر و سپس انگلیسی را انتخاب کن. ۳۷ بستهٔ گفتار و مدل تشخیص زبان `tinylid` مستقیماً از Hugging Face دریافت می‌شوند. دیکته پس از نصب آفلاین است.

- جست‌وجوی زبان، نمایش حجم و پیشرفت، مکث و ادامه، لغو، حذف، نصب دوباره، محدودیت Wi-Fi و ورود فایل رسمی با بررسی SHA-256.
- تشخیص خودکار آزمایشی: یک زبان نصب‌شده برای هر پیام، با بازگشت به فارسی. برای گفتار کوتاه و ترکیبی انتخاب دستی را امتحان کن.
- سه حالت درج با پیش‌نمایش: جایگزینی تا پایان، درج بین متن و افزودن به آخر. برای دیدن تفاوت، کرسر را وسط جمله بگذار. دو حالت اول فقط محدودهٔ انتخاب‌شده را جایگزین می‌کنند.
- تایپ پیوسته پس از خالی شدن همان کادر، تا پنج دقیقه برای هر پیام. بهبود لغو و جلوگیری از تغییر متن پس از ویرایش دستی.
- بهبود اعداد فارسی و انگلیسی، شماره‌ها، ساعت، مبلغ، ایموجی، علائم و واژه‌نامه. فرمان‌های ویرایش اختیاری‌اند؛ هنگام مکث میکروفون روشن است و «پیام بعدی» فقط خط جدید می‌سازد.

### ارتقا از ۳٫۶ را دستی انجام بده

- **اندروید ۸+:** `FloatingMic-3.7.apk` را بدون حذف نسخهٔ رسمی قبلی نصب کن. امضای قبلی حفظ شده است.
- **ویندوز ۱۰ و ۱۱، x64:** از برنامه کنار ساعت خارج شو، `FloatingMic-Windows.zip` را در پوشه‌ای تازه استخراج کن و `FloatingMic.exe` را اجرا کن. WebView2 لازم است. تنظیمات در `%APPDATA%\FloatingMic` می‌مانند.

به‌روزرسان ۳٫۶ به نام قدیمی APK و وجود مدل انگلیسی در ZIP وابسته است. اگر انگلیسی استفاده می‌کردی، یک بار آن را از داخل برنامه بگیر. هش فایل را با `SHA256SUMS` مقایسه کن. فایل اجرایی ویندوز امضای Authenticode ندارد. اگر سیستم هشدار بدافزار داد نصب را متوقف کن. [امنیت و مجوزها](https://github.com/Miladmi1994/FloatingMic/blob/v3.7/SECURITY.md)

### FloatingMic 3.7

One Android 8+ APK and one portable Windows 10/11 x64 ZIP. Both include Persian. Get English (`en-fa`) or another pack under **Dictation → Manage language packs**, then select your language. Downloads come directly from Hugging Face. Optional TinyLID picks one language per message. Speech recognition runs offline. New features include three insertion modes with a preview, improved continuous typing, spoken numbers, emoji counts and optional voice edits. Pause keeps the microphone active. Next inserts a newline.

**Upgrade manually from 3.6** because its updater expects the previous filenames or bundled English data. Install the APK over the signed release, or quit the Windows tray app and extract the complete ZIP into a new folder. English requires a one-time download. Check `SHA256SUMS`. Windows requires WebView2 and the executable is unsigned. Stop if your security software reports malware.
