package com.hoshinocapsule;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 设置页：
 * - 星河岛展开卡片样式（紧凑单行 / 详情仪表盘、显示内容二选一）
 * - 胶囊速率模式
 * - 胶囊与卡片图标（内置实时星河岛收起态胶囊 + 展开大卡片联动预览台 & 可视化图标画廊卡片）
 * - 展开卡片整卡宽度绝对居中开关 + 50.00% 左右位置无极拖动条（含微调与一键归中）
 * - 外观主题与界面风格
 */
public class SettingsActivity extends Activity {
    private static final int STEP_BP = 5; // 微调按钮单次步进 0.05%（5 基点）
    private static final long DRAG_BROADCAST_INTERVAL_MS = 80L;

    private Ui ui;
    private String signature;

    // 实时预览台引用（切换本页任意星河岛设置项或拖动 50.00% 滑块时均实时联动刷新）
    private LinearLayout stageExpBox;
    private ImageView stageCapIconView;
    private ImageView stageSubPillIconView;
    private ImageView stageExpIconView;
    private TextView stageActiveTagView;
    private TextView stageCapLeftRate;
    private View stageCapCameraHole;
    private TextView stageCapRightRate;
    private TextView stageExpTitleView;
    private TextView stageExpSubtitleView;
    private TextView stageExpCompactStopBtn;
    private TextView stageExpDashBottomStopBtn;
    private LinearLayout stageDashTilesBox;

    // 文字整卡绝对居中与 50.00% 左右位置拖动条控件引用
    private Switch centerTextSwitch;
    private LinearLayout posSliderBox;
    private SeekBar posSeekBar;
    private TextView posValueBadge;
    private TextView posResetBtn;
    private boolean updatingPosProgrammatically = false;
    private long lastDragBroadcastElapsed = 0L;

