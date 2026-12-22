package com.hoshinocapsule;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 设置页（v42）：
 * - 星流原生极简分组行 + 悬浮圆角弹出菜单
 * - 内嵌实时星河岛收起态胶囊（含高速主题色点亮预览）+ 展开大卡片联动预览台 & 5 款可视化图标画廊
 * - 整卡绝对居中开关 + 带 50.00% 中心磁吸、线性马达微震反馈与 ‹/› 长按连续步进的厚胶囊滑块
 */
public class SettingsActivity extends Activity {
    private static final int STEP_BP = 5; // 单次微调 0.05%（5 基点）
    private static final int SNAP_CENTER_RADIUS_BP = 18; // 手指拖动经过 50.00% ± 0.18% 时轻吸归中
    private static final long DRAG_BROADCAST_INTERVAL_MS = 80L;
    private static final long AUTO_REPEAT_INITIAL_MS = 320L;
    private static final long AUTO_REPEAT_INTERVAL_MS = 55L;

    private Ui ui;
    private String signature;
    private final Handler repeatHandler = new Handler(Looper.getMainLooper());

    // 实时预览台引用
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

    // 分组下拉行引用
    private TextView cardStyleValueTv;
    private LinearLayout dashMetricsRow;
    private TextView dashMetricsValueTv;
    private TextView capsuleModeValueTv;

    // 文字整卡绝对居中与 50.00% 厚胶囊滑块引用
    private Switch centerTextSwitch;
    private LinearLayout posSliderSection;
    private CapsuleSliderView posCapsuleSlider;
    private TextView posValueTv;
    private TextView posResetTv;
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

