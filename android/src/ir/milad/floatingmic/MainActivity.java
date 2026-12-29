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

import java.util.ArrayList;
import java.util.List;

/**
 * Settings screen, Material You style: dynamic colour on Android 12+
 * (tonal fallback below that, dark palette when the system is dark),
 * grouped list cards, segmented buttons, one filled primary button.
 * Plain and quiet like Google's own settings — no gradients, no glow.
 *
 * Motion is spring-based ({@link SpringCurve}) and interaction-only:
 * a short staggered entrance, the segmented indicator slide, and a
 * small press settle on selectable cards. Nothing loops or idles.
 *
 * App language (fa RTL / en LTR) and dictation language (fa / en model)
 * are independent toggles, both persisted in {@link ThemePrefs}.
 */
public class MainActivity extends Activity {

    /** Material You tonal palette, resolved per system theme/dynamic colour. */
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
    private TextView updateStatus;
    private Button updateActionButton;
    private String pendingUpdateUrl;
    private java.io.File downloadedUpdate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi(true);
    }

    // ---------- palette ----------

    private Palette resolvePalette() {
        boolean dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        Palette pal = new Palette();
        if (Build.VERSION.SDK_INT >= 31) {
            // Material You dynamic colour, straight from the system.
            pal.bg = sys(dark ? android.R.color.system_neutral1_900
                    : android.R.color.system_neutral1_50);
            pal.card = sys(dark ? android.R.color.system_neutral1_800
                    : android.R.color.system_neutral1_0);
            pal.container = sys(dark ? android.R.color.system_neutral2_800
                    : android.R.color.system_accent2_50);
            pal.primary = sys(dark ? android.R.color.system_accent1_200
                    : android.R.color.system_accent1_600);
            pal.onPrimary = sys(dark ? android.R.color.system_accent1_800
                    : android.R.color.system_accent1_0);
            pal.primaryContainer = sys(dark ? android.R.color.system_accent1_700
                    : android.R.color.system_accent1_100);
            pal.onPrimaryContainer = sys(dark ? android.R.color.system_accent1_100
                    : android.R.color.system_accent1_900);
            pal.text = sys(dark ? android.R.color.system_neutral1_100
                    : android.R.color.system_neutral1_900);
            pal.sub = sys(dark ? android.R.color.system_neutral1_300
                    : android.R.color.system_neutral1_700);
            pal.outline = sys(dark ? android.R.color.system_neutral2_600
                    : android.R.color.system_neutral2_200);
            pal.divider = sys(dark ? android.R.color.system_neutral2_800
                    : android.R.color.system_neutral2_100);
        } else if (dark) {
            pal.bg = 0xFF131314; pal.card = 0xFF1E1F20; pal.container = 0xFF282A2C;
            pal.primary = 0xFFA8C7FA; pal.onPrimary = 0xFF062E6F;
            pal.primaryContainer = 0xFF0842A0; pal.onPrimaryContainer = 0xFFD3E3FD;
            pal.text = 0xFFE3E3E3; pal.sub = 0xFFC4C7C5;
            pal.outline = 0xFF444746; pal.divider = 0xFF2E3032;
        } else {
            pal.bg = 0xFFF0F4F9; pal.card = 0xFFFFFFFF; pal.container = 0xFFE9EEF6;
            pal.primary = 0xFF0B57D0; pal.onPrimary = 0xFFFFFFFF;
            pal.primaryContainer = 0xFFD3E3FD; pal.onPrimaryContainer = 0xFF041E49;
            pal.text = 0xFF1F1F1F; pal.sub = 0xFF444746;
            pal.outline = 0xFFC4C7C5; pal.divider = 0xFFE1E6EE;
        }
        return pal;
    }

    private int sys(int colorRes) {
        return getResources().getColor(colorRes, getTheme());
    }

    // ---------- building the screen ----------

    private void buildUi(boolean animateEntrance) {
        p = resolvePalette();
        s = Strings.of(ThemePrefs.uiLang(this));
        rtl = s.fa;
        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.bg);
        if (Build.VERSION.SDK_INT >= 23) {
            int flags = getWindow().getDecorView().getSystemUiVisibility();
            boolean lightBg = !isDark(p.bg);
            getWindow().getDecorView().setSystemUiVisibility(lightBg
                    ? flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    : flags & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        int scrollY = scroll != null ? scroll.getScrollY() : 0;
        List<View> entrance = new ArrayList<>();

        scroll = new ScrollView(this);
        scroll.setBackgroundColor(p.bg);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        root.setPadding(dp(20), dp(16), dp(20), dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        View header = makeHeader();
        root.addView(header);
        entrance.add(header);

        TextView title = text(s.appName(), 30, p.text, true);
        LinearLayout.LayoutParams titleLp = wrap();
        titleLp.setMargins(0, dp(20), 0, 0);
        root.addView(title, titleLp);
        entrance.add(title);

        TextView tagline = text(s.tagline(), 14, p.sub, false);
        tagline.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams tagLp = wrap();
        tagLp.setMargins(0, dp(6), 0, dp(24));
        root.addView(tagline, tagLp);
        entrance.add(tagline);

        toggleButton = new Button(this);
        toggleButton.setTextSize(16);
        toggleButton.setTypeface(Typeface.DEFAULT_BOLD);
        toggleButton.setAllCaps(false);
        toggleButton.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams toggleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        toggleLp.setMargins(0, 0, 0, dp(8));
        toggleButton.setLayoutParams(toggleLp);
        toggleButton.setOnClickListener(v -> toggleService());
        root.addView(toggleButton);
        entrance.add(toggleButton);

        View language = makeLanguageCard();
        root.addView(sectionLabel(s.sectionLanguage()));
        root.addView(language);
        entrance.add(language);

        root.addView(sectionLabel(s.sectionStyle()));
        View edgeCard = makeThemeCard(0, ThemePrefs.THEME_EDGE, s.themeEdge(), s.themeEdgeSub());
        View islandCard = makeThemeCard(1, ThemePrefs.THEME_ISLAND, s.themeIsland(), s.themeIslandSub());
        root.addView(edgeCard);
        root.addView(islandCard);
        entrance.add(edgeCard);
        entrance.add(islandCard);
        View edgeSettings = makeEdgeSettingsCard();
        root.addView(edgeSettings);
        entrance.add(edgeSettings);

        root.addView(sectionLabel(s.sectionDictation()));
        View dictation = makeDictationCard();
        root.addView(dictation);
        entrance.add(dictation);

        root.addView(sectionLabel(s.sectionNotification()));
        View notification = makeNotificationCard();
        root.addView(notification);
        entrance.add(notification);

        root.addView(sectionLabel(s.sectionUpdate()));
        View update = makeUpdateCard();
        root.addView(update);
        entrance.add(update);

        root.addView(sectionLabel(s.sectionPermissions()));
        View permissions = makePermissionsCard();
        root.addView(permissions);
        entrance.add(permissions);

        View help = makeHelpCard();
        root.addView(help);
        entrance.add(help);

        TextView footer = text(s.footer() + "\n" + s.versionLabel(
                UpdateManager.currentVersion(this),
                !ThemePrefs.hasEnglishModel(this)), 12, p.sub, false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footLp = wrap();
        footLp.setMargins(0, dp(20), 0, 0);
        root.addView(footer, footLp);

        setContentView(scroll);
        refreshStatus();
        if (scrollY > 0) scroll.post(() -> scroll.scrollTo(0, scrollY));

        if (animateEntrance) {
            // One short spring stagger on open; nothing after that.
            for (int i = 0; i < entrance.size(); i++) {
                View v = entrance.get(i);
                v.setAlpha(0f);
                v.setTranslationY(dp(14));
                v.animate().alpha(1f).translationY(0f)
                        .setStartDelay(i * 45L)
                        .setDuration(420)
                        .setInterpolator(t -> SpringCurve.SOFT.value(t))
                        .start();
            }
        }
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
        mark.setBackground(rounded(0xFF101012, 14, 0, 0));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_logo);
        logo.setContentDescription(s.appName());
        FrameLayout.LayoutParams logoLp = new FrameLayout.LayoutParams(dp(34), dp(34));
        logoLp.gravity = Gravity.CENTER;
        mark.addView(logo, logoLp);
        bar.addView(mark, new LinearLayout.LayoutParams(dp(46), dp(46)));

        View spacer = new View(this);
        bar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView chip = text(s.offline(), 12, p.onPrimaryContainer, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(14), dp(6), dp(14), dp(6));
        chip.setBackground(rounded(p.primaryContainer, 999, 0, 0));
        bar.addView(chip);
        return bar;
    }

    private View sectionLabel(String label) {
        TextView t = text(label, 13, p.primary, true);
        LinearLayout.LayoutParams lp = wrap();
        lp.setMargins(dp(6), dp(18), dp(6), dp(8));
        t.setLayoutParams(lp);
        return t;
    }

    /** Grouped list card: white/dark surface, 28dp corners, hairline rows. */
    private LinearLayout groupCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(p.card, 28, 0, 0));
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

    private View makeLanguageCard() {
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
        card.addView(divider());
        if (ThemePrefs.hasEnglishModel(this)) {
            card.addView(languageRow(s.dictationLanguage(), s.faEnSub(),
                    ThemePrefs.modelLang(this), lang -> {
                        ThemePrefs.setModelLang(this, lang);
                        notifySettingsChanged();
                    }));
        } else {
            // Persian-only build: no English model shipped at all.
            card.addView(infoRow(s.dictationLanguage() + " — " + s.persianOnly(),
                    s.persianOnlySub()));
        }
        return card;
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
        TextView d = text(sub, 13, p.sub, false);
        d.setPadding(0, dp(2), 0, dp(12));
        d.setLineSpacing(dp(3), 1f);
        row.addView(d);

        SegmentedControl seg = new SegmentedControl(this);
        seg.configure(first, second, selected, rtl,
                p.container, p.primaryContainer, p.onPrimaryContainer, p.sub, p.outline,
                listener::onIndex);
        row.addView(seg, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        return row;
    }

    // ---------- theme cards (styles 4 and 2, unchanged floating art) ----------

    private View makeThemeCard(int index, final int theme, String title, String desc) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(title);
        card.setOnClickListener(v -> {
            pressSettle(v);
            selectTheme(theme);
        });
        LinearLayout.LayoutParams lp = wrap();
        lp.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(lp);
        themeCards[index] = card;

        TextView radio = text("", 14, p.onPrimary, true);
        radio.setGravity(Gravity.CENTER);
        card.addView(radio, new LinearLayout.LayoutParams(dp(24), dp(24)));
        themeRadios[index] = radio;

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, dp(12), 0);
        texts.addView(text(title, 16, p.text, false));
        TextView d = text(desc, 13, p.sub, false);
        d.setPadding(0, dp(3), 0, 0);
        d.setLineSpacing(dp(3), 1f);
        texts.addView(d);
        card.addView(texts, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        FloatingMicView preview = new FloatingMicView(this);
        preview.setEdgeStyle(ThemePrefs.flatTab(this),
                ThemePrefs.edgeOpacity(this), ThemePrefs.edgeSize(this));
        preview.setPreview(theme, true);
        preview.setLanguage(rtl);
        preview.setContentDescription(title);
        card.addView(preview, new LinearLayout.LayoutParams(dp(118), dp(60)));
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
            themeCards[i].setBackground(ripple(
                    rounded(on ? p.primaryContainer : p.card, 28,
                            on ? p.primary : 0, on ? 2 : 0),
                    28, withAlpha(p.primary, 40)));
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
        row.setPadding(dp(20), dp(12), dp(16), dp(12));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 16, p.text, false));
        if (sub != null && !sub.isEmpty()) {
            TextView d = text(sub, 13, p.sub, false);
            d.setPadding(0, dp(2), dp(10), 0);
            d.setLineSpacing(dp(3), 1f);
            texts.addView(d);
        }
        row.addView(texts, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setContentDescription(title);
        if (Build.VERSION.SDK_INT >= 23) {
            sw.setThumbTintList(ColorStateList.valueOf(p.primary));
            sw.setTrackTintList(ColorStateList.valueOf(p.primaryContainer));
        }
        sw.setOnCheckedChangeListener((v, on) -> listener.onBool(on));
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
        bar.setMax(max - min);
        bar.setProgress(Math.max(min, Math.min(max, value)) - min);
        bar.setContentDescription(title);
        if (Build.VERSION.SDK_INT >= 21) {
            bar.setProgressTintList(ColorStateList.valueOf(p.primary));
            bar.setThumbTintList(ColorStateList.valueOf(p.primary));
        }
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int v = progress + min;
                valueLabel.setText(format.apply(v));
                if (fromUser && !notifyOnReleaseOnly) listener.onInt(v);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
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
                p.container, p.primaryContainer, p.onPrimaryContainer, p.sub, p.outline,
                listener::onIndex);
        row.addView(seg, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        return row;
    }

    private View editRow(String title, String value, boolean url,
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
        edit.setText(value);
        edit.setSingleLine(true);
        edit.setTextSize(14);
        edit.setTextColor(p.text);
        edit.setHintTextColor(p.sub);
        edit.setBackground(rounded(p.container, 14, 0, 0));
        edit.setPadding(dp(14), dp(10), dp(14), dp(10));
        edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        edit.setInputType(url
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI
                : InputType.TYPE_CLASS_TEXT);
        if (url) edit.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        edit.setContentDescription(title);
        line.addView(edit, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button save = new Button(this);
        save.setText(s.save());
        save.setTextSize(14);
        save.setAllCaps(false);
        save.setTextColor(p.onPrimaryContainer);
        save.setBackground(ripple(rounded(p.primaryContainer, 999, 0, 0),
                999, withAlpha(p.primary, 50)));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(44));
        saveLp.setMargins(dp(10), 0, 0, 0);
        save.setLayoutParams(saveLp);
        save.setOnClickListener(v -> {
            listener.onText(edit.getText().toString());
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

    private View actionRow(String title, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(14), dp(16), dp(14));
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
                s.sideRight(), s.sideLeft(),
                ThemePrefs.edgeRight(this) ? 0 : 1, index -> {
                    ThemePrefs.setTabPosition(this, index == 0,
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
        return card;
    }

    // ---------- dictation extras ----------

    private View makeDictationCard() {
        LinearLayout card = groupCard();
        card.addView(segmentedRow(s.insertMode(), s.insertModeSub(),
                s.modeReplaceToEnd(), s.modeInsert(),
                ThemePrefs.insertMode(this) == InsertLogic.MODE_INSERT ? 1 : 0,
                index -> ThemePrefs.setInsertMode(this,
                        index == 1 ? InsertLogic.MODE_INSERT
                                : InsertLogic.MODE_REPLACE_TO_END)));
        card.addView(divider());
        card.addView(switchRow(s.autoStop(), s.autoStopSub(),
                ThemePrefs.autoStopEnabled(this),
                on -> ThemePrefs.setAutoStopEnabled(this, on)));
        card.addView(divider());
        card.addView(editRow(s.autoStopWord(),
                ThemePrefs.autoStopCommand(this), false,
                value -> ThemePrefs.setAutoStopCommand(this, value)));
        card.addView(divider());
        card.addView(switchRow(s.elongated(), s.elongatedSub(),
                ThemePrefs.elongatedFix(this),
                on -> ThemePrefs.setElongatedFix(this, on)));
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

    // ---------- in-app update (GitHub Releases) ----------

    private View makeUpdateCard() {
        LinearLayout card = groupCard();
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(20), dp(14), dp(20), dp(8));
        inner.addView(text(s.updateCheck(), 16, p.text, false));
        TextView sub = text(s.updateSub(UpdateManager.currentVersion(this)),
                13, p.sub, false);
        sub.setPadding(0, dp(2), 0, dp(12));
        sub.setLineSpacing(dp(3), 1f);
        inner.addView(sub);
        updateStatus = text("", 14, p.primary, true);
        updateStatus.setVisibility(View.GONE);
        inner.addView(updateStatus);
        updateActionButton = new Button(this);
        updateActionButton.setText(s.updateCheck());
        updateActionButton.setTextSize(15);
        updateActionButton.setAllCaps(false);
        updateActionButton.setTextColor(p.onPrimary);
        updateActionButton.setBackground(ripple(
                rounded(p.primary, 999, 0, 0), 999, withAlpha(p.onPrimary, 60)));
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50));
        btnLp.setMargins(0, dp(10), 0, dp(6));
        updateActionButton.setLayoutParams(btnLp);
        updateActionButton.setOnClickListener(v -> onUpdateButton());
        inner.addView(updateActionButton);
        card.addView(inner);
        card.addView(divider());
        card.addView(editRow(s.updateUrlLabel(), ThemePrefs.updateUrl(this), true,
                value -> ThemePrefs.setUpdateUrl(this, value)));
        return card;
    }

    private void onUpdateButton() {
        if (downloadedUpdate != null && downloadedUpdate.exists()) {
            if (!UpdateManager.install(this, downloadedUpdate)) {
                Toast.makeText(this, s.installPermission(), Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (pendingUpdateUrl != null) {
            downloadUpdate(pendingUpdateUrl);
            return;
        }
        updateActionButton.setEnabled(false);
        updateStatus.setVisibility(View.VISIBLE);
        updateStatus.setText(s.updateChecking());
        UpdateManager.check(this, ThemePrefs.updateUrl(this),
                new UpdateManager.CheckCallback() {
                    @Override
                    public void onResult(boolean newer, String version,
                                         String apkUrl, String assetName) {
                        updateActionButton.setEnabled(true);
                        if (apkUrl == null) {
                            updateStatus.setText(s.updateNoApk());
                        } else if (!newer) {
                            updateStatus.setText(s.updateLatest(
                                    UpdateManager.currentVersion(MainActivity.this)));
                        } else {
                            pendingUpdateUrl = apkUrl;
                            updateStatus.setText(s.updateAvailable(version));
                            updateActionButton.setText(s.updateDownload());
                        }
                    }

                    @Override
                    public void onError(String message) {
                        updateActionButton.setEnabled(true);
                        updateStatus.setText(s.updateFailed(message));
                    }
                });
    }

    private void downloadUpdate(String apkUrl) {
        updateActionButton.setEnabled(false);
        updateStatus.setText(s.updateDownloading(0));
        UpdateManager.download(this, apkUrl, new UpdateManager.DownloadCallback() {
            @Override public void onProgress(int percent) {
                updateStatus.setText(s.updateDownloading(percent));
            }

            @Override public void onDone(java.io.File apk) {
                downloadedUpdate = apk;
                pendingUpdateUrl = null;
                updateActionButton.setEnabled(true);
                updateActionButton.setText(s.updateDownload());
                updateStatus.setText(s.updateDownloaded());
                if (!UpdateManager.install(MainActivity.this, apk)) {
                    Toast.makeText(MainActivity.this,
                            s.installPermission(), Toast.LENGTH_LONG).show();
                }
            }

            @Override public void onError(String message) {
                updateActionButton.setEnabled(true);
                updateStatus.setText(s.updateFailed(message));
            }
        });
    }

    // ---------- permissions ----------

    private View makePermissionsCard() {
        LinearLayout card = groupCard();
        card.addView(permissionRow(0, s.permMic(), s.permMicSub(), v -> requestMic()));
        card.addView(divider());
        card.addView(permissionRow(1, s.permOverlay(), s.permOverlaySub(), v -> requestOverlay()));
        card.addView(divider());
        card.addView(permissionRow(2, s.permInsert(), s.permInsertSub(), v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        return card;
    }

    private View permissionRow(int index, String title, String desc,
                               View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(14), dp(16), dp(14));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(title);
        row.setOnClickListener(v -> {
            pressSettle(v);
            listener.onClick(v);
        });

        TextView dot = text("", 15, p.sub, true);
        dot.setGravity(Gravity.CENTER);
        row.addView(dot, new LinearLayout.LayoutParams(dp(40), dp(40)));
        statusDots[index] = dot;

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, dp(10), 0);
        texts.addView(text(title, 16, p.text, false));
        TextView d = text(desc, 13, p.sub, false);
        d.setPadding(0, dp(2), 0, 0);
        texts.addView(d);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView pill = text("", 12, p.sub, true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(12), dp(5), dp(12), dp(5));
        row.addView(pill);
        statusPills[index] = pill;

        TextView chevron = text(rtl ? "‹" : "›", 22, p.sub, false);
        chevron.setGravity(Gravity.CENTER);
        chevron.setPadding(dp(6), 0, dp(2), 0);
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
            pill.setText(s.needed());
            pill.setTextColor(p.sub);
            pill.setBackground(rounded(0x00000000, 999, p.outline, 1));
        }
    }

    // ---------- help ----------

    private View makeHelpCard() {
        LinearLayout card = groupCard();
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(20), dp(14), dp(20), dp(16));
        inner.addView(text(s.helpTitle(), 16, p.text, false));
        TextView help = text(s.helpBody(), 13, p.sub, false);
        help.setLineSpacing(dp(5), 1f);
        help.setPadding(0, dp(8), 0, 0);
        inner.addView(help);
        card.addView(inner);
        return card;
    }

    // ---------- small helpers ----------

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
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

        if (OverlayService.isRunning()) {
            toggleButton.setText(s.stopButton());
            toggleButton.setTextColor(p.onPrimaryContainer);
            toggleButton.setBackground(ripple(
                    rounded(p.primaryContainer, 999, 0, 0), 999, withAlpha(p.primary, 50)));
        } else {
            toggleButton.setText(s.startButton());
            toggleButton.setTextColor(p.onPrimary);
            toggleButton.setBackground(ripple(
                    rounded(p.primary, 999, 0, 0), 999, withAlpha(p.onPrimary, 60)));
        }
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
        return enabled != null && enabled.contains(getPackageName());
    }

    private void requestMic() {
        if (Build.VERSION.SDK_INT >= 33) {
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
