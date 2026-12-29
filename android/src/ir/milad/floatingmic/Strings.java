package ir.milad.floatingmic;

/**
 * Every user-facing string, Persian and English. Pure Java (no Android
 * imports) so the table is unit-testable and shared by the settings
 * screen, the overlay toasts/notification and the island capsule.
 *
 * Usage: {@code Strings.of(ThemePrefs.uiLang(context)).startButton}
 */
final class Strings {

    final boolean fa; // true = Persian (RTL), false = English (LTR)

    private Strings(boolean fa) {
        this.fa = fa;
    }

    static Strings of(String lang) {
        return new Strings(!"en".equals(lang));
    }

    // ---- settings screen ----
    String appName() { return fa ? "میکروفون شناور" : "Floating Mic"; }
    String offline() { return fa ? "آفلاین" : "Offline"; }
    String tagline() {
        return fa
                ? "گفتار را همان لحظه که حرف می‌زنی، سر جای کرسر تایپ می‌کند. روی خود گوشی، بدون اینترنت."
                : "Types as you speak, right at the cursor. On-device, no internet.";
    }

    String sectionLanguage() { return fa ? "زبان" : "Language"; }
    String uiLanguage() { return fa ? "زبان برنامه" : "App language"; }
    String uiLanguageSub() {
        return fa ? "زبان همین صفحه و پیام‌ها" : "Language of this screen and messages";
    }
    String dictationLanguage() { return fa ? "زبان گفتار" : "Dictation language"; }
    String dictationLanguageSub() {
        return fa
                ? "مدل تبدیل صدا به متن؛ هر دو مدل داخل برنامه‌اند"
                : "Speech-to-text model; both models are built in";
    }
    String persian() { return fa ? "فارسی" : "Persian"; }
    String english() { return fa ? "انگلیسی" : "English"; }

    String sectionInsert() { return fa ? "درج متن" : "Text insertion"; }
    String insertMode() {
        return fa ? "کرسر وسط متن باشد" : "Cursor in the middle of text";
    }
    String insertModeSub() {
        return fa
                ? "جایگزینی تا پایان: از کرسر تا آخر متن با گفته‌ات عوض می‌شود؛ درج بین متن: گفته‌ات وسط متن می‌نشیند و بقیه می‌ماند. متن انتخاب‌شده در هر دو حالت جایگزین می‌شود"
                : "Replace to end: dictation replaces from the cursor to the end; Insert in place: it goes in at the cursor and the rest stays. Selected text is replaced in both modes";
    }
    String modeReplaceToEnd() { return fa ? "جایگزینی تا پایان" : "Replace to end"; }
    String modeInsert() { return fa ? "درج بین متن" : "Insert in place"; }

    String sectionStyle() { return fa ? "دکمهٔ شناور" : "Floating button"; }
    String themeEdge() { return fa ? "زبانهٔ لبهٔ صفحه" : "Edge tab"; }
    String themeEdgeSub() {
        return fa
                ? "باریک و سیاه‌وسفید؛ موقع ضبط نقطهٔ قرمز و زمان‌سنج"
                : "Slim black-and-white tab; red dot and timer while recording";
    }
    String themeIsland() { return fa ? "جزیرهٔ پویا" : "Dynamic island"; }
    String themeIslandSub() {
        return fa
                ? "کپسول بالای صفحه؛ موقع ضبط موج صدا و زمان‌سنج"
                : "Capsule at the top; voice waveform and timer while recording";
    }

    String sectionPermissions() { return fa ? "مجوزها" : "Permissions"; }
    String permMic() { return fa ? "میکروفون و اعلان" : "Microphone & notifications"; }
    String permMicSub() {
        return fa ? "برای ضبط صدا و اعلان فعال‌بودن" : "To record audio and show the active notice";
    }
    String permOverlay() { return fa ? "نمایش روی برنامه‌های دیگر" : "Display over other apps"; }
    String permOverlaySub() {
        return fa ? "برای دیده‌شدن دکمه روی همهٔ برنامه‌ها" : "So the button floats over every app";
    }
    String permInsert() { return fa ? "درج متن (دسترسی‌پذیری)" : "Insert text (accessibility)"; }
    String permInsertSub() {
        return fa ? "برای نوشتن متن در کادر فعال" : "To type the transcript into the focused field";
    }
    String granted() { return fa ? "فعال" : "On"; }
    String needed() { return fa ? "لازم است" : "Needed"; }

