package ir.milad.floatingmic;

/** JVM unit tests for EmojiCommands + InsertLogic. Run: android/run-tests.sh */
public class LogicTest {

    private static int passed = 0, failed = 0;

    private static void eq(String label, Object expected, Object actual) {
        if (expected == null ? actual == null : expected.equals(actual)) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + label + "\n  expected: " + expected
                    + "\n  actual:   " + actual);
        }
    }

    private static void emoji(String in, String expected) {
        eq("emoji «" + in + "»", expected, EmojiCommands.apply(in));
    }

    private static void punct(String in, String expected) {
        eq("punct «" + in + "»", expected, PunctuationCommands.process(in, false));
    }

    private static void tone(String in, String expected) {
        eq("tone «" + in + "»", expected, PunctuationCommands.process(in, true));
    }

    public static void main(String[] args) {
        for(String phrase:new String[]{"یک ماه گذشت","دو چشم دارد","سه. قلب من","سه\nقلب من"}) emoji(phrase,phrase);
        emoji("دو تا چشم", "👀👀");
        punct("colon cancer", "colon cancer");
        tone("چه میشه", "چه میشه");
        tone("وای فای قطعه", "وای فای قطعه");
        eq("whole terms", "با گ شروع میشه", EnglishTerms.apply("با گ شروع میشه", ""));
        eq("stop and heart", "سلام", SpeechText.checkAutoStop("سلام تمام ❤️", "تمام").text);
        eq("custom stop", "سلام", SpeechText.checkAutoStop("سلام بس کن! 👩‍💻", "بس کن").text);
        eq("long acronyms", "ChatGPT و CI/CD روی GitHub", EnglishTerms.apply("چت جی پی تی و سی آی سی دی روی گیتهاب", ""));
        eq("suffixes", "API‌ها و pull request‌های من", EnglishTerms.apply("ایپی‌آی‌ها و پول ریکوست‌های من", ""));
        eq("exclude entire phrase", "گیت هاب و گیت‌هاب", EnglishTerms.apply("گیت هاب و گیت‌هاب", "-گیتهاب"));
        eq("ordinary words", "این کار را پیش ببر، راست میگی؟", EnglishTerms.apply("این کار را پیش ببر، راست میگی؟", ""));
        eq("domains", "Google Play و GitHub Actions، MRI", EnglishTerms.apply("گوگل پلی و گیت هاب اکشنز، ام آر آی", ""));
        eq("boundaries", "Git\nهاب، GH", EnglishTerms.apply("گیت\nهاب، گیت‌هاب", "گیتهاب=GH"));
        // --- emoji commands: counts, with/without ایموجی and تا ---
        emoji("سه تا ایموجی خنده", "😂😂😂");
        emoji("دو تا قلب", "❤️❤️");
        emoji("ایموجی آتیش", "🔥");
        emoji("چهار تا ایموجی گریه", "😭😭😭😭");
        emoji("یه لایک", "👍");
        emoji("یک شست بالا", "👍");
        emoji("دو چشمک", "😉😉");
        emoji("ایموجی تعجب سه تا", "😲😲😲");
        emoji("گل پنج تا", "🌹🌹🌹🌹🌹");
        emoji("ستاره", "⭐");                       // bare name = whole transcript
        emoji("دو تا بوس", "😘😘");
        emoji("سه عصبانی", "😡😡😡");
        emoji("ایموجی خواب", "😴");
        emoji("دو تا فکر", "🤔🤔");
        emoji("پنج تا تشویق", "👏👏👏👏👏");
        emoji("دو تا دست زدن", "👏👏");
        emoji("سه تا دست", "👏👏👏");
        emoji("ایموجی قلب قرمز", "❤️");
        emoji("دو تا قلب شکسته", "💔💔");
        emoji("ده تا ستاره", "⭐⭐⭐⭐⭐⭐⭐⭐⭐⭐");
        emoji("بیست تا قلب", "❤️".repeat(20));
        emoji("صد تا قلب", "صد تا قلب");           // صد is not a count word: untouched

        // digits: Latin, Persian, Arabic-Indic; glued counter
        emoji("3 تا خنده", "😂😂😂");
        emoji("۳ تا قلب", "❤️❤️❤️");
        emoji("٢ تا آتیش", "🔥🔥");
        emoji("سهتا خنده", "😂😂😂");
        emoji("3تا قلب", "❤️❤️❤️");
        emoji("25 تا قلب", "❤️".repeat(20));        // capped at MAX_COUNT
        emoji("دو دونه گل", "🌹🌹");

        // inside a sentence; multiple commands; «و» between groups dropped
        emoji("سلام سه تا ایموجی خنده خداحافظ", "سلام 😂😂😂 خداحافظ");
        emoji("سه تا قلب و دو تا خنده", "❤️❤️❤️😂😂");
        emoji("دمت گرم دو تا آتیش", "دمت گرم 🔥🔥");
        emoji("ایموجی های قلب", "❤️");

        // ordinary sentences must NOT be rewritten
        emoji("از ته قلب دوستت دارم", "از ته قلب دوستت دارم");
        emoji("قلبم درد می کند", "قلبم درد می کند");
        emoji("سه تا کتاب خریدم", "سه تا کتاب خریدم");
        emoji("امروز هوا خوب است", "امروز هوا خوب است");
        emoji("", "");
        emoji("سه تا ایموجی", "سه تا ایموجی");     // no emoji name: untouched

        // --- emoji commands: English ---
        emoji("three laughing emojis", "😂😂😂");
        emoji("two hearts", "❤️❤️");
        emoji("emoji fire", "🔥");
        emoji("fire emoji", "🔥");
        emoji("three hearts and two stars", "❤️❤️❤️⭐⭐");
        emoji("heart three times", "❤️❤️❤️");
        emoji("5 stars", "⭐⭐⭐⭐⭐");
        emoji("ten thumbs up", "👍".repeat(10));
        emoji("two broken hearts", "💔💔");
        emoji("an emoji heart", "❤️");
        emoji("emoji kiss three", "😘😘😘");
        emoji("thanks two claps", "thanks 👏👏");
        emoji("twenty rockets", "🚀".repeat(20));
        emoji("25 hearts", "❤️".repeat(20));       // capped
        emoji("heart", "❤️");                      // bare name = whole transcript
        emoji("Three Hearts", "❤️❤️❤️");          // case-insensitive
        // mixed fa/en in one sentence
        emoji("دمت گرم two hearts", "دمت گرم ❤️❤️");
        emoji("thanks سه تا قلب", "thanks ❤️❤️❤️");
        // ordinary English must NOT be rewritten
        emoji("I love you from my heart", "I love you from my heart");
        emoji("three books on the table", "three books on the table");
        emoji("a heart of gold", "a heart of gold");
        emoji("the sun is shining today", "the sun is shining today");

        // --- bilingual strings: both tables complete and distinct ---
        Strings fa = Strings.of("fa"), en = Strings.of("en");
        eq("fa is rtl table", true, fa.fa);
        eq("en is ltr table", false, en.fa);
        eq("unknown lang falls back to fa", true, Strings.of("xx").fa);
        String[][] pairs = {
                {fa.appName(), en.appName()}, {fa.tagline(), en.tagline()},
                {fa.uiLanguage(), en.uiLanguage()},
                {fa.dictationLanguage(), en.dictationLanguage()},
                {fa.themeEdge(), en.themeEdge()}, {fa.themeIsland(), en.themeIsland()},
                {fa.permMic(), en.permMic()}, {fa.permOverlay(), en.permOverlay()},
                {fa.permInsert(), en.permInsert()},
                {fa.startButton(), en.startButton()}, {fa.stopButton(), en.stopButton()},
                {fa.helpBody(), en.helpBody()}, {fa.notifTitle(), en.notifTitle()},
                {fa.tapToRecord(), en.tapToRecord()},
                {fa.transcribing(), en.transcribing()},
                {fa.inserted(), en.inserted()}, {fa.copied(), en.copied()},
        };
        for (String[] pair : pairs) {
            eq("string pair non-empty/distinct: " + pair[1],
                    true, !pair[0].isEmpty() && !pair[1].isEmpty() && !pair[0].equals(pair[1]));
        }

        // --- spring curve: endpoints, overshoot, settle ---
        eq("spring soft starts at 0", 0f, SpringCurve.SOFT.value(0f));
        eq("spring soft ends at 1", 1f, SpringCurve.SOFT.value(1f));
        eq("spring lively ends at 1", 1f, SpringCurve.LIVELY.value(1f));
        float softPeak = 0f, livelyPeak = 0f;
        for (int i = 0; i <= 100; i++) {
            softPeak = Math.max(softPeak, SpringCurve.SOFT.value(i / 100f));
            livelyPeak = Math.max(livelyPeak, SpringCurve.LIVELY.value(i / 100f));
        }
        eq("soft spring overshoots a little", true, softPeak > 1.01f && softPeak < 1.10f);
        eq("lively spring overshoots more, bounded", true,
                livelyPeak > softPeak && livelyPeak < 1.16f);
        eq("settle spring never overshoots", true,
                SpringCurve.SETTLE.value(0.5f) < 1f
                        && SpringCurve.SETTLE.value(0.9f) > 0.95f);
        eq("spring mostly there by halfway", true, SpringCurve.SOFT.value(0.5f) > 0.9f);

        // --- insert logic: cursor, selection, spacing, hint ---
        InsertLogic.Result r;
        r = InsertLogic.compute("سلام دنیا", 4, 4, "خوبی");   // cursor mid-text
        eq("cursor insert", "سلام خوبی دنیا", r.newText);
        eq("cursor pos", 9, r.cursor);

        r = InsertLogic.compute("سلام دنیا", 5, 9, "رفیق");   // replace selection only
        eq("selection replace", "سلام رفیق", r.newText);

        r = InsertLogic.compute("abcdef", 2, 4, "XY");         // mid-word, no stray spaces
        eq("mid-word replace", "abXYef", r.newText);
        eq("mid-word cursor", 4, r.cursor);

        r = InsertLogic.compute("", 0, 0, "سلام");
        eq("empty field", "سلام", r.newText);

        r = InsertLogic.compute("سلام", -1, -1, "دنیا");      // invalid selection -> append
        eq("append fallback", "سلام دنیا", r.newText);

        r = InsertLogic.compute("سلام", 4, 4, "😂😂");         // emoji: no forced space
        eq("emoji append", "سلام😂😂", r.newText);

        r = InsertLogic.compute("سلام دنیا", 0, 4, "درود");
        eq("replace first word", "درود دنیا", r.newText);

        // placeholder / hint handling (Telegram «Message» bug): placeholders
        // exposed as getText() with a collapsed caret at 0 are empty, not
        // text to prepend; real text at the caret or in a selection is kept.
        eq("hint equals text at cursor 0 is placeholder", "",
                InsertLogic.effectiveText("Message", "Message", false, 0, 0));
        eq("known placeholder at cursor 0 is empty", "",
                InsertLogic.effectiveText("Message", null, false, 0, 0));
        eq("known placeholder with missing cursor is empty", "",
                InsertLogic.effectiveText("Message", null, false, -1, -1));
        for(String typed:new String[]{"Message", "پیام", "Enter your name"}) {
            int[] caret=InsertLogic.fieldSelection(typed,typed,typed.length(),typed.length());
            eq("typed equal hint at end",typed,InsertLogic.effectiveText(
                    typed,typed,false,typed.length(),typed.length()));
            int[] selection=InsertLogic.fieldSelection(typed,typed,0,typed.length());
            eq("keep explicit selection start",0,selection[0]);
            eq("keep explicit selection end",typed.length(),selection[1]);
            eq("explicit selection preserved as text",typed,
                    InsertLogic.effectiveText(typed,typed,false,0,typed.length()));
        }
        eq("showing hint", "", InsertLogic.effectiveText("Message", null, true, 0, 0));
        eq("typed Message kept", "Message",
                InsertLogic.effectiveText("Message", null, false, 7, 7));
        eq("real text kept", "سلام",
                InsertLogic.effectiveText("سلام", "Message", false, 4, 4));
        String emptyPlaceholder = InsertLogic.effectiveText("Message", "Message", false, 0, 0);
        eq("placeholder does not leak into dictation", "سلام",
                InsertLogic.compute(emptyPlaceholder, 0, 0, "سلام").newText);
        eq("placeholder counts as cleared after send", true,
                InsertLogic.messageCleared(true, true, "سلام", emptyPlaceholder));

        // selection choice: start snapshot vs live
        int[] sel = InsertLogic.chooseSelection("سلام دنیا", 9, 9, "سلام دنیا", 5, 9);
        eq("snapshot selection wins when unchanged", "5,9", sel[0] + "," + sel[1]);

        sel = InsertLogic.chooseSelection("سلام دنیا!", 10, 10, "سلام دنیا", 5, 9);
        eq("live wins when text changed", "10,10", sel[0] + "," + sel[1]);

        sel = InsertLogic.chooseSelection("سلام", -1, -1, null, -1, -1);
        eq("no selection -> end", "4,4", sel[0] + "," + sel[1]);

        sel = InsertLogic.chooseSelection("سلام دنیا", 4, 4, null, -1, -1);
        eq("live cursor", "4,4", sel[0] + "," + sel[1]);


        // --- live streaming: provisional region diff replacement ---
        // Cursor mid-text; partials grow and get corrected; surrounding
        // text («سلام» before, « دنیا» after) must survive every update.
        String base = "سلام دنیا";
        InsertLogic.Result live;
        live = InsertLogic.liveUpdate(base, 4, 4, "خوبی");
        eq("live partial 1", "سلام خوبی دنیا", live.newText);
        String expected = live.newText;
        live = InsertLogic.liveUpdate(base, 4, 4, "خوبی رفیق");
        eq("live partial 2 grows", "سلام خوبی رفیق دنیا", live.newText);
        eq("live cursor at provisional end", 14, live.cursor);
        live = InsertLogic.liveUpdate(base, 4, 4, "چطوری رفیق"); // correction
        eq("live partial corrected", "سلام چطوری رفیق دنیا", live.newText);
        live = InsertLogic.liveUpdate(base, 4, 4, "");            // cleared
        eq("live cleared restores base", base, live.newText);

        // Selection replaced by provisional, then corrected/finalized.
        live = InsertLogic.liveUpdate(base, 5, 9, "رفیق");
        eq("live replaces selection", "سلام رفیق", live.newText);
        live = InsertLogic.liveUpdate(base, 5, 9, "رفیق جان");
        eq("live selection final", "سلام رفیق جان", live.newText);

        // Hint/empty base: provisional is the whole field.
        live = InsertLogic.liveUpdate("", 0, 0, "سلام حاجی");
        eq("live empty base", "سلام حاجی", live.newText);

        // Emoji command finalized over provisional words.
        String fin = EmojiCommands.apply("سه تا قلب");
        live = InsertLogic.liveUpdate(base, 9, 9, fin);
        eq("live emoji final", "سلام دنیا❤️❤️❤️", live.newText);

        // Guard: user edit during streaming stops live updates.
        eq("guard ok", true, InsertLogic.liveGuardOk(expected, expected));
        eq("guard user edit", false,
                InsertLogic.liveGuardOk("سلام خوبی دنیا!", expected));
        eq("guard null", false, InsertLogic.liveGuardOk("x", null));

        eq("clean partial dots", "سلام حاجی", InsertLogic.cleanPartial("سلام حاجی..."));
        eq("clean partial ellipsis", "سلام", InsertLogic.cleanPartial("سلام…"));
        eq("clean partial plain", "سلام", InsertLogic.cleanPartial(" سلام "));

        // --- live typing: chunk size, PCM16 codec, gate, coalescer, diff ---
        eq("chunk is 32ms", 32, LiveTyping.CHUNK_MS);
        eq("chunk samples in 320-640", true,
                LiveTyping.CHUNK_SAMPLES >= 320 && LiveTyping.CHUNK_SAMPLES <= 640);
        short[] pcm = {0, 1, -1, 32767, -32768, 12345, -12345};
        byte[] raw = java.util.Base64.getDecoder().decode(
                LiveTyping.encodePcm16Base64(pcm, pcm.length));
        eq("pcm16 byte count", pcm.length * 2, raw.length);
        boolean roundTrip = true;
        for (int i = 0; i < pcm.length; i++) {
            short v = (short) ((raw[i * 2] & 0xff) | (raw[i * 2 + 1] << 8));
            if (v != pcm[i]) roundTrip = false;
        }
        eq("pcm16le round trip", true, roundTrip);
        // 512 PCM16 samples base64 vs old 6400 float32 samples base64
        int newChars = LiveTyping.encodePcm16Base64(
                new short[LiveTyping.CHUNK_SAMPLES], LiveTyping.CHUNK_SAMPLES).length();
        eq("new chunk b64 chars", 1368, newChars);
        eq("rms silence", 0f, LiveTyping.rms(new short[512], 512));
        eq("rms full scale ~1", true,
                LiveTyping.rms(new short[]{32767, -32768}, 2) > 0.99f);

        // VoiceGate: holds leading silence, onset after 2 loud chunks,
        // max-hold releases, endpoint hint once per silence stretch.
        LiveTyping.VoiceGate gate = new LiveTyping.VoiceGate();
        eq("gate holds silence 1", false, gate.feed(0.001f, 32));
        eq("gate holds silence 2", false, gate.feed(0.001f, 32));
        eq("gate one loud chunk held (click reject)", false, gate.feed(0.2f, 32));
        eq("gate onset streams", true, gate.feed(0.2f, 32));
        eq("gate keeps streaming silence (model VAD endpoints)",
                true, gate.feed(0.0f, 32));
        eq("no endpoint yet", false, gate.pollEndpoint());
        for (int i = 0; i < 40; i++) gate.feed(0.0f, 32); // 1280ms silence
        eq("endpoint after 900ms silence", true, gate.pollEndpoint());
        eq("endpoint only once", false, gate.pollEndpoint());
        gate.feed(0.2f, 32);
        for (int i = 0; i < 40; i++) gate.feed(0.0f, 32);
        eq("endpoint again after new speech", true, gate.pollEndpoint());

        LiveTyping.VoiceGate soft = new LiveTyping.VoiceGate();
        LiveTyping.VoiceGate fan = new LiveTyping.VoiceGate();
        for(int i=0;i<120;i++) fan.feed(0.03f+0.001f*(float)Math.sin(i),32);
        eq("fan stops feeding voice timer",false,fan.voiced());
        eq("fan endpoint",true,fan.pollEndpoint());
        for(int i=0;i<110;i++) fan.feed(i%3==0?0.031f:0.043f,32);
        eq("voice over fan",true,fan.voiced());
        eq("no premature fan endpoint",false,fan.pollEndpoint());
        for(int i=0;i<60;i++) fan.feed(0.03f+0.001f*(float)Math.sin(i),32);
        eq("return to fan",true,fan.pollEndpoint());
        eq("fan after transcript stops recording",true,fan.noiseTimeout(4500,1500,1000));
        eq("new speech defers stop",false,fan.noiseTimeout(4500,2000,1000));
        eq("paused or empty recording",false,fan.noiseTimeout(4500,1000,0));
        eq("silent room unchanged",false,gate.noiseTimeout(4500,1000,1000));
        LiveTyping.VoiceGate quiet = new LiveTyping.VoiceGate();
        for(int i=0;i<120;i++) quiet.feed(i%2==0?0.008f:0.011f,32);
        eq("quiet speech",true,quiet.voiced());
        eq("quiet speech not cut",false,quiet.pollEndpoint());
        boolean released = false;
        long heldMs = 0;
        for (int i = 0; i < 100 && !released; i++) {
            released = soft.feed(0.002f, 32); // under threshold forever
            heldMs += 32;
        }
        eq("gate max-hold releases (nothing dropped)", true, released);
        eq("gate max-hold <= 1200ms+chunk", true,
                heldMs <= LiveTyping.GATE_MAX_HOLD_MS + 32);

        // PartialCoalescer: trailing edge kept, committed growth flushes
        // at once, duplicates dropped, spacing honoured.
        LiveTyping.PartialCoalescer pc = new LiveTyping.PartialCoalescer();
        eq("first partial flushes", LiveTyping.PartialCoalescer.FLUSH_NOW,
                pc.offer("سلام", 0, 1000));
        pc.markFlushed(pc.takePending(), 0, 1000);
        eq("partial inside interval schedules",
                LiveTyping.PartialCoalescer.SCHEDULE, pc.offer("سلام دنیا", 0, 1030));
        eq("schedule delay", 40L, pc.scheduleDelayMs(1030));
        eq("newer partial replaces pending (coalesce)",
                LiveTyping.PartialCoalescer.SCHEDULE, pc.offer("سلام دنیا خوبی", 0, 1040));
        eq("pending is latest", "سلام دنیا خوبی", pc.pendingText);
        eq("committed growth flushes immediately",
                LiveTyping.PartialCoalescer.FLUSH_NOW, pc.offer("سلام دنیا خوبی رفیق", 9, 1050));
        pc.markFlushed(pc.takePending(), 9, 1050);
        eq("duplicate dropped", LiveTyping.PartialCoalescer.DROP,
                pc.offer("سلام دنیا خوبی رفیق", 9, 2000));
        eq("after interval flushes", LiveTyping.PartialCoalescer.FLUSH_NOW,
                pc.offer("سلام دنیا خوبی رفیق جان", 9, 2000));
        pc.reset();
        eq("reset flushes", LiveTyping.PartialCoalescer.FLUSH_NOW,
                pc.offer("x", 0, 0));

        // InsertLogic.diff: append / correction / empty / emoji boundary
        InsertLogic.Diff d = InsertLogic.diff("سلام", "سلام دنیا");
        eq("diff append prefix", 4, d.prefix);
        eq("diff append removed", "", d.removed);
        eq("diff append inserted", " دنیا", d.inserted);
        eq("diff appendOnly", true, d.isAppendOnly(4));
        d = InsertLogic.diff("سلام خوبی دنیا", "سلام چطوری دنیا");
        eq("diff correction removed", "خوب", d.removed); // shared ی is common suffix
        eq("diff correction inserted", "چطور", d.inserted);
        eq("diff empty", true, InsertLogic.diff("abc", "abc").isEmpty());
        d = InsertLogic.diff("a😂b", "a😂😂b");
        eq("diff emoji inserted whole", "😂", d.inserted);
        eq("diff emoji removed empty", "", d.removed);
        d = InsertLogic.diff("سلام دنیا", "سلام");
        eq("diff shrink removed", " دنیا", d.removed);

        // --- cursor-back / selection replacement regressions ---
        // Reversed selection (RTL text selected right-to-left) used to
        // be "invalid" and silently became append-at-end.
        sel = InsertLogic.normalizeSelection("سلام دنیا", 9, 5);
        eq("reversed RTL selection normalized", "5,9", sel[0] + "," + sel[1]);
        r = InsertLogic.compute("سلام دنیا", 9, 5, "رفیق");
        eq("reversed selection replaced, not appended", "سلام رفیق", r.newText);
        sel = InsertLogic.chooseDictationSelection(
                "سلام دنیا", 9, 9, "سلام دنیا", 9, 5);
        eq("dictation honours reversed snapshot selection", "5,9",
                sel[0] + "," + sel[1]);

        // Indices past the text (hint counted, trailing newline trimmed)
        // clamp instead of appending.
        sel = InsertLogic.normalizeSelection("سلام", 2, 99);
        eq("selection clamped to text", "2,4", sel[0] + "," + sel[1]);
        sel = InsertLogic.normalizeSelection("سلام", 99, 99);
        eq("cursor clamped to end", "4,4", sel[0] + "," + sel[1]);
        sel = InsertLogic.normalizeSelection("سلام", -1, 2);
        eq("one-sided selection is cursor", "2,2", sel[0] + "," + sel[1]);
        sel = InsertLogic.normalizeSelection("سلام", -1, -1);
        eq("no selection stays absent", "-1,-1", sel[0] + "," + sel[1]);

        // Surrogate pairs are never split.
        sel = InsertLogic.normalizeSelection("a😂b", 2, 2);
        eq("cursor inside emoji snaps past it", "3,3", sel[0] + "," + sel[1]);
        sel = InsertLogic.normalizeSelection("a😂b", 2, 4);
        eq("range grows over whole emoji", "1,4", sel[0] + "," + sel[1]);
        r = InsertLogic.compute("سلام 😂 دنیا", 5, 7, "❤️");
        eq("emoji selection replaced", "سلام ❤️ دنیا", r.newText);

        // Tap artifact: live selection collapsed to the end, snapshot
        // (touch-down) selection/cursor wins.
        sel = InsertLogic.chooseDictationSelection(
                "سلام دنیا", 9, 9, "سلام دنیا", 5, 9);
        eq("collapsed selection restored from snapshot", "5,9",
                sel[0] + "," + sel[1]);
        sel = InsertLogic.chooseDictationSelection(
                "سلام دنیا", 9, 9, "سلام دنیا", 4, 4);
        eq("cursor-back restored from snapshot", "4,4", sel[0] + "," + sel[1]);
        sel = InsertLogic.chooseDictationSelection(
                "سلام دنیا", -1, -1, "سلام دنیا", 4, 4);
        eq("vanished cursor restored from snapshot", "4,4",
                sel[0] + "," + sel[1]);

        // Cosmetic text change + collapse: intent still wins.
        sel = InsertLogic.chooseDictationSelection(
                "سلام دنیا", 9, 9, "سلام دنیا ", 5, 9);
        eq("selection kept after trailing-space trim", "5,9",
                sel[0] + "," + sel[1]);
        sel = InsertLogic.chooseDictationSelection(
                "سلام دنیا", 9, 9, "سلام دنیا ", 4, 4);
        eq("cursor-back kept after trailing-space trim", "4,4",
                sel[0] + "," + sel[1]);

        // Genuine new user action wins over the snapshot.
        sel = InsertLogic.chooseDictationSelection(
                "سلام دنیا!", 0, 4, "سلام دنیا", 5, 9);
        eq("fresh live selection wins", "0,4", sel[0] + "," + sel[1]);
        sel = InsertLogic.chooseDictationSelection(
                "سلام دنیا!", 4, 4, "سلام دنیا", 9, 9);
        eq("re-parked live cursor wins", "4,4", sel[0] + "," + sel[1]);
        sel = InsertLogic.chooseDictationSelection(
                "متن کاملا جدید", 14, 14, "سلام دنیا", 5, 9);
        eq("unrelated new text uses live end", "14,14", sel[0] + "," + sel[1]);
        sel = InsertLogic.chooseDictationSelection(
                "سلام دنیا", 4, 4, null, -1, -1);
        eq("no snapshot uses live cursor", "4,4", sel[0] + "," + sel[1]);
        sel = InsertLogic.chooseDictationSelection(
                "سلام دنیا", -1, -1, null, -1, -1);
        eq("nothing known appends at end", "9,9", sel[0] + "," + sel[1]);

        // Tracked-selection rescue merge (capture already collapsed).
        sel = InsertLogic.mergeCaptureSelection(
                "سلام دنیا", 9, 9, "سلام دنیا", 5, 9);
        eq("tracked selection rescues collapsed capture", "5,9",
                sel[0] + "," + sel[1]);
        sel = InsertLogic.mergeCaptureSelection(
                "سلام دنیا", -1, -1, "سلام دنیا", 4, 4);
        eq("tracked cursor rescues empty capture", "4,4",
                sel[0] + "," + sel[1]);
        sel = InsertLogic.mergeCaptureSelection(
                "سلام دنیا", 4, 4, "سلام دنیا", 5, 9);
        eq("fresh mid-text capture beats tracked", "4,4",
                sel[0] + "," + sel[1]);
        sel = InsertLogic.mergeCaptureSelection(
                "سلام دنیا", 0, 4, "سلام دنیا", 5, 9);
        eq("fresh capture selection beats tracked", "0,4",
                sel[0] + "," + sel[1]);
        sel = InsertLogic.mergeCaptureSelection(
                "سلام دنیا!", 10, 10, "سلام دنیا", 5, 9);
        eq("tracked ignored when text differs", "10,10",
                sel[0] + "," + sel[1]);
        sel = InsertLogic.mergeCaptureSelection(
                "سلام دنیا", 9, 9, "سلام دنیا", 9, 9);
        eq("both at end stays at end", "9,9", sel[0] + "," + sel[1]);

        // Same-field identity: view id decides; bounds may shift with
        // the keyboard; identical text rescues a moved field.
        eq("same field by view id despite moved bounds", true,
                InsertLogic.sameField("app", "app:id/input", "EditText",
                        new int[]{0, 100, 500, 200}, "سلام",
                        "app", "app:id/input", "EditText",
                        new int[]{0, 900, 500, 1000}, "سلام دنیا"));
        eq("different view id is different field", false,
                InsertLogic.sameField("app", "app:id/search", "EditText",
                        new int[]{0, 100, 500, 200}, "سلام",
                        "app", "app:id/input", "EditText",
                        new int[]{0, 100, 500, 200}, "سلام"));
        eq("same field by overlapping bounds, no id", true,
                InsertLogic.sameField("app", null, "EditText",
                        new int[]{0, 100, 500, 200}, "سلام",
                        "app", null, "EditText",
                        new int[]{0, 150, 500, 260}, "سلام دنیا"));
        eq("moved field rescued by identical text", true,
                InsertLogic.sameField("app", null, "EditText",
                        new int[]{0, 100, 500, 200}, "سلام دنیا",
                        "app", null, "EditText",
                        new int[]{0, 900, 500, 1000}, "سلام دنیا"));
        eq("moved field, different text, no id: not same", false,
                InsertLogic.sameField("app", null, "EditText",
                        new int[]{0, 100, 500, 200}, "سلام",
                        "app", null, "EditText",
                        new int[]{0, 900, 500, 1000}, "دنیا"));
        eq("different package is different field", false,
                InsertLogic.sameField("app.a", null, "EditText",
                        new int[]{0, 100, 500, 200}, "سلام",
                        "app.b", null, "EditText",
                        new int[]{0, 100, 500, 200}, "سلام"));

        // Full live session over a selection: partials replace only the
        // selected region, correction included, surrounding RTL text
        // preserved; empty final restores text AND selection.
        String selBase = "سلام دنیا خوبی";
        live = InsertLogic.liveUpdate(selBase, 5, 9, "رفیق");
        eq("live over selection partial", "سلام رفیق خوبی", live.newText);
        live = InsertLogic.liveUpdate(selBase, 5, 9, "رفیق جان");
        eq("live over selection corrected", "سلام رفیق جان خوبی", live.newText);
        eq("live over selection cursor", 13, live.cursor);
        live = InsertLogic.finalResult(selBase, 5, 9, "رفیق جان");
        eq("final over selection", "سلام رفیق جان خوبی", live.newText);
        live = InsertLogic.finalResult(selBase, 5, 9, "");
        eq("empty final restores original text", selBase, live.newText);
        eq("empty final restores selection", "5,9",
                live.cursor + "," + live.cursorEnd);
        live = InsertLogic.finalResult(selBase, 4, 4, null);
        eq("null final restores cursor", "4,4",
                live.cursor + "," + live.cursorEnd);

        // Cursor at start / end, RTL + Latin mix, hint-empty base.
        r = InsertLogic.compute("سلام دنیا", 0, 0, "درود");
        eq("insert at very start", "درود سلام دنیا", r.newText);
        r = InsertLogic.compute("hello دنیا world", 6, 10, "رفیق");
        eq("mixed RTL/Latin selection replace", "hello رفیق world", r.newText);
        r = InsertLogic.compute("", 0, 0, "سلام");
        eq("hint-empty base insert", "سلام", r.newText);
        eq("hint text with selection indices is empty base", "",
                InsertLogic.effectiveText("Message", "Message", true, 0, 0));
        sel = InsertLogic.normalizeSelection("", 0, 7);
        eq("hint selection indices clamp to empty", "0,0",
                sel[0] + "," + sel[1]);

        // --- punctuation voice commands: Persian ---
        punct("میای علامت سوال", "میای؟");
        punct("میای علامت سؤال", "میای؟");
        punct("سلام علامت تعجب", "سلام!");
        punct("تمام شد نقطه", "تمام شد.");
        punct("نقطه", ".");
        punct("سلام ویرگول خوبی ویرگول رفیق", "سلام، خوبی، رفیق");
        punct("اومد نقطه ویرگول ولی دیر شد", "اومد؛ ولی دیر شد");
        punct("اینطوری دو نقطه سلام", "اینطوری: سلام");
        punct("صبر کن سه نقطه", "صبر کن…");
        punct("گفت پرانتز باز سلام پرانتز بسته", "گفت (سلام)");
        punct("گفت گیومه باز سلام گیومه بسته", "گفت «سلام»");
        punct("گفت گیومه سلام گیومه", "گفت «سلام»");       // toggle pair
        punct("سلام خط تیره خوبی", "سلام — خوبی");
        punct("سلام خط جدید خوبی", "سلام\nخوبی");
        punct("سلام پاراگراف جدید خوبی", "سلام\n\nخوبی");
        punct("سلام خط جدید", "سلام\n");                    // trailing newline kept
        punct("میای علامت سوال خط جدید آره", "میای؟\nآره");
        punct("تمام نقطه خط جدید شروع", "تمام.\nشروع");
        punct("سلام علامت تعجب علامت تعجب", "سلام!!");      // repeated stacks
        punct("سه تا قلب علامت تعجب", "❤️❤️❤️!");           // emoji + punct
        punct("میای علامت سوال؟", "میای؟");                  // ASR mark not doubled
        punct("میای. علامت سوال", "میای؟");                  // explicit replaces ASR .
        // ordinary sentences with command words as nouns stay untouched
        punct("از نقطه نظر من این خوبه", "از نقطه نظر من این خوبه");
        punct("نقطه ضعفش همینه", "نقطه ضعفش همینه");
        punct("علامت سوال را روی تخته کشید", "علامت سوال را روی تخته کشید");
        punct("گیومه ها را بردار", "گیومه ها را بردار");
        punct("دو نقطه روی صفحه بود", "دو نقطه روی صفحه بود");

        // --- punctuation voice commands: English ---
        punct("are you coming question mark", "are you coming?");
        punct("wow exclamation point", "wow!");
        punct("hello comma how are you", "hello, how are you");
        punct("that is it period", "that is it.");
        punct("that is it full stop", "that is it.");
        punct("wait semicolon listen colon now", "wait; listen: now");
        punct("well ellipsis maybe", "well… maybe");
        punct("say open parenthesis hi close parenthesis", "say (hi)");
        punct("say open quote hi close quote", "say “hi”");
        punct("say quote hi quote", "say “hi”");
        punct("hello dash world", "hello — world");
        punct("well hyphen known", "well-known");
        punct("hello new line world", "hello\nworld");
        punct("hello new paragraph world", "hello\n\nworld");
        punct("period of time", "period of time");           // bare period mid-sentence
        punct("dash to the store", "dash to the store");     // dash as verb
        punct("a dash of salt", "a dash of salt");           // dash as noun
        punct("the comma is missing", "the comma is missing");

        // --- sentence tone: interrogative (final only) ---
        tone("آیا میای", "آیا میای؟");
        tone("چرا نیومدی", "چرا نیومدی؟");
        tone("چطور شد", "چطور شد؟");
        tone("سلام چطوری", "سلام چطوری؟");
        tone("کجا رفتی", "کجا رفتی؟");
        tone("چقدر شد", "چقدر شد؟");
        tone("مگه نگفتم", "مگه نگفتم؟");
        tone("مگر نمی دونی", "مگر نمی دونی؟");
        tone("این چیه", "این چیه؟");
        tone("اون کیه", "اون کیه؟");
        tone("چی شد", "چی شد؟");
        tone("کی میاد", "کی میاد؟");
        tone("چه خبر", "چه خبر؟");
        tone("where are you", "where are you?");
        tone("why did you go", "why did you go?");
        tone("how are you", "how are you?");
        tone("are you coming", "are you coming?");
        tone("can you help me", "can you help me?");
        tone("do you know him", "do you know him?");
        tone("is it ready", "is it ready?");
        // conservative: statements with embedded/ordinary question words
        tone("می دونم چرا نیومد", "می دونم چرا نیومد");
        tone("نمی دونم کجا رفت", "نمی دونم کجا رفت");
        tone("چرا که دیر بود برگشتم", "چرا که دیر بود برگشتم");
        tone("هر کی اومد خبر بده", "هر کی اومد خبر بده");
        tone("هر چقدر خواستی بردار", "هر چقدر خواستی بردار");
        tone("چند تا کتاب خریدم", "چند تا کتاب خریدم");
        tone("امروز هوا خوب است", "امروز هوا خوب است");
        tone("do your homework", "do your homework");
        tone("have a seat", "have a seat");
        tone("the meeting is tomorrow", "the meeting is tomorrow");
        // explicit punctuation never doubled or overridden
        tone("آیا میای علامت سوال", "آیا میای؟");
        tone("آیا میای.", "آیا میای.");
        tone("چرا رفتی!", "چرا رفتی!");
        tone("سلام نقطه", "سلام.");
        // partials get no tone (would land mid-sentence)
        punct("آیا میای", "آیا میای");
        punct("چرا", "چرا");

        // --- sentence tone: exclamatory ---
        tone("چه قشنگه", "چه قشنگه!");
        tone("چه هواییه", "چه هواییه!");
        tone("عجب آدمیه", "عجب آدمیه!");
        tone("وای خدا", "وای خدا!");
        tone("ای وای", "ای وای!");
        tone("آفرین بهت", "آفرین بهت!");
        tone("دمت گرم آفرین", "دمت گرم آفرین!");
        tone("به به چه عالیه", "به به چه عالیه!");
        tone("wow that is great", "wow that is great!");
        tone("what a beautiful day", "what a beautiful day!");
        tone("how beautiful", "how beautiful!");
        tone("آفرین سه تا قلب", "آفرین! ❤️❤️❤️"); // mark before emoji suffix
        tone("آفرین گفت و رفت", "آفرین گفت و رفت"); // reported, not exclaimed
        tone("چه خبره", "چه خبره؟");               // asks, not exclaims

        // --- replace-from-cursor-to-end (default) vs insert mode ---
        String tail = "سلام دنیا خوبی";
        eq("append ignores selection", tail+" رفیق", InsertLogic.computeMode(tail,5,9,"رفیق",InsertLogic.MODE_APPEND).newText);
        eq("append live from middle", tail+" رفیق", InsertLogic.liveUpdate(tail,4,4,"رفیق",InsertLogic.MODE_APPEND,true).newText);
        for(int mode:new int[]{InsertLogic.MODE_REPLACE_TO_END,InsertLogic.MODE_INSERT,InsertLogic.MODE_APPEND}) {
            live=InsertLogic.liveUpdate(tail,5,9,"",mode,true);
            eq("empty partial restores selection " + mode,tail,live.newText);
            eq("cancel restores range " + mode,"5,9",live.cursor+","+live.cursorEnd);
        }
        for(boolean legacy:new boolean[]{true,false}) eq("single APK " + legacy,"FloatingMic-3.7.apk",
                UpdateLogic.releaseAsset("v3.7",new String[]{"FloatingMic-3.7-fa-en.apk","FloatingMic-3.7.apk"},legacy));
        // cursor after «سلام» (4), tail « دنیا خوبی»
        r = InsertLogic.computeMode(tail, 4, 4, "رفیق",
                InsertLogic.MODE_REPLACE_TO_END);
        eq("replace-to-end drops tail, keeps space", "سلام رفیق", r.newText);
        eq("replace-to-end cursor", 9, r.cursor);
        r = InsertLogic.computeMode(tail, 4, 4, "رفیق", InsertLogic.MODE_INSERT);
        eq("insert mode keeps tail", "سلام رفیق دنیا خوبی", r.newText);
        r = InsertLogic.computeMode(tail, 14, 14, "رفیق",
                InsertLogic.MODE_REPLACE_TO_END);
        eq("cursor at end same in replace mode", "سلام دنیا خوبی رفیق", r.newText);
        r = InsertLogic.computeMode(tail, 5, 9, "رفیق",
                InsertLogic.MODE_REPLACE_TO_END);
        eq("selection replaced in replace mode", "سلام رفیق خوبی", r.newText);
        r = InsertLogic.computeMode(tail, 5, 9, "رفیق", InsertLogic.MODE_INSERT);
        eq("selection replaced in insert mode", "سلام رفیق خوبی", r.newText);
        sel = InsertLogic.dictationRange(tail, 4, 4,
                InsertLogic.MODE_REPLACE_TO_END, true);
        eq("range expands to end", "4,14", sel[0] + "," + sel[1]);
        sel = InsertLogic.dictationRange(tail, 4, 4,
                InsertLogic.MODE_REPLACE_TO_END, false);
        eq("range stays cursor before stable", "4,4", sel[0] + "," + sel[1]);

        // Live partials: tail visible until stable, then replaced;
        // cancel/empty-final restore original text + cursor.
        live = InsertLogic.liveUpdate(tail, 4, 4, "رفی",
                InsertLogic.MODE_REPLACE_TO_END, false);
        eq("unstable partial keeps tail", "سلام رفی دنیا خوبی", live.newText);
        live = InsertLogic.liveUpdate(tail, 4, 4, "رفیق جان",
                InsertLogic.MODE_REPLACE_TO_END, true);
        eq("stable partial replaces tail", "سلام رفیق جان", live.newText);
        live = InsertLogic.liveUpdate(tail, 4, 4, "",
                InsertLogic.MODE_REPLACE_TO_END, true);
        eq("empty partial restores original", tail, live.newText);
        eq("empty partial restores cursor", 4, live.cursor);
        live = InsertLogic.finalResult(tail, 4, 4, "رفیق جان",
                InsertLogic.MODE_REPLACE_TO_END);
        eq("final replaces tail", "سلام رفیق جان", live.newText);
        live = InsertLogic.finalResult(tail, 4, 4, "",
                InsertLogic.MODE_REPLACE_TO_END);
        eq("empty final restores tail", tail, live.newText);
        eq("empty final restores cursor", "4,4",
                live.cursor + "," + live.cursorEnd);
        live = InsertLogic.liveUpdate(tail, 4, 4, "رفیق",
                InsertLogic.MODE_INSERT, true);
        eq("insert-mode live keeps tail", "سلام رفیق دنیا خوبی", live.newText);
        live = InsertLogic.finalResult(tail, 5, 9, "",
                InsertLogic.MODE_REPLACE_TO_END);
        eq("empty final restores selection in replace mode", "5,9",
                live.cursor + "," + live.cursorEnd);

        // New settings strings exist in both languages.
        eq("insert mode strings fa/en distinct", true,
                !fa.modeReplaceToEnd().equals(en.modeReplaceToEnd())
                        && !fa.modeInsert().equals(en.modeInsert())
                        && !fa.insertModeSub().isEmpty()
                        && !en.insertModeSub().isEmpty());


        // --- v3.0 elongated / stretched words ---
        eq("elong fa salaam", "سلام", SpeechText.normalizeElongated("سلاااام"));
        eq("elong fa khoob", "خوب", SpeechText.normalizeElongated("خووووب"));
        eq("elong fa aali", "عالیه", SpeechText.normalizeElongated("عااالیه"));
        eq("elong fa sentence", "سلام رفیق خوبی",
                SpeechText.normalizeElongated("سلااام رفیییق خوووبی"));
        eq("elong tatweel", "سلام", SpeechText.normalizeElongated("ســـلام"));
        eq("elong en so", "so good", SpeechText.normalizeElongated("soooo good"));
        eq("elong en love", "love", SpeechText.normalizeElongated("loooove"));
        eq("elong en hello", "hello", SpeechText.normalizeElongated("hellooo"));
        eq("elong en yes", "yes", SpeechText.normalizeElongated("yessss"));
        eq("elong double kept fa", "الله", SpeechText.normalizeElongated("الله"));
        eq("elong double kept en", "book see", SpeechText.normalizeElongated("book see"));
        eq("elong mama kept", "ماما دادا", SpeechText.normalizeElongated("ماما دادا"));
        eq("elong syllable fold", "بابا", SpeechText.normalizeElongated("بابابابا"));
        eq("elong laughter kept", "هههه", SpeechText.normalizeElongated("هههه"));
        eq("elong spaced repeat kept", "نه نه نه",
                SpeechText.normalizeElongated("نه نه نه"));
        eq("elong punctuation kept", "سلام؟ خوبی!",
                SpeechText.normalizeElongated("سلااام؟ خوووبی!"));
        eq("elong numbers kept", "عدد ۱۰۰۰", SpeechText.normalizeElongated("عدد ۱۰۰۰"));

        // --- v3.0 auto-stop command (default تمام) ---
        eq("stop triggers", true,
                SpeechText.checkAutoStop("سلام خوبی تمام", "تمام").triggered);
        eq("stop strips", "سلام خوبی",
                SpeechText.checkAutoStop("سلام خوبی تمام", "تمام").text);
        eq("stop alone", "",
                SpeechText.checkAutoStop("تمام", "تمام").text);
        eq("stop mid-sentence no", false,
                SpeechText.checkAutoStop("تمام شد بریم", "تمام").triggered);
        eq("stop substring no", false,
                SpeechText.checkAutoStop("کارم تماما انجام شد", "تمام").triggered);
        eq("stop trailing punct", "بریم",
                SpeechText.checkAutoStop("بریم تمام.", "تمام").text);
        eq("stop custom word", "hello",
                SpeechText.checkAutoStop("hello done", "done").text);
        eq("stop custom fa phrase", "سلام",
                SpeechText.checkAutoStop("سلام پایان ضبط", "پایان ضبط").text);
        eq("stop arabic yeh variant", true,
                SpeechText.checkAutoStop("سلام تموم شد يالا", "یالا").triggered);
        eq("stop empty command no", false,
                SpeechText.checkAutoStop("سلام تمام", "").triggered);
        eq("command normalize", "تمام",
                SpeechText.normalizeCommand("  تمام. "));

        eq("mixed Arabic letters", "خیلی", SpeechText.normalizeElongated("خيییليیی").replace('ي','ی'));
        eq("mixed case run", "So", SpeechText.normalizeElongated("SoOOoo"));
        eq("vowel with marks", "سلاَم", SpeechText.normalizeElongated("سلاَاَاَم"));
        eq("spaced vowel tail", "عالی", SpeechText.normalizeElongated("عالی ی ی ی"));
        eq("keep conjunctions", "من و و و تو", SpeechText.normalizeElongated("من و و و تو"));
        eq("keep repeated words", "آره آره آره", SpeechText.normalizeElongated("آره آره آره"));
        eq("unicode stop", "🎙 سلام", SpeechText.checkAutoStop("🎙 سلام، پايان‌ِ  ضَبط!", "پایان ضبط").text);
        eq("stop punctuation", "سلام", SpeechText.checkAutoStop("سلام، تمام. نقطه!", "تمام نقطه").text);
        eq("stop colloquial", "سلام", SpeechText.checkAutoStop("سلام تموم نقطه", "تمام نقطه").text);
        eq("stop zwnj", "سلام", SpeechText.checkAutoStop("سلام پایان‌ضبط…", "پایان ضبط").text);
        eq("stop elongated", "خوب", SpeechText.checkAutoStop("خوب تماااام", "تمام").text);
        eq("stop Arabic numbers", "بله", SpeechText.checkAutoStop("بله پایان ۱۲", "پایان 12").text);
        eq("stop punctuation inside phrase", "Hello, my friend.", SpeechText.checkAutoStop("Hello, my friend. Stop recording.", "stop recording").text);
        eq("stop preserves command prefix", false, SpeechText.checkAutoStop("ناتمام!", "تمام").triggered);
        eq("stop ignores invalid input", "", SpeechText.normalizeCommand(" …، ؟ "));
        eq("stop rejects oversize", "", SpeechText.normalizeCommand("12345678901234567890123456789012345678901"));
        testStopGate();
        testContinuous();
        testLiveSession();
        testReleases();
        System.out.println("LogicTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    // --- live session: cursor / manual edit / Enter rebase ---
    // Simulates a field: plan() against current field text+selection,
    // then the planned result becomes the field (cursor at result).
    private static String applyPlan(InsertLogic.LiveSession session,
            String clean, boolean isFinal, String field, int selStart, int selEnd) {
        InsertLogic.LiveSession.Plan plan =
                session.plan(clean, isFinal, !clean.isEmpty(), field, selStart, selEnd);
        if (plan == null) return field;
        session.commit(plan, clean);
        return plan.result.newText;
    }

    private static void testLiveSession() {
        String tail = "سلام دنیا خوبی"; // cursor 4 = after «سلام»
        // Middle cursor, insert mode: suffix preserved, partials grow in place.
        InsertLogic.LiveSession s = new InsertLogic.LiveSession(
                tail, 4, 4, InsertLogic.MODE_INSERT);
        String field = applyPlan(s, "رفیق", false, tail, 4, 4);
        eq("session insert middle", "سلام رفیق دنیا خوبی", field);
        field = applyPlan(s, "رفیق جان", false, field, 9, 9);
        eq("session insert middle grows", "سلام رفیق جان دنیا خوبی", field);
        field = applyPlan(s, "رفیق جانم", true, field, 13, 13);
        eq("session insert middle final", "سلام رفیق جانم دنیا خوبی", field);

        // Middle cursor, replace-to-end (default): tail replaced.
        s = new InsertLogic.LiveSession(tail, 4, 4, InsertLogic.MODE_REPLACE_TO_END);
        field = applyPlan(s, "رفیق", false, tail, 4, 4);
        eq("session replace middle", "سلام رفیق", field);
        field = applyPlan(s, "رفیق جان", true, field, 9, 9);
        eq("session replace middle final", "سلام رفیق جان", field);

        // Selection range at start: replaced in both modes, tail kept.
        for (int mode : new int[]{InsertLogic.MODE_REPLACE_TO_END,
                InsertLogic.MODE_INSERT}) {
            s = new InsertLogic.LiveSession(tail, 5, 9, mode);
            field = applyPlan(s, "رفیق", false, tail, 5, 9);
            eq("session selection mode " + mode, "سلام رفیق خوبی", field);
        }

        // Manual delete mid-dictation: typing continues at the user's
        // cursor, deleted word stays deleted, nothing duplicated.
        s = new InsertLogic.LiveSession("", 0, 0, InsertLogic.MODE_INSERT);
        field = applyPlan(s, "سلام رفیق خوبی", false, "", 0, 0);
        eq("session before manual delete", "سلام رفیق خوبی", field);
        field = "سلام خوبی"; // user deleted «رفیق », cursor after «سلام »
        field = applyPlan(s, "سلام رفیق خوبی جان", false, field, 5, 5);
        eq("session manual delete continues", "سلام جان خوبی", field);
        field = applyPlan(s, "سلام رفیق خوبی جانم", true, field, 9, 9);
        eq("session manual delete final", "سلام جانم خوبی", field);

        // Manual correction mid-dictation: correction never overwritten.
        s = new InsertLogic.LiveSession("", 0, 0, InsertLogic.MODE_INSERT);
        field = applyPlan(s, "سلام رفیق", false, "", 0, 0);
        field = "سلام حاجی"; // user corrected the last word, cursor at end
        field = applyPlan(s, "سلام رفیق جان", false, field, 9, 9);
        eq("session manual correction continues", "سلام حاجی جان", field);

        // Manual Enter mid-dictation: new paragraph, no leading space.
        s = new InsertLogic.LiveSession("", 0, 0, InsertLogic.MODE_INSERT);
        field = applyPlan(s, "سلام رفیق", false, "", 0, 0);
        field = "سلام رفیق\n"; // user pressed Enter, cursor after it
        field = applyPlan(s, "سلام رفیق خوبی", false, field, 10, 10);
        eq("session manual enter continues", "سلام رفیق\nخوبی", field);
        field = applyPlan(s, "سلام رفیق خوبی جان", true, field, 14, 14);
        eq("session manual enter final", "سلام رفیق\nخوبی جان", field);

        // Manual edit in replace-to-end mode must not delete the tail
        // the user kept after their cursor.
        s = new InsertLogic.LiveSession(tail, 4, 4, InsertLogic.MODE_REPLACE_TO_END);
        field = applyPlan(s, "رفیق", false, tail, 4, 4); // tail replaced
        field = "سلام رفیق دنیا"; // user re-typed a tail, cursor after «رفیق»
        field = applyPlan(s, "رفیق جان", false, field, 9, 9);
        eq("session rebase keeps tail", "سلام رفیق جان دنیا", field);

        // Cursor move mid-session (tap to start): suffix lands there.
        s = new InsertLogic.LiveSession(tail, 4, 4, InsertLogic.MODE_INSERT);
        field = applyPlan(s, "رفیق", false, tail, 4, 4);
        field = applyPlan(s, "رفیق جان", false, field, 0, 0);
        eq("session cursor move continues", "جان سلام رفیق دنیا خوبی", field);

        // Range selection mid-session: suffix replaces the selection.
        s = new InsertLogic.LiveSession(tail, 4, 4, InsertLogic.MODE_INSERT);
        field = applyPlan(s, "رفیق", false, tail, 4, 4);
        field = applyPlan(s, "رفیق جان", false, field, 5, 9);
        eq("session selection move continues", "سلام جان دنیا خوبی", field);

        // Editor ignores ACTION_SET_SELECTION (cursor stuck at end):
        // no false rebase, no duplication, text stays at the cursor.
        s = new InsertLogic.LiveSession(tail, 4, 4, InsertLogic.MODE_INSERT);
        field = applyPlan(s, "رفیق", false, tail, 4, 4);
        field = applyPlan(s, "رفیق جان", false, field,
                field.length(), field.length());
        eq("session selection-ignoring editor", "سلام رفیق جان دنیا خوبی", field);

        // Empty final / cancel without manual edit restore the original.
        s = new InsertLogic.LiveSession(tail, 5, 9, InsertLogic.MODE_REPLACE_TO_END);
        field = applyPlan(s, "رفیق", false, tail, 5, 9);
        InsertLogic.LiveSession.Plan plan =
                s.plan("", true, true, field, 9, 9);
        eq("session empty final restores", tail, plan.result.newText);
        eq("session empty final restores sel", "5,9",
                plan.result.cursor + "," + plan.result.cursorEnd);
        eq("session cancel restores", tail, s.cancelResult().newText);

        // Empty final / cancel after manual edit leave the field alone.
        s = new InsertLogic.LiveSession("", 0, 0, InsertLogic.MODE_INSERT);
        field = applyPlan(s, "سلام رفیق", false, "", 0, 0);
        field = "سلام حاجی";
        plan = s.plan("سلام رفیق", true, true, field, 9, 9);
        eq("session final after edit keeps field", "سلام حاجی", plan.result.newText);
        eq("session cancel after edit is null", null, s.cancelResult());

        // ASR retraction (partial back to empty) restores the original.
        s = new InsertLogic.LiveSession(tail, 4, 4, InsertLogic.MODE_INSERT);
        field = applyPlan(s, "رفیق", false, tail, 4, 4);
        field = applyPlan(s, "", false, field, 9, 9);
        eq("session retraction restores", tail, field);

        // stripCommitted: suffix only, ASR revision, retraction.
        eq("strip suffix", "جان", InsertLogic.stripCommitted("سلام رفیق", "سلام رفیق جان"));
        eq("strip revision", "م جان", InsertLogic.stripCommitted("سلام رفیق", "سلام رفیقم جان"));
        eq("strip retracted", "", InsertLogic.stripCommitted("سلام رفیق", "سلام"));
        eq("strip empty committed", "سلام", InsertLogic.stripCommitted("", "سلام"));
    }

    private static void testContinuous() {
        eq("same editor cleared", true, InsertLogic.messageCleared(true,true,"سلام",""));
        eq("manual modification", false, InsertLogic.messageCleared(true,true,"سلام","سلا"));
        eq("different chat field", false, InsertLogic.messageCleared(true,false,"سلام",""));
        eq("not our draft", false, InsertLogic.messageCleared(false,true,"سلام",""));
        eq("clear only once", false, InsertLogic.messageCleared(true,true,"",""));
        eq("no field", false, InsertLogic.messageCleared(true,true,"draft",null));
        // Samsung/One UI send shapes: placeholder back with the caret
        // at its end, whitespace/newline residue, custom hint as text.
        eq("placeholder caret at end cleared", true,
                InsertLogic.messageCleared(true,true,"سلام","Message","Message"));
        eq("known placeholder no hint cleared", true,
                InsertLogic.messageCleared(true,true,"سلام","پیام",null));
        eq("whitespace cleared", true,
                InsertLogic.messageCleared(true,true,"سلام"," \n\t ",null));
        eq("newline cleared", true,
                InsertLogic.messageCleared(true,true,"سلام","\n",null));
        eq("custom hint cleared", true,
                InsertLogic.messageCleared(true,true,"سلام","Write here","Write here"));
        eq("real remaining text not cleared", false,
                InsertLogic.messageCleared(true,true,"سلام","سلام دنیا",null));
        eq("placeholder equal to draft not cleared", false,
                InsertLogic.messageCleared(true,true,"Message","Message","Message"));
        eq("blank-ish null is not blank", false,
                InsertLogic.isBlankFieldText(null, "Message"));
        // Editor identity without node/window identity.
        int[] bounds = {0, 900, 1000, 1050};
        eq("recreated node same view id", true,
                InsertLogic.sameEditorForRebase("org.telegram", "app:id/input",
                        "EditText", bounds,
                        "org.telegram", "app:id/input",
                        "EditText", new int[]{0, 400, 1000, 550}));
        eq("recreated node class+bounds, no id", true,
                InsertLogic.sameEditorForRebase("org.telegram", null,
                        "EditText", bounds,
                        "org.telegram", null, "EditText",
                        new int[]{0, 950, 1000, 1100}));
        eq("keyboard shift bounds approx", true,
                InsertLogic.sameEditorForRebase("org.telegram", null,
                        "EditText", bounds,
                        "org.telegram", null, "EditText",
                        new int[]{0, 750, 1000, 900}));
        eq("different package rejected", false,
                InsertLogic.sameEditorForRebase("org.telegram", "app:id/input",
                        "EditText", bounds,
                        "com.whatsapp", "app:id/input",
                        "EditText", bounds));
        eq("unknown package rejected", false,
                InsertLogic.sameEditorForRebase(null, "app:id/input",
                        "EditText", bounds,
                        null, "app:id/input", "EditText", bounds));
        eq("different view id rejected", false,
                InsertLogic.sameEditorForRebase("org.telegram", "app:id/input",
                        "EditText", bounds,
                        "org.telegram", "app:id/search",
                        "EditText", bounds));
        eq("different bounds+class rejected", false,
                InsertLogic.sameEditorForRebase("org.telegram", null,
                        "EditText", bounds,
                        "org.telegram", null, "SearchView",
                        new int[]{0, 0, 1000, 150}));
        eq("far bounds rejected", false,
                InsertLogic.sameEditorForRebase("org.telegram", null,
                        "EditText", bounds,
                        "org.telegram", null, "EditText",
                        new int[]{0, 0, 1000, 150}));
        // Broken-session recovery is service-level (broken flag), but
        // the session state it relies on: after a send rebase the
        // next message starts clean and the sent text never returns.
        InsertLogic.LiveSession cs =
                new InsertLogic.LiveSession("", 0, 0, InsertLogic.MODE_INSERT);
        String cfield = applyPlan(cs, "سلام خوبی", false, "", 0, 0);
        eq("continuous first message", "سلام خوبی", cfield);
        cs.resetForNextMessage();
        cfield = applyPlan(cs, "پیام دوم", false, "", 0, 0);
        eq("continuous next message clean", "پیام دوم", cfield);
        // Manual clear (select-all delete) is the same cleared shape.
        eq("manual clear cleared", true,
                InsertLogic.messageCleared(true,true,"سلام خوبی","",null));
        eq("English digits", "call 1234567890", Strings.digits("call ۱۲۳٤٥٦۷۸۹۰",false));
        eq("Persian digits", "زمان ۱۲:۰۵", Strings.digits("زمان 12:05",true));
        eq("keycap preserved", "1️⃣", Strings.digits("1️⃣",true));
        eq("English version", "Version 3.7", Strings.of("en").versionLabel("۳.۷"));
        LiveTyping.PartialCoalescer queue = new LiveTyping.PartialCoalescer();
        queue.markFlushed("hello", 5, 1000);
        queue.offer("hello again", 5, 1001);
        queue.reset();
        eq("no stale writes after send", false, queue.hasPending());
        eq("can repeat sent message", LiveTyping.PartialCoalescer.FLUSH_NOW,queue.offer("hello",0,1002));
    }

    private static void testStopGate() {
        SpeechText.StopGate gate = new SpeechText.StopGate();
        eq("hide command in partial", "متن", gate.offer("متن تمام", "تمام", 1000).text);
        eq("confirm wait", 850L, gate.remaining("تمام", 1000, 900));
        gate.offer("متن تمام", "تمام", 1500);
        eq("duplicate does not reset", 0L, gate.remaining("تمام",1850,900));
        eq("speech continues", 470L, gate.remaining("تمام", 1850,1800));
        eq("command changed", -1L, gate.remaining("پایان", 1850,900));
        gate.offer("متن تمام شد", "تمام", 1900);
        eq("continued partial cancels", -1L, gate.remaining("تمام",3000,2500));
        gate.offer("تمام", "تمام", 4000);
        gate.offer("", "تمام", 4200);
        eq("retracted partial cancels", -1L, gate.remaining("تمام",5000,4200));
        gate.offer("تمام", "", 6000);
        eq("disabled stop", -1L, gate.remaining("تمام",7000,6200));
        gate.offer("تمام", "تمام", 7000);
        eq("bounded noise extension", 0L, gate.remaining("تمام",9500,9490));
        gate.reset();
        eq("new recording resets", -1L, gate.remaining("تمام",10000,9490));

    }

    private static void testReleases() {
        Strings fa = Strings.of("fa"), en = Strings.of("en");
        String[] builds = {"FloatingMic-3.3-fa-en.apk", "FloatingMic-3.3-fa-only.apk"};
        eq("release fa", builds[1], UpdateLogic.releaseAsset("v3.3", builds,true));
        eq("release en", builds[0], UpdateLogic.releaseAsset("v3.3", builds,false));
        eq("no mismatched version", null, UpdateLogic.releaseAsset("v3.4", builds,true));
        eq("no mismatched model", null, UpdateLogic.releaseAsset("v3.3",new String[]{builds[0]},true));
        eq("no prerelease", null, UpdateLogic.releaseAsset("v3.3-beta",builds,true));
        eq("no redirected files", null, UpdateLogic.releaseAsset("v3.3",new String[]{"https://example.org/"+builds[0]},false));
        // --- v3.0 update logic ---
        eq("version newer", true, UpdateLogic.isNewer("v3.1", "3.0"));
        eq("version same", false, UpdateLogic.isNewer("3.0", "3.0"));
        eq("version older", false, UpdateLogic.isNewer("2.5", "3.0"));
        eq("version patch", true, UpdateLogic.isNewer("3.0.1", "3.0"));
        eq("asset fa-only", "FloatingMic-3.0-fa-only.apk",
                UpdateLogic.pickAsset(new String[]{
                        "FloatingMic-3.0-fa-en.apk",
                        "FloatingMic-3.0-fa-only.apk", "notes.txt"}, true));
        eq("asset fa-en", "FloatingMic-3.0-fa-en.apk",
                UpdateLogic.pickAsset(new String[]{
                        "FloatingMic-3.0-fa-only.apk",
                        "FloatingMic-3.0-fa-en.apk"}, false));
        eq("asset fallback", "FloatingMic.apk",
                UpdateLogic.pickAsset(new String[]{"FloatingMic.apk"}, true));

        // v3.0 strings exist in both languages.
        eq("v3 strings fa/en", true,
                !fa.notifHidden().equals(en.notifHidden())
                        && !fa.flatTab().isEmpty() && !en.flatTab().isEmpty()
                        && fa.opacityValue(80).contains("۸۰")
                        && en.opacityValue(80).equals("80%")
                        && !fa.autoStop().isEmpty() && !en.updateCheck().isEmpty());

    }
}
