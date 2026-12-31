## میکروفون شناور ۳٫۸ برای اندروید و ویندوز

**فارسی داخل هر دو برنامه است.** بسته‌های زبان نصب‌شده، تنظیمات و مدل‌ها هنگام ارتقا حفظ می‌شوند. برای انگلیسی یا زبان دیگر، بستهٔ `en-fa` یا بستهٔ دلخواه را از «گفتار ← مدیریت و دانلود زبان‌ها» بگیر. دیکته پس از نصب آفلاین است.

- **تشخیص کارت:** هشت جفت عددی متوالی، حتی بدون گفتن «کارت»، به شمارهٔ ۱۶رقمی گروه‌بندی می‌شوند. «کارت بانکی»، «شماره کارتم اینه»، کاما، نقطه، مکث، خط جدید، «و» و نیم‌فاصله پشتیبانی می‌شوند. مثال: «شصت و سه، هفتاد و هفت، دوازده، سی و چهار، پنجاه و شش، هفتاد و هشت، نود، صفر پنج» ← «۶۳۷۷ ۱۲۳۴ ۵۶۷۸ ۹۰۰۵». زنجیره‌های کوتاه‌تر یا اضافه حدس زده نمی‌شوند.
- **حفاظت از متن فنی و اعداد:** ارقام ایمیل، نشانی اینترنتی، کد، نسخه و توکن‌های لاتین مثل `user123@example.com`، `UTF-8` و `v3.7` تغییر نمی‌کنند؛ حتی وقتی تبدیل اعداد یا اصلاح کشیدگی روشن است. ارقام مستقل طبق تنظیم کاربر تبدیل می‌شوند.
- **مبلغ، ساعت و اعشار:** «سه ممیز پنج میلیون تومان» ← «۳٬۵۰۰٬۰۰۰ تومان»، «دو و نیم میلیون» ← «۲٬۵۰۰٬۰۰۰»، «پنج صد تومان» ← «۵۰۰ تومان» و «ساعت هشت سی» ← «۸:۳۰». «یک و نیم ساعت»، «یک میلیون و پانصد هزار تومان» و «سه ممیز صفر پنج» درست می‌مانند.
- **ایموجی، نگارش و فرمان توقف:** «یک ماه گذشت»، «دو چشم دارد» و «سه. قلب من» ایموجی ناخواسته نمی‌گیرند. `colon cancer` و «با گ شروع میشه» دست‌نخورده می‌مانند و «چه میشه» و «وای فای قطعه» اشتباه علامت‌گذاری نمی‌شوند. فرمان توقف سفارشی با ایموجی یا علامت انتهایی شناخته می‌شود و خود فرمان و ایموجی وارد متن نهایی نمی‌شوند.
- **توقف مطمئن در نویز:** نویز ثابت فن یا کولر دیگر ضبط را بی‌پایان باز نمی‌گذارد. پس از دریافت متن و تأخیر کوتاه، ضبط قطع می‌شود؛ گفتار آرام اشتباه قطع نمی‌شود و رفتار سکوت کامل حفظ شده است. سقف پنج‌دقیقه‌ای و مصرف بیکار تغییر نکرده‌اند.
- **بسته‌های سالم و پیام روشن:** بستهٔ هم‌اندازهٔ خراب با SHA-256 شناسایی می‌شود، نصب‌شده نمایش داده نمی‌شود و پیام دانلود مجدد می‌دهد. نسخهٔ اندروید همچنان با همان گواهی و کلید رسمی امضا شده است.
- **منوهای تازه:** فهرست زبان، مدیریت بسته‌ها و منوی سینی ویندوز با منوهای سفید و مشکی، گوشه‌های گرد، انتخاب با تیک و زمینه، اسکرول محدود، جهت هوشمند و پشتیبانی صفحه‌کلید، RTL و LTR بازطراحی شدند. انتخاب‌گرهای خام مرورگر و منوی خام سیستم حذف شدند.
- **درج در کادرهای دارای hint:** در اندروید متن واقعی که با متن راهنمای کادر برابر است پاک نمی‌شود و دیکته به آن اضافه می‌شود.
- **ویندوز بومی:** مسیر قدیمی Electron حذف شد و باینری بومی Rust، WebView2 و درج مستقیم حفظ شدند.