    String startButton() { return fa ? "شروع دکمهٔ شناور" : "Start floating button"; }
    String stopButton() { return fa ? "توقف دکمهٔ شناور" : "Stop floating button"; }
    String running() { return fa ? "دکمهٔ شناور روشن است" : "Floating button is on"; }
    String stopped() { return fa ? "دکمهٔ شناور خاموش شد" : "Floating button turned off"; }
    String startedHint() {
        return fa ? "زبانهٔ شناور روشن شد؛ لبهٔ صفحه را ببین"
                : "Floating tab is on — look at the screen edge";
    }
    String needMicFirst() { return fa ? "اول مجوز میکروفون را بده" : "Allow microphone access first"; }
    String needOverlayFirst() {
        return fa ? "اول مجوز نمایش روی برنامه‌ها را بده" : "Allow display over other apps first";
    }

    String helpTitle() { return fa ? "راهنما" : "How it works"; }
    String helpBody() {
        if (fa) {
            return "• در هر برنامه‌ای داخل کادر متن بزن، بعد روی زبانهٔ باریک لبهٔ صفحه بزن و حرف بزن؛ کلمه‌ها همان لحظه سر جای کرسر تایپ می‌شوند و برای پایان دوباره بزن.\n"
                    + "• اگر بخشی از متن را انتخاب کرده باشی، گفته‌ات جای همان بخش می‌نشیند. اگر کرسر را وسط متن برگردانده باشی، پیش‌فرض از کرسر تا آخر متن جایگزین می‌شود؛ از تنظیمات «درج متن» می‌توانی «درج بین متن» را انتخاب کنی.\n"
                    + "• ایموجی صوتی، فارسی و انگلیسی: «سه تا ایموجی خنده» یا “three laughing emojis” ← 😂😂😂؛ «دو تا قلب» یا “two hearts” ← ❤️❤️.\n"
                    + "• علائم نگارشی صوتی: «علامت سوال» ؟، «علامت تعجب» !، «ویرگول» ،، «نقطه ویرگول» ؛، «دو نقطه» :، «سه نقطه» …، «پرانتز باز/بسته»، «گیومه»، «خط تیره»، «خط جدید»، «پاراگراف جدید» و در پایان جمله «نقطه» .؛ انگلیسی هم: question mark, exclamation point, comma, period و…\n"
                    + "• لحن جمله خودکار فهمیده می‌شود: جملهٔ سوالی (آیا…، چرا…، چطور…) با ؟ و تعجبی (چه قشنگه، وای، آفرین) با ! تمام می‌شود، اگر خودت علامتی نگفته باشی.\n"
                    + "• نگه‌داشتن زبانه آن را بدون ضبط باز می‌کند؛ نگه‌داشتن هنگام ضبط، ضبط را لغو می‌کند.\n"
                    + "• زبانه را بکش تا جایش عوض شود؛ به سمت دیگر صفحه بکش تا لبه‌اش عوض شود.\n"
                    + "• مدل فقط هنگام ضبط بارگذاری و بعد از تبدیل متن از حافظه خارج می‌شود؛ در حالت بیکار هیچ انیمیشن و تایمری اجرا نمی‌شود.\n"
                    + "• اگر کادر متنی فعال پیدا نشود، متن در حافظه کپی می‌شود تا خودت بچسبانی.\n"
                    + "• پایان ضبط با صدا: در آخر گفته‌ات بگو «تمام» (قابل تغییر در تنظیمات گفتار) تا ضبط خودش تمام شود؛ خود «تمام» نوشته نمی‌شود. کلمهٔ کشیده هم عادی نوشته می‌شود: «سلاااام» ← سلام.\n"
                    + "• اعلان ثابت را از تنظیمات «اعلان» می‌توانی کمینه/پنهان کنی؛ اندروید حذف کاملش را اجازه نمی‌دهد. اندازه، سمت، جای عمودی، تخت‌بودن و شفافیت زبانه هم در «دکمهٔ شناور» است.\n"
                    + "• در مرحلهٔ ۳، اگر گزینه خاکستری بود: تنظیمات ← برنامه‌ها ← میکروفون شناور ← ⋮ ← «اجازه تنظیمات محدودشده».";
        }
        return "• In any app, tap a text field, tap the slim tab at the screen edge, and speak. Words type live at the cursor; tap again to finish.\n"
                + "• If you selected some text first, your dictation replaces just that part. If you moved the cursor back into the text, dictation replaces from the cursor to the end by default; switch to “Insert in place” under Text insertion to keep the tail.\n"
                + "• Voice emoji, English and Persian: “three laughing emojis” or «سه تا ایموجی خنده» → 😂😂😂; “two hearts” or «دو تا قلب» → ❤️❤️.\n"
                + "• Voice punctuation: question mark ?, exclamation point !, comma ,, semicolon ;, colon :, ellipsis …, open/close parenthesis and quote, dash, new line, new paragraph, and period at the end of a sentence; Persian too: «علامت سوال» ؟، «ویرگول» ،، «خط جدید»…\n"
                + "• Sentence tone is detected: questions (why…, are you…) end with ? and exclamations (wow, what a day) with !, unless you dictated a mark yourself.\n"
                + "• Long-press the tab to expand it without recording; long-press while recording to cancel.\n"
                + "• Drag the tab to move it; drag it across the screen to switch edges.\n"
                + "• The model loads only while recording and leaves memory afterwards; idle means no animation and no timers.\n"
                + "• If no text field is focused, the transcript is copied so you can paste it.\n"
                + "• Stop by voice: end your dictation with “تمام” (changeable under Dictation) and recording stops by itself; the command is not written. Stretched words are normalized too: “soooo” → so.\n"
                + "• The persistent notification can be made minimal/hidden under Notification; Android does not allow removing it entirely. Tab size, side, vertical position, flat mode and transparency live under Floating button.\n"
                + "• If step 3 is greyed out: Settings → Apps → Floating Mic → ⋮ → “Allow restricted settings”.";
    }
    String footer() {
        return fa ? "صدا روی گوشی می‌ماند  •  TinyASR"
                : "Audio stays on your phone  •  TinyASR";
    }