    private final Bitmap[] previewIconBitmaps = new Bitmap[Ui.DASH_ICON_KEYS.length];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ui = new Ui(this);
        signature = ui.signature();
        setTheme(ui.activityThemeRes());
        super.onCreate(savedInstanceState);
        ui.setupStatusBar(this);
        prepareIconBitmaps();
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ui == null || !new Ui(this).signature().equals(signature)) {
            recreate();
        }
    }

    private void prepareIconBitmaps() {
        for (int i = 0; i < Ui.DASH_ICON_KEYS.length; i++) {
            String k = Ui.DASH_ICON_KEYS[i];
            if ("app".equals(k)) {
                previewIconBitmaps[i] = Icons.appIconBadgeForPreview(this, IslandModule.FLCLASH, ui.accentKey);
            } else {
                previewIconBitmaps[i] = Icons.dashboardBadge(k, ui.accentKey);
            }
        }
    }

    private int iconIndexOf(String key) {
        for (int i = 0; i < Ui.DASH_ICON_KEYS.length; i++) {
            if (Ui.DASH_ICON_KEYS[i].equals(key)) return i;
        }
        return 0;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(ui.bg());
        Ui.applySystemBarsPadding(scroll);

        final int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(8), pad, dp(28));
        scroll.addView(root);

        // 顶栏：统一极简线条返回按钮 + 标题
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int size = dp(40);
        bar.addView(ui.topIconButton(this, "返回",
                Icons.back(this, ui.topIconColor(), dp(20)), v -> finish()));

        TextView title = ui.text(this, "设置", 20f, ui.text, true);
        title.setGravity(Gravity.CENTER);
        bar.addView(title, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(new View(this), new LinearLayout.LayoutParams(size, size));
        root.addView(bar);

        // 星河岛显示
        root.addView(ui.sectionTitle(this, "星河岛显示"));

        // 1. 展开卡片样式（紧凑单行 / 详情仪表盘 + 仪表盘显示内容二选一）
        LinearLayout cardStyleBox = ui.card(this);
        cardStyleBox.addView(ui.text(this, "展开卡片样式", 16f, ui.text, true));
        TextView csDesc = ui.text(this,
                "切换展开大卡片排版；「详情仪表盘」可按需选择显示全部四项或仅上传 + 下载，点选即时生效",
                12f, ui.sub, false);
        csDesc.setPadding(0, dp(3), 0, dp(10));
        csDesc.setLineSpacing(0, 1.15f);
        cardStyleBox.addView(csDesc);

        LinearLayout csRow = new LinearLayout(this);
        csRow.setOrientation(LinearLayout.HORIZONTAL);
        String curCardStyle = Ui.getCardStyle(this);
        final TextView[] csBtns = new TextView[Ui.CARD_STYLE_KEYS.length];
        final LinearLayout dashBox = new LinearLayout(this);
        dashBox.setOrientation(LinearLayout.VERTICAL);

        for (int i = 0; i < Ui.CARD_STYLE_KEYS.length; i++) {
            final int idx = i;
            final String key = Ui.CARD_STYLE_KEYS[i];
            boolean sel = key.equals(curCardStyle);
            TextView btn = ui.text(this, Ui.CARD_STYLE_NAMES[i], 14f, sel ? ui.accent : ui.sub, sel);
            btn.setGravity(Gravity.CENTER);
            btn.setPadding(0, dp(12), 0, dp(12));
            applySelectPill(btn, sel);
            csBtns[i] = btn;
            btn.setOnClickListener(v -> {
                Ui.setCardStyle(this, key);
                for (int k = 0; k < csBtns.length; k++) {
                    boolean on = (k == idx);
                    csBtns[k].setTextColor(on ? ui.accent : ui.sub);
                    csBtns[k].getPaint().setFakeBoldText(on);
                    csBtns[k].invalidate();
                    applySelectPill(csBtns[k], on);
                }
                dashBox.setAlpha("dashboard".equals(key) ? 1.0f : 0.55f);
                refreshLivePreviewStage();
            });
            csRow.addView(btn, Ui.half(this, i == 0));
        }
        cardStyleBox.addView(csRow);

        // 仪表盘显示内容（二选一：全部显示 / 上传 + 下载）
        dashBox.setAlpha("dashboard".equals(curCardStyle) ? 1.0f : 0.55f);
        dashBox.addView(ui.dividerView(this), Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.6f)), dp(14), 0));
        TextView dashTitle = ui.text(this, "仪表盘显示内容", 13.5f, ui.sub, true);
        dashTitle.setPadding(0, dp(12), 0, dp(4));
        dashBox.addView(dashTitle);

        final ImageView[] dmRadios = new ImageView[Ui.DASH_METRIC_KEYS.length];
        final TextView[] dmLabels = new TextView[Ui.DASH_METRIC_KEYS.length];
        final TextView[] dmBadges = new TextView[Ui.DASH_METRIC_KEYS.length];
        String curDashMetrics = Ui.getDashboardMetrics(this);

        for (int i = 0; i < Ui.DASH_METRIC_KEYS.length; i++) {
            final int idx = i;
            final String mKey = Ui.DASH_METRIC_KEYS[i];
            boolean sel = mKey.equals(curDashMetrics);

            if (i > 0) {
                dashBox.addView(ui.dividerView(this));
            }

            LinearLayout mRow = new LinearLayout(this);
            mRow.setOrientation(LinearLayout.HORIZONTAL);
            mRow.setGravity(Gravity.CENTER_VERTICAL);
            mRow.setPadding(0, dp(12), 0, dp(12));

            ImageView radio = new ImageView(this);
            radio.setImageDrawable(ui.radioIcon(this, sel));
            dmRadios[i] = radio;
            int rSize = dp(22);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(rSize, rSize);
            rlp.rightMargin = dp(12);
            mRow.addView(radio, rlp);

            TextView lb = ui.text(this, Ui.DASH_METRIC_NAMES[i], 15f, sel ? ui.accent : ui.text, sel);
            dmLabels[i] = lb;
            mRow.addView(lb, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView preview = ui.text(this, Ui.DASH_METRIC_PREVIEWS[i], 11.5f,
                    sel ? ui.accent : ui.sub, true);
            preview.setPadding(dp(10), dp(4), dp(10), dp(4));
            preview.setBackground(ui.roundRing(
                    sel ? ui.accentSoft : ui.chip,
                    dp(12),
                    sel ? Math.max(1, dp(0.8f)) : 0,
                    ui.accentBorder));
            dmBadges[i] = preview;
            mRow.addView(preview);

            mRow.setOnClickListener(v -> {
                if (!"dashboard".equals(Ui.getCardStyle(this))) {
                    Ui.setCardStyle(this, "dashboard");
                    for (int k = 0; k < csBtns.length; k++) {
                        boolean on = "dashboard".equals(Ui.CARD_STYLE_KEYS[k]);
                        csBtns[k].setTextColor(on ? ui.accent : ui.sub);
                        csBtns[k].getPaint().setFakeBoldText(on);
                        csBtns[k].invalidate();
                        applySelectPill(csBtns[k], on);
                    }
                    dashBox.setAlpha(1.0f);
                }
                Ui.setDashboardMetrics(this, mKey);
                for (int k = 0; k < Ui.DASH_METRIC_KEYS.length; k++) {
                    boolean on = (k == idx);
                    dmRadios[k].setImageDrawable(ui.radioIcon(this, on));
                    dmLabels[k].setTextColor(on ? ui.accent : ui.text);
                    dmLabels[k].getPaint().setFakeBoldText(on);
                    dmLabels[k].invalidate();
                    dmBadges[k].setTextColor(on ? ui.accent : ui.sub);
                    dmBadges[k].setBackground(ui.roundRing(
                            on ? ui.accentSoft : ui.chip,
                            dp(12),
                            on ? Math.max(1, dp(0.8f)) : 0,
                            ui.accentBorder));
                }
                refreshLivePreviewStage();
            });
            dashBox.addView(mRow);
        }

        cardStyleBox.addView(dashBox);
        root.addView(cardStyleBox);

        // 2. 胶囊速率显示（三选一）
        LinearLayout capsuleCard = ui.card(this);
        capsuleCard.addView(ui.text(this, "胶囊速率显示", 16f, ui.text, true));
        TextView capDesc = ui.text(this, "点选后实时同步至状态栏胶囊；与展开大卡片的显示项互不影响", 12f, ui.sub, false);
        capDesc.setPadding(0, dp(3), 0, dp(8));
        capsuleCard.addView(capDesc);

        final ImageView[] radios = new ImageView[Ui.CAPSULE_KEYS.length];
        final TextView[] labels = new TextView[Ui.CAPSULE_KEYS.length];
        final TextView[] badges = new TextView[Ui.CAPSULE_KEYS.length];
        String curCapMode = Ui.getCapsuleMode(this);

        for (int i = 0; i < Ui.CAPSULE_KEYS.length; i++) {
            final int idx = i;
            final String key = Ui.CAPSULE_KEYS[i];
            boolean sel = key.equals(curCapMode);

            if (i > 0) {
                capsuleCard.addView(ui.dividerView(this));
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(13), 0, dp(13));

            ImageView radio = new ImageView(this);
            radio.setImageDrawable(ui.radioIcon(this, sel));
            radios[i] = radio;
            int rSize = dp(22);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(rSize, rSize);
            rlp.rightMargin = dp(12);
            row.addView(radio, rlp);

            TextView lb = ui.text(this, Ui.CAPSULE_NAMES[i], 15.5f, sel ? ui.accent : ui.text, sel);
            labels[i] = lb;
            row.addView(lb, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView preview = ui.text(this, Ui.CAPSULE_PREVIEWS[i], 11.5f,
                    sel ? ui.accent : ui.sub, true);
            preview.setPadding(dp(10), dp(4), dp(10), dp(4));
            preview.setBackground(ui.roundRing(
                    sel ? ui.accentSoft : ui.chip,
                    dp(12),
                    sel ? Math.max(1, dp(0.8f)) : 0,
                    ui.accentBorder));
            badges[i] = preview;
            row.addView(preview);

            row.setOnClickListener(v -> {
                Ui.setCapsuleMode(this, key);
                for (int k = 0; k < Ui.CAPSULE_KEYS.length; k++) {
                    boolean on = (k == idx);
                    radios[k].setImageDrawable(ui.radioIcon(this, on));
                    labels[k].setTextColor(on ? ui.accent : ui.text);
                    labels[k].getPaint().setFakeBoldText(on);
                    labels[k].invalidate();
                    badges[k].setTextColor(on ? ui.accent : ui.sub);
                    badges[k].setBackground(ui.roundRing(
                            on ? ui.accentSoft : ui.chip,
                            dp(12),
                            on ? Math.max(1, dp(0.8f)) : 0,
                            ui.accentBorder));
                }
                refreshLivePreviewStage();
            });
            capsuleCard.addView(row);
        }
        root.addView(capsuleCard, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(12), 0));

        // 3. 胶囊与卡片图标（内置实时星河岛收起态胶囊 + 展开大卡片联动预览台 & 5 款可视化图标卡片 + 整卡居中与 50.00% 拖动条）
        LinearLayout expandedCard = ui.card(this);
        expandedCard.addView(ui.text(this, "胶囊与卡片图标", 16f, ui.text, true));
        TextView iconDesc = ui.text(this,
                "顶部状态栏胶囊与展开大卡片默认同步换肤；点选下方图标卡或拖动位置条即可在预览台与状态栏实时生效",
                12f, ui.sub, false);
        iconDesc.setPadding(0, dp(3), 0, dp(12));
        iconDesc.setLineSpacing(0, 1.15f);
        expandedCard.addView(iconDesc);

        // 内嵌曜石黑星河岛实机预览台（无论浅色或深色主题都真实还原黑色星河岛胶囊与大卡片整卡宽度居中）
        expandedCard.addView(buildLivePreviewStage(), Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(12)));

        // 可视化图标画廊：2 + 2 双列定制矢量徽章卡 + 1 通栏原生应用图标卡
        String curDashIcon = Ui.getDashboardIcon(this);
        final LinearLayout[] iconCards = new LinearLayout[Ui.DASH_ICON_KEYS.length];
        final TextView[] iconCardTitles = new TextView[Ui.DASH_ICON_KEYS.length];
        final TextView[] iconCardSubs = new TextView[Ui.DASH_ICON_KEYS.length];

        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout gridRow = new LinearLayout(this);
            gridRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 2; col++) {
                final int idx = rowIdx * 2 + col;
                LinearLayout item = createVisualIconCard(
                        idx,
                        Ui.DASH_ICON_KEYS[idx].equals(curDashIcon),
                        false,
                        iconCards,
                        iconCardTitles,
                        iconCardSubs);
                gridRow.addView(item, Ui.half(this, col == 0));
            }
            expandedCard.addView(gridRow, Ui.lp(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    0,
                    dp(9)));
        }

        // 第 5 项（应用图标）通栏可视化卡片
        LinearLayout appIconCard = createVisualIconCard(
                4,
                Ui.DASH_ICON_KEYS[4].equals(curDashIcon),
                true,
                iconCards,
                iconCardTitles,
                iconCardSubs);
        expandedCard.addView(appIconCard, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                0,
                dp(14)));

        expandedCard.addView(ui.dividerView(this));
        boolean centerEnabled = Ui.isCenterCardText(this);
        expandedCard.addView(centerSwitchRow(
                "展开卡片文字居中",
                "按整张展开卡片总宽度绝对居中对齐配置名与副标题（不受左右图标或按钮宽度影响），两种卡片样式均即时生效",
                centerEnabled,
                (b, checked) -> {
                    Ui.setCenterCardText(this, checked);
                    if (posSliderBox != null) {
                        posSliderBox.setAlpha(checked ? 1.0f : 0.48f);
                    }
                    refreshLivePreviewStage();
                }));

        // 50.00% 左右位置无极拖动条（含 - / + 亚像素微调与一键归中 50.00%）
        expandedCard.addView(buildCardTextPositionSlider(centerEnabled));

        root.addView(expandedCard, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(12), 0));

        // 初始化首次预览台画面
        refreshLivePreviewStage();

        // 外观
        root.addView(ui.sectionTitle(this, "外观"));
        LinearLayout appearance = new LinearLayout(this);
        appearance.setOrientation(LinearLayout.HORIZONTAL);
        String mode = Ui.getMode(this);
        appearance.addView(themeTile("浅色模式", false, "light".equals(mode)), Ui.half(this, true));
        appearance.addView(themeTile("深色模式", true, "dark".equals(mode)), Ui.half(this, false));
        root.addView(appearance);

        LinearLayout sysRow = ui.card(this);
        sysRow.setOrientation(LinearLayout.HORIZONTAL);
        sysRow.setGravity(Gravity.CENTER_VERTICAL);
        sysRow.addView(ui.text(this, "跟随系统深浅色", 16f, ui.text, true), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked("system".equals(mode));
        sw.setOnCheckedChangeListener((b, checked) -> {
            Ui.setMode(this, checked ? "system" : (ui.dark ? "dark" : "light"));
            recreate();
        });
        sysRow.addView(sw);
        root.addView(sysRow, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(12), 0));

        // 主题颜色（4 色实时点选）
        LinearLayout colorCard = ui.card(this);
        LinearLayout colorHeader = new LinearLayout(this);
        colorHeader.setOrientation(LinearLayout.HORIZONTAL);
        colorHeader.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout colorLeft = new LinearLayout(this);
        colorLeft.setOrientation(LinearLayout.VERTICAL);
        colorLeft.addView(ui.text(this, "主题颜色", 16f, ui.text, true));
        TextView accentSub = ui.text(this, ui.accentDisplayName(), 12f, ui.sub, false);
        accentSub.setPadding(0, dp(2), 0, 0);
        colorLeft.addView(accentSub);
        colorHeader.addView(colorLeft, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout dotsRow = new LinearLayout(this);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < Ui.ACCENT_KEYS.length; i++) {
            final String key = Ui.ACCENT_KEYS[i];
            boolean sel = key.equals(ui.accentKey);
            int dotColor = Ui.previewAccentColor(key, ui.dark);
            View dot = new View(this);
            int dotSize = dp(sel ? 30 : 24);
            dot.setBackground(ui.roundRing(
                    dotColor,
                    dotSize / 2f,
                    sel ? dp(2.5f) : 0,
                    ui.dark ? 0xFFFFFFFF : 0xFF17171A));
            dot.setContentDescription(Ui.ACCENT_NAMES[i]);
            dot.setOnClickListener(v -> {
                Ui.setAccent(this, key);
                recreate();
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dotSize, dotSize);
            if (i > 0) dlp.leftMargin = dp(10);
            dotsRow.addView(dot, dlp);
        }
        colorHeader.addView(dotsRow);
        colorCard.addView(colorHeader);
        root.addView(colorCard, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(12), 0));

        // 界面风格
        LinearLayout styleCard = ui.card(this);
        styleCard.addView(ui.text(this, "界面风格", 16f, ui.text, true));
        TextView sd = ui.text(this, "切换圆角与卡片比例；功能一致，即时生效", 12f, ui.sub, false);
        sd.setPadding(0, dp(3), dp(10), dp(10));
        styleCard.addView(sd);

        LinearLayout styleRow = new LinearLayout(this);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        String style = Ui.getStyle(this);
        styleRow.addView(styleButton("Miux（大圆角）", "miux".equals(style), "miux"), Ui.half(this, true));
        styleRow.addView(styleButton("COUI（紧凑）", "coui".equals(style), "coui"), Ui.half(this, false));
        styleCard.addView(styleRow);
        root.addView(styleCard, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(12), 0));

        // 其他
        root.addView(ui.sectionTitle(this, "其他"));
        LinearLayout other = ui.card(this);
        other.addView(infoRow("使用帮助", HELP_SUMMARY));
        other.addView(ui.dividerView(this));
        other.addView(infoRow("更新日志", CHANGELOG));
        other.addView(ui.dividerView(this));
        other.addView(infoRow("作者", "歪包喵"));
        root.addView(other);
        return scroll;
    }

    /** 构建 50.00% 展开卡片文字左右位置无极拖动条（带 0.01% 双位小数徽章、微调步进与一键重置）。 */
    private View buildCardTextPositionSlider(boolean centerEnabled) {
        posSliderBox = new LinearLayout(this);
        posSliderBox.setOrientation(LinearLayout.VERTICAL);
        int boxPadH = dp(12);
        posSliderBox.setPadding(boxPadH, dp(11), boxPadH, dp(11));
        posSliderBox.setBackground(ui.roundRing(
                ui.chip,
                dp(ui.coui ? 13 : 18),
                Math.max(1, dp(0.7f)),
                ui.dark ? 0x16FFFFFF : 0x0C000000));
        posSliderBox.setAlpha(centerEnabled ? 1.0f : 0.48f);

        int initBp = Ui.getCardTextPosBp(this);

        // 顶部行：标题 + [ − ] [ 50.00% ] [ + ] [ 重置 ]
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView labelTv = ui.text(this, "文字左右位置", 14f, ui.text, true);
        topRow.addView(labelTv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView minusBtn = buildStepButton("−", v -> nudgePositionBp(-STEP_BP));
        topRow.addView(minusBtn);

        posValueBadge = ui.text(this, Ui.formatCardTextPos(initBp), 12.5f, ui.accent, true);
        if (Build.VERSION.SDK_INT >= 21) {
            posValueBadge.setFontFeatureSettings("tnum");
        }
        posValueBadge.setGravity(Gravity.CENTER);
        posValueBadge.setMinWidth(dp(66));
        posValueBadge.setPadding(dp(9), dp(4), dp(9), dp(4));
        posValueBadge.setBackground(ui.roundRing(
                ui.accentSoft, dp(11), Math.max(1, dp(0.8f)), ui.accentBorder));
        posValueBadge.setOnClickListener(v -> setPositionBpFromControl(Ui.DEFAULT_CARD_TEXT_POS_BP, true));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeLp.leftMargin = dp(6);
        badgeLp.rightMargin = dp(6);
        topRow.addView(posValueBadge, badgeLp);

        TextView plusBtn = buildStepButton("+", v -> nudgePositionBp(STEP_BP));
        topRow.addView(plusBtn);

        posResetBtn = ui.text(this, "重置", 12f, ui.sub, true);
        posResetBtn.setGravity(Gravity.CENTER);
        posResetBtn.setPadding(dp(10), dp(4.5f), dp(10), dp(4.5f));
        posResetBtn.setOnClickListener(v -> setPositionBpFromControl(Ui.DEFAULT_CARD_TEXT_POS_BP, true));
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        resetLp.leftMargin = dp(7);
        topRow.addView(posResetBtn, resetLp);

        posSliderBox.addView(topRow);

        // 中部拖动轨道（中心带 50.00% 刻度锚线）
        FrameLayout trackWrap = new FrameLayout(this);
        View centerTick = new View(this);
        centerTick.setBackground(ui.roundRing(
                ui.dark ? 0x55FFFFFF : 0x3817171A, dp(1.5f), 0, 0));
        FrameLayout.LayoutParams tickLp = new FrameLayout.LayoutParams(dp(2), dp(12));
        tickLp.gravity = Gravity.CENTER;
        trackWrap.addView(centerTick, tickLp);

        posSeekBar = new SeekBar(this);
        posSeekBar.setMax(Ui.MAX_CARD_TEXT_POS_BP);
        posSeekBar.setProgress(initBp);
        posSeekBar.setPadding(dp(10), dp(7), dp(10), dp(7));
        if (Build.VERSION.SDK_INT >= 21) {
            posSeekBar.setProgressTintList(ColorStateList.valueOf(ui.accent));
            posSeekBar.setThumbTintList(ColorStateList.valueOf(ui.accent));
            posSeekBar.setProgressBackgroundTintList(ColorStateList.valueOf(
                    ui.dark ? 0x33FFFFFF : 0x2217171A));
        }
        posSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingPosProgrammatically) return;
                int clean = Ui.clampCardTextPosBp(progress);
                if (fromUser) {
                    ensureCenterSwitchEnabled();
                }
                updatePositionReadoutUi(clean);
                long now = SystemClock.elapsedRealtime();
                boolean shouldBroadcast = !fromUser || (now - lastDragBroadcastElapsed >= DRAG_BROADCAST_INTERVAL_MS);
                Ui.setCardTextPosBp(SettingsActivity.this, clean, shouldBroadcast);
                if (shouldBroadcast) {
                    lastDragBroadcastElapsed = now;
                }
                updateStageExpTextPositions();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                ensureCenterSwitchEnabled();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int finalBp = Ui.clampCardTextPosBp(seekBar.getProgress());
                updatePositionReadoutUi(finalBp);
                Ui.setCardTextPosBp(SettingsActivity.this, finalBp, true);
                lastDragBroadcastElapsed = SystemClock.elapsedRealtime();
                updateStageExpTextPositions();
            }
        });
        trackWrap.addView(posSeekBar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        posSliderBox.addView(trackWrap, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, dp(4), 0));

        // 底部刻度说明行：0.00% 靠左 —— 50.00% 整卡绝对居中 —— 100.00% 靠右
        FrameLayout scaleRow = new FrameLayout(this);
        scaleRow.setPadding(dp(4), 0, dp(4), 0);

        TextView leftCap = ui.text(this, "靠左", 10.5f, ui.sub, false);
        scaleRow.addView(leftCap, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.CENTER_VERTICAL));

        TextView midCap = ui.text(this, "50.00% 整卡正中", 10.5f, ui.sub, false);
        midCap.setOnClickListener(v -> setPositionBpFromControl(Ui.DEFAULT_CARD_TEXT_POS_BP, true));
        scaleRow.addView(midCap, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));

        TextView rightCap = ui.text(this, "靠右", 10.5f, ui.sub, false);
        scaleRow.addView(rightCap, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL));

        posSliderBox.addView(scaleRow);
        updatePositionReadoutUi(initBp);

        LinearLayout.LayoutParams boxLp = Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(10),
                dp(2));
        posSliderBox.setLayoutParams(boxLp);
        return posSliderBox;
    }

    private TextView buildStepButton(String symbol, View.OnClickListener click) {
        TextView btn = ui.text(this, symbol, 15f, ui.text, true);
        btn.setGravity(Gravity.CENTER);
        int w = dp(28);
        int h = dp(26);
        btn.setBackground(ui.roundRing(
                ui.card,
                dp(9),
                Math.max(1, dp(0.8f)),
                ui.dark ? 0x24FFFFFF : 0x16000000));
        btn.setOnClickListener(click);
        btn.setLayoutParams(new LinearLayout.LayoutParams(w, h));
        return btn;
    }

    private void ensureCenterSwitchEnabled() {
        if (centerTextSwitch != null && !centerTextSwitch.isChecked()) {
            centerTextSwitch.setChecked(true);
        }
        if (posSliderBox != null) {
            posSliderBox.setAlpha(1.0f);
        }
    }

    private void nudgePositionBp(int deltaBp) {
        int cur = Ui.getCardTextPosBp(this);
        setPositionBpFromControl(cur + deltaBp, true);
    }

    private void setPositionBpFromControl(int targetBp, boolean broadcast) {
        int clean = Ui.clampCardTextPosBp(targetBp);
        ensureCenterSwitchEnabled();
        updatingPosProgrammatically = true;
        if (posSeekBar != null) {
            posSeekBar.setProgress(clean);
        }
        updatingPosProgrammatically = false;
        updatePositionReadoutUi(clean);
        Ui.setCardTextPosBp(this, clean, broadcast);
        updateStageExpTextPositions();
    }

    private void updatePositionReadoutUi(int bp) {
        if (posValueBadge != null) {
            posValueBadge.setText(Ui.formatCardTextPos(bp));
        }
        if (posResetBtn != null) {
            boolean isDefault = (bp == Ui.DEFAULT_CARD_TEXT_POS_BP);
            posResetBtn.setTextColor(isDefault ? ui.sub : ui.accent);
            posResetBtn.setBackground(ui.roundRing(
                    isDefault ? ui.card : ui.accentSoft,
                    dp(10),
                    Math.max(1, dp(0.8f)),
                    isDefault ? (ui.dark ? 0x20FFFFFF : 0x12000000) : ui.accentBorder));
            posResetBtn.setAlpha(isDefault ? 0.68f : 1.0f);
        }
    }

    /** 构建内嵌在设置页中的原生星河岛实机联动预览台（顶部收起态主副胶囊 + 按整卡宽度绝对居中的展开大卡片）。 */
    private View buildLivePreviewStage() {
        LinearLayout stage = new LinearLayout(this);
        stage.setOrientation(LinearLayout.VERTICAL);
        int pH = dp(13);
        stage.setPadding(pH, dp(12), pH, dp(14));
        int islandAccent = Icons.dashboardAccentColor(ui.accentKey);
        GradientDrawable stageBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{blendStageTop(islandAccent), 0xFF12131C});
        stageBg.setCornerRadius(dp(ui.coui ? 14 : 20));
        stageBg.setStroke(Math.max(1, dp(0.9f)), 0x26FFFFFF);
        stage.setBackground(stageBg);

        // 顶部说明角标行
        LinearLayout tagRow = new LinearLayout(this);
        tagRow.setOrientation(LinearLayout.HORIZONTAL);
        tagRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView leftTag = ui.text(this, "星河岛实时预览", 11f, 0xFFA2A4B8, false);
        tagRow.addView(leftTag, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        stageActiveTagView = ui.text(this, "", 11.5f, islandAccent, true);
        tagRow.addView(stageActiveTagView);
        stage.addView(tagRow, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(10)));

        // 状态栏收起态主胶囊 + 右侧副胶囊小圆球
        LinearLayout capRow = new LinearLayout(this);
        capRow.setOrientation(LinearLayout.HORIZONTAL);
        capRow.setGravity(Gravity.CENTER);

        LinearLayout mainPill = new LinearLayout(this);
        mainPill.setOrientation(LinearLayout.HORIZONTAL);
        mainPill.setGravity(Gravity.CENTER_VERTICAL);
        mainPill.setPadding(dp(5), dp(4.5f), dp(11), dp(4.5f));
        mainPill.setBackground(ui.roundRing(0xFF07070A, dp(20), Math.max(1, dp(0.8f)), 0x24FFFFFF));

        stageCapIconView = new ImageView(this);
        stageCapIconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int capIconPx = dp(21);
        LinearLayout.LayoutParams cilp = new LinearLayout.LayoutParams(capIconPx, capIconPx);
        cilp.rightMargin = dp(7);
        mainPill.addView(stageCapIconView, cilp);

        stageCapLeftRate = ui.text(this, "↑24.6KB", 11.5f, 0xFFF5F5FA, true);
        mainPill.addView(stageCapLeftRate);

        stageCapCameraHole = new View(this);
        stageCapCameraHole.setBackground(ui.roundRing(0xFF171923, dp(6), Math.max(1, dp(0.7f)), 0x3360A5FA));
        int holePx = dp(10);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(holePx, holePx);
        hlp.leftMargin = dp(10);
        hlp.rightMargin = dp(10);
        mainPill.addView(stageCapCameraHole, hlp);

        stageCapRightRate = ui.text(this, "↓3.8MB", 11.5f, 0xFFF5F5FA, true);
        mainPill.addView(stageCapRightRate);
        capRow.addView(mainPill);

        LinearLayout subPill = new LinearLayout(this);
        subPill.setGravity(Gravity.CENTER);
        int subPillPx = dp(30);
        subPill.setBackground(ui.roundRing(0xFF07070A, subPillPx / 2f, Math.max(1, dp(0.8f)), 0x24FFFFFF));
        stageSubPillIconView = new ImageView(this);
        stageSubPillIconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int subIconPx = dp(20);
        subPill.addView(stageSubPillIconView, new LinearLayout.LayoutParams(subIconPx, subIconPx));
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(subPillPx, subPillPx);
        splp.leftMargin = dp(7);
        capRow.addView(subPill, splp);

        stage.addView(capRow, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(11)));

        // 展开大卡片模拟框（FrameLayout 头部支持按整张卡片总宽度 0.00%–100.00% 绝对坐标定位）
        stageExpBox = new LinearLayout(this);
        stageExpBox.setOrientation(LinearLayout.VERTICAL);
        int expPad = dp(13);
        stageExpBox.setPadding(expPad, dp(12), expPad, dp(12));
        stageExpBox.setBackground(ui.roundRing(0xFF0A0B10, dp(ui.coui ? 15 : 22), Math.max(1, dp(0.8f)), 0x1FFFFFFF));
        stageExpBox.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if ((r - l) != (or - ol)) {
                v.post(this::updateStageExpTextPositions);
            }
        });

        FrameLayout expTop = new FrameLayout(this);
        expTop.setMinimumHeight(dp(44));

        stageExpIconView = new ImageView(this);
        stageExpIconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int expIconPx = dp(44);
        expTop.addView(stageExpIconView, new FrameLayout.LayoutParams(
                expIconPx, expIconPx, Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout textStack = new LinearLayout(this);
        textStack.setOrientation(LinearLayout.VERTICAL);
        textStack.setClipChildren(false);
        textStack.setClipToPadding(false);

        stageExpTitleView = ui.text(this, "香港节点", 15f, 0xFFFFFFFF, true);
        stageExpTitleView.setSingleLine(true);
        stageExpTitleView.setEllipsize(TextUtils.TruncateAt.END);
        textStack.addView(stageExpTitleView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        stageExpSubtitleView = ui.text(this, "运行中 · 18 分钟", 12f, 0xFF9A9CA8, false);
        stageExpSubtitleView.setSingleLine(true);
        stageExpSubtitleView.setEllipsize(TextUtils.TruncateAt.END);
        stageExpSubtitleView.setPadding(0, dp(2), 0, 0);
        textStack.addView(stageExpSubtitleView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        expTop.addView(textStack, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL));

        // 紧凑单行右侧「暂停」按钮
        stageExpCompactStopBtn = ui.text(this, "暂停", 12.5f, islandAccent, true);
        stageExpCompactStopBtn.setGravity(Gravity.CENTER);
        stageExpCompactStopBtn.setPadding(dp(13), dp(6), dp(13), dp(6));
        expTop.addView(stageExpCompactStopBtn, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL));

        stageExpBox.addView(expTop, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 详情仪表盘数据格行
        stageDashTilesBox = new LinearLayout(this);
        stageDashTilesBox.setOrientation(LinearLayout.HORIZONTAL);
        stageExpBox.addView(stageDashTilesBox, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, dp(10), 0));

        // 详情仪表盘底部通栏红色「暂停」按钮（与真实星河岛 DetailsCard LoneFill.FULL 完全一致）
        stageExpDashBottomStopBtn = ui.text(this, "暂停", 12.5f, 0xFFF87171, true);
        stageExpDashBottomStopBtn.setGravity(Gravity.CENTER);
        stageExpDashBottomStopBtn.setPadding(0, dp(7.5f), 0, dp(7.5f));
        stageExpDashBottomStopBtn.setBackground(
                ui.roundRing(0x2EEF4444, dp(14), Math.max(1, dp(0.7f)), 0x44F87171));
        stageExpBox.addView(stageExpDashBottomStopBtn, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, dp(8), 0));

        stage.addView(stageExpBox);
        return stage;
    }

    private int blendStageTop(int rgb) {
        int r = Math.round(0x16 * 0.80f + ((rgb >> 16) & 0xFF) * 0.20f);
        int g = Math.round(0x18 * 0.80f + ((rgb >> 8) & 0xFF) * 0.20f);
        int b = Math.round(0x26 * 0.80f + (rgb & 0xFF) * 0.20f);
        return 0xFF000000 | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    /** 按整卡总宽度（stageExpBox.getWidth()）与当前百分比（50.00% 为整卡几何中心）实时更新预览台标题与副标题坐标。 */
    private void updateStageExpTextPositions() {
        if (stageExpBox == null || stageExpTitleView == null || stageExpSubtitleView == null) {
            return;
        }
        int cardW = stageExpBox.getWidth();
        if (cardW <= 0) {
            stageExpBox.post(this::updateStageExpTextPositions);
            return;
        }
        int expPad = dp(13);
        int topW = Math.max(1, cardW - expPad * 2);
        boolean isDash = "dashboard".equals(Ui.getCardStyle(this));
        int minLeft = dp(44 + 8);
        int rightBtnW = (!isDash && stageExpCompactStopBtn != null
                && stageExpCompactStopBtn.getVisibility() == View.VISIBLE)
                ? (stageExpCompactStopBtn.getWidth() > 0 ? stageExpCompactStopBtn.getWidth() : dp(52))
                : 0;
        int maxRight = isDash ? topW : Math.max(minLeft + dp(24), topW - rightBtnW - dp(8));
        int availW = Math.max(dp(24), maxRight - minLeft);

        stageExpTitleView.setMaxWidth(availW);
        stageExpSubtitleView.setMaxWidth(availW);

        boolean center = Ui.isCenterCardText(this);
        if (!center) {
            stageExpTitleView.setTranslationX(minLeft);
            stageExpSubtitleView.setTranslationX(minLeft);
            return;
        }

        int posBp = Ui.getCardTextPosBp(this);
        float targetCenterInTop = (cardW * (posBp / 10000f)) - expPad;
        applyFullCardLinePosition(stageExpTitleView, targetCenterInTop, minLeft, maxRight, availW);
        applyFullCardLinePosition(stageExpSubtitleView, targetCenterInTop, minLeft, maxRight, availW);
    }

    private void applyFullCardLinePosition(TextView tv, float targetCenterInTop,
                                           int minLeft, int maxRight, int availW) {
        CharSequence cs = tv.getText();
        float naturalW = (cs == null || cs.length() == 0) ? 0f : tv.getPaint().measureText(cs.toString());
        float renderW = Math.min(naturalW, (float) availW);
        float desiredLeft = targetCenterInTop - (renderW * 0.5f);
        float maxLeft = maxRight - renderW;
        if (desiredLeft > maxLeft) desiredLeft = maxLeft;
        if (desiredLeft < minLeft) desiredLeft = minLeft;
        tv.setTranslationX(desiredLeft);
    }

    /** 根据当前所有星河岛选项实时刷新预览台画面。 */
    private void refreshLivePreviewStage() {
        if (stageCapIconView == null) return;
        String iconKey = Ui.getDashboardIcon(this);
        int idx = iconIndexOf(iconKey);
        Bitmap bmp = previewIconBitmaps[idx];
        int islandAccent = Icons.dashboardAccentColor(ui.accentKey);

        stageCapIconView.setImageBitmap(bmp);
        stageSubPillIconView.setImageBitmap(bmp);
        stageExpIconView.setImageBitmap(bmp);
        stageActiveTagView.setText("当前：" + Ui.DASH_ICON_NAMES[idx]);
        stageActiveTagView.setTextColor(islandAccent);

        // 1. 胶囊速率显示模式联动
        String capMode = Ui.getCapsuleMode(this);
        if ("down".equals(capMode)) {
            stageCapLeftRate.setVisibility(View.GONE);
            stageCapCameraHole.setVisibility(View.GONE);
            stageCapRightRate.setVisibility(View.VISIBLE);
            stageCapRightRate.setText("↓ 3.8MB");
        } else if ("up".equals(capMode)) {
            stageCapLeftRate.setVisibility(View.VISIBLE);
            stageCapLeftRate.setText("↑ 24.6KB");
            stageCapCameraHole.setVisibility(View.GONE);
            stageCapRightRate.setVisibility(View.GONE);
        } else {
            stageCapLeftRate.setVisibility(View.VISIBLE);
            stageCapLeftRate.setText("↑24.6KB");
            stageCapCameraHole.setVisibility(View.VISIBLE);
            stageCapRightRate.setVisibility(View.VISIBLE);
            stageCapRightRate.setText("↓3.8MB");
        }

        // 2. 展开卡片样式（紧凑单行 vs 详情仪表盘）与显示内容联动
        boolean isDash = "dashboard".equals(Ui.getCardStyle(this));
        if (isDash) {
            stageExpSubtitleView.setText("运行中 · 18 分钟");
            stageExpCompactStopBtn.setVisibility(View.GONE);
            stageExpDashBottomStopBtn.setVisibility(View.VISIBLE);
            stageDashTilesBox.setVisibility(View.VISIBLE);
            stageDashTilesBox.removeAllViews();

            if ("both".equals(Ui.getDashboardMetrics(this))) {
                stageDashTilesBox.addView(buildStageTile("↑ 上传", "24.6KB/s", 14.5f), Ui.equalCol(this, true));
                stageDashTilesBox.addView(buildStageTile("↓ 下载", "3.8MB/s", 14.5f), Ui.equalCol(this, false));
            } else {
                stageDashTilesBox.addView(buildStageTile("↑ 上传", "25KB", 12.5f), Ui.equalCol(this, true));
                stageDashTilesBox.addView(buildStageTile("↓ 下载", "3.8MB", 12.5f), Ui.equalCol(this, true));
                stageDashTilesBox.addView(buildStageTile("CPU", "1.2%", 12.5f), Ui.equalCol(this, true));
                stageDashTilesBox.addView(buildStageTile("内存", "68MB", 12.5f), Ui.equalCol(this, false));
            }
        } else {
            stageExpSubtitleView.setText("24.6KB ↑   3.8MB ↓");
            stageExpCompactStopBtn.setVisibility(View.VISIBLE);
            stageExpCompactStopBtn.setTextColor(islandAccent);
            stageExpCompactStopBtn.setBackground(ui.roundRing(
                    (0x2A000000 | (islandAccent & 0x00FFFFFF)),
                    dp(16),
                    Math.max(1, dp(0.7f)),
                    (0x55000000 | (islandAccent & 0x00FFFFFF))));
            stageDashTilesBox.setVisibility(View.GONE);
            stageExpDashBottomStopBtn.setVisibility(View.GONE);
        }

        // 3. 按整卡总宽度与当前百分比（默认 50.00%）同步定位标题与副标题
        updateStageExpTextPositions();
    }

    private View buildStageTile(String labelStr, String valStr, float valSp) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(9), dp(7.5f), dp(9), dp(7.5f));
        tile.setBackground(ui.roundRing(0x14FFFFFF, dp(12), 0, 0));

        TextView k = ui.text(this, labelStr, 10.5f, 0xFF9CA3AF, false);
        k.setSingleLine(true);
        tile.addView(k);

        TextView v = ui.text(this, valStr, valSp, 0xFFFFFFFF, true);
        v.setSingleLine(true);
        v.setPadding(0, dp(2), 0, 0);
        tile.addView(v);
        return tile;
    }

    /** 创建带真实高清矢量徽章图标、名称与简介的可视化选择卡片。 */
    private LinearLayout createVisualIconCard(final int idx,
                                              boolean selected,
                                              boolean fullWidth,
                                              final LinearLayout[] allCards,
                                              final TextView[] allTitles,
                                              final TextView[] allSubs) {
        final String key = Ui.DASH_ICON_KEYS[idx];
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int hPad = dp(fullWidth ? 13 : 10.5f);
        int vPad = dp(10.5f);
        card.setPadding(hPad, vPad, hPad, vPad);
        applyIconCardStyle(card, selected);

        ImageView iconIv = new ImageView(this);
        iconIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconIv.setImageBitmap(previewIconBitmaps[idx]);
        int iconPx = dp(40);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(iconPx, iconPx);
        ilp.rightMargin = dp(10);
        card.addView(iconIv, ilp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView nameTv = ui.text(this, Ui.DASH_ICON_NAMES[idx], 14f, selected ? ui.accent : ui.text, true);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(nameTv);

        TextView descTv = ui.text(this, Ui.DASH_ICON_DESCS[idx], 11f, ui.sub, false);
        descTv.setSingleLine(true);
        descTv.setEllipsize(TextUtils.TruncateAt.END);
        descTv.setPadding(0, dp(2), 0, 0);
        textCol.addView(descTv);

        card.addView(textCol, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        allCards[idx] = card;
        allTitles[idx] = nameTv;
        allSubs[idx] = descTv;

        card.setOnClickListener(v -> {
            Ui.setDashboardIcon(this, key);
            for (int k = 0; k < allCards.length; k++) {
                if (allCards[k] == null) continue;
                boolean on = (k == idx);
                applyIconCardStyle(allCards[k], on);
                allTitles[k].setTextColor(on ? ui.accent : ui.text);
            }
            refreshLivePreviewStage();
        });
        return card;
    }

    private void applyIconCardStyle(LinearLayout card, boolean selected) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(ui.coui ? 13 : 18));
        g.setColor(selected ? ui.accentSoft : ui.chip);
        if (selected) {
            g.setStroke(dp(1.6f), ui.accent);
        } else {
            g.setStroke(Math.max(1, dp(0.7f)), ui.dark ? 0x16FFFFFF : 0x0C000000);
        }
        card.setBackground(g);
    }

    private void applySelectPill(TextView tv, boolean selected) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(ui.radius);
        g.setColor(selected ? ui.accentSoft : ui.chip);
        if (selected) {
            g.setStroke(dp(1.5f), ui.accent);
        }
        tv.setBackground(g);
    }

    private View centerSwitchRow(String rowTitle, String rowDesc, boolean initial,
                                 CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(2));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(ui.text(this, rowTitle, 16f, ui.text, true));
        TextView desc = ui.text(this, rowDesc, 12f, ui.sub, false);
        desc.setPadding(0, dp(3), dp(10), 0);
        desc.setLineSpacing(0, 1.15f);
        left.addView(desc);
        row.addView(left, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        centerTextSwitch = new Switch(this);
        centerTextSwitch.setChecked(initial);
        centerTextSwitch.setOnCheckedChangeListener(listener);
        row.setOnClickListener(v -> centerTextSwitch.setChecked(!centerTextSwitch.isChecked()));
        row.addView(centerTextSwitch);
        return row;
    }

    private static final String HELP_SUMMARY =
            "1. 在 LSPosed 中启用本模块，作用域勾选「系统界面」与「FlClash」。\n"
                    + "2. 安装或更新模块后，点首页左上角重启图标一键重启系统界面与 FlClash。\n"
                    + "3. 可在本页实时预览台点选 5 款胶囊与卡片图标，并通过「50.00% 左右位置拖动条」按整卡宽度绝对居中或微调标题水平位置，实时生效。\n"
                    + "4. 息屏锁屏期间自动暂停后台跨进程刷新与采样，亮屏瞬间即时恢复；全模块除云更新外无任何后台联网请求。";

    private static final String CHANGELOG =
            "v40：将展开大卡片标题与副标题升级为按整张卡片总宽度绝对居中（消除左右图标与按钮宽度不对称偏移及详情仪表盘右侧虚占偏移），并新增带 50.00% 双位小数实时显示、−/+ 微调与一键重置的「文字左右位置」无极拖动条，预览台与真实星河岛同步生效。\n"
                    + "v39：新增「星芒灵猫」与「跃迁星漩」两款磨砂极光玻璃矢量图标（共 5 款可选）；将设置页单调的文字按钮升级为内嵌「星河岛实时联动预览台 + 可视化图标画廊卡片」，切换卡片样式、速率模式、图标、居中或主题色均可实时预览。\n"
                    + "v38：新增杀后台防「幽灵胶囊」自动回收机制（Service.onDestroy 兜底 + 亮屏动态 setStaleAt 超时保护）；关闭代理新增星河岛原生 Outro「已暂停」丝滑退场提示；新增常驻 SystemUI 配置中转实现 FlClash 冷启动零丢包样式同步；优化 onForeground 入口零分配短路省电，并将 4 套主题色同步覆盖至「紧凑单行」卡片。\n"
                    + "v37：彻底移除匿名使用统计功能及相关联网代码（全模块仅保留云更新一项联网功能）；状态栏胶囊（及副胶囊小圆球）与展开大卡片改为默认同步换肤所选图标，并移除两项冗余图标开关。\n"
                    + "v36：新增息屏零唤醒休眠省电机制（锁屏期间自动暂停跨进程投送与采样，亮屏瞬时恢复）；优化详情仪表盘空闲 IPC 去重与单线程 Paint 复用。\n"
                    + "v35：修复云更新下载进度弹窗闪退问题，并升级后台守护式 Root 静默自更新（覆盖安装后自动重新打开新版界面提示重启生效）。\n"
                    + "v34：修复展开卡片「应用图标」切换无效的问题，并将「星轨脉冲 / 极光双流 / 应用图标」扩展为紧凑单行与详情仪表盘两种样式通用。\n"
                    + "v33：重绘详情仪表盘左侧图标（新增磨砂极光玻璃质感的「星轨脉冲」与「极光双流」高清矢量徽章，随主题色实时联动）；仪表盘显示内容精简为「全部显示」与「上传 + 下载」两项。\n"
                    + "v32：新增「详情仪表盘」展开大卡片样式（展示运行时长与单键静默暂停）及显示内容选择；新增「展开卡片文字居中」（同时支持紧凑单行与详情仪表盘），点选即时生效。\n"
                    + "v30：新增星河岛胶囊速率显示模式选择（下载速率 / 上传 + 下载速率 / 上传速率），点选即时同步无需重启。\n"
                    + "v29：彻底重做全套圆角弹窗（快捷重启卡片列表、检查更新、发现新版本、下载进度弹窗），全面淘汰原生系统弹窗。\n"
                    + "v28：修复设置页切换外观后返回主界面不自动刷新的问题，并联动全局背景渐变。\n"
                    + "v27：重绘全套极简细线条圆形顶栏图标；修复点击星河岛卡片「暂停」按钮时拉起 FlClash 主界面的问题。\n"
                    + "v26：修复首页漏发 FlClash 状态查询与下拉快捷面板胶囊闪烁；新增一键双进程重启、4 套主题色与流式 Root 静默更新；APK 体积缩减 67%。\n"
                    + "v25：优化构建打包脚本与内置工具链。\n"
                    + "v24：云更新支持国内机 root 静默更新（su pm install），失败时退回普通安装器。\n"
                    + "v22：云更新（打开首页自动检查、可手动检查并下载安装）。\n"
                    + "v21：修复后台时「停止」按钮无效（改由系统界面代为启动停止动作）。\n"
                    + "v20：恢复胶囊左侧应用图标。\n"
                    + "v18：卡片改为「数值 ↑ 数值 ↓」排版。\n"
                    + "v14–v16：新增桌面状态页、浅色/深色与 Miux/COUI 风格切换。\n"
                    + "v13：模块改名为 Hoshi no Capsule，包名改为 com.hoshinocapsule。";

    private View infoRow(String label, String detail) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(10), 0, dp(10));
        col.addView(ui.text(this, label, 16f, ui.text, true));
        TextView d = ui.text(this, detail, 12f, ui.sub, false);
        d.setPadding(0, dp(4), 0, 0);
        d.setLineSpacing(0, 1.25f);
        col.addView(d);
        return col;
    }

    private View themeTile(String label, boolean darkTile, boolean selected) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.VERTICAL);
        preview.setPadding(dp(12), dp(14), dp(12), dp(12));
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                darkTile ? new int[]{0xFF2A3E7A, 0xFF2B64C8}
                        : new int[]{0xFF9FD3FA, 0xFFBFE3FB});
        g.setCornerRadius(ui.radius);
        if (selected) {
            g.setStroke(dp(2f), ui.accent);
        }
        preview.setBackground(g);
        for (int i = 0; i < 2; i++) {
            View bar = new View(this);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(8));
            bg.setColor(darkTile ? 0xFF1D4E9E : 0xFFFFFFFF);
            bar.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
            lp.bottomMargin = dp(8);
            preview.addView(bar, lp);
        }
        box.addView(preview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView tv = ui.text(this, label, 14f, selected ? ui.accent : ui.text, selected);
        tv.setPadding(0, dp(8), 0, 0);
        box.addView(tv);
        box.setOnClickListener(v -> {
            Ui.setMode(this, darkTile ? "dark" : "light");
            recreate();
        });
        return box;
    }

    private View styleButton(String label, boolean selected, String style) {
        TextView tv = ui.text(this, label, 14f, selected ? ui.accent : ui.sub, selected);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(12), 0, dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(ui.radius);
        g.setColor(selected ? ui.card : ui.chip);
        if (selected) g.setStroke(dp(1.5f), ui.accent);
        tv.setBackground(g);
        tv.setOnClickListener(v -> {
            Ui.setStyle(this, style);
            recreate();
        });
        return tv;
    }
}