### ارتقا از ۳٫۷

- **اندروید ۸+:** در «تنظیمات» به‌روزرسانی را بررسی و نصب کن، یا `FloatingMic-3.8.apk` را روی نسخهٔ رسمی ۳٫۷ نصب کن. حذف نسخهٔ قبلی لازم نیست و امضای رسمی قبلی حفظ شده است.
- **ویندوز ۱۰ و ۱۱، x64:** از منوی کنار ساعت «تنظیمات» را باز کن و به‌روزرسانی را نصب کن؛ یا از برنامه خارج شو و `FloatingMic-Windows.zip` را در پوشه‌ای تازه استخراج کن. WebView2 لازم است و تنظیمات و مدل‌ها در `%APPDATA%\FloatingMic` می‌مانند.

هش فایل‌ها را با `SHA256SUMS` مقایسه کن. فایل اجرایی ویندوز امضای Authenticode ندارد. اگر ابزار امنیتی هشدار بدافزار داد نصب را متوقف کن. [امنیت و مجوزها](https://github.com/Miladmi1994/FloatingMic/blob/v3.8/SECURITY.md)

### FloatingMic 3.8

One Android 8+ APK and one portable Windows 10/11 x64 ZIP. Both include Persian. Installed language packs, models and settings are preserved. Get English (`en-fa`) or another pack under **Dictation → Manage language packs**. Speech recognition runs offline after downloading optional packs.

- Detect 16-digit cards from eight consecutive pairs even without the word "card", with support for "bank card", "my card number is", commas, pauses, newlines, "and", and ZWNJ. Short or extra chains are not completed.
- Preserve digits inside email addresses, URLs, versions and Latin technical tokens such as `user123@example.com`, `UTF-8` and `v3.7`, even with spoken-number conversion and elongated-word correction enabled. Independent numbers still follow the user's setting.
- Correct scaled decimals, amounts, hours and "one and a half" phrases while preserving leading zeroes and existing healthy behavior.
- Avoid false emoji and punctuation on ordinary sentences, keep `colon cancer` and whole-word glossary boundaries, and strip a custom emoji stop command from the final text.
- Adaptive noise-floor calibration for steady fan or cooler noise on both platforms. Recording stops after speech with a bounded delay, quiet speech is preserved, and the five-minute cap and idle behavior remain unchanged.
- Verify installed language packs by SHA-256 outside UI row rendering. A same-size damaged pack is shown as damaged with a clear re-download message. The Android APK keeps its official signing certificate.
- Shared custom white/black menus on both platforms for language selection, language packs and the Windows tray: rounded surfaces, check and background selection state, bounded scrolling, smart direction, keyboard and screen-reader support, RTL/LTR and immediate value updates. Default browser selects and raw system menus were removed.
- Android keeps real text that equals the field hint and appends dictation to it. The obsolete Electron path was removed while preserving the native Rust/WebView2 app and shared pipeline.

**Upgrade from 3.7:** use Check for updates in Settings, or install `FloatingMic-3.8.apk` over the signed 3.7 APK. On Windows, use the built-in updater in Settings or quit the tray app and extract the complete ZIP into a fresh folder. Existing preferences and models remain. Check `SHA256SUMS`. Windows requires WebView2 and the executable is unsigned. Stop if your security software reports malware.

**Testing note:** automated Node/JVM/Rust suites and practical Windows WebView2, WinForms and WPF checks passed. The new Android UI was compiled and logic-tested but was not exercised on a physical Android device before this release.
