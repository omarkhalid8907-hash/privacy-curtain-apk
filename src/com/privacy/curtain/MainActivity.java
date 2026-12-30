package com.privacy.curtain;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity implements PrivacyService.StateListener {

    private static final int REQ_OVERLAY = 2001;
    private static final int REQ_NOTIF = 2002;

    private PhonePreviewView previewView;
    private View permissionCard;
    private TextView statusPill;
    private TextView mainToggleBtn;
    private TextView stopBtn;

    private TextView[] modeChips = new TextView[4];
    private TextView[] presetChips = new TextView[4];
    private View[] tintChips = new View[4];

    private TextView opacityValueTxt;
    private SeekBar opacitySeek;
    private TextView widthLabelTxt;
    private TextView widthValueTxt;
    private SeekBar widthSeek;
    private LinearLayout stripPosGroup;
    private TextView stripPosValueTxt;
    private SeekBar stripPosSeek;
    private TextView softnessValueTxt;
    private SeekBar softnessSeek;
    private TextView touchHintTxt;

    private Switch meshSwitch;
    private Switch bubbleSwitch;
    private Switch touchSafeSwitch;

    private boolean bindingControls = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.bg_root));
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(16);
        int baseTop = dp(18);
        int baseBottom = dp(28);
        root.setPadding(pad, baseTop, pad, baseBottom);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset;
            int botInset;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                topInset = sys.top;
                botInset = sys.bottom;
            } else {
                topInset = insets.getSystemWindowInsetTop();
                botInset = insets.getSystemWindowInsetBottom();
            }
            root.setPadding(pad, baseTop + topInset, pad, baseBottom + botInset);
            return insets;
        });
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(buildHeader());
        root.addView(space(dp(12)));

        permissionCard = buildPermissionCard();
        root.addView(permissionCard);
        root.addView(space(dp(10)));

        // Live Interactive Phone Preview + Main Buttons
        root.addView(buildPreviewCard());
        root.addView(space(dp(14)));

        // Quick Presets
        root.addView(buildPresetsCard());
        root.addView(space(dp(12)));

        // Privacy Modes
        root.addView(buildModesCard());
        root.addView(space(dp(12)));

        // Sliders Fine Tuning
        root.addView(buildSlidersCard());
        root.addView(space(dp(12)));

        // Color Tints
        root.addView(buildTintsCard());
        root.addView(space(dp(12)));

        // Switches (Mesh, Bubble, Touch-safe)
        root.addView(buildSwitchesCard());
        root.addView(space(dp(12)));

        // Tip Card
        root.addView(buildTipCard());

        setContentView(scroll);

        syncUIFromPrefs();
        PrivacyService.setStateListener(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        PrivacyService.setStateListener(this);
        syncUIFromPrefs();
    }

    @Override
    protected void onDestroy() {
        PrivacyService.setStateListener(null);
        super.onDestroy();
    }

    @Override
    public void onStateChanged() {
        runOnUiThread(this::syncUIFromPrefs);
    }

    private View buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        // Shield badge icon
        ImageView badge = new ImageView(this);
        badge.setImageResource(R.drawable.ic_shield);
        badge.setColorFilter(Color.WHITE);
        int bp = dp(10);
        badge.setPadding(bp, bp, bp, bp);
        GradientDrawable bbg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] { 0xFF4F46E5, 0xFF38BDF8 }
        );
        bbg.setCornerRadius(dp(14));
        badge.setBackground(bbg);
        row.addView(badge, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(dp(12));
        tlp.setMarginEnd(dp(8));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextSize(20f);
        title.setTypeface(null, Typeface.BOLD);

        TextView sub = new TextView(this);
        sub.setText("تعتيم جوانب الشاشة لحماية خصوصيتك");
        sub.setTextColor(getColor(R.color.text_secondary));
        sub.setTextSize(12.5f);

        titles.addView(title);
        titles.addView(sub);
        row.addView(titles, tlp);

        statusPill = new TextView(this);
        statusPill.setTextSize(12f);
        statusPill.setTypeface(null, Typeface.BOLD);
        statusPill.setPadding(dp(12), dp(6), dp(12), dp(6));
        row.addView(statusPill);

        return row;
    }

    private View buildPermissionCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_warning_card);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView title = new TextView(this);
        title.setText("مطلوب صلاحية الظهور فوق التطبيقات");
        title.setTextColor(0xFFFCA5A5);
        title.setTextSize(14.5f);
        title.setTypeface(null, Typeface.BOLD);

        TextView desc = new TextView(this);
        desc.setText("لكي يعمل التعتيم فوق واتساب والمتصفح والكيبورد، اسمح للتطبيق بالعرض فوق التطبيقات الأخرى (مرة واحدة فقط).");
        desc.setTextColor(0xFFE5C7C7);
        desc.setTextSize(12.5f);
        desc.setPadding(0, dp(5), 0, dp(10));

        Button btn = new Button(this);
        btn.setText("منح الصلاحية الآن");
        btn.setAllCaps(false);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(13.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setBackgroundResource(R.drawable.bg_button_primary);
        btn.setOnClickListener(v -> requestOverlayPermission());

        card.addView(title);
        card.addView(desc);
        card.addView(btn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        return card;
    }

    private View buildPreviewCard() {
        LinearLayout card = createCard();
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView label = new TextView(this);
        label.setText("معاينة مباشرة للشاشة");
        label.setTextColor(getColor(R.color.text_secondary));
        label.setTextSize(12.5f);
        label.setGravity(Gravity.CENTER);
        card.addView(label);
        card.addView(space(dp(6)));

        previewView = new PhonePreviewView(this);
        previewView.setOnStripDragListener(centerPct -> {
            if (!bindingControls) {
                bindingControls = true;
                stripPosSeek.setProgress(centerPct - 10);
                stripPosValueTxt.setText(centerPct + "%");
                bindingControls = false;
                notifyServiceUpdate();
            }
        });
        card.addView(previewView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(296)));
        card.addView(space(dp(12)));

        // Action row: Main Toggle + Stop
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);

        mainToggleBtn = new TextView(this);
        mainToggleBtn.setGravity(Gravity.CENTER);
        mainToggleBtn.setTextColor(Color.WHITE);
        mainToggleBtn.setTextSize(15.5f);
        mainToggleBtn.setTypeface(null, Typeface.BOLD);
        mainToggleBtn.setPadding(dp(12), dp(13), dp(12), dp(13));
        mainToggleBtn.setOnClickListener(v -> onMainToggleClicked());

        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        actions.addView(mainToggleBtn, mlp);

        stopBtn = new TextView(this);
        stopBtn.setText("إيقاف");
        stopBtn.setGravity(Gravity.CENTER);
        stopBtn.setTextColor(0xFFFCA5A5);
        stopBtn.setTextSize(14f);
        stopBtn.setTypeface(null, Typeface.BOLD);
        stopBtn.setBackgroundResource(R.drawable.bg_button_stop);
        stopBtn.setPadding(dp(18), dp(13), dp(18), dp(13));
        stopBtn.setOnClickListener(v -> {
            PrivacyService.sendAction(this, PrivacyService.ACTION_STOP);
            Toast.makeText(this, "تم إيقاف ستار الخصوصية", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMarginStart(dp(10));
        actions.addView(stopBtn, slp);

        card.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private View buildPresetsCard() {
        LinearLayout card = createCard();
        card.addView(sectionTitle("قوالب سريعة"));
        card.addView(space(dp(10)));

        String[] names = new String[] { "مواصلات", "مكتب", "ليلي", "كلمة سر" };
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView chip = makeChip(names[i]);
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setOnClickListener(v -> {
                PrivacyPrefs.applyPreset(this, idx);
                syncUIFromPrefs();
                notifyServiceUpdate();
                highlightPresetTemporarily(idx);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.setMarginStart(dp(6));
            row.addView(chip, lp);
            presetChips[i] = chip;
        }
        card.addView(row);
        return card;
    }

    private void highlightPresetTemporarily(int idx) {
        for (int i = 0; i < presetChips.length; i++) {
            presetChips[i].setBackgroundResource(i == idx ? R.drawable.bg_chip_selected : R.drawable.bg_chip);
            presetChips[i].setTextColor(i == idx ? Color.WHITE : getColor(R.color.text_secondary));
        }
    }

    private View buildModesCard() {
        LinearLayout card = createCard();
        card.addView(sectionTitle("وضع التعتيم"));
        card.addView(space(dp(10)));

        String[] labels = new String[] { "جناب فقط", "إطار كامل", "شريط قراءة", "شامل + جناب" };

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);

        for (int i = 0; i < labels.length; i++) {
            final int mode = i;
            TextView chip = makeChip(labels[i]);
            chip.setOnClickListener(v -> {
                PrivacyPrefs.setMode(this, mode);
                syncUIFromPrefs();
                notifyServiceUpdate();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 2 == 1) lp.setMarginStart(dp(8));
            if (i < 2) row1.addView(chip, lp);
            else row2.addView(chip, lp);
            modeChips[i] = chip;
        }

        card.addView(row1);
        card.addView(space(dp(8)));
        card.addView(row2);
        return card;
    }

    private View buildSlidersCard() {
        LinearLayout card = createCard();
        card.addView(sectionTitle("تخصيص الشدة والأبعاد"));
        card.addView(space(dp(10)));

        // Opacity (15..98)
        opacityValueTxt = new TextView(this);
        opacitySeek = makeSeekBar(83); // 15 + 83 = 98
        card.addView(sliderHeader("شدة التعتيم", opacityValueTxt));
        card.addView(opacitySeek);
        touchHintTxt = new TextView(this);
        touchHintTxt.setTextSize(11f);
        touchHintTxt.setTextColor(getColor(R.color.text_muted));
        touchHintTxt.setPadding(0, dp(2), 0, dp(8));
        card.addView(touchHintTxt);

        // Side Width / Strip Height
        widthLabelTxt = new TextView(this);
        widthLabelTxt.setTextColor(getColor(R.color.text_primary));
        widthLabelTxt.setTextSize(13.5f);
        widthValueTxt = new TextView(this);
        widthSeek = makeSeekBar(45);
        card.addView(sliderHeaderCustom(widthLabelTxt, widthValueTxt));
        card.addView(widthSeek);
        card.addView(space(dp(10)));

        // Strip vertical position (only visible in MODE_STRIP)
        stripPosGroup = new LinearLayout(this);
        stripPosGroup.setOrientation(LinearLayout.VERTICAL);
        stripPosValueTxt = new TextView(this);
        stripPosSeek = makeSeekBar(80); // 10..90
        stripPosGroup.addView(sliderHeader("مكان شريط القراءة (أو اسحب من المعاينة)", stripPosValueTxt));
        stripPosGroup.addView(stripPosSeek);
        stripPosGroup.addView(space(dp(10)));
        card.addView(stripPosGroup);

        // Softness (0..100)
        softnessValueTxt = new TextView(this);
        softnessSeek = makeSeekBar(100);
        card.addView(sliderHeader("نعومة التدرج على الحواف", softnessValueTxt));
        card.addView(softnessSeek);

        bindSliderListeners();
        return card;
    }

    private void bindSliderListeners() {
        opacitySeek.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onChanged(int p) {
                if (bindingControls) return;
                int val = 15 + p;
                PrivacyPrefs.setOpacity(MainActivity.this, val);
                updateOpacityText();
                previewView.refreshFromPrefs();
                notifyServiceUpdate();
            }
        });

        widthSeek.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onChanged(int p) {
                if (bindingControls) return;
                int mode = PrivacyPrefs.getMode(MainActivity.this);
                if (mode == PrivacyPrefs.MODE_STRIP) {
                    int val = 10 + p;
                    PrivacyPrefs.setStripHeight(MainActivity.this, val);
                    widthValueTxt.setText(val + "%");
                } else {
                    int val = 10 + p;
                    PrivacyPrefs.setSideWidth(MainActivity.this, val);
                    widthValueTxt.setText(val + "% كل جنب");
                }
                previewView.refreshFromPrefs();
                notifyServiceUpdate();
            }
        });

        stripPosSeek.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onChanged(int p) {
                if (bindingControls) return;
                int val = 10 + p;
                PrivacyPrefs.setStripCenter(MainActivity.this, val);
                stripPosValueTxt.setText(val + "%");
                previewView.refreshFromPrefs();
                notifyServiceUpdate();
            }
        });

        softnessSeek.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onChanged(int p) {
                if (bindingControls) return;
                PrivacyPrefs.setSoftness(MainActivity.this, p);
                softnessValueTxt.setText(p <= 5 ? "حاد" : p + "%");
                previewView.refreshFromPrefs();
                notifyServiceUpdate();
            }
        });
    }

    private View buildTintsCard() {
        LinearLayout card = createCard();
        card.addView(sectionTitle("لون التعتيم"));
        card.addView(space(dp(10)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        for (int i = 0; i < PrivacyPrefs.TINT_COLORS.length; i++) {
            final int idx = i;
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(6), dp(9), dp(6), dp(9));

            View dot = new View(this);
            GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            dg.setColor(0xFF000000 | PrivacyPrefs.TINT_COLORS[i]);
            dg.setStroke(dp(1), 0xFF64748B);
            dot.setBackground(dg);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(14), dp(14));
            dlp.setMarginEnd(dp(6));
            chip.addView(dot, dlp);

            TextView tv = new TextView(this);
            tv.setText(PrivacyPrefs.TINT_NAMES[i]);
            tv.setTextSize(12.5f);
            tv.setTextColor(getColor(R.color.text_primary));
            chip.addView(tv);

            chip.setOnClickListener(v -> {
                PrivacyPrefs.setColorIndex(this, idx);
                syncUIFromPrefs();
                notifyServiceUpdate();
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.setMarginStart(dp(6));
            row.addView(chip, lp);
            tintChips[i] = chip;
        }
        card.addView(row);
        return card;
    }

    private View buildSwitchesCard() {
        LinearLayout card = createCard();
        card.addView(sectionTitle("خيارات إضافية"));
        card.addView(space(dp(8)));

        meshSwitch = addSwitchRow(card, "شبكة مانعة للتلصص",
                "خطوط دقيقة على الجناب تصعّب القراءة من الزاوية",
                checked -> {
                    if (bindingControls) return;
                    PrivacyPrefs.setMeshEnabled(this, checked);
                    previewView.refreshFromPrefs();
                    notifyServiceUpdate();
                });

        card.addView(divider());

        bubbleSwitch = addSwitchRow(card, "زر التحكم العائم",
                "أيقونة صغيرة على طرف الشاشة للإخفاء والإظهار بلمسة واحدة",
                checked -> {
                    if (bindingControls) return;
                    PrivacyPrefs.setShowBubble(this, checked);
                    notifyServiceUpdate();
                });

        card.addView(divider());

        touchSafeSwitch = addSwitchRow(card, "حماية اللمس (أندرويد 12+)",
                "يمنع حجب الضغط على حروف الكيبورد الجانبية (حد أقصى 79%)",
                checked -> {
                    if (bindingControls) return;
                    PrivacyPrefs.setTouchSafe(this, checked);
                    updateOpacityText();
                    previewView.refreshFromPrefs();
                    notifyServiceUpdate();
                });

        return card;
    }

    private View buildTipCard() {
        LinearLayout card = createCard();
        TextView t = new TextView(this);
        t.setText("نصيحة سريعة: تقدر تضيف زر «ستار الخصوصية» في شريط الإشعارات العلوي (Quick Settings) علشان تشغّله وتقفله فوراً من أي تطبيق.\n\nملاحظة: التطبيق يعمل كفلتر تعتيم برمجي لتقليل وضوح الأطراف والتركيز على منتصف الشاشة، ولا يغيّر زاوية استقطاب الشاشة الفيزيائية مثل اللاصقة الزجاجية.");
        t.setTextColor(getColor(R.color.text_secondary));
        t.setTextSize(12f);
        t.setLineSpacing(dp(3), 1.0f);
        card.addView(t);
        return card;
    }

    private void syncUIFromPrefs() {
        bindingControls = true;

        boolean hasOverlay = Settings.canDrawOverlays(this);
        permissionCard.setVisibility(hasOverlay ? View.GONE : View.VISIBLE);

        boolean running = PrivacyPrefs.isRunning(this);
        boolean paused = PrivacyPrefs.isPaused(this);

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(16));
        if (running && !paused) {
            statusPill.setText("● شغال");
            statusPill.setTextColor(0xFF6EE7B7);
            pillBg.setColor(0xFF0A2E25);
            pillBg.setStroke(dp(1), 0xFF10B981);

            mainToggleBtn.setText("إخفاء التعتيم مؤقتاً");
            mainToggleBtn.setBackgroundResource(R.drawable.bg_button_active);
            stopBtn.setVisibility(View.VISIBLE);
        } else if (running && paused) {
            statusPill.setText("● مخفي");
            statusPill.setTextColor(0xFFFCD34D);
            pillBg.setColor(0xFF33270D);
            pillBg.setStroke(dp(1), 0xFFF59E0B);

            mainToggleBtn.setText("إظهار التعتيم الآن");
            mainToggleBtn.setBackgroundResource(R.drawable.bg_button_primary);
            stopBtn.setVisibility(View.VISIBLE);
        } else {
            statusPill.setText("○ متوقف");
            statusPill.setTextColor(getColor(R.color.text_secondary));
            pillBg.setColor(0xFF192340);
            pillBg.setStroke(dp(1), 0xFF334155);

            mainToggleBtn.setText("تشغيل تعتيم الشاشة");
            mainToggleBtn.setBackgroundResource(R.drawable.bg_button_primary);
            stopBtn.setVisibility(View.GONE);
        }
        statusPill.setBackground(pillBg);

        // Modes
        int mode = PrivacyPrefs.getMode(this);
        for (int i = 0; i < modeChips.length; i++) {
            boolean sel = (i == mode);
            modeChips[i].setBackgroundResource(sel ? R.drawable.bg_chip_selected : R.drawable.bg_chip);
            modeChips[i].setTextColor(sel ? Color.WHITE : getColor(R.color.text_secondary));
            modeChips[i].setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
        }

        // Opacity
        int op = PrivacyPrefs.getOpacity(this);
        opacitySeek.setProgress(op - 15);
        updateOpacityText();

        // Width / Strip height
        if (mode == PrivacyPrefs.MODE_STRIP) {
            widthLabelTxt.setText("ارتفاع الشريط الواضح");
            int sh = PrivacyPrefs.getStripHeight(this);
            widthSeek.setMax(45); // 10..55
            widthSeek.setProgress(sh - 10);
            widthValueTxt.setText(sh + "%");
            stripPosGroup.setVisibility(View.VISIBLE);
            int sc = PrivacyPrefs.getStripCenter(this);
            stripPosSeek.setProgress(sc - 10);
            stripPosValueTxt.setText(sc + "%");
        } else {
            widthLabelTxt.setText("عرض التعتيم الجانبي");
            int sw = PrivacyPrefs.getSideWidth(this);
            widthSeek.setMax(34); // 10..44
            widthSeek.setProgress(Math.min(34, sw - 10));
            widthValueTxt.setText(sw + "% كل جنب");
            stripPosGroup.setVisibility(View.GONE);
        }

        // Softness
        int soft = PrivacyPrefs.getSoftness(this);
        softnessSeek.setProgress(soft);
        softnessValueTxt.setText(soft <= 5 ? "حاد" : soft + "%");

        // Tints
        int colorIdx = PrivacyPrefs.getColorIndex(this);
        for (int i = 0; i < tintChips.length; i++) {
            tintChips[i].setBackgroundResource(i == colorIdx ? R.drawable.bg_chip_selected : R.drawable.bg_chip);
        }

        // Switches
        meshSwitch.setChecked(PrivacyPrefs.isMeshEnabled(this));
        bubbleSwitch.setChecked(PrivacyPrefs.isShowBubble(this));
        touchSafeSwitch.setChecked(PrivacyPrefs.isTouchSafe(this));

        previewView.refreshFromPrefs();
        bindingControls = false;
    }

    private void updateOpacityText() {
        int raw = PrivacyPrefs.getOpacity(this);
        int mode = PrivacyPrefs.getMode(this);
        boolean coversCenter = (mode == PrivacyPrefs.MODE_VIGNETTE || mode == PrivacyPrefs.MODE_FULL);
        int eff = Math.round(PrivacyPrefs.getEffectiveOpacity(this, coversCenter) * 100f);

        if (eff < raw) {
            opacityValueTxt.setText(eff + "% (آمن)");
            touchHintTxt.setText(coversCenter
                    ? "تم تحديد الشدة عند 79% في هذا الوضع لضمان عدم تعطل اللمس على أندرويد 12+"
                    : "مفعل وضع حماية اللمس (الحد الأقصى 79% لتعمل حروف الكيبورد الجانبية بسلاسة)");
        } else {
            opacityValueTxt.setText(raw + "%");
            touchHintTxt.setText(!PrivacyPrefs.isTouchSafe(this) && !coversCenter && raw > 80
                    ? "تنبيه: فوق 80% قد يتوقف اللمس فوق الحواف الداكنة فقط بينما يظل المنتصف طبيعياً"
                    : "تقدر تلمس وتكتب في كل أجزاء الشاشة بشكل طبيعي");
        }
    }

    private void onMainToggleClicked() {
        if (!Settings.canDrawOverlays(this)) {
            requestOverlayPermission();
            return;
        }
        maybeRequestNotificationPermission();

        boolean running = PrivacyPrefs.isRunning(this);
        boolean paused = PrivacyPrefs.isPaused(this);

        if (!running) {
            PrivacyService.sendAction(this, PrivacyService.ACTION_START);
        } else if (paused) {
            PrivacyService.sendAction(this, PrivacyService.ACTION_RESUME);
        } else {
            PrivacyService.sendAction(this, PrivacyService.ACTION_PAUSE);
        }
    }

    private void notifyServiceUpdate() {
        if (PrivacyPrefs.isRunning(this) && Settings.canDrawOverlays(this)) {
            if (!PrivacyService.refreshActiveInstance()) {
                PrivacyService.sendAction(this, PrivacyService.ACTION_UPDATE);
            }
        }
    }

    private void requestOverlayPermission() {
        try {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            startActivityForResult(intent, REQ_OVERLAY);
        } catch (Throwable t) {
            Intent fallback = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
            startActivityForResult(fallback, REQ_OVERLAY);
        }
    }

    private void maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_NOTIF);
            }
        }
    }

    // ---- UI Helper Builders ----

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(15), dp(14), dp(15), dp(14));
        return card;
    }

    private TextView sectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(getColor(R.color.text_primary));
        tv.setTextSize(14.5f);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    private TextView makeChip(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(13f);
        tv.setPadding(dp(6), dp(10), dp(6), dp(10));
        tv.setBackgroundResource(R.drawable.bg_chip);
        tv.setTextColor(getColor(R.color.text_secondary));
        return tv;
    }

    private LinearLayout sliderHeader(String label, TextView valueTv) {
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(getColor(R.color.text_primary));
        l.setTextSize(13.5f);
        return sliderHeaderCustom(l, valueTv);
    }

    private LinearLayout sliderHeaderCustom(TextView labelTv, TextView valueTv) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(2), 0, dp(4));

        row.addView(labelTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        valueTv.setTextColor(getColor(R.color.accent_sky));
        valueTv.setTextSize(13f);
        valueTv.setTypeface(null, Typeface.BOLD);
        row.addView(valueTv);
        return row;
    }

    private SeekBar makeSeekBar(int max) {
        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setProgressDrawable(getDrawable(R.drawable.seekbar_progress));
        sb.setThumb(getDrawable(R.drawable.seekbar_thumb));
        sb.setSplitTrack(false);
        sb.setPadding(dp(10), dp(8), dp(10), dp(8));
        return sb;
    }

    private Switch addSwitchRow(LinearLayout parent, String title, String subtitle, SwitchListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(getColor(R.color.text_primary));
        t.setTextSize(13.5f);
        t.setTypeface(null, Typeface.BOLD);

        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextColor(getColor(R.color.text_secondary));
        s.setTextSize(11.5f);

        col.addView(t);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        int[][] states = new int[][] {
                new int[] { android.R.attr.state_checked },
                new int[] {}
        };
        sw.setThumbTintList(new android.content.res.ColorStateList(states, new int[] { 0xFFFFFFFF, 0xFFCBD5E1 }));
        sw.setTrackTintList(new android.content.res.ColorStateList(states, new int[] { 0xFF6366F1, 0xFF334155 }));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> listener.onToggle(isChecked));
        LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swlp.setMarginStart(dp(10));
        row.addView(sw, swlp);

        row.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        parent.addView(row);
        return sw;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0xFF1F2B4A);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        v.setLayoutParams(lp);
        return v;
    }

    private View space(int px) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px));
        return v;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private interface SwitchListener {
        void onToggle(boolean checked);
    }

    private abstract static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        abstract void onChanged(int progress);
        @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) { onChanged(progress); }
        @Override public void onStartTrackingTouch(SeekBar seekBar) {}
        @Override public void onStopTrackingTouch(SeekBar seekBar) {}
    }
}
