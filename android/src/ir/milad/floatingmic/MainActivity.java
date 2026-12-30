package ir.milad.floatingmic;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;


/** Offline dictation dashboard. All three pages share a single service and preferences. */
public class MainActivity extends Activity {

    private static final class Palette {
        int bg, card, container, primary, onPrimary, primaryContainer,
                onPrimaryContainer, text, sub, outline, divider;
    }

    private Palette p;
    private Strings s;
    private boolean rtl;

    private ScrollView scroll;
    private Button toggleButton;
    private final TextView[] statusDots = new TextView[3];
    private final TextView[] statusPills = new TextView[3];
    private final LinearLayout[] themeCards = new LinearLayout[2];
    private final TextView[] themeRadios = new TextView[2];
    private final FloatingMicView[] themePreviews = new FloatingMicView[2];
    private int page;
    private TextView state, hint;
    private LinearLayout pages;
    private SegmentedControl tabs;
    private VoiceMark mark;
    private boolean dark;
    private Typeface normal, boldFace;
    private final int[] positions = new int[3];
    private int checkId;
    private LanguagePacks transfer;
    private android.app.AlertDialog transferDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) page = savedInstanceState.getInt("page");
        buildUi(true);
    }

    // ---------- palette ----------

    private Palette resolvePalette() {
        dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        Palette pal = new Palette();
        if (dark) {
            pal.bg = 0xFF101010; pal.card = 0xF0252525; pal.container = 0x55000000;
            pal.primary = 0xFFF6F6F6; pal.onPrimary = 0xFF111111;
            pal.primaryContainer = 0x28FFFFFF; pal.onPrimaryContainer = Color.WHITE;
            pal.text = Color.WHITE; pal.sub = 0xFFCCCCCC;
            pal.outline = 0xFF858585; pal.divider = 0x20FFFFFF;
        } else {
            pal.bg = 0xFFF2F2F2; pal.card = 0xEFFFFFFF; pal.container = 0x10000000;
            pal.primary = 0xFF151515; pal.onPrimary = Color.WHITE;
            pal.primaryContainer = 0x12000000; pal.onPrimaryContainer = 0xFF171717;
            pal.text = 0xFF171717; pal.sub = 0xFF535353;
            pal.outline = 0xFF808080; pal.divider = 0x1D000000;
        }
        return pal;
    }

    // ---------- building the screen ----------

    private void buildUi(boolean animateEntrance) {
        p = resolvePalette();
        s = Strings.of(ThemePrefs.uiLang(this));
        rtl = s.fa;
        normal = rtl ? getResources().getFont(R.font.vazirmatn) : Typeface.create("sans-serif", Typeface.NORMAL);
        boldFace = Typeface.create(normal, Typeface.BOLD);
        checkId++;
        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.bg);
        if (Build.VERSION.SDK_INT >= 23) {
            int flags = getWindow().getDecorView().getSystemUiVisibility();
            boolean lightBg = !isDark(p.bg);
            getWindow().getDecorView().setSystemUiVisibility(lightBg
                    ? flags | (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
                    : flags & ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        }

        int scrollY = scroll != null ? scroll.getScrollY() : 0;
        LinearLayout shell = column();
        shell.setBackground(new Glass(dark));
        shell.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        shell.setPadding(dp(16), dp(10), dp(16), 0);
        shell.addView(makeHeader(), wrap());
        tabs = new SegmentedControl(this);
        tabs.asNavigation();
        tabs.configure(new String[]{rtl ? "خانه" : "Home", s.sectionDictation(),
                        rtl ? "تنظیمات" : "Settings"}, page, rtl,
                p.card, p.primary, p.onPrimary, p.sub, p.divider, this::showPage);
        LinearLayout.LayoutParams nav = new LinearLayout.LayoutParams(-1, dp(68));
        nav.setMargins(dp(4), dp(6), dp(4), dp(12));
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        shell.addView(tabs, nav);
        pages = column();
        pages.setPadding(0, dp(12), 0, dp(28));
        scroll.addView(pages);
        LinearLayout home = column(), speech = column(), settings = column();
        pages.addView(home); pages.addView(speech); pages.addView(settings);
        home.addView(makeDashboard());
        home.addView(sectionLabel(s.sectionStyle()));
        LinearLayout styles = new LinearLayout(this);
        styles.setBaselineAligned(false);
        styles.addView(makeThemeCard(0, ThemePrefs.THEME_EDGE, s.themeEdge(), s.themeEdgeSub()),
                new LinearLayout.LayoutParams(0, -1, 1));
        styles.addView(new View(this), new LinearLayout.LayoutParams(dp(10), 1));
        styles.addView(makeThemeCard(1, ThemePrefs.THEME_ISLAND, s.themeIsland(), s.themeIslandSub()),
                new LinearLayout.LayoutParams(0, -1, 1));
        home.addView(styles);
        LinearLayout placement = groupCard();
        LinearLayout.LayoutParams placementLp = wrap();
        placementLp.topMargin = dp(12);
        View advanced = makeEdgeSettingsCard();
        advanced.setBackground(null);
        advanced.setVisibility(View.GONE);
        placement.addView(actionRow(rtl ? "اندازه، موقعیت و شفافیت" : "Size, position & opacity",
                v -> expand(placement, v, advanced)));
        placement.addView(advanced);
        home.addView(placement, placementLp);
        speech.addView(makeLanguageCard());
        speech.addView(sectionLabel(s.sectionInsert()));
        speech.addView(makeDictationCard());
        speech.addView(sectionLabel(s.helpTitle()));
        speech.addView(makeHelpCard());
        settings.addView(sectionLabel(s.sectionPermissions()));
        settings.addView(makePermissionsCard());
        settings.addView(sectionLabel(s.sectionLanguage()));
        settings.addView(makeUiLanguageCard());
        settings.addView(sectionLabel(s.sectionNotification()));
        settings.addView(makeNotificationCard());
        settings.addView(sectionLabel(s.sectionUpdate()));
        settings.addView(makeUpdates());
        TextView footer = text(s.footer() + "\nFloatingMic " + currentVersion(), 12, p.sub, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(18), 0, 0);
        settings.addView(footer);
        setContentView(shell);
        showPage(page);
        refreshStatus();
        if (!animateEntrance) scroll.post(() -> scroll.scrollTo(0, scrollY));
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void showPage(int index) {
        int previous = page;
        if (index != page) positions[page] = scroll.getScrollY();
        page = index;
        dismissEditor();
        for (int i = 0; i < pages.getChildCount(); i++) {
            pages.getChildAt(i).setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        scroll.post(() -> { if (page == index) scroll.scrollTo(0, positions[index]); });
        pages.animate().cancel();
        pages.setTranslationX(dp(22) * Integer.signum(index-previous) * (rtl ? -1 : 1));
        pages.setTranslationY(dp(9));
        pages.setAlpha(.16f);
        pages.animate().alpha(1).translationX(0).translationY(0).setDuration(370)
                .setInterpolator(SpringCurve.SETTLE::value).start();
    }

    private void expand(LinearLayout card, View header, View detail) {
        boolean open = detail.getVisibility() == View.GONE;
        android.transition.TransitionManager.beginDelayedTransition(card,
                new android.transition.AutoTransition().setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER)
                        .setDuration(260).setInterpolator(new android.view.animation.PathInterpolator(.2f,0,.2f,1)));
        detail.setVisibility(open ? View.VISIBLE : View.GONE);
        LinearLayout row = (LinearLayout) header;
        row.getChildAt(row.getChildCount()-1).animate().rotation(open ? (rtl ? -90 : 90) : 0).setDuration(260).start();
    }

    private void dismissEditor() {
        View focus = getCurrentFocus();
        if (focus instanceof EditText) {
            getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .hideSoftInputFromWindow(focus.getWindowToken(), 0);
            focus.clearFocus();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("page", page);
        super.onSaveInstanceState(out);
    }

    @Override public void onBackPressed() {
        if (page == 0) super.onBackPressed();
        else tabs.select(0, true);
    }

    private View makeDashboard() {
        LinearLayout card = column();
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(12), dp(6), dp(12), dp(18));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF303030, 0xFF151515, 0xFF101010});
        bg.setCornerRadius(dp(34));
        bg.setStroke(dp(1),0x65FFFFFF);
        card.setBackground(bg);
        mark = new VoiceMark(this);
        card.addView(mark, new LinearLayout.LayoutParams(-1, dp(98)));
        state = text("", 20, Color.WHITE, true);
        state.setGravity(Gravity.CENTER);
        card.addView(state);
        hint = text("", 14, 0xFFCCCCCC, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 0, 0, dp(14));
        card.addView(hint);
        toggleButton = new Button(this);
        toggleButton.setTextSize(16);
        toggleButton.setTypeface(boldFace);
        toggleButton.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        toggleButton.setAllCaps(false);
        toggleButton.setStateListAnimator(null);
        toggleButton.setMinHeight(dp(50));
        toggleButton.setOnClickListener(v -> { pressSettle(v); toggleService(); });
        LinearLayout.LayoutParams button = wrap();
        button.setMargins(dp(10),0,dp(10),0);
        card.addView(toggleButton, button);
        return card;
    }

    private static boolean isDark(int color) {
        double lum = 0.299 * Color.red(color) + 0.587 * Color.green(color)
                + 0.114 * Color.blue(color);
        return lum < 128;
    }

    private View makeHeader() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        // App mark on its dark squircle, like the launcher icon.
        FrameLayout mark = new FrameLayout(this);
        mark.setBackground(rounded(0xFF131313, 14, 0x36FFFFFF, 1));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_logo);
        logo.setContentDescription(s.appName());
        FrameLayout.LayoutParams logoLp = new FrameLayout.LayoutParams(dp(34), dp(34));
        logoLp.gravity = Gravity.CENTER;
        mark.addView(logo, logoLp);
        bar.addView(mark, new LinearLayout.LayoutParams(dp(46), dp(46)));

        TextView title = text(s.appName(), 19, p.text, true);
        title.setPadding(dp(10), 0, dp(10), 0);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

        TextView chip = text(s.offline(), 12, p.onPrimaryContainer, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(14), dp(6), dp(14), dp(6));
        chip.setBackground(rounded(p.primaryContainer, 999, 0, 0));
        bar.addView(chip);
        return bar;
    }

    private View sectionLabel(String label) {
        TextView t = text(label, 16, p.text, true);
        LinearLayout.LayoutParams lp = wrap();
        lp.setMargins(dp(6), dp(18), dp(6), dp(8));
        t.setLayoutParams(lp);
        return t;
    }

    /** Grouped list card: white/dark surface, 28dp corners, hairline rows. */
    private LinearLayout groupCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Glass.panel(dark, false, dp(24)));
        card.setPadding(0, dp(6), 0, dp(6));
        LinearLayout.LayoutParams lp = wrap();
        card.setLayoutParams(lp);
        return card;
    }

    private View divider() {
        View d = new View(this);
        d.setBackgroundColor(p.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2));
        lp.setMargins(dp(20), 0, dp(20), 0);
        d.setLayoutParams(lp);
        return d;
    }

    // ---------- language card ----------

    private View makeUiLanguageCard() {
        LinearLayout card = groupCard();
        card.addView(languageRow(s.uiLanguage(), s.uiLanguageSub(),
                ThemePrefs.uiLang(this), lang -> {
                    if (lang.equals(ThemePrefs.uiLang(this))) return;
                    ThemePrefs.setUiLang(this, lang);
                    notifySettingsChanged();
                    // Rebuild in the new language/direction, keep scroll.
                    buildUi(false);
                    scroll.setAlpha(0f);
                    scroll.animate().alpha(1f).setDuration(260)
                            .setInterpolator(t -> SpringCurve.SETTLE.value(t)).start();
                }));
        return card;
    }

    private View makeLanguageCard() {
        LinearLayout card = groupCard();
        java.util.Set<String> installed = new java.util.LinkedHashSet<>();
        installed.add("fa");
        for (LanguagePacks pack : LanguagePacks.all(this)) if (pack.installed()) installed.addAll(pack.languages);
        String[] codes = installed.toArray(new String[0]);
        String[] labels = new String[codes.length];
        for (int i = 0; i < codes.length; i++) labels[i] = LanguagePacks.label(codes[i], rtl);
        card.addView(actionRow(s.dictationLanguage() + " · " + LanguagePacks.label(ThemePrefs.modelLang(this), rtl),
                v -> new android.app.AlertDialog.Builder(this).setTitle(s.dictationLanguage())
                        .setItems(labels, (d, i) -> selectLanguage(codes[i])).show()));
        card.addView(actionRow(rtl ? "مدیریت و دانلود زبان‌ها" : "Manage language packs", v -> managePacks()));
        card.addView(switchRow(rtl ? "دانلود بسته‌ها فقط با Wi-Fi" : "Download packs over Wi-Fi only",
                rtl ? "تشخیص گفتار همیشه آفلاین است." : "Recognition always runs offline.",
                ThemePrefs.wifiOnly(this),on -> ThemePrefs.setWifiOnly(this,on)));
        return card;
    }

    private void selectLanguage(String code) {
        ThemePrefs.setModelLang(this, code);
        notifySettingsChanged();
        buildUi(false);
    }

    private void managePacks() {
        java.util.List<LanguagePacks> packs = LanguagePacks.all(this);
        String[] names = new String[packs.size()];
        for (int i = 0; i < names.length; i++) {
            LanguagePacks pack = packs.get(i);
            java.util.List<String> labels = new java.util.ArrayList<>();
            for (String code : pack.languages) labels.add(LanguagePacks.label(code, rtl));
            names[i] = (pack.installed() ? "✓ " : "") + String.join(" / ", labels) + "\n" + pack.id +
                    String.format(java.util.Locale.ROOT, " · %.1f MB", pack.size/1e6);
        }
        long used=0;
        for(LanguagePacks pack:packs) used+=pack.file.length()+pack.part.length();
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(15),dp(8),dp(15),0);
        EditText search=new EditText(this);
        search.setHint(rtl?"جست‌وجوی زبان یا کد آن":"Search by language or code");
        search.setSingleLine(true);
        search.setTypeface(normal);
        panel.addView(search);
        android.widget.ListView list=new android.widget.ListView(this);
        panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        java.util.ArrayList<Integer> shown=new java.util.ArrayList<>();
        Runnable filter=()->{
            String key=search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            shown.clear();
            java.util.ArrayList<String> rows=new java.util.ArrayList<>();
            for(int i=0;i<names.length;i++) if(names[i].toLowerCase(java.util.Locale.ROOT).contains(key)) {
                rows.add(names[i]); shown.add(i);
            }
            list.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_list_item_1,rows));
        };
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter.run();}
            public void afterTextChanged(android.text.Editable s){}
        });
        filter.run();
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
                .setTitle(String.format(java.util.Locale.ROOT,"TinyASR · %.1f MB",used/1e6)).setView(panel).show();
        dialog.getWindow().setLayout(-1,(int)(getResources().getDisplayMetrics().heightPixels*0.8));
        list.setOnItemClickListener((parent,v,index,row)->{
            int i=shown.get(index);dialog.dismiss();packOptions(packs.get(i),names[i]);
        });
    }

    private void packOptions(LanguagePacks pack, String title) {
        android.app.AlertDialog.Builder dialog = new android.app.AlertDialog.Builder(this).setTitle(title);
        if (pack.installed()) {
            String[] labels = new String[pack.languages.size()];
            for (int i=0; i<labels.length; i++) labels[i] = LanguagePacks.label(pack.languages.get(i), rtl);
            dialog.setItems(labels, (d, i) -> selectLanguage(pack.languages.get(i)))
                    .setNegativeButton(rtl ? "حذف بسته" : "Remove pack", (d, i) -> {
                        String active = ThemePrefs.modelLang(this);
                        if (pack.remove()) selectLanguage(active.equals(ThemePrefs.modelLang(this)) ? active : "fa");
                        else Toast.makeText(this, s.updateFailed(), Toast.LENGTH_SHORT).show();
                    });
        } else {
            dialog.setMessage(rtl ? "دانلود مستقیم از Hugging Face، سپس دیکتهٔ آفلاین. فارسی همیشه روی دستگاه می‌ماند."
                    : "Download from Hugging Face for offline use. Persian stays installed.");
        }
        String action = pack.installed() ? (rtl ? "نصب مجدد" : "Reinstall") : pack.part.exists()
                ? (rtl ? "ادامهٔ دانلود" : "Resume") : (rtl ? "دانلود" : "Download");
        if (!pack.installed() && pack.part.exists()) dialog.setNegativeButton(rtl?"حذف ناقص":"Discard",(d,i)->pack.remove());
        dialog.setNeutralButton(rtl?"ورود فایل":"Import file",(d,i)-> {
            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            startActivityForResult(picker, 700 + LanguagePacks.all(this).indexOf(pack));
        });
        dialog.setPositiveButton(action, (d, i) -> downloadPack(pack,null)).show();
    }

    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(code>=700 && code<700+LanguagePacks.all(this).size() && result==RESULT_OK && data!=null
                && data.getData()!=null && "content".equals(data.getData().getScheme()))
            downloadPack(LanguagePacks.all(this).get(code-700),data.getData());
    }

    private void downloadPack(LanguagePacks pack,Uri local) {
        if(local==null && !LanguagePacks.networkAllowed(this)) {
            Toast.makeText(this,rtl?"برای دانلود به Wi-Fi وصل شو.":"Connect to Wi-Fi to download.",Toast.LENGTH_LONG).show();
            return;
        }
        if (!pack.start()) {
            Toast.makeText(this, rtl ? "یک دانلود دیگر در حال انجام است" : "A download is in progress", Toast.LENGTH_SHORT).show();
            return;
        }
        transfer = pack;
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this).setTitle(pack.id)
                .setMessage(local == null ? "0% · huggingface.co" : (rtl ? "بررسی فایل…" : "Verifying file…"))
                .setCancelable(false).setNegativeButton(rtl ? "لغو" : "Cancel", (d,i) -> pack.stop = 2);
        if (local == null) builder.setNeutralButton(rtl ? "مکث" : "Pause", (d,i) -> pack.stop = 1);
        android.app.AlertDialog box = transferDialog = builder.show();
        new Thread(() -> {
            boolean failed = false;
            try { pack.install(getApplicationContext(),local,pct -> runOnUiThread(() -> {
                if (box.isShowing() && !isDestroyed()) box.setMessage(pct + "% · huggingface.co");
            })); } catch (Exception e) { failed = true; }
            final boolean error = failed;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (box != transferDialog) return;
                transfer = null;
                transferDialog = null;
                if (box.isShowing()) box.dismiss();
                if (pack.stop != 0) return;
                if (error) Toast.makeText(this, rtl?"نصب نشد. فایل، اتصال و فضای خالی را بررسی کن.":"Check file, connection and free space.", Toast.LENGTH_LONG).show();
                else if(pack.languages.size()==1) selectLanguage(pack.languages.get(0));
                else {buildUi(false);packOptions(pack,pack.id);}
            });
        }, "language-pack").start();
    }

    private interface LangListener {
        void onLang(String lang);
    }

    private View languageRow(String title, String sub, String current, LangListener listener) {
        // Endonyms, like Google's language pickers: فارسی | English.
        return segmentedRow(title, sub, "فارسی", "English",
                ThemePrefs.LANG_EN.equals(current) ? 1 : 0,
                index -> listener.onLang(
                        index == 1 ? ThemePrefs.LANG_EN : ThemePrefs.LANG_FA));
    }

    private interface IndexListener {
        void onIndex(int index);
    }

    private View segmentedRow(String title, String sub, String first, String second,
                              int selected, IndexListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(20), dp(14), dp(20), dp(16));

        row.addView(text(title, 16, p.text, false));
        if (!sub.isEmpty()) {
            TextView d = text(sub, 13, p.sub, false);
            d.setPadding(0, dp(2), 0, 0);
            d.setLineSpacing(dp(3), 1f);
            row.addView(d);
        }
        row.addView(new View(this), new LinearLayout.LayoutParams(1, dp(10)));

        SegmentedControl seg = new SegmentedControl(this);
        seg.configure(first, second, selected, rtl,
                p.container, p.primaryContainer, p.onPrimaryContainer, p.sub, p.divider,
                listener::onIndex);
        row.addView(seg, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        return row;
    }

    // ---------- theme cards (styles 4 and 2, unchanged floating art) ----------

    private View makeThemeCard(int index, final int theme, String title, String desc) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(12), dp(10), dp(12));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(title);
        card.setOnClickListener(v -> {
            pressSettle(v);
            selectTheme(theme);
        });
        themeCards[index] = card;
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView radio = text("", 12, p.onPrimary, true);
        radio.setGravity(Gravity.CENTER);
        head.addView(radio, new LinearLayout.LayoutParams(dp(20), dp(20)));
        themeRadios[index] = radio;
        TextView name = text(title, 14, p.text, true);
        name.setPaddingRelative(dp(6), 0, 0, 0);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(head);
        FloatingMicView preview = new FloatingMicView(this);
        preview.setEdgeStyle(ThemePrefs.flatTab(this),
                ThemePrefs.edgeOpacity(this), ThemePrefs.edgeSize(this));
        preview.setPreview(theme, true);
        preview.setLanguage(rtl);
        preview.setContentDescription(title);
        card.addView(preview, new LinearLayout.LayoutParams(-1, dp(62)));
        TextView caption = text(desc, 12, p.sub, false);
        caption.setGravity(Gravity.CENTER);
        card.addView(caption);
        themePreviews[index] = preview;
        return card;
    }

    private void selectTheme(int theme) {
        ThemePrefs.setTheme(this, theme);
        renderThemeCards();
        notifySettingsChanged();
    }

    private void renderThemeCards() {
        for (FloatingMicView preview : themePreviews) {
            if (preview != null) preview.setEdgeStyle(ThemePrefs.flatTab(this),
                    ThemePrefs.edgeOpacity(this), ThemePrefs.edgeSize(this));
        }
        int selected = ThemePrefs.theme(this);
        int[] themes = {ThemePrefs.THEME_EDGE, ThemePrefs.THEME_ISLAND};
        for (int i = 0; i < 2; i++) {
            boolean on = themes[i] == selected;
            themeCards[i].setSelected(on);
            themeCards[i].setBackground(ripple(
                    Glass.panel(dark, on, dp(23)), 23, withAlpha(p.primary, 40)));
            TextView radio = themeRadios[i];
            if (on) {
                radio.setText("✓");
                radio.setTextColor(p.onPrimary);
                radio.setBackground(circle(p.primary, 0, 0));
            } else {
                radio.setText("");
                radio.setBackground(circle(0x00000000, p.outline, 2));
            }
        }
    }


    // ---------- generic setting rows (switch / slider / edit / action) ----------

    private interface BoolListener { void onBool(boolean value); }
    private interface IntListener { void onInt(int value); }
    private interface TextListener { void onText(String value); }

    private View infoRow(String title, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(20), dp(14), dp(20), dp(16));
        row.addView(text(title, 16, p.text, false));
        TextView d = text(sub, 13, p.sub, false);
        d.setPadding(0, dp(2), 0, 0);
        d.setLineSpacing(dp(3), 1f);
        row.addView(d);
        return row;
    }

    private View switchRow(String title, String sub, boolean checked,
                           BoolListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(20), dp(12), dp(16), dp(12));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 16, p.text, false));
        if (sub != null && !sub.isEmpty()) {
            TextView d = text(sub, 13, p.sub, false);
            d.setPaddingRelative(0, dp(2), dp(10), 0);
            d.setLineSpacing(dp(3), 1f);
            texts.addView(d);
        }
        row.addView(texts, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setShowText(false);
        sw.setMinHeight(dp(48));
        sw.setSwitchMinWidth(dp(54));
        GradientDrawable thumb = circle(Color.WHITE, Color.TRANSPARENT, 0);
        thumb.setSize(dp(24),dp(24));
        sw.setThumbDrawable(new android.graphics.drawable.InsetDrawable(thumb,dp(3)));
        GradientDrawable track = rounded(Color.WHITE, 18, 0, 0);
        track.setSize(dp(54),dp(30));
        sw.setTrackDrawable(track);
        sw.setSplitTrack(false);
        sw.setChecked(checked);
        sw.setContentDescription(title);
        if (Build.VERSION.SDK_INT >= 23) {
            int[][] states = {{android.R.attr.state_checked}, {}};
            sw.setThumbTintList(new ColorStateList(states, new int[]{p.onPrimary, Color.WHITE}));
            sw.setTrackTintList(new ColorStateList(states, new int[]{p.primary, dark ? 0xFF646464 : 0xFFAAAAAA}));
        }
        sw.setOnCheckedChangeListener((v, on) -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            listener.onBool(on);
        });
        row.addView(sw);
        row.setClickable(true);
        row.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        return row;
    }

    private View sliderRow(String title, int min, int max, int value,
                           java.util.function.IntFunction<String> format,
                           IntListener listener, boolean notifyOnReleaseOnly) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(20), dp(12), dp(20), dp(10));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text(title, 16, p.text, false),
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView valueLabel = text(format.apply(value), 14, p.primary, true);
        head.addView(valueLabel);
        row.addView(head);
        SeekBar bar = new SeekBar(this);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setMax(max - min);
        bar.setProgress(Math.max(min, Math.min(max, value)) - min);
        bar.setContentDescription(title);
        if (Build.VERSION.SDK_INT >= 21) {
            bar.setProgressTintList(ColorStateList.valueOf(p.primary));
            bar.setThumbTintList(ColorStateList.valueOf(p.primary));
        }
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean tracking;
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int v = progress + min;
                valueLabel.setText(format.apply(v));
                if (fromUser && (!notifyOnReleaseOnly || !tracking)) listener.onInt(v);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { tracking = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                tracking = false;
                listener.onInt(sb.getProgress() + min);
            }
        });
        row.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40)));
        return row;
    }

    private View segmentedRow3(String title, String sub, String[] options,
                               int selected, IndexListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(20), dp(14), dp(20), dp(16));
        row.addView(text(title, 16, p.text, false));
        if (sub != null && !sub.isEmpty()) {
            TextView d = text(sub, 13, p.sub, false);
            d.setPadding(0, dp(2), 0, dp(12));
            d.setLineSpacing(dp(3), 1f);
            row.addView(d);
        } else {
            row.addView(new View(this), new LinearLayout.LayoutParams(1, dp(12)));
        }
        SegmentedControl seg = new SegmentedControl(this);
        seg.configure(options, selected, rtl,
                p.container, p.primaryContainer, p.onPrimaryContainer, p.sub, p.divider,
                listener::onIndex);
        row.addView(seg, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        return row;
    }

    private View editRow(String title, String value,
                         TextListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(20), dp(12), dp(20), dp(14));
        row.addView(text(title, 16, p.text, false));
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lineLp = wrap();
        lineLp.setMargins(0, dp(8), 0, 0);
        EditText edit = new EditText(this);
        edit.setTextLocale(rtl ? new java.util.Locale("fa") : java.util.Locale.ENGLISH);
        edit.setText(Strings.digits(value,rtl));
        edit.setSingleLine(true);
        edit.setTextSize(14);
        edit.setTextColor(p.text);
        edit.setHintTextColor(p.sub);
        edit.setBackground(rounded(p.container, 14, 0, 0));
        edit.setPadding(dp(14), dp(10), dp(14), dp(10));
        edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        edit.setInputType(InputType.TYPE_CLASS_TEXT);
        edit.setTypeface(normal);
        edit.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        edit.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        edit.setContentDescription(title);
        line.addView(edit, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button save = new Button(this);
        save.setText(s.save());
        save.setTypeface(boldFace);
        save.setStateListAnimator(null);
        save.setTextSize(14);
        save.setAllCaps(false);
        save.setTextColor(p.onPrimaryContainer);
        save.setBackground(ripple(rounded(p.primaryContainer, 999, 0, 0),
                999, withAlpha(p.primary, 50)));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(44));
        saveLp.setMarginStart(dp(10));
        save.setLayoutParams(saveLp);
        save.setOnClickListener(v -> {
            String cmd = SpeechText.normalizeCommand(edit.getText().toString());
            if (cmd.isEmpty()) {
                edit.setError(rtl ? "یک فرمان معتبر تا ۴۰ نویسه وارد کن" : "Enter a command of up to 40 characters");
                edit.requestFocus();
                return;
            }
            listener.onText(cmd);
            edit.setText(Strings.digits(cmd,rtl));
            dismissEditor();
            Toast.makeText(this, s.saved(), Toast.LENGTH_SHORT).show();
            edit.clearFocus();
        });
        edit.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                save.performClick();
                return true;
            }
            return false;
        });
        line.addView(save);
        row.addView(line, lineLp);
        return row;
    }

    private View multilineEditRow(String title, String hint, String value,
                                  TextListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(20), dp(12), dp(20), dp(14));
        row.addView(text(title, 15, p.text, false));
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setHint(hint);
        edit.setMinLines(2);
        edit.setMaxLines(5);
        edit.setSingleLine(false);
        edit.setTextSize(13);
        edit.setTextColor(p.text);
        edit.setHintTextColor(p.sub);
        edit.setBackground(rounded(p.container, 14, 0, 0));
        edit.setPadding(dp(14), dp(10), dp(14), dp(10));
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        edit.setTypeface(normal);
        edit.setGravity(Gravity.START | Gravity.TOP);
        edit.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        LinearLayout.LayoutParams editLp = wrap();
        editLp.setMargins(0, dp(8), 0, dp(8));
        row.addView(edit, editLp);
        Button save = new Button(this);
        save.setText(s.save());
        save.setTypeface(boldFace);
        save.setStateListAnimator(null);
        save.setTextSize(14);
        save.setAllCaps(false);
        save.setTextColor(p.onPrimaryContainer);
        save.setBackground(ripple(rounded(p.primaryContainer, 999, 0, 0),
                999, withAlpha(p.primary, 50)));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(40));
        save.setLayoutParams(saveLp);
        save.setOnClickListener(v -> {
            listener.onText(edit.getText().toString());
            dismissEditor();
            Toast.makeText(this, s.saved(), Toast.LENGTH_SHORT).show();
            edit.clearFocus();
        });
        row.addView(save);
        return row;
    }

    private View actionRow(String title, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(20), dp(14), dp(16), dp(14));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(title);
        row.setOnClickListener(v -> {
            pressSettle(v);
            listener.onClick(v);
        });
        row.addView(text(title, 16, p.text, false),
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView chevron = text(rtl ? "‹" : "›", 22, p.sub, false);
        chevron.setTextDirection(View.TEXT_DIRECTION_LTR);
        chevron.setGravity(Gravity.CENTER);
        row.addView(chevron);
        return row;
    }

    // ---------- edge-button settings ----------

    private View makeEdgeSettingsCard() {
        LinearLayout card = groupCard();
        card.addView(segmentedRow3(s.edgeSize(), null,
                new String[]{s.sizeSmall(), s.sizeMedium(), s.sizeLarge()},
                ThemePrefs.edgeSize(this), index -> {
                    ThemePrefs.setEdgeSize(this, index);
                    renderThemeCards();
                    notifySettingsChanged();
                }));
        card.addView(divider());
        card.addView(segmentedRow(s.edgeSide(), "",
                rtl ? s.sideRight() : s.sideLeft(), rtl ? s.sideLeft() : s.sideRight(),
                ThemePrefs.edgeRight(this) == rtl ? 0 : 1, index -> {
                    ThemePrefs.setTabPosition(this, (index == 0) == rtl,
                            ThemePrefs.tabYDp(this));
                    notifySettingsChanged();
                }));
        card.addView(divider());
        int screenDp = Math.round(getResources().getDisplayMetrics().heightPixels
                / getResources().getDisplayMetrics().density);
        int posPercent = Math.max(5, Math.min(90,
                ThemePrefs.tabYDp(this) * 100 / Math.max(1, screenDp)));
        card.addView(sliderRow(s.edgePosition(), 5, 90, posPercent,
                v -> s.opacityValue(v), v -> {
                    ThemePrefs.setTabPosition(this, ThemePrefs.edgeRight(this),
                            screenDp * v / 100);
                    notifySettingsChanged();
                }, true));
        card.addView(divider());
        card.addView(switchRow(s.flatTab(), s.flatTabSub(),
                ThemePrefs.flatTab(this), on -> {
                    ThemePrefs.setFlatTab(this, on);
                    renderThemeCards();
                    notifySettingsChanged();
                }));
        card.addView(divider());
        card.addView(sliderRow(s.edgeOpacity(), 20, 100,
                ThemePrefs.edgeOpacity(this), v -> s.opacityValue(v), v -> {
                    ThemePrefs.setEdgeOpacity(this, v);
                    renderThemeCards();
                    notifySettingsChanged();
                }, true));
        card.addView(divider());
        card.addView(switchRow(s.onlyInTextField(), s.onlyInTextFieldSub(),
                ThemePrefs.onlyInTextField(this), on -> {
                    ThemePrefs.setOnlyInTextField(this, on);
                    notifySettingsChanged();
                }));
        return card;
    }

    // ---------- dictation extras ----------

    private View makeDictationCard() {
        LinearLayout card = groupCard();
        card.addView(infoRow(s.insertMode(), rtl ? "کرسر نمونه را جابه‌جا کن تا نتیجهٔ درج «دوست من» را ببینی."
                : "Move the sample cursor to preview inserting “friend”."));
        TextView result = text("", 14, p.primary, false);
        EditText sample = new EditText(this) {
            @Override protected void onSelectionChanged(int start, int end) {
                super.onSelectionChanged(start, end);
                if (start >= 0 && end >= 0) result.setText(InsertLogic.computeMode(getText().toString(), start, end,
                        rtl ? "دوست من" : "friend", ThemePrefs.insertMode(MainActivity.this)).newText);
            }
        };
        sample.setTextColor(p.text);
        sample.setTypeface(normal);
        sample.setText(rtl ? "سلام خوبی؟" : "Hello how are you?");
        sample.setSelection(rtl ? 5 : 6);
        SegmentedControl modes = new SegmentedControl(this);
        modes.configure(rtl ? new String[]{"تا پایان", "بین متن", "افزودن به آخر"}
                        : new String[]{"Replace to end", "Insert", "Append"}, ThemePrefs.insertMode(this), rtl,
                p.container, p.primaryContainer, p.onPrimaryContainer, p.sub, p.divider, index -> {
                    ThemePrefs.setInsertMode(this, index);
                    result.setText(InsertLogic.computeMode(sample.getText().toString(), sample.getSelectionStart(),
                            sample.getSelectionEnd(), rtl ? "دوست من" : "friend", index).newText);
                });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(48));
        params.setMargins(dp(14), 0, dp(14), 0);
        card.addView(modes, params);
        sample.setPadding(dp(20), dp(8), dp(20), dp(8));
        result.setPadding(dp(20), dp(6), dp(20), dp(14));
        card.addView(sample);
        card.addView(result);
        card.addView(divider());
        card.addView(switchRow(rtl ? "تایپ پیوسته" : "Continuous typing",
                rtl ? "بعد از ارسال یا پاک کردن کل متن، در همان کادر به گفتن ادامه بده. هر پیام تا ۵ دقیقه."
                        : "Keep speaking after sending or clearing the same field. Up to 5 minutes per message.",
                ThemePrefs.continuous(this), on -> ThemePrefs.setContinuous(this, on)));
        card.addView(divider());
        View command = editRow(s.autoStopWord(),
                ThemePrefs.autoStopCommand(this),
                value -> ThemePrefs.setAutoStopCommand(this, value));
        command.setVisibility(ThemePrefs.autoStopEnabled(this) ? View.VISIBLE : View.GONE);
        card.addView(switchRow(s.autoStop(), s.autoStopSub(),
                ThemePrefs.autoStopEnabled(this), on -> {
                    ThemePrefs.setAutoStopEnabled(this, on);
                    android.transition.TransitionManager.beginDelayedTransition(card);
                    command.setVisibility(on ? View.VISIBLE : View.GONE);
                }));
        card.addView(command);
        card.addView(switchRow(rtl?"تبدیل عددهای گفتاری به رقم":"Format spoken numbers",
                rtl?"مثل ساعت ده و نیم یا شماره تلفن":"For example, times and phone numbers",
                ThemePrefs.spokenNumbers(this),on->ThemePrefs.setSpokenNumbers(this,on)));
        card.addView(actionRow(rtl?"فرمان‌های ویرایش صوتی":"Voice editing commands",v->{
            String examples=rtl?"pause=مکث دیکته\nresume=ادامه دیکته\nnext=پیام بعدی\nword=حذف کلمه آخر\nclear=پاک کن دیکته\nundo=برگردان ویرایش"
                    :"pause=pause dictation\nresume=resume dictation\nnext=next message\nword=delete last word\nclear=clear dictation\nundo=undo edit";
            String saved=ThemePrefs.voiceEdits(this);
            EditText edit=new EditText(this);
            edit.setTypeface(normal);
            edit.setText(saved.isEmpty()?examples:saved);
            edit.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2048)});
            new android.app.AlertDialog.Builder(this).setTitle(rtl?"فرمان‌های ویرایش":"Edit commands")
                    .setMessage(rtl?"هر خط: نام فرمان=عبارت دلخواه. هنگام مکث میکروفون روشن می‌ماند. پیام بعدی فقط خط جدید می‌سازد. برای فعال‌سازی ذخیره کن."
                            :"One action=phrase per line. Pause leaves the microphone on. Next starts a new line without sending. Save to enable.")
                    .setView(edit).setPositiveButton(s.save(),(d,i)->ThemePrefs.setVoiceEdits(this,edit.getText().toString()))
                    .setNeutralButton(rtl?"غیرفعال":"Disable",(d,i)->ThemePrefs.setVoiceEdits(this,""))
                    .setNegativeButton(android.R.string.cancel,null).show();
        }));
        card.addView(divider());
        card.addView(switchRow(s.elongated(), s.elongatedSub(),
                ThemePrefs.elongatedFix(this),
                on -> ThemePrefs.setElongatedFix(this, on)));
        card.addView(divider());
        View customGlossary = multilineEditRow(s.englishTermsCustom(), s.englishTermsCustomHint(),
                ThemePrefs.englishTermsCustom(this),
                value -> ThemePrefs.setEnglishTermsCustom(this, value));
        customGlossary.setVisibility(ThemePrefs.englishTerms(this) ? View.VISIBLE : View.GONE);
        card.addView(switchRow(s.englishTerms(), s.englishTermsSub(),
                ThemePrefs.englishTerms(this), on -> {
                    ThemePrefs.setEnglishTerms(this, on);
                    android.transition.TransitionManager.beginDelayedTransition(card);
                    customGlossary.setVisibility(on ? View.VISIBLE : View.GONE);
                }));
        card.addView(customGlossary);
        card.addView(divider());
        card.addView(switchRow(s.copyClipboard(), s.copyClipboardSub(),
                ThemePrefs.copyClipboard(this),
                on -> ThemePrefs.setCopyClipboard(this, on)));
        return card;
    }

    // ---------- notification settings ----------

    private View makeNotificationCard() {
        LinearLayout card = groupCard();
        card.addView(segmentedRow3(s.notifMode(), s.notifModeSub(),
                new String[]{s.notifNormal(), s.notifMinimal(), s.notifHidden()},
                ThemePrefs.notifMode(this), index -> {
                    ThemePrefs.setNotifMode(this, index);
                    notifySettingsChanged();
                }));
        card.addView(divider());
        card.addView(actionRow(s.notifChannelSettings(), v -> {
            Intent i = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            i.putExtra(Settings.EXTRA_CHANNEL_ID,
                    OverlayService.channelIdForMode(ThemePrefs.notifMode(this)));
            startActivity(i);
        }));
        card.addView(divider());
        card.addView(actionRow(s.notifAppSettings(), v -> {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        }));
        return card;
    }

    private String currentVersion() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException e) { return "–"; }
    }

    private volatile boolean updateCancelRequested = false;

    private View makeUpdates() {
        LinearLayout card = groupCard();
        String installed = currentVersion();
        TextView status = text(rtl ? "فقط با درخواست تو به گیت‌هاب وصل می‌شود." : "Connects to GitHub only when you check.", 14, p.sub, false);
        status.setPadding(dp(18), dp(10), dp(18), dp(10));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(status);
        Button check = new Button(this);
        check.setAllCaps(false);
        check.setTypeface(boldFace);
        check.setTextSize(15);
        check.setText(rtl ? "بررسی به‌روزرسانی" : "Check for updates");
        check.setBackground(ripple(rounded(p.primary, 24, 0, 0), 24, 0x45FFFFFF));
        check.setStateListAnimator(null);
        check.setTextColor(p.onPrimary);
        LinearLayout.LayoutParams lp = wrap();
        lp.setMargins(dp(16), dp(4), dp(16), dp(6));
        card.addView(check, lp);

        android.widget.ProgressBar progress = new android.widget.ProgressBar(
                this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgress(0);
        progress.setVisibility(View.GONE);
        if (Build.VERSION.SDK_INT >= 21) {
            progress.setProgressTintList(ColorStateList.valueOf(p.primary));
        }
        LinearLayout.LayoutParams progLp = wrap();
        progLp.setMargins(dp(18), dp(6), dp(18), dp(4));
        card.addView(progress, progLp);

        Button actionBtn = new Button(this);
        actionBtn.setAllCaps(false);
        actionBtn.setTypeface(boldFace);
        actionBtn.setTextSize(15);
        actionBtn.setBackground(ripple(rounded(p.primaryContainer, 24, 0, 0), 24, withAlpha(p.primary, 50)));
        actionBtn.setStateListAnimator(null);
        actionBtn.setTextColor(p.onPrimaryContainer);
        actionBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams actLp = wrap();
        actLp.setMargins(dp(16), dp(4), dp(16), dp(8));
        card.addView(actionBtn, actLp);

        check.setOnClickListener(v -> {
            int id = ++checkId;
            updateCancelRequested = true;
            actionBtn.setVisibility(View.GONE);
            progress.setVisibility(View.GONE);
            check.setEnabled(false);
            check.setAlpha(.55f);
            status.setText(rtl ? "در حال بررسی گیت‌هاب…" : "Checking GitHub…");
            new Thread(() -> {
                ReleaseCheck response;
                try { response = ReleaseCheck.fetch(installed, true); }
                catch (Exception ignored) { response = null; }
                final ReleaseCheck result = response;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || checkId != id) return;
                    check.setEnabled(true);
                    check.setAlpha(1);
                    if (result == null) {
                        status.setText(rtl ? "بررسی انجام نشد. دوباره تلاش کن یا صفحهٔ نسخه‌ها را باز کن." : "Check failed. Retry or view releases on GitHub.");
                    } else if (!result.newer) {
                        status.setText(rtl ? "برنامه به‌روز است." : "You’re up to date.");
                    } else if (result.download == null) {
                        status.setText(rtl ? "نسخهٔ جدید منتشر شده، اما فایل مناسب این نسخه موجود نیست." : "Update available, but this build is missing.");
                    } else {
                        status.setText(rtl ? "نسخهٔ جدید آمادهٔ دانلود است." : "Update available and ready to download.");
                        actionBtn.setText((rtl ? "دانلود " : "Download ") + "\u2066" + Strings.digits(result.tag, rtl) + "\u2069");
                        actionBtn.setBackground(ripple(rounded(p.primaryContainer, 24, 0, 0), 24, withAlpha(p.primary, 50)));
                        actionBtn.setTextColor(p.onPrimaryContainer);
                        actionBtn.setOnClickListener(btn -> startInAppDownload(result, check, progress, actionBtn, status, id));
                        actionBtn.setVisibility(View.VISIBLE);
                    }
                });
            }, "release-check").start();
        });
        card.addView(actionRow(s.updateCheck(), v -> openLink(ReleaseCheck.RELEASES)));
        return card;
    }

    private void startInAppDownload(ReleaseCheck result, Button check,
                                    android.widget.ProgressBar progress,
                                    Button actionBtn, TextView status, int id) {
        updateCancelRequested = false;
        check.setEnabled(false);
        check.setAlpha(.55f);
        progress.setIndeterminate(true);
        progress.setProgress(0);
        progress.setVisibility(View.VISIBLE);
        status.setText(s.updateDownloading());
        actionBtn.setText(s.updateCancel());
        actionBtn.setOnClickListener(v -> updateCancelRequested = true);

        new Thread(() -> {
            java.io.File outFile = ApkProvider.apkFile(this);
            java.io.File tmpFile = new java.io.File(outFile.getParentFile(), "pending-update.apk");
            boolean ok = false;
            try {
                String currentUrl = result.download;
                javax.net.ssl.HttpsURLConnection conn = null;
                for (int hops = 0; hops < 6; hops++) {
                    java.net.URL u = new java.net.URL(currentUrl);
                    if (!"https".equals(u.getProtocol()) || !("github.com".equals(u.getHost())
                            || u.getHost().endsWith(".githubusercontent.com"))) throw new java.io.IOException();
                    conn = (javax.net.ssl.HttpsURLConnection) u.openConnection();
                    conn.setInstanceFollowRedirects(false);
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(20000);
                    conn.setRequestProperty("User-Agent", "FloatingMic-Android");
                    int code = conn.getResponseCode();
                    if (code >= 300 && code < 400) {
                        String loc = conn.getHeaderField("Location");
                        conn.disconnect();
                        if (loc == null) throw new java.io.IOException("Missing redirect");
                        currentUrl = new java.net.URL(u, loc).toString();
                        conn = null;
                        continue;
                    }
                    if (code != 200) throw new java.io.IOException("HTTP " + code);
                    break;
                }
                if (conn == null) throw new java.io.IOException("No connection");
                long total = conn.getContentLengthLong();
                try (java.io.InputStream in = conn.getInputStream();
                     java.io.FileOutputStream out = new java.io.FileOutputStream(tmpFile)) {
                    byte[] buf = new byte[16384];
                    long readTotal = 0;
                    long lastUi = 0;
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        if (updateCancelRequested || checkId != id) {
                            throw new java.io.IOException("Cancelled");
                        }
                        if (readTotal + n > result.size) throw new java.io.IOException();
                        out.write(buf, 0, n);
                        readTotal += n;
                        long now = android.os.SystemClock.elapsedRealtime();
                        if (now - lastUi >= 120 || (total > 0 && readTotal >= total)) {
                            lastUi = now;
                            final long done = readTotal;
                            final long tot = total;
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed() || checkId != id) return;
                                if (tot > 0) {
                                    int pct = (int) Math.min(100, (done * 100L) / tot);
                                    progress.setIndeterminate(false);
                                    progress.setProgress(pct);
                                    String mbDone = String.format(java.util.Locale.US, "%.1f", done / (1024f * 1024f));
                                    String mbTot = String.format(java.util.Locale.US, "%.1f", tot / (1024f * 1024f));
                                    status.setText(Strings.digits(pct + "%  (" + mbDone + " / " + mbTot + " MB)", rtl));
                                } else {
                                    String mbDone = String.format(java.util.Locale.US, "%.1f", done / (1024f * 1024f));
                                    status.setText(s.updateDownloading() + " " + Strings.digits(mbDone + " MB", rtl));
                                }
                            });
                        }
                    }
                } finally {
                    conn.disconnect();
                }
                if (tmpFile.length() != result.size || !result.hash.equals(LanguagePacks.digest(tmpFile)))
                    throw new java.io.IOException();
                PackageManager pm = getPackageManager();
                android.content.pm.PackageInfo newer = pm.getPackageArchiveInfo(tmpFile.getPath(), PackageManager.GET_SIGNATURES);
                android.content.pm.PackageInfo local = pm.getPackageInfo(getPackageName(), PackageManager.GET_SIGNATURES);
                if (newer == null || !getPackageName().equals(newer.packageName) || newer.versionCode <= local.versionCode
                        || !result.tag.replaceFirst("^[vV]", "").equals(newer.versionName)
                        || newer.signatures == null || newer.signatures.length == 0
                        || !java.util.Arrays.equals(local.signatures, newer.signatures)) throw new java.io.IOException();
                java.nio.file.Files.move(tmpFile.toPath(), outFile.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                ok = true;
            } catch (Exception ignored) {
                tmpFile.delete();
                ok = false;
            }
            final boolean success = ok;
            final boolean cancelled = updateCancelRequested;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || checkId != id) return;
                check.setEnabled(true);
                check.setAlpha(1);
                if (success) {
                    progress.setIndeterminate(false);
                    progress.setProgress(100);
                    status.setText(s.updateReady());
                    actionBtn.setText(s.updateInstall());
                    actionBtn.setBackground(ripple(rounded(p.primary, 24, 0, 0), 24, 0x45FFFFFF));
                    actionBtn.setTextColor(p.onPrimary);
                    actionBtn.setOnClickListener(v -> installDownloadedApk(status));
                } else {
                    progress.setVisibility(View.GONE);
                    status.setText(cancelled ? (rtl ? "دانلود لغو شد." : "Download cancelled.") : s.updateFailed());
                    actionBtn.setText((rtl ? "دانلود " : "Download ") + "\u2066" + Strings.digits(result.tag, rtl) + "\u2069");
                    actionBtn.setOnClickListener(btn -> startInAppDownload(result, check, progress, actionBtn, status, id));
                }
            });
        }, "apk-download").start();
    }

    private void installDownloadedApk(TextView status) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            status.setText(s.updateInstallPerm());
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
            return;
        }
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(ApkProvider.contentUri(), "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(install);
        } catch (Exception e) {
            Toast.makeText(this, s.updateFailed(), Toast.LENGTH_SHORT).show();
        }
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, rtl ? "مرورگر پیدا نشد" : "No browser available", Toast.LENGTH_SHORT).show();
        }
    }

    private void explainInsertion() {
        Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        if (hasAccessibility()) { startActivity(intent); return; }
        new android.app.AlertDialog.Builder(this)
                .setTitle(s.permInsert())
                .setMessage(rtl ? "برای تایپ مستقیم، سرویس دسترسی‌پذیری می‌تواند محتوای پنجره‌ها را ببیند. برنامه متن کادر فعال، محل نشانگر و انتخاب را روی گوشی پردازش می‌کند و متن گفتار را در آن می‌نویسد. این دسترسی اختیاری است. برای استفاده بدون آن، کپی در کلیپ‌بورد را در بخش گفتار فعال کن."
                        : "Accessibility can access window contents. Floating Mic processes the focused field’s text, cursor and selection on this device to insert dictation. This is optional. To paste manually instead, enable clipboard copying under Dictation.")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(rtl ? "ادامه به تنظیمات" : "Open settings", (d, which) -> startActivity(intent)).show();
    }

    // ---------- permissions ----------

    private View makePermissionsCard() {
        LinearLayout card = groupCard();
        card.addView(permissionRow(0, s.permMic(), s.permMicSub(), v -> requestMic()));
        card.addView(divider());
        card.addView(permissionRow(1, s.permOverlay(), s.permOverlaySub(), v -> requestOverlay()));
        card.addView(divider());
        card.addView(permissionRow(2, s.permInsert(), s.permInsertSub(), v ->
                explainInsertion()));
        return card;
    }

    private View permissionRow(int index, String title, String desc,
                               View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(16), dp(14), dp(14), dp(14));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(title);
        row.setOnClickListener(v -> {
            pressSettle(v);
            listener.onClick(v);
        });

        TextView dot = text("", 15, p.sub, true);
        dot.setGravity(Gravity.CENTER);
        row.addView(dot, new LinearLayout.LayoutParams(dp(30), dp(30)));
        statusDots[index] = dot;

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPaddingRelative(dp(10), 0, dp(8), 0);
        texts.addView(text(title, 16, p.text, false));
        TextView d = text(desc, 13, p.sub, false);
        d.setPadding(0, dp(2), 0, 0);
        texts.addView(d);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView pill = text("", 12, p.sub, true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(8), dp(5), dp(8), dp(5));
        row.addView(pill);
        statusPills[index] = pill;

        TextView chevron = text(rtl ? "‹" : "›", 22, p.sub, false);
        chevron.setGravity(Gravity.CENTER);
        chevron.setTextDirection(View.TEXT_DIRECTION_LTR);
        chevron.setPaddingRelative(dp(6), 0, dp(2), 0);
        row.addView(chevron);
        return row;
    }

    private void renderPermission(int index, boolean granted) {
        TextView dot = statusDots[index];
        if (dot == null) return;
        if (granted) {
            dot.setText("✓");
            dot.setTextColor(p.onPrimaryContainer);
            dot.setBackground(circle(p.primaryContainer, 0, 0));
        } else {
            dot.setText(rtl ? String.valueOf("۱۲۳".charAt(index)) : String.valueOf(index + 1));
            dot.setTextColor(p.sub);
            dot.setBackground(circle(p.container, 0, 0));
        }
        TextView pill = statusPills[index];
        if (granted) {
            pill.setText(s.granted());
            pill.setTextColor(p.onPrimaryContainer);
            pill.setBackground(rounded(p.primaryContainer, 999, 0, 0));
        } else {
            pill.setText(index == 2 ? (rtl ? "اختیاری" : "Optional") : s.needed());
            pill.setTextColor(p.sub);
            pill.setBackground(rounded(0x00000000, 999, p.outline, 1));
        }
    }

    // ---------- help ----------

    private View makeHelpCard() {
        LinearLayout card = groupCard();
        String[] tips = s.helpBody().split("\\n");
        String[] topics = rtl ? new String[]{"شروع و پایان ضبط", "درج و جایگزینی متن", "ایموجی و نشانه‌گذاری", "کنترل دکمه", "پردازش و کپی متن", "فرمان توقف و اعلان"}
                : new String[]{"Start and stop", "Editing text", "Emoji & punctuation", "Button gestures", "Processing & clipboard", "Voice stop & notifications"};
        int[] starts = {0, 1, 2, 5, 7, 9, tips.length};
        for (int i = 0; i < topics.length; i++) {
            if (i > 0) card.addView(divider());
            String body = android.text.TextUtils.join("\n\n", java.util.Arrays.copyOfRange(tips, starts[i], starts[i+1]));
            TextView detail = text(body, 14, p.sub, false);
            detail.setPadding(dp(18), 0, dp(18), dp(14));
            detail.setLineSpacing(dp(4), 1f);
            detail.setVisibility(View.GONE);
            card.addView(actionRow(topics[i], v -> expand(card, v, detail)));
            card.addView(detail);
        }
        return card;
    }

    // ---------- small helpers ----------

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        t.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        t.setTextLocale(rtl ? new java.util.Locale("fa") : java.util.Locale.ENGLISH);
        t.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(bold ? boldFace : normal);
        return t;
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private GradientDrawable rounded(int fill, int radiusDp, int strokeColor, int strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) d.setStroke(dp(strokeDp), strokeColor);
        return d;
    }

    private GradientDrawable circle(int fill, int strokeColor, int strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        if (strokeDp > 0) d.setStroke(dp(strokeDp), strokeColor);
        return d;
    }

    private Drawable ripple(Drawable content, int radiusDp, int rippleColor) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    private static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    /** Brief spring press feedback on a tapped row/card. */
    private void pressSettle(View v) {
        v.setScaleX(0.985f);
        v.setScaleY(0.985f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(320)
                .setInterpolator(t -> SpringCurve.SOFT.value(t)).start();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ---------- status & service ----------

    private void refreshStatus() {
        if (toggleButton == null) return;
        renderThemeCards();
        renderPermission(0, hasMic());
        renderPermission(1, hasOverlay());
        renderPermission(2, hasAccessibility());

        boolean on = OverlayService.isRunning();
        mark.sync(on);
        state.setText(on ? (rtl ? "آمادهٔ گفتار" : "Ready to dictate") : (rtl ? "تایپ صوتی" : "Voice typing"));
        hint.setText(on ? (rtl ? "برای ضبط، روی زبانهٔ کنار صفحه بزن" : "Tap the edge tab to start recording") : s.tagline());
        toggleButton.setText(on ? s.stopButton() : s.startButton());
        toggleButton.setTextColor(on ? Color.WHITE : 0xFF151515);
        GradientDrawable button = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                on ? new int[]{0x22FFFFFF,0x11FFFFFF} : new int[]{Color.WHITE,0xFFECECEC});
        button.setCornerRadius(dp(32));
        button.setStroke(dp(1),0x9AFFFFFF);
        toggleButton.setBackground(ripple(button,32,0x55FFFFFF));
    }

    /** Theme/language changes apply to the running overlay immediately. */
    private void notifySettingsChanged() {
        if (!OverlayService.isRunning()) return;
        Intent i = new Intent(this, OverlayService.class);
        i.setAction(OverlayService.ACTION_THEME_CHANGED);
        startService(i); // already foreground; this just delivers the intent
    }

    private boolean hasMic() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasOverlay() {
        return Settings.canDrawOverlays(this);
    }

    private boolean hasAccessibility() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        android.content.ComponentName expected = new android.content.ComponentName(this, InsertAccessibilityService.class);
        for (String id : enabled.split(":")) {
            if (expected.equals(android.content.ComponentName.unflattenFromString(id))) return true;
        }
        return false;
    }

    private void requestMic() {
        if (hasMic()) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } else if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        }
    }

    private void requestOverlay() {
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    private void toggleService() {
        if (OverlayService.isRunning()) {
            stopService(new Intent(this, OverlayService.class));
            Toast.makeText(this, s.stopped(), Toast.LENGTH_SHORT).show();
        } else {
            if (!hasMic()) {
                Toast.makeText(this, s.needMicFirst(), Toast.LENGTH_LONG).show();
                requestMic();
                return;
            }
            if (!hasOverlay()) {
                Toast.makeText(this, s.needOverlayFirst(), Toast.LENGTH_LONG).show();
                requestOverlay();
                return;
            }
            Intent i = new Intent(this, OverlayService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            Toast.makeText(this, s.startedHint(), Toast.LENGTH_LONG).show();
        }
        refreshStatus();
        toggleButton.postDelayed(this::refreshStatus, 350);
    }

    @Override
    protected void onDestroy() {
        updateCancelRequested = true;
        if (transfer != null && transfer.stop == 0) transfer.stop = 1;
        if (transferDialog != null) transferDialog.dismiss();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Palette may have changed (dark mode / wallpaper) while away.
        if (p != null && resolvePalette().bg != p.bg) buildUi(false);
        else refreshStatus();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshStatus();
    }
}
