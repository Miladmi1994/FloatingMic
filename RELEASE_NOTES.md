## میکروفون شناور ۳٫۸٫۳ برای اندروید و ویندوز

**نسخهٔ اصلاحی ۳٫۸٫۳:** رفع کامل مشکلات اعداد، شماره تلفن و شماره کارت، حذف نقطهٔ خودکار آخر جمله‌ها، رفع کلمهٔ اضافهٔ `Message` در تایپ پیوستهٔ اندروید و مجموعهٔ اصلاحات پایداری و کارایی در هر دو پلتفرم.

### اصلاحات ۳٫۸٫۳

- **اعداد، شماره تلفن و شماره کارت:** پشتیبانی از ترکیبات نیم‌فاصله‌دار و «و» چسبیده (مثل «بیست‌وپنج هزار تومان» ← «۲۵٬۰۰۰ تومان»، «هزاروچهارصدوچهار» ← «۱۴۰۴»)، تلفظ‌های محاوره‌ای (`پونصد`، `چارصد`، `هفصد`، `شیشصد`، `سی صد`، `و ربع`)، دقیقه با صفر پیشرو («ساعت هشت و صفر پنج» ← «۸:۰۵»)، شماره موبایل و تلفن ثابت ایران با مکث و ویرگول (`۰۹۱۲ ۳۴۵ ۶۷۸۹`، `۰۲۱ ۸۸۷۷ ۶۶۵۵`)، و شماره کارت ۱۶رقمی در الگوهای ۴×۴، ۸×۲، ۱۶×۱، ترکیبی و ۴رقمی گفتاری.
- **حذف نقطهٔ خودکار آخر جمله‌ها:** نقطه‌های خودکار اضافه شده توسط TinyASR حذف می‌شوند، اما فرمان‌های صوتی صریح («نقطه»، `period`، `full stop`)، اعداد اعشاری (`۳.۵`)، سه‌نقطه (`...`) و شناسه‌های فنی (`v3.7`، `example.com`) حفظ می‌شوند. تشخیص لحن سوالی/تعجبی در انتهای جمله همچنان فعال است.
- **رفع کلمهٔ اضافهٔ `Message` در تایپ پیوسته (اندروید):** پس از ارسال پیام در تلگرام (مخصوصاً روی Samsung/One UI)، وقتی کادر متن `Message` را با کرسر در انتها برمی‌گرداند، دیگر به ابتدای پیام‌های بعدی و ایموجی‌ها چسبانده نمی‌شود.
- **پایداری اندروید:** پیشگیری از کرش `ForegroundService` روی اندروید ۱۴+ (`START_NOT_STICKY` و بررسی مجوز قبل از `startForeground`)، اصلاح ترتیب توقف `AudioRecord`، ریست `origBase` هنگام لغو پیام دوم در تایپ پیوسته، بازیابی نود در `cancelLiveInternal()`، بهبود آپدیتر (مقابله با تداخل دانلود/لغو، استفاده از `GET_SIGNING_CERTIFICATES` و پشتیبانی از ریلیزهای چندپلتفرمی)، کش کردن ماژول WASM، و حذف ~۲٬۰۶۰ خط کد مرده و واگرای جاوا.
- **پایداری و کارایی ویندوز:** افزودن `SetCapture`/`ReleaseCapture` برای جلوگیری از گیرکردن درگ دکمهٔ شناور، ارسال `Shift+Enter` برای خط جدید در اپ‌های غیر-Win32، رفع race ناهمگام `SendInput` با poll کوتاه و `retry`، نوشتن atomic فایل تنظیمات، پاکسازی پوشه‌های موقت `.update-*` پس از لغو آپدیت، اصلاح `hwndOwner`/COM در دیالوگ انتخاب فایل، حذف `<script>` بلاک‌شده توسط CSP، متوقف کردن حلقهٔ `requestAnimationFrame` در WebView مخفی و بهبود دسترسی‌پذیری تنظیمات.

### ارتقا از ۳٫۸٫۲ یا ۳٫۸٫۱

- **اندروید ۸+:** در «تنظیمات» به‌روزرسانی را بررسی و نصب کن، یا `FloatingMic-3.8.3.apk` را روی نسخهٔ رسمی قبلی نصب کن. حذف نسخهٔ قبلی لازم نیست؛ امضای رسمی از ۳٫۲ ثابت مانده و تنظیمات و بسته‌های زبان حفظ می‌شوند.
- **ویندوز ۱۰ و ۱۱، x64:** از برنامهٔ قبلی کنار ساعت خارج شو و `FloatingMic-Windows.zip` را در پوشه‌ای تازه باز کن (یا از به‌روزرسانی داخلی تنظیمات استفاده کن). WebView2 لازم است و فایل اجرایی امضای Authenticode ندارد.