    @Override
    protected void onStop() {
        super.onStop();
        repeatHandler.removeCallbacksAndMessages(null);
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
        return Ui.indexOfKey(Ui.DASH_ICON_KEYS, key);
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

        // 顶栏：极简线条返回按钮 + 标题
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

        // ─────────────────────── 1. 星河岛显示（紧凑单行下拉分组卡片） ───────────────────────
        root.addView(ui.sectionTitle(this, "星河岛显示"));
        LinearLayout displayGroup = ui.groupCard(this);

        int initStyleIdx = Ui.indexOfKey(Ui.CARD_STYLE_KEYS, Ui.getCardStyle(this));
        cardStyleValueTv = createValueLabel(Ui.CARD_STYLE_NAMES[initStyleIdx]);
        LinearLayout styleRow = buildDropdownRow("展开卡片样式", cardStyleValueTv);
        styleRow.setOnClickListener(v -> {
            int curIdx = Ui.indexOfKey(Ui.CARD_STYLE_KEYS, Ui.getCardStyle(this));
            ui.showDropdownPopup(this, styleRow, Ui.CARD_STYLE_NAMES, curIdx, idx -> {
                String chosen = Ui.CARD_STYLE_KEYS[idx];
                Ui.setCardStyle(this, chosen);
                cardStyleValueTv.setText(Ui.CARD_STYLE_NAMES[idx]);
                if (dashMetricsRow != null) {
                    dashMetricsRow.setAlpha("dashboard".equals(chosen) ? 1.0f : 0.48f);
                }
                refreshLivePreviewStage();
            });
        });
        displayGroup.addView(styleRow);
        displayGroup.addView(ui.dividerView(this));

        int initMetricIdx = Ui.indexOfKey(Ui.DASH_METRIC_KEYS, Ui.getDashboardMetrics(this));
        dashMetricsValueTv = createValueLabel(Ui.DASH_METRIC_NAMES[initMetricIdx]);
        dashMetricsRow = buildDropdownRow("仪表盘显示内容", dashMetricsValueTv);
        dashMetricsRow.setAlpha("dashboard".equals(Ui.getCardStyle(this)) ? 1.0f : 0.48f);
        dashMetricsRow.setOnClickListener(v -> {
            int curIdx = Ui.indexOfKey(Ui.DASH_METRIC_KEYS, Ui.getDashboardMetrics(this));
            ui.showDropdownPopup(this, dashMetricsRow, Ui.DASH_METRIC_POPUP_NAMES, curIdx, idx -> {
                if (!"dashboard".equals(Ui.getCardStyle(this))) {
                    Ui.setCardStyle(this, "dashboard");
                    cardStyleValueTv.setText(Ui.CARD_STYLE_NAMES[1]);
                    dashMetricsRow.setAlpha(1.0f);
                }
                Ui.setDashboardMetrics(this, Ui.DASH_METRIC_KEYS[idx]);
                dashMetricsValueTv.setText(Ui.DASH_METRIC_NAMES[idx]);
                refreshLivePreviewStage();
            });
        });
        displayGroup.addView(dashMetricsRow);
        displayGroup.addView(ui.dividerView(this));

        int initCapIdx = Ui.indexOfKey(Ui.CAPSULE_KEYS, Ui.getCapsuleMode(this));
        capsuleModeValueTv = createValueLabel(Ui.CAPSULE_NAMES[initCapIdx]);
        LinearLayout capModeRow = buildDropdownRow("胶囊速率显示", capsuleModeValueTv);
        capModeRow.setOnClickListener(v -> {
            int curIdx = Ui.indexOfKey(Ui.CAPSULE_KEYS, Ui.getCapsuleMode(this));
            ui.showDropdownPopup(this, capModeRow, Ui.CAPSULE_NAMES, curIdx, idx -> {
                Ui.setCapsuleMode(this, Ui.CAPSULE_KEYS[idx]);
                capsuleModeValueTv.setText(Ui.CAPSULE_NAMES[idx]);
                refreshLivePreviewStage();
            });
        });
        displayGroup.addView(capModeRow);
        root.addView(displayGroup);

        // ─────────────────────── 2. 胶囊与卡片图标 + 实时预览台 + 50.00% 厚胶囊拖动条 ───────────────────────
        LinearLayout expandedCard = ui.card(this);
        expandedCard.addView(ui.text(this, "胶囊与卡片图标", 16f, ui.text, true));
        TextView iconDesc = ui.text(this,
                "状态栏胶囊与展开大卡片默认同步换肤；高速流量（≥ 1.0 MB/s）自动点亮胶囊主题色",
                12f, ui.sub, false);
        iconDesc.setPadding(0, dp(3), 0, dp(11));
        expandedCard.addView(iconDesc);

        expandedCard.addView(buildLivePreviewStage(), Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(11)));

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
                    dp(8)));
        }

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
                dp(12)));

        expandedCard.addView(ui.dividerView(this));
        boolean centerEnabled = Ui.isCenterCardText(this);
        expandedCard.addView(centerSwitchRow(
                "展开卡片文字居中",
                "按整张展开卡片总宽度绝对居中对齐标题与副标题",
                centerEnabled,
                (b, checked) -> {
                    Ui.performTickHaptic(b);
                    Ui.setCenterCardText(this, checked);
                    if (posSliderSection != null) {
                        posSliderSection.setAlpha(checked ? 1.0f : 0.45f);
                    }
                    refreshLivePreviewStage();
                }));

        expandedCard.addView(ui.dividerView(this));
        expandedCard.addView(buildCardTextPositionSlider(centerEnabled));

        root.addView(expandedCard, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(12), 0));

        refreshLivePreviewStage();

        // ─────────────────────── 3. 显示与外观（单张紧凑分组卡片） ───────────────────────
        root.addView(ui.sectionTitle(this, "显示与外观"));
        LinearLayout appearanceGroup = ui.groupCard(this);

        int curModeIdx = Ui.indexOfKey(Ui.MODE_KEYS, Ui.getMode(this));
        final TextView modeValTv = createValueLabel(Ui.MODE_NAMES[curModeIdx]);
        final LinearLayout modeRow = buildDropdownRow("深浅模式", modeValTv);
        modeRow.setOnClickListener(v -> {
            int idxNow = Ui.indexOfKey(Ui.MODE_KEYS, Ui.getMode(this));
            ui.showDropdownPopup(this, modeRow, Ui.MODE_NAMES, idxNow, idx -> {
                String targetMode = Ui.MODE_KEYS[idx];
                if (!targetMode.equals(Ui.getMode(this))) {
                    Ui.setMode(this, targetMode);
                    recreate();
                }
            });
        });
        appearanceGroup.addView(modeRow);
        appearanceGroup.addView(ui.dividerView(this));

        int curStyleIdx = Ui.indexOfKey(Ui.STYLE_KEYS, Ui.getStyle(this));
        final TextView uiStyleValTv = createValueLabel(Ui.STYLE_NAMES[curStyleIdx]);
        final LinearLayout uiStyleRow = buildDropdownRow("界面风格", uiStyleValTv);
        uiStyleRow.setOnClickListener(v -> {
            int idxNow = Ui.indexOfKey(Ui.STYLE_KEYS, Ui.getStyle(this));
            ui.showDropdownPopup(this, uiStyleRow, Ui.STYLE_NAMES, idxNow, idx -> {
                String targetStyle = Ui.STYLE_KEYS[idx];
                if (!targetStyle.equals(Ui.getStyle(this))) {
                    Ui.setStyle(this, targetStyle);
                    recreate();
                }
            });
        });
        appearanceGroup.addView(uiStyleRow);
        appearanceGroup.addView(ui.dividerView(this));

        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER_VERTICAL);
        colorRow.setPadding(dp(2), dp(13), dp(2), dp(13));
        colorRow.addView(ui.text(this, "主题颜色", 16f, ui.text, false), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout dotsRow = new LinearLayout(this);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < Ui.ACCENT_KEYS.length; i++) {
            final String key = Ui.ACCENT_KEYS[i];
            boolean sel = key.equals(ui.accentKey);
            int dotColor = Ui.previewAccentColor(key, ui.dark);
            View dot = new View(this);
            int dotSize = dp(sel ? 26 : 21);
            dot.setBackground(ui.roundRing(
                    dotColor,
                    dotSize / 2f,
                    sel ? dp(2.2f) : 0,
                    ui.dark ? 0xFFFFFFFF : 0xFF17171A));
            dot.setContentDescription(Ui.ACCENT_NAMES[i]);
            dot.setOnClickListener(v -> {
                Ui.performClickHaptic(v);
                if (!key.equals(ui.accentKey)) {
                    Ui.setAccent(this, key);
                    recreate();
                }
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dotSize, dotSize);
            if (i > 0) dlp.leftMargin = dp(10);
            dotsRow.addView(dot, dlp);
        }
        colorRow.addView(dotsRow);
        appearanceGroup.addView(colorRow);
        root.addView(appearanceGroup);

        // ─────────────────────── 4. 其他 ───────────────────────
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

    private TextView createValueLabel(String initialText) {
        TextView tv = ui.text(this, initialText, 15f, ui.sub, false);
        tv.setSingleLine(true);
        return tv;
    }

    private LinearLayout buildDropdownRow(String rowTitle, TextView valueTv) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(14.5f), dp(2), dp(14.5f));

        TextView titleTv = ui.text(this, rowTitle, 16f, ui.text, false);
        row.addView(titleTv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        row.addView(valueTv);

        ImageView chev = new ImageView(this);
        int chevPx = dp(17);
        chev.setImageDrawable(Icons.unfoldMore(this, ui.sub, chevPx));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(chevPx, chevPx);
        clp.leftMargin = dp(5);
        row.addView(chev, clp);
        return row;
    }

    /** 构建带中心磁吸微震与 ‹ / › 长按连续步进的 50.00% 厚胶囊滑块区域。 */
    private View buildCardTextPositionSlider(boolean centerEnabled) {
        posSliderSection = new LinearLayout(this);
        posSliderSection.setOrientation(LinearLayout.VERTICAL);
        posSliderSection.setPadding(dp(2), dp(12), dp(2), dp(10));
        posSliderSection.setAlpha(centerEnabled ? 1.0f : 0.45f);

        int initBp = Ui.getCardTextPosBp(this);

        LinearLayout headRow = new LinearLayout(this);
        headRow.setOrientation(LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);

        headRow.addView(ui.text(this, "文字左右位置", 16f, ui.text, false),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        posResetTv = ui.text(this, "重置", 12.5f, ui.accent, true);
        posResetTv.setPadding(dp(8), dp(3), dp(8), dp(3));
        posResetTv.setOnClickListener(v -> {
            Ui.performClickHaptic(v);
            setPositionBpFromControl(Ui.DEFAULT_CARD_TEXT_POS_BP, true);
        });
        headRow.addView(posResetTv);

        TextView stepLeft = ui.text(this, "‹", 19f, ui.sub, false);
        stepLeft.setGravity(Gravity.CENTER);
        stepLeft.setPadding(dp(10), dp(2), dp(7), dp(2));
        attachAutoRepeatStep(stepLeft, -STEP_BP);
        headRow.addView(stepLeft);

        posValueTv = ui.text(this, Ui.formatCardTextPos(initBp), 15f, ui.sub, false);
        if (Build.VERSION.SDK_INT >= 21) {
            posValueTv.setFontFeatureSettings("tnum");
        }
        posValueTv.setGravity(Gravity.END);
        posValueTv.setOnClickListener(v -> {
            Ui.performClickHaptic(v);
            setPositionBpFromControl(Ui.DEFAULT_CARD_TEXT_POS_BP, true);
        });
        headRow.addView(posValueTv);

        TextView stepRight = ui.text(this, "›", 19f, ui.sub, false);
        stepRight.setGravity(Gravity.CENTER);
        stepRight.setPadding(dp(7), dp(2), dp(4), dp(2));
        attachAutoRepeatStep(stepRight, STEP_BP);
        headRow.addView(stepRight);

        posSliderSection.addView(headRow);

        posCapsuleSlider = new CapsuleSliderView(
                this,
                ui.dark ? 0x22FFFFFF : 0x1417171A,
                ui.dark ? ui.accent : ui.accentFill,
                ui.dark ? 0x45FFFFFF : 0x2E17171A,
                initBp,
                (bp, finished) -> {
                    ensureCenterSwitchEnabled();
                    updatePositionReadoutUi(bp);
                    long now = SystemClock.elapsedRealtime();
                    boolean shouldBroadcast = finished || (now - lastDragBroadcastElapsed >= DRAG_BROADCAST_INTERVAL_MS);
                    Ui.setCardTextPosBp(SettingsActivity.this, bp, shouldBroadcast);
                    if (shouldBroadcast) {
                        lastDragBroadcastElapsed = now;
                    }
                    updateStageExpTextPositions();
                });
        posSliderSection.addView(posCapsuleSlider, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(36), dp(8), 0));

        updatePositionReadoutUi(initBp);
        return posSliderSection;
    }

    /** 为 ‹ / › 微调按钮绑定单点步进 + 长按连续自动步进 + 线性马达微震反馈（不受 50.00% 磁吸限制）。 */
    private void attachAutoRepeatStep(final View btn, final int deltaBp) {
        final Runnable repeatTask = new Runnable() {
            @Override
            public void run() {
                if (!btn.isPressed() || isFinishing()) return;
                Ui.performTickHaptic(btn);
                long now = SystemClock.elapsedRealtime();
                boolean shouldBroadcast = (now - lastDragBroadcastElapsed >= DRAG_BROADCAST_INTERVAL_MS);
                nudgePositionBp(deltaBp, shouldBroadcast);
                if (shouldBroadcast) {
                    lastDragBroadcastElapsed = now;
                }
                repeatHandler.postDelayed(this, AUTO_REPEAT_INTERVAL_MS);
            }
        };

        btn.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.setPressed(true);
                v.setAlpha(0.55f);
                Ui.performTickHaptic(v);
                nudgePositionBp(deltaBp, true);
                lastDragBroadcastElapsed = SystemClock.elapsedRealtime();
                repeatHandler.removeCallbacks(repeatTask);
                repeatHandler.postDelayed(repeatTask, AUTO_REPEAT_INITIAL_MS);
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                v.setAlpha(1.0f);
                repeatHandler.removeCallbacks(repeatTask);
                // 松手时确保最终位置完整广播同步
                Ui.setCardTextPosBp(SettingsActivity.this, Ui.getCardTextPosBp(SettingsActivity.this), true);
                lastDragBroadcastElapsed = SystemClock.elapsedRealtime();
                return true;
            }
            return false;
        });
    }

    private void ensureCenterSwitchEnabled() {
        if (centerTextSwitch != null && !centerTextSwitch.isChecked()) {
            centerTextSwitch.setChecked(true);
        }
        if (posSliderSection != null) {
            posSliderSection.setAlpha(1.0f);
        }
    }

    private void nudgePositionBp(int deltaBp, boolean broadcast) {
        int cur = Ui.getCardTextPosBp(this);
        setPositionBpFromControl(cur + deltaBp, broadcast);
    }

    private void setPositionBpFromControl(int targetBp, boolean broadcast) {
        int clean = Ui.clampCardTextPosBp(targetBp);
        ensureCenterSwitchEnabled();
        if (posCapsuleSlider != null) {
            posCapsuleSlider.setProgressBp(clean);
        }
        updatePositionReadoutUi(clean);
        Ui.setCardTextPosBp(this, clean, broadcast);
        updateStageExpTextPositions();
    }

    private void updatePositionReadoutUi(int bp) {
        if (posValueTv != null) {
            posValueTv.setText(Ui.formatCardTextPos(bp));
        }
        if (posResetTv != null) {
            boolean isDefault = (bp == Ui.DEFAULT_CARD_TEXT_POS_BP);
            posResetTv.setVisibility(isDefault ? View.GONE : View.VISIBLE);
        }
    }

    /** 厚胶囊跑道滑块：支持手指经过 50.00% 中心锚点时轻吸归中并触发一次线性马达刻度微震。 */
    private static final class CapsuleSliderView extends View {
        interface Listener {
            void onChanged(int bp, boolean finished);
        }

        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float trackHeightPx;
        private final float thumbRadiusPx;
        private final float tickRadiusPx;
        private final Listener listener;
        private int progressBp;
        private boolean snappedCenterDuringTouch = false;

        CapsuleSliderView(Context c, int trackColor, int fillColor, int tickColor,
                          int initialBp, Listener listener) {
            super(c);
            this.progressBp = Ui.clampCardTextPosBp(initialBp);
            this.listener = listener;
            this.trackHeightPx = Ui.dp(c, 25);
            this.thumbRadiusPx = Ui.dp(c, 8.2f);
            this.tickRadiusPx = Math.max(2f, Ui.dp(c, 1.8f));

            trackPaint.setStyle(Paint.Style.FILL);
            trackPaint.setColor(trackColor);

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);

            tickPaint.setStyle(Paint.Style.FILL);
            tickPaint.setColor(tickColor);

            thumbShadowPaint.setStyle(Paint.Style.FILL);
            thumbShadowPaint.setColor(0x22000000);

            thumbPaint.setStyle(Paint.Style.FILL);
            thumbPaint.setColor(0xFFFFFFFF);
        }

        void setProgressBp(int bp) {
            int clean = Ui.clampCardTextPosBp(bp);
            if (this.progressBp != clean) {
                this.progressBp = clean;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float cy = h * 0.5f;
            float r = Math.min(trackHeightPx * 0.5f, h * 0.5f);
            float top = cy - r;
            float bottom = cy + r;

            rect.set(0f, top, w, bottom);
            canvas.drawRoundRect(rect, r, r, trackPaint);

            canvas.drawCircle(w * 0.5f, cy, tickRadiusPx, tickPaint);

            float travel = Math.max(1f, w - 2f * r);
            float thumbCx = r + travel * (progressBp / 10000f);
            rect.set(0f, top, Math.min(w, thumbCx + r), bottom);
            canvas.drawRoundRect(rect, r, r, fillPaint);

            canvas.drawCircle(thumbCx, cy + 1f, thumbRadiusPx + 0.8f, thumbShadowPaint);
            canvas.drawCircle(thumbCx, cy, thumbRadiusPx, thumbPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                ViewParent parent = getParent();
                if (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(true);
                }
                snappedCenterDuringTouch = (progressBp == Ui.DEFAULT_CARD_TEXT_POS_BP);
                updateFromTouch(event.getX(), false);
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                updateFromTouch(event.getX(), false);
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                updateFromTouch(event.getX(), true);
                snappedCenterDuringTouch = false;
                return true;
            }
            return super.onTouchEvent(event);
        }

        private void updateFromTouch(float x, boolean finished) {
            int w = getWidth();
            if (w <= 0) return;
            float r = Math.min(trackHeightPx * 0.5f, getHeight() * 0.5f);
            float travel = Math.max(1f, w - 2f * r);
            float ratio = (x - r) / travel;
            if (ratio < 0f) ratio = 0f;
            if (ratio > 1f) ratio = 1f;
            int rawBp = Ui.clampCardTextPosBp(Math.round(ratio * 10000f));

            // 中心 50.00% ± 0.18% 磁吸归中 + 单次线性马达刻度震动反馈
            int newBp = rawBp;
            if (Math.abs(rawBp - Ui.DEFAULT_CARD_TEXT_POS_BP) <= SNAP_CENTER_RADIUS_BP) {
                newBp = Ui.DEFAULT_CARD_TEXT_POS_BP;
                if (!snappedCenterDuringTouch) {
                    snappedCenterDuringTouch = true;
                    Ui.performTickHaptic(this);
                }
            } else {
                snappedCenterDuringTouch = false;
            }

            if (newBp != progressBp || finished) {
                progressBp = newBp;
                invalidate();
                if (listener != null) {
                    listener.onChanged(newBp, finished);
                }
            }
        }
    }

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

        // 示例速率 ↓3.8MB (>= 1.0 MB/s) 同步展示高速主题强调色点亮效果
        stageCapRightRate = ui.text(this, "↓3.8MB", 11.5f, islandAccent, true);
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

        stageExpCompactStopBtn = ui.text(this, "暂停", 12.5f, islandAccent, true);
        stageExpCompactStopBtn.setGravity(Gravity.CENTER);
        stageExpCompactStopBtn.setPadding(dp(13), dp(6), dp(13), dp(6));
        expTop.addView(stageExpCompactStopBtn, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL));

        stageExpBox.addView(expTop, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        stageDashTilesBox = new LinearLayout(this);
        stageDashTilesBox.setOrientation(LinearLayout.HORIZONTAL);
        stageExpBox.addView(stageDashTilesBox, Ui.lp(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, dp(10), 0));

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

        String capMode = Ui.getCapsuleMode(this);
        if ("down".equals(capMode)) {
            stageCapLeftRate.setVisibility(View.GONE);
            stageCapCameraHole.setVisibility(View.GONE);
            stageCapRightRate.setVisibility(View.VISIBLE);
            stageCapRightRate.setText("↓ 3.8MB");
            stageCapRightRate.setTextColor(islandAccent);
        } else if ("up".equals(capMode)) {
            stageCapLeftRate.setVisibility(View.VISIBLE);
            stageCapLeftRate.setText("↑ 24.6KB");
            stageCapLeftRate.setTextColor(0xFFF5F5FA);
            stageCapCameraHole.setVisibility(View.GONE);
            stageCapRightRate.setVisibility(View.GONE);
        } else {
            stageCapLeftRate.setVisibility(View.VISIBLE);
            stageCapLeftRate.setText("↑24.6KB");
            stageCapLeftRate.setTextColor(0xFFF5F5FA);
            stageCapCameraHole.setVisibility(View.VISIBLE);
            stageCapRightRate.setVisibility(View.VISIBLE);
            stageCapRightRate.setText("↓3.8MB");
            stageCapRightRate.setTextColor(islandAccent);
        }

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
        int vPad = dp(9.5f);
        card.setPadding(hPad, vPad, hPad, vPad);
        applyIconCardStyle(card, selected);

        ImageView iconIv = new ImageView(this);
        iconIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconIv.setImageBitmap(previewIconBitmaps[idx]);
        int iconPx = dp(38);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(iconPx, iconPx);
        ilp.rightMargin = dp(10);
        card.addView(iconIv, ilp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView nameTv = ui.text(this, Ui.DASH_ICON_NAMES[idx], 13.8f, selected ? ui.accent : ui.text, true);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(nameTv);

        TextView descTv = ui.text(this, Ui.DASH_ICON_DESCS[idx], 11f, ui.sub, false);
        descTv.setSingleLine(true);
        descTv.setEllipsize(TextUtils.TruncateAt.END);
        descTv.setPadding(0, dp(1.5f), 0, 0);
        textCol.addView(descTv);

        card.addView(textCol, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        allCards[idx] = card;
        allTitles[idx] = nameTv;
        allSubs[idx] = descTv;

        card.setOnClickListener(v -> {
            Ui.performClickHaptic(v);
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

    private View centerSwitchRow(String rowTitle, String rowDesc, boolean initial,
                                 CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(12), dp(2), dp(12));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(ui.text(this, rowTitle, 16f, ui.text, false));
        TextView desc = ui.text(this, rowDesc, 12f, ui.sub, false);
        desc.setPadding(0, dp(2), dp(10), 0);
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
                    + "3. 拖动 50.00% 胶囊滑块经过中线可自动轻吸归中并触发微震，按住 ‹ / › 可连续微调；高速下载（≥ 1.0 MB/s）时胶囊右侧网速会自动点亮为当前主题色。\n"
                    + "4. 息屏锁屏期间自动暂停后台跨进程刷新与采样，亮屏瞬间即时恢复；全模块除云更新外无任何后台联网请求。";

    private static final String CHANGELOG =
            "v42：桌面首页同步改版为紧凑分组行 + 彩色圆点状态标 + 双栏胶囊快捷按钮；状态栏双速率胶囊升级为真像素宽度对称平衡，并在高速流量（≥ 1.0 MB/s）时自动点亮主题强调色；50.00% 厚胶囊滑块新增中心磁吸、线性马达微震反馈与 ‹/› 长按连续步进；云更新弹窗升级为实时百分比厚胶囊进度条。\n"
                    + "v41：全面重构设置页排版为星流原生紧凑单行下拉样式 + 悬浮圆角弹出菜单，并将 50.00% 文字左右位置滑块升级为内嵌白圆点厚胶囊滑块。\n"
                    + "v40：将展开大卡片标题与副标题升级为按整张卡片总宽度绝对居中，新增 50.00% 双位小数文字左右位置拖动微调，预览台与真实星河岛同步生效。\n"
                    + "v39：新增「星芒灵猫」与「跃迁星漩」两款磨砂极光玻璃矢量图标（共 5 款可选）；内嵌星河岛实时联动预览台与可视化图标画廊。\n"
                    + "v38：新增杀后台防「幽灵胶囊」自动回收机制；关闭代理新增原生 Outro「已暂停」丝滑退场提示；新增常驻 SystemUI 配置中转。\n"
                    + "v37：彻底移除匿名使用统计功能及相关联网代码；状态栏胶囊与展开大卡片默认同步换肤所选图标。\n"
                    + "v36：新增息屏零唤醒休眠省电机制；优化详情仪表盘空闲 IPC 去重与单线程 Paint 复用。\n"
                    + "v35：修复云更新下载进度弹窗闪退问题，升级后台守护式 Root 静默自更新。\n"
                    + "v34：修复展开卡片「应用图标」切换无效问题，扩展为双样式通用。\n"
                    + "v33：重绘磨砂极光玻璃矢量徽章；精简仪表盘显示内容为两项。\n"
                    + "v32：新增「详情仪表盘」展开大卡片样式与「展开卡片文字居中」。\n"
                    + "v30：新增星河岛胶囊速率显示模式三选一，即时生效。";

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
}