    // ---- v3.0: edge button, dictation extras, notification, updates ----
    String sectionDictation() { return fa ? "گفتار" : "Dictation"; }
    String persianOnly() { return fa ? "فقط فارسی" : "Persian only"; }
    String persianOnlySub() {
        return fa ? "این نسخه فقط مدل فارسی دارد؛ حجم کمتر"
                : "This build ships the Persian model only; smaller download";
    }
    String faEnSub() {
        return fa ? "هر دو مدل فارسی و انگلیسی داخل برنامه‌اند"
                : "Both Persian and English models are built in";
    }
    String edgeSize() { return fa ? "اندازهٔ دکمهٔ لبه" : "Edge button size"; }
    String sizeSmall() { return fa ? "کوچک" : "Small"; }
    String sizeMedium() { return fa ? "متوسط" : "Medium"; }
    String sizeLarge() { return fa ? "بزرگ" : "Large"; }
    String edgeSide() { return fa ? "سمت صفحه" : "Screen side"; }
    String sideRight() { return fa ? "راست" : "Right"; }
    String sideLeft() { return fa ? "چپ" : "Left"; }
    String edgePosition() { return fa ? "جای عمودی" : "Vertical position"; }
    String flatTab() { return fa ? "زبانهٔ کاملاً تخت" : "Fully flat tab"; }
    String flatTabSub() {
        return fa ? "مستطیل چسبیده به لبه، بدون گوشهٔ گرد و برجستگی"
                : "Flush rectangle on the edge, no rounded corners or depth";
    }
    String edgeOpacity() { return fa ? "شفافیت دکمه" : "Button transparency"; }
    String opacityValue(int percent) {
        return fa ? faDigits(percent) + "٪" : percent + "%";
    }
    String autoStop() { return fa ? "توقف با فرمان صوتی" : "Stop by voice command"; }
    String autoStopSub() {
        return fa ? "وقتی در پایان گفته‌ات بگویی، ضبط خودش تمام می‌شود و خود فرمان نوشته نمی‌شود"
                : "Say it at the end of your dictation and recording stops; the command itself is not written";
    }
    String autoStopWord() { return fa ? "فرمان توقف" : "Stop command"; }
    String elongated() { return fa ? "اصلاح کلمه‌های کشیده" : "Fix stretched words"; }
    String elongatedSub() {
        return fa ? "«سلاااام» و «خووووب» به شکل عادی نوشته می‌شوند"
                : "“soooo” and «سلاااام» are written in their normal spelling";
    }
    String copyClipboard() { return fa ? "کپی در حافظه" : "Copy to clipboard"; }
    String copyClipboardSub() {
        return fa ? "متن نهایی علاوه بر درج، در حافظه هم کپی می‌شود؛ اگر کادر متنی نباشد هم از همین‌جا می‌چسبانی"
                : "The final text is also copied; if no text field is focused you paste it from there";
    }
    String sectionNotification() { return fa ? "اعلان" : "Notification"; }
    String notifMode() { return fa ? "اعلان ثابت" : "Persistent notification"; }
    String notifNormal() { return fa ? "معمولی" : "Normal"; }
    String notifMinimal() { return fa ? "کمینه" : "Minimal"; }
    String notifHidden() { return fa ? "پنهان" : "Hidden"; }
    String notifModeSub() {
        return fa
                ? "اندروید برای سرویس فعال اعلان می‌خواهد و کامل حذفش نمی‌کند؛ «کمینه/پنهان» آن را بی‌صدا و جمع‌وجور می‌کند و در تنظیمات سیستم هم می‌توانی کانالش را خاموش کنی"
                : "Android requires a notice for the running service and will not remove it entirely; Minimal/Hidden makes it silent and compact, and you can also turn its channel off in system settings";
    }
    String notifChannelSettings() { return fa ? "تنظیمات کانال اعلان" : "Notification channel settings"; }
    String notifAppSettings() { return fa ? "تنظیمات اعلان برنامه" : "App notification settings"; }
    String notifStopAction() { return fa ? "توقف" : "Stop"; }
    String sectionUpdate() { return fa ? "به‌روزرسانی" : "Updates"; }
    String updateCheck() { return fa ? "بررسی به‌روزرسانی" : "Check for updates"; }
    String updateSub(String version) {
        return fa ? "نسخهٔ فعلی " + version + "؛ فقط با زدن این دکمه به اینترنت وصل می‌شود، گفتار همیشه آفلاین است"
                : "Current version " + version + "; connects only when you tap, dictation stays offline";
    }
    String updateUrlLabel() { return fa ? "نشانی بررسی (GitHub Releases)" : "Update source (GitHub Releases)"; }
    String save() { return fa ? "ذخیره" : "Save"; }
    String saved() { return fa ? "ذخیره شد" : "Saved"; }
    String updateChecking() { return fa ? "در حال بررسی…" : "Checking…"; }
    String updateLatest(String v) {
        return fa ? "همین نسخهٔ آخر است (" + v + ")" : "You are on the latest version (" + v + ")";
    }
    String updateAvailable(String v) {
        return fa ? "نسخهٔ " + v + " آماده است" : "Version " + v + " is available";
    }
    String updateDownload() { return fa ? "دانلود و نصب" : "Download & install"; }
    String updateDownloading(int percent) {
        return fa ? "در حال دانلود… " + faDigits(percent) + "٪"
                : "Downloading… " + percent + "%";
    }
    String updateFailed(String err) {
        return fa ? "بررسی به‌روزرسانی نشد: " + err : "Update check failed: " + err;
    }
    String updateDownloaded() {
        return fa ? "دانلود شد؛ نصب را تأیید کن" : "Downloaded — confirm the install";
    }
    String updateNoApk() {
        return fa ? "در این انتشار فایل APK پیدا نشد" : "No APK asset found in this release";
    }
    String installPermission() {
        return fa ? "برای نصب، اجازهٔ «نصب برنامه‌های ناشناس» را به میکروفون شناور بده"
                : "Allow “install unknown apps” for Floating Mic to install the update";
    }
    String noFieldNoCopy() {
        return fa ? "کادر متنی پیدا نشد و کپی در حافظه خاموش است"
                : "No text field found and clipboard copy is off";
    }
    String versionLabel(String v, boolean faOnly) {
        return fa ? "نسخه " + v + (faOnly ? "  •  فارسی" : "  •  فارسی + English")
                : "Version " + v + (faOnly ? "  •  Persian" : "  •  Persian + English");
    }
    private static String faDigits(int n) {
        String s = String.valueOf(n);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            sb.append(c >= '0' && c <= '9' ? "۰۱۲۳۴۵۶۷۸۹".charAt(c - '0') : c);
        }
        return sb.toString();
    }

    // ---- overlay: notification, capsule, toasts ----
    String notifTitle() { return fa ? "میکروفون شناور فعال است" : "Floating Mic is active"; }
    String notifText() {
        return fa ? "روی زبانهٔ لبهٔ صفحه بزن و حرف بزن"
                : "Tap the tab at the screen edge and speak";
    }
    String tapToRecord() { return fa ? "برای ضبط بزن" : "Tap to record"; }
    String transcribing() { return fa ? "تبدیل به متن" : "Transcribing"; }
    String transcribingToast() {
        return fa ? "در حال تبدیل صدا به متن…" : "Transcribing…";
    }
    String inserted() { return fa ? "متن درج شد" : "Text inserted"; }
    String copied() { return fa ? "متن کپی شد" : "Text copied"; }
    String cancelled() { return fa ? "ضبط لغو شد" : "Recording cancelled"; }
    String noAudio() { return fa ? "صدایی ضبط نشد" : "No audio recorded"; }
    String noText() { return fa ? "متنی تشخیص داده نشد" : "No speech recognized"; }
    String micUnavailable() { return fa ? "میکروفون در دسترس نیست" : "Microphone unavailable"; }
    String micNotGranted() { return fa ? "مجوز میکروفون داده نشده است" : "Microphone permission not granted"; }
    String micFailed() { return fa ? "میکروفون راه نیفتاد" : "Microphone failed to start"; }
    String tooSlow() {
        return fa ? "تبدیل صدا خیلی طول کشید؛ دوباره تلاش کن"
                : "Transcription took too long; try again";
    }
    String engineNotReady(String err) {
        return fa ? "موتور تشخیص آماده نیست: " + err : "Speech engine not ready: " + err;
    }
    String engineError(String err) {
        return fa ? "خطا در تشخیص صدا: " + err : "Speech recognition error: " + err;
    }
}