هش فایل‌ها را با `SHA256SUMS` مقایسه کن. اگر ابزار امنیتی هشدار بدافزار داد نصب را متوقف کن. [امنیت و مجوزها](https://github.com/Miladmi1994/FloatingMic/blob/v3.8.3/SECURITY.md)

### FloatingMic 3.8.3

**3.8.3 release (Android & Windows):** overhauls spoken numbers, phone numbers, and bank cards; removes automatic trailing periods while preserving explicit commands; fixes the Android continuous-typing `"Message"` prefix bug; and applies full audit fixes across both platforms.

- **Numbers, phones & bank cards:** supports ZWNJ and glued-`و` compounds (`بیست‌وپنج هزار تومان` → `۲۵٬۰۰۰ تومان`, `هزاروچهارصدوچهار` → `۱۴۰۴`), colloquial Persian forms (`پونصد`, `چارصد`, `هفصد`, `شیشصد`, `سی صد`, `و ربع`), leading-zero minutes (`ساعت هشت و صفر پنج` → `ساعت ۸:۰۵`), Iranian mobile/landline numbers across commas/pauses (`۰۹۱۲ ۳۴۵ ۶۷۸۹`, `۰۲۱ ۸۸۷۷ ۶۶۵۵`), and 16-digit bank cards in 4×4, 8×2, 16×1, mixed, and spoken 4-digit patterns.
- **No automatic trailing periods:** strips TinyASR-added sentence-ending periods while preserving explicit `نقطه`/`period`/`full stop` commands, decimals (`3.14`, `۳.۵`), ellipses (`...`), and technical tokens (`v3.7`, `example.com`). Final question/exclamation tone detection still runs.
- **Android continuous-typing `"Message"` fix:** placeholder text exposed with the caret at the end after Send on Telegram/One UI is treated as empty while expecting a blank field, preventing `"Message "` from leaking onto subsequent messages or emoji.
- **Android stability:** prevents Android 14+ foreground-service crashes (`START_NOT_STICKY` + permission guard + `stopSelf()`), fixes `AudioRecord` stop order, resets `origBase` on next message so cancelling message 2 keeps the field empty, restores node re-acquisition in `cancelLiveInternal()`, hardens the updater (sequence-isolated downloads, `GET_SIGNING_CERTIFICATES` on API 28+, multi-platform release lookup, safe `moveReplace`), caches compiled WASM in `engine.html`/`lid.js`, and removes ~2,060 lines of dead/diverged Java text classes.
- **Windows stability & performance:** adds `SetCapture`/`ReleaseCapture` to prevent stuck drags on the 34×34 floating button, sends `Shift+Enter` for `\n` in non-Win32 editors, fixes async `SendInput` vs snapshot race with bounded polling and retry, writes `settings.json` atomically, cleans up `.update-*` staging directories on cancel, fixes file-dialog `hwndOwner`/COM initialization, removes CSP-blocked inline script, stops idle `requestAnimationFrame` in the hidden engine WebView, and improves settings accessibility.

**Upgrade:** install `FloatingMic-3.8.3.apk` over the signed release on Android (certificate unchanged since 3.2; settings and language packs preserved) or extract `FloatingMic-Windows.zip` on Windows 10/11 x64 (or update from Settings). Verify `SHA256SUMS`. Windows binary is unsigned. Stop if security software reports malware.

**Testing note:** Node suite 376/376, Android JVM suites (`LogicTest` 328/328, `PlatformTest` 17/17), and Rust unit suite 12/12 passed; Android APK signature verified against the v3.2 release certificate.

---

## میکروفون شناور ۳٫۸٫۲ برای اندروید

**نسخهٔ اصلاحی ۳٫۸٫۲:** قرص ضبط حالا موج ریکوردری دارد، دیکته دقیقاً سر جای کرسر می‌نشیند و ویرایش دستی یا اینتر وسط دیکته دیگر تایپ را متوقف نمی‌کند.

### اصلاحات ۳٫۸٫۲

- **موج ریکوردری:** قرص ضبط با ۱۲ میلهٔ موج زنده از دامنهٔ واقعی صدا حرکت می‌کند؛ مشکی‌وسفید، در هر دو تم و هر دو سمت لبه.
- **کرسر وسط متن:** دیکته دیگر همیشه به آخر متن اضافه نمی‌شود؛ در حالت درج بین متن می‌نشیند و در حالت جایگزینی از کرسر تا آخر را عوض می‌کند. متن انتخاب‌شده هم همان‌جا جایگزین می‌شود.
- **ویرایش دستی وسط دیکته:** اگر وسط ضبط کلمه‌ای را دستی پاک یا اصلاح کنی، تایپ از کرسر خودت ادامه پیدا می‌کند و اصلاحت بازنویسی نمی‌شود.
- **اینتر دستی وسط دیکته:** رفتن به پاراگراف جدید وسط ضبط دیگر تایپ را نمی‌کشد؛ ادامه در پاراگراف تازه نوشته می‌شود.

### ارتقا از ۳٫۸٫۱

- **اندروید ۸+:** در «تنظیمات» به‌روزرسانی را بررسی و نصب کن، یا `FloatingMic-3.8.2.apk` را روی نسخهٔ رسمی ۳٫۸٫۱ نصب کن. حذف نسخهٔ قبلی لازم نیست؛ امضای رسمی از ۳٫۲ ثابت مانده و تنظیمات و بسته‌های زبان حفظ می‌شوند.
- **ویندوز:** در این نسخه تغییری ندارد؛ همان `FloatingMic-Windows.zip` انتشار ۳٫۸٫۱ معتبر است.

هش فایل‌ها را با `SHA256SUMS` مقایسه کن. اگر ابزار امنیتی هشدار بدافزار داد نصب را متوقف کن. [امنیت و مجوزها](https://github.com/Miladmi1994/FloatingMic/blob/v3.8.2/SECURITY.md)

### FloatingMic 3.8.2

**3.8.2 hotfix (Android):** recorder-style waveform on the recording pill, dictation now lands at the cursor instead of always appending at the end, and manual edits or Enter mid-dictation no longer kill typing.

- **Waveform:** the recording pill shows 12 live bars driven by real microphone level, black/white, both themes and both screen edges.
- **Mid-text cursor:** dictation inserts between text in insert mode and replaces from the cursor in replace mode; a selection is replaced in place.
- **Manual edit mid-dictation:** deleting or correcting a word by hand while recording rebases the session to your cursor; typing continues and your correction is never overwritten.
- **Manual Enter mid-dictation:** starting a new paragraph while recording no longer stops typing; dictation continues in the new paragraph.

**Upgrade from 3.8.1:** use Check for updates in Settings, or install `FloatingMic-3.8.2.apk` over the signed 3.8.1 release. No uninstall needed; the official signing certificate is unchanged since 3.2 and settings and language packs are preserved. Windows is unchanged in this release; the 3.8.1 `FloatingMic-Windows.zip` remains current. Check `SHA256SUMS`. Stop if your security software reports malware.

**Testing note:** Android logic suite 475/475 (27 new cursor/manual-edit scenarios) and Windows suite 329/329 passed; the APK was built and signature-verified. Physical Android device testing remains recommended.

---

## میکروفون شناور ۳٫۸٫۱ برای اندروید و ویندوز

**نسخهٔ اصلاحی ۳٫۸٫۱:** این نسخه مشکل تایپ پیوسته و متن راهنمای کادر را برطرف می‌کند و مطمئن می‌شود پردازش جدید اعداد و کارت پس از به‌روزرسانی بارگذاری شود.

### اصلاحات ۳٫۸٫۱

- **رفع کلمهٔ اضافهٔ «Message»:** متن راهنمای کادر پیام (مثل `Message`، `پیام` یا `Type a message`) وقتی کادر خالی است دیگر وارد متن دیکته نمی‌شود. متن واقعی کاربر که با راهنمای کادر برابر است حفظ می‌شود.
- **رفع تایپ پیوسته:** پس از ارسال پیام یا خالی‌شدن کادر، برنامه دوباره کادر را خالی تشخیص می‌دهد، پیام بعدی را از صفر شروع می‌کند و زمان‌سنج و متن پیام قبلی را ریست می‌کند؛ دیگر لازم نیست ضبط را دستی متوقف و دوباره شروع کنی.
- **رفع کش شدن اعداد و کارت:** WebView اندروید و WebView2 ویندوز دیگر نسخهٔ قدیمی `dictation.js` را از کش پس از به‌روزرسانی اجرا نمی‌کنند. به همین دلیل ممکن بود نسخهٔ ۳٫۸ با وجود نصب شدن، اعداد و شمارهٔ کارت را با کد قبلی پردازش کند. حالا کش پاک/غیرفعال می‌شود و آدرس موتور هم نسخه‌دار است.
- **گسترش تشخیص کارت:** عبارت‌هایی مثل «شماره کارت من اینه»، «شماره کارت بانکی من اینه» و `card number is` هم پشتیبانی می‌شوند.

### ویژگی‌های نسخهٔ ۳٫۸ که حفظ شده‌اند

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

### ارتقا از ۳٫۸ یا ۳٫۷

- **اندروید ۸+:** در «تنظیمات» به‌روزرسانی را بررسی و نصب کن، یا `FloatingMic-3.8.1.apk` را روی نسخهٔ رسمی ۳٫۸ یا ۳٫۷ نصب کن. حذف نسخهٔ قبلی لازم نیست و امضای رسمی قبلی حفظ شده است. پس از نصب، کش موتور پاک می‌شود.
- **ویندوز ۱۰ و ۱۱، x64:** از منوی کنار ساعت «تنظیمات» را باز کن و به‌روزرسانی را نصب کن؛ یا از برنامه خارج شو و `FloatingMic-Windows.zip` را در پوشه‌ای تازه استخراج کن. WebView2 لازم است و تنظیمات و مدل‌ها در `%APPDATA%\FloatingMic` می‌مانند.

هش فایل‌ها را با `SHA256SUMS` مقایسه کن. فایل اجرایی ویندوز امضای Authenticode ندارد. اگر ابزار امنیتی هشدار بدافزار داد نصب را متوقف کن. [امنیت و مجوزها](https://github.com/Miladmi1994/FloatingMic/blob/v3.8.1/SECURITY.md)

### FloatingMic 3.8.1

**3.8.1 hotfix:** fixes continuous typing and the extra "Message" placeholder text, and makes sure the new number/card pipeline is loaded after updating.

- **No placeholder leak:** empty message fields that expose `Message`, `پیام` or `Type a message` as accessible text no longer add that word to dictation. Real user text is preserved.
- **Continuous typing restored:** after sending a message or clearing the field, the app detects the empty field again and starts the next message from zero with a fresh timer and decoder session.
- **Fresh number/card code after update:** Android WebView and Windows WebView2 no longer run a cached previous `dictation.js` after an update. The Android engine is cache-busted by version and all engine responses are no-store; Windows disables the WebView2 cache.
- **More card phrases:** "my card number is" / «شماره کارت من اینه» / «شماره کارت بانکی من اینه» are also recognized.

**Features retained from 3.8:** one Android 8+ APK and one portable Windows 10/11 x64 ZIP. Both include Persian. Installed language packs, models and settings are preserved. Get English (`en-fa`) or another pack under **Dictation → Manage language packs**. Speech recognition runs offline after downloading optional packs.

- Detect 16-digit cards from eight consecutive pairs even without the word "card", with support for "bank card", "my card number is", commas, pauses, newlines, "and", and ZWNJ. Short or extra chains are not completed.
- Preserve digits inside email addresses, URLs, versions and Latin technical tokens such as `user123@example.com`, `UTF-8` and `v3.7`, even with spoken-number conversion and elongated-word correction enabled. Independent numbers still follow the user's setting.
- Correct scaled decimals, amounts, hours and "one and a half" phrases while preserving leading zeroes and existing healthy behavior.
- Avoid false emoji and punctuation on ordinary sentences, keep `colon cancer` and whole-word glossary boundaries, and strip a custom emoji stop command from the final text.
- Adaptive noise-floor calibration for steady fan or cooler noise on both platforms. Recording stops after speech with a bounded delay, quiet speech is preserved, and the five-minute cap and idle behavior remain unchanged.
- Verify installed language packs by SHA-256 outside UI row rendering. A same-size damaged pack is shown as damaged with a clear re-download message. The Android APK keeps its official signing certificate.
- Shared custom white/black menus on both platforms for language selection, language packs and the Windows tray: rounded surfaces, check and background selection state, bounded scrolling, smart direction, keyboard and screen-reader support, RTL/LTR and immediate value updates. Default browser selects and raw system menus were removed.
- Android keeps real text that equals the field hint and appends dictation to it. The obsolete Electron path was removed while preserving the native Rust/WebView2 app and shared pipeline.

**Upgrade from 3.8 or 3.7:** use Check for updates in Settings, or install `FloatingMic-3.8.1.apk` over the signed release. On Windows, use the built-in updater in Settings or quit the tray app and extract the complete ZIP into a fresh folder. Existing preferences and models remain. Check `SHA256SUMS`. Windows requires WebView2 and the executable is unsigned. Stop if your security software reports malware.

**Testing note:** automated Node/JVM/Rust suites and practical Windows WebView2, WinForms and WPF checks passed. The Android UI fixes were compiled and logic-tested; physical Android device testing remains recommended.
