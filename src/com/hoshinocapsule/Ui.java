package com.hoshinocapsule;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** 界面配色、触感微震、悬浮圆角下拉菜单、实时厚胶囊下载进度弹窗与复用组件库。 */
final class Ui {
    static final String[] ACCENT_KEYS = {"blue", "violet", "cyan", "pink"};
    static final String[] ACCENT_NAMES = {"星河蓝（默认）", "星云紫", "极光青", "樱花粉"};
    private static final int[] ACCENT_LIGHT = {0xFF4C6DF7, 0xFF7C3AED, 0xFF0284C7, 0xFFDB2777};
    private static final int[] ACCENT_DARK = {0xFF7C93FF, 0xFFA78BFA, 0xFF38BDF8, 0xFFF472B6};

    static final String[] MODE_KEYS = {"system", "light", "dark"};
    static final String[] MODE_NAMES = {"跟随系统", "浅色", "深色"};

    static final String[] STYLE_KEYS = {"miux", "coui"};
    static final String[] STYLE_NAMES = {"Miux（大圆角）", "COUI（紧凑）"};

    static final String[] CAPSULE_KEYS = {"down", "both", "up"};
    static final String[] CAPSULE_NAMES = {"下载速率", "上传 + 下载速率", "上传速率"};

    static final String[] CARD_STYLE_KEYS = {"compact", "dashboard"};
    static final String[] CARD_STYLE_NAMES = {"紧凑单行", "详情仪表盘"};

    static final String[] DASH_METRIC_KEYS = {"all", "both"};
    static final String[] DASH_METRIC_NAMES = {"全部显示", "上传 + 下载"};
    static final String[] DASH_METRIC_POPUP_NAMES = {
            "全部显示（含 CPU · 内存）",
            "上传 + 下载"
    };

    static final String[] DASH_ICON_KEYS = {"star", "flow", "neko", "vortex", "app"};
    static final String[] DASH_ICON_NAMES = {"星轨脉冲", "极光双流", "星芒灵猫", "跃迁星漩", "应用图标"};
    static final String[] DASH_ICON_DESCS = {
            "星环与四芒星",
            "上下行双流箭",
            "猫耳剪影微星",
            "三叶跃迁旋臂",
            "使用 FlClash 原生应用图标"
    };

    /** 展开卡片文字水平位置（万分比基点：0 = 0.00%，5000 = 50.00% 整卡正中，10000 = 100.00%）。 */
    static final int MIN_CARD_TEXT_POS_BP = 0;
    static final int MAX_CARD_TEXT_POS_BP = 10000;
    static final int DEFAULT_CARD_TEXT_POS_BP = 5000;

    private static final int[] BG1_LIGHT = {0xFFF4E9FC, 0xFFF2EAFF, 0xFFE8F5FE, 0xFFFFEAF3};
    private static final int[] BG2_LIGHT = {0xFFFDE9F1, 0xFFEAE5FF, 0xFFEAFBF6, 0xFFFCE7F6};
    private static final int[] BG1_DARK = {0xFF15131C, 0xFF171322, 0xFF111921, 0xFF1E131A};
    private static final int[] BG2_DARK = {0xFF1E1726, 0xFF211830, 0xFF14212A, 0xFF271621};

    interface OptionCallback {
        void onSelect(int index);
    }

    final boolean dark;
    final boolean coui;
    final int bg1, bg2, card, chip, text, sub, accent, accentFill, accentSoft, accentBorder, divider, tile;
    final float radius;
    final String mode;
    final String style;
    final String accentKey;

    Ui(Context c) {
        SharedPreferences p = c.getSharedPreferences("ui", Context.MODE_PRIVATE);
        mode = p.getString("mode", "system");
        boolean sysDark = (c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dark = "dark".equals(mode) || ("system".equals(mode) && sysDark);
        style = p.getString("style", "miux");
        coui = "coui".equals(style);
        accentKey = p.getString("accent", "blue");
        radius = dp(c, coui ? 14 : 24);

        int accentIdx = accentIndex(accentKey);
        accentFill = ACCENT_LIGHT[accentIdx];
        if (dark) {
            bg1 = BG1_DARK[accentIdx];
            bg2 = BG2_DARK[accentIdx];
            card = coui ? 0xFF201F29 : 0xFF24222E;
            chip = 0xFF2F2D3C;
            text = 0xFFF2F2F6;
            sub = 0xFFA6A6B0;
            accent = ACCENT_DARK[accentIdx];
            accentSoft = withAlpha(ACCENT_DARK[accentIdx], 0x28);
            accentBorder = withAlpha(ACCENT_DARK[accentIdx], 0x55);
            divider = 0x1FFFFFFF;
            tile = 0xFF2B4C99;
        } else {
            bg1 = BG1_LIGHT[accentIdx];
            bg2 = BG2_LIGHT[accentIdx];
            card = 0xFFFFFFFF;
            chip = 0xFFF5F3FA;
            text = 0xFF17171A;
            sub = 0xFF6E6E73;
            accent = ACCENT_LIGHT[accentIdx];
            accentSoft = withAlpha(ACCENT_LIGHT[accentIdx], 0x1A);
            accentBorder = withAlpha(ACCENT_LIGHT[accentIdx], 0x42);
            divider = 0x14000000;
            tile = 0xFFBBD9F7;
        }
    }

    static int withAlpha(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0x00FFFFFF);
    }

    /** 触发无需额外权限的系统线性马达细腻刻度微震。 */
    static void performTickHaptic(View v) {
        if (v == null) return;
        try {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        } catch (Throwable ignored) {
        }
    }

    /** 触发点选确认触感微震。 */
    static void performClickHaptic(View v) {
        if (v == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
            } else {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
        } catch (Throwable ignored) {
        }
    }

    static int indexOfKey(String[] keys, String target) {
        if (keys == null || target == null) return 0;
        for (int i = 0; i < keys.length; i++) {
            if (target.equals(keys[i])) return i;
        }
        return 0;
    }

    static int accentIndex(String key) {
        return indexOfKey(ACCENT_KEYS, key);
    }

    static int previewAccentColor(String key, boolean dark) {
        int idx = accentIndex(key);
        return dark ? ACCENT_DARK[idx] : ACCENT_LIGHT[idx];
    }

    String accentDisplayName() {
        return ACCENT_NAMES[accentIndex(accentKey)];
    }

    String signature() {
        return mode + "|" + (dark ? "dark" : "light") + "|" + style + "|" + accentKey;
    }

    int activityThemeRes() {
        return dark
                ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar;
    }

    static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    static String getMode(Context c) {
        String m = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("mode", "system");
        if ("light".equals(m) || "dark".equals(m) || "system".equals(m)) return m;
        return "system";
    }

    static void setMode(Context c, String mode) {
        c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("mode", mode).apply();
    }

    static String getStyle(Context c) {
        String s = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("style", "miux");
        return "coui".equals(s) ? "coui" : "miux";
    }

    static void setStyle(Context c, String style) {
        c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("style", style).apply();
    }

    static String getAccent(Context c) {
        String a = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("accent", "blue");
        for (String k : ACCENT_KEYS) {
            if (k.equals(a)) return a;
        }
        return "blue";
    }

    static void setAccent(Context c, String accent) {
        c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("accent", accent).apply();
        broadcastIslandConfig(c);
    }

    static String getCapsuleMode(Context c) {
        String m = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("capsule_mode", "both");
        if ("down".equals(m) || "up".equals(m) || "both".equals(m)) return m;
        return "both";
    }

    static void setCapsuleMode(Context c, String capsuleMode) {
        c.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .edit()
                .putString("capsule_mode", capsuleMode)
                .apply();
        broadcastIslandConfig(c);
    }

    static String getCardStyle(Context c) {
        String s = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("card_style", "compact");
        return "dashboard".equals(s) ? "dashboard" : "compact";
    }

    static void setCardStyle(Context c, String cardStyle) {
        String clean = "dashboard".equals(cardStyle) ? "dashboard" : "compact";
        c.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .edit()
                .putString("card_style", clean)
                .apply();
        broadcastIslandConfig(c);
    }

    static String normalizeDashMetrics(String m) {
        return "both".equals(m) ? "both" : "all";
    }

    static String getDashboardMetrics(Context c) {
        String m = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("dashboard_metrics", "all");
        return normalizeDashMetrics(m);
    }

    static void setDashboardMetrics(Context c, String metrics) {
        String clean = normalizeDashMetrics(metrics);
        c.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .edit()
                .putString("dashboard_metrics", clean)
                .apply();
        broadcastIslandConfig(c);
    }

    static String normalizeDashIcon(String s) {
        for (String k : DASH_ICON_KEYS) {
            if (k.equals(s)) return s;
        }
        return "star";
    }

    static String getDashboardIcon(Context c) {
        String s = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("dashboard_icon", "star");
        return normalizeDashIcon(s);
    }

    static void setDashboardIcon(Context c, String iconStyle) {
        String clean = normalizeDashIcon(iconStyle);
        c.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .edit()
                .putString("dashboard_icon", clean)
                .apply();
        broadcastIslandConfig(c);
    }

    static boolean isCenterCardText(Context c) {
        return c.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .getBoolean("center_card_text", true);
    }

    static void setCenterCardText(Context c, boolean center) {
        c.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("center_card_text", center)
                .apply();
        broadcastIslandConfig(c);
    }

    static int clampCardTextPosBp(int bp) {
        if (bp < MIN_CARD_TEXT_POS_BP) return MIN_CARD_TEXT_POS_BP;
        if (bp > MAX_CARD_TEXT_POS_BP) return MAX_CARD_TEXT_POS_BP;
        return bp;
    }

    static int getCardTextPosBp(Context c) {
        int bp = c.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .getInt("card_text_pos_bp", DEFAULT_CARD_TEXT_POS_BP);
        return clampCardTextPosBp(bp);
    }

    static void setCardTextPosBp(Context c, int bp, boolean broadcast) {
        int clean = clampCardTextPosBp(bp);
        SharedPreferences.Editor ed = c.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .edit()
                .putInt("card_text_pos_bp", clean);
        if (!broadcast) {
            ed.putLong("config_ts", System.currentTimeMillis());
        }
        ed.apply();
        if (broadcast) {
            broadcastIslandConfig(c);
        }
    }

    static void setCardTextPosBp(Context c, int bp) {
        setCardTextPosBp(c, bp, true);
    }

    static String formatCardTextPos(int bp) {
        return String.format(Locale.US, "%.2f%%", clampCardTextPosBp(bp) / 100.0);
    }

    static long getConfigTimestamp(Context c) {
        return c.getSharedPreferences("ui", Context.MODE_PRIVATE).getLong("config_ts", 0L);
    }

    static void attachIslandConfigExtras(Context c, Intent i, long ts) {
        if (ts > 0L) {
            i.putExtra("config_ts", ts);
        }
        i.putExtra("capsule_mode", getCapsuleMode(c));
        i.putExtra("card_style", getCardStyle(c));
        i.putExtra("dashboard_metrics", getDashboardMetrics(c));
        i.putExtra("dashboard_icon", getDashboardIcon(c));
        i.putExtra("accent_key", getAccent(c));
        i.putExtra("center_card_text", isCenterCardText(c));
        i.putExtra("card_text_pos_bp", getCardTextPosBp(c));
    }

    static void broadcastIslandConfig(Context c) {
        long ts = System.currentTimeMillis();
        try {
            c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putLong("config_ts", ts).apply();
        } catch (Throwable ignored) {
        }
        sendConfigToPackage(c, IslandModule.FLCLASH, ts);
        sendConfigToPackage(c, IslandModule.SYSTEMUI, ts);
    }

    private static void sendConfigToPackage(Context c, String pkg, long ts) {
        try {
            Intent i = new Intent(IslandModule.ACTION_CONFIG);
            i.setPackage(pkg);
            attachIslandConfigExtras(c, i, ts);
            c.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }

    void setupStatusBar(Activity act) {
        if (Build.VERSION.SDK_INT >= 23) {
            act.getWindow().setStatusBarColor(Color.TRANSPARENT);
            act.getWindow().setNavigationBarColor(Color.TRANSPARENT);
            int flags = dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (!dark && Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            act.getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }

    static void applySystemBarsPadding(ScrollView scroll) {
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(0, top, 0, bottom);
            return insets;
        });
    }

    GradientDrawable bg() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{bg1, bg2});
    }

    GradientDrawable cardBg(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(radius);
        g.setColor(card);
        if (coui) {
            g.setStroke(Math.max(1, dp(c, 0.8f)), dark ? 0x1EFFFFFF : 0x10000000);
        }
        return g;
    }

    GradientDrawable chipBg() {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(radius);
        g.setColor(chip);
        return g;
    }

    GradientDrawable topCircleBg(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, 20));
        g.setColor(dark ? 0xFF282634 : 0xF7FFFFFF);
        g.setStroke(Math.max(1, dp(c, 0.8f)), dark ? 0x24FFFFFF : 0x12383050);
        return g;
    }

    ImageView topIconButton(Context c, String desc, android.graphics.drawable.Drawable icon,
                            View.OnClickListener click) {
        ImageView iv = new ImageView(c);
        iv.setImageDrawable(icon);
        iv.setContentDescription(desc);
        iv.setBackground(topCircleBg(c));
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int size = dp(c, 40);
        int pad = dp(c, 10);
        iv.setPadding(pad, pad, pad, pad);
        iv.setOnClickListener(v -> {
            performClickHaptic(v);
            if (click != null) click.onClick(v);
        });
        iv.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return iv;
    }

    int topIconColor() {
        return dark ? 0xFFEAEAF2 : 0xFF383A48;
    }

    GradientDrawable roundRing(int fillColor, float r, int strokeWidth, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(r);
        g.setColor(fillColor);
        if (strokeWidth > 0) {
            g.setStroke(strokeWidth, strokeColor);
        }
        return g;
    }

    GradientDrawable glass(Context c, float r) {
        if (coui) {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(c, 14));
            g.setColor(card);
            g.setStroke(Math.max(1, dp(c, 1f)), dark ? 0x26FFFFFF : 0x14000000);
            return g;
        }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                dark ? new int[]{0x33FFFFFF, 0x14FFFFFF} : new int[]{0xEEFFFFFF, 0xBCFFFFFF});
        g.setCornerRadius(r);
        g.setStroke(Math.max(1, dp(c, 1f)), dark ? 0x2EFFFFFF : 0x88FFFFFF);
        return g;
    }

    TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) tv.getPaint().setFakeBoldText(true);
        return tv;
    }

    TextView sectionTitle(Context c, String s) {
        TextView tv = text(c, s, coui ? 13.5f : 14f, sub, true);
        tv.setPadding(dp(c, 6), dp(c, 16), 0, dp(c, 8));
        return tv;
    }

    LinearLayout card(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, coui ? 14 : 16);
        box.setPadding(p, p, p, p);
        box.setBackground(cardBg(c));
        box.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0));
        return box;
    }

    LinearLayout groupCard(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int pH = dp(c, coui ? 14 : 16);
        int pV = dp(c, 4);
        box.setPadding(pH, pV, pH, pV);
        box.setBackground(cardBg(c));
        box.setLayoutParams(lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0));
        return box;
    }

    View dividerView(Context c) {
        View line = new View(c);
        line.setBackgroundColor(divider);
        line.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.6f))));
        return line;
    }

    View primaryButton(Context c, String label, View.OnClickListener click) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        b.setTextColor(accent);
        b.getPaint().setFakeBoldText(true);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setPadding(dp(c, 10), dp(c, 13.5f), dp(c, 10), dp(c, 13.5f));
        b.setBackground(glass(c, radius + dp(c, 8)));
        if (!coui) {
            b.setElevation(dp(c, 1.2f));
        }
        b.setOnClickListener(v -> {
            performClickHaptic(v);
            if (click != null) click.onClick(v);
        });
        return b;
    }

    // ─────────────────────── 悬浮圆角弹出选择菜单 ───────────────────────

    PopupWindow showDropdownPopup(Context ctx, final View anchorRow,
                                  String[] options, int selectedIdx,
                                  final OptionCallback cb) {
        if (options == null || options.length == 0 || anchorRow == null) {
            return null;
        }
        performTickHaptic(anchorRow);
        final int shadowPad = dp(ctx, 10);
        FrameLayout outer = new FrameLayout(ctx);
        outer.setPadding(shadowPad, shadowPad, shadowPad, shadowPad);
        outer.setClipToPadding(false);
        outer.setClipChildren(false);

        LinearLayout menuCard = new LinearLayout(ctx);
        menuCard.setOrientation(LinearLayout.VERTICAL);
        int innerPad = dp(ctx, 7);
        menuCard.setPadding(innerPad, innerPad, innerPad, innerPad);

        int menuSurface = dark ? 0xFF191A22 : 0xFFFFFFFF;
        int menuBorder = dark ? 0x2AFFFFFF : 0x14000000;
        float menuRadius = dp(ctx, coui ? 16 : 22);
        menuCard.setBackground(roundRing(menuSurface, menuRadius, Math.max(1, dp(ctx, 0.9f)), menuBorder));
        if (Build.VERSION.SDK_INT >= 21) {
            menuCard.setElevation(dp(ctx, 14));
        }

        Paint measurePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        measurePaint.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 15.5f, ctx.getResources().getDisplayMetrics()));
        measurePaint.setFakeBoldText(true);
        float maxTextW = 0f;
        for (String opt : options) {
            if (opt != null) {
                float w = measurePaint.measureText(opt);
                if (w > maxTextW) maxTextW = w;
            }
        }
        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int targetMenuW = Math.min(
                screenW - dp(ctx, 40),
                Math.max(dp(ctx, 178), Math.round(maxTextW) + dp(ctx, 50)));

        final PopupWindow popup = new PopupWindow(
                outer,
                targetMenuW + shadowPad * 2,
                WindowManager.LayoutParams.WRAP_CONTENT,
                true);
        popup.setOutsideTouchable(true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        float itemRadius = dp(ctx, coui ? 11 : 15);
        int itemPadH = dp(ctx, 15);
        int itemPadV = dp(ctx, 11.5f);

        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            boolean sel = (i == selectedIdx);
            TextView item = text(ctx, options[i], 15.5f, sel ? accent : text, sel);
            item.setPadding(itemPadH, itemPadV, itemPadH, itemPadV);
            item.setSingleLine(true);
            if (sel) {
                item.setBackground(roundRing(accentSoft, itemRadius, 0, 0));
            }
            item.setOnClickListener(v -> {
                performClickHaptic(v);
                popup.dismiss();
                if (cb != null) cb.onSelect(idx);
            });
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                ilp.topMargin = dp(ctx, 2);
            }
            menuCard.addView(item, ilp);
        }

        outer.addView(menuCard, new FrameLayout.LayoutParams(
                targetMenuW, FrameLayout.LayoutParams.WRAP_CONTENT));

        final android.graphics.drawable.Drawable prevBg = anchorRow.getBackground();
        anchorRow.setBackground(roundRing(
                dark ? 0x16FFFFFF : 0x09000000, dp(ctx, 12), 0, 0));
        popup.setOnDismissListener(() -> anchorRow.setBackground(prevBg));

        outer.measure(
                View.MeasureSpec.makeMeasureSpec(targetMenuW + shadowPad * 2, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int popupH = outer.getMeasuredHeight();
        int popupW = targetMenuW + shadowPad * 2;

        int[] loc = new int[2];
        anchorRow.getLocationOnScreen(loc);
        int screenH = ctx.getResources().getDisplayMetrics().heightPixels;
        boolean flipUp = (loc[1] + anchorRow.getHeight() + popupH - shadowPad > screenH - dp(ctx, 42));

        int xOff = anchorRow.getWidth() - popupW + shadowPad;
        int yOff = flipUp
                ? -(anchorRow.getHeight() + popupH - shadowPad)
                : (-shadowPad + dp(ctx, 2));

        menuCard.setPivotX(targetMenuW * 0.85f);
        menuCard.setPivotY(flipUp ? Math.max(1, popupH - shadowPad * 2) : 0f);
        menuCard.setAlpha(0f);
        menuCard.setScaleX(0.92f);
        menuCard.setScaleY(0.92f);

        popup.showAsDropDown(anchorRow, xOff, yOff);
        menuCard.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(145L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
        return popup;
    }

    // ─────────────────────── 定制圆角弹窗系统（含实时厚胶囊下载进度弹窗） ───────────────────────

    private Dialog createBaseDialog(Activity act, LinearLayout contentBox, boolean cancelable) {
        final Dialog dialog = new Dialog(act);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(cancelable);

        FrameLayout outer = new FrameLayout(act);
        int margin = dp(act, 22);
        outer.setPadding(margin, margin, margin, margin);
        if (cancelable) {
            outer.setOnClickListener(v -> dialog.dismiss());
        }

        float dlgRadius = dp(act, coui ? 20 : 28);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(act, 22);
        contentBox.setPadding(pad, dp(act, 24), pad, pad);
        contentBox.setBackground(roundRing(card, dlgRadius,
                Math.max(1, dp(act, 0.8f)), dark ? 0x24FFFFFF : 0x10000000));
        contentBox.setClickable(true);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        outer.addView(contentBox, lp);

        dialog.setContentView(outer);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(dark ? 0.64f : 0.42f);
        }

        contentBox.setAlpha(0f);
        contentBox.setScaleX(0.95f);
        contentBox.setScaleY(0.95f);
        contentBox.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(170L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
        return dialog;
    }

    private TextView dialogPillButton(Context c, String label, int mode, View.OnClickListener click) {
        TextView btn = new TextView(c);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        btn.getPaint().setFakeBoldText(true);
        btn.setGravity(Gravity.CENTER);
        int hPad = dp(c, 16);
        int vPad = dp(c, 13);
        btn.setPadding(hPad, vPad, hPad, vPad);

        float pillRadius = dp(c, coui ? 14 : 24);
        int bgColor;
        int fgColor;
        if (mode == 2) {
            bgColor = accentFill;
            fgColor = 0xFFFFFFFF;
        } else if (mode == 1) {
            bgColor = accentSoft;
            fgColor = accent;
        } else {
            bgColor = chip;
            fgColor = sub;
        }
        btn.setTextColor(fgColor);
        btn.setBackground(roundRing(bgColor, pillRadius, 0, 0));
        btn.setOnClickListener(v -> {
            performClickHaptic(v);
            if (click != null) click.onClick(v);
        });
        return btn;
    }

    Dialog showInfoDialog(Activity act, String titleStr, String messageStr,
                          String btnLabel, Runnable onConfirm) {
        LinearLayout box = new LinearLayout(act);
        final Dialog dialog = createBaseDialog(act, box, true);

        TextView title = text(act, titleStr, 19f, text, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView msg = text(act, messageStr, 14.5f, sub, false);
        msg.setGravity(Gravity.CENTER);
        msg.setLineSpacing(0, 1.3f);
        box.addView(msg, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 12), dp(act, 22)));

        TextView okBtn = dialogPillButton(act, btnLabel == null ? "知道了" : btnLabel, 1, v -> {
            dialog.dismiss();
            if (onConfirm != null) onConfirm.run();
        });
        box.addView(okBtn, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        dialog.show();
        return dialog;
    }

    Dialog showConfirmDialog(Activity act, String titleStr, String subtitleStr, String detailNotes,
                             String negLabel, String posLabel, Runnable onPositive) {
        LinearLayout box = new LinearLayout(act);
        final Dialog dialog = createBaseDialog(act, box, true);

        TextView title = text(act, titleStr, 19f, text, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        if (subtitleStr != null && !subtitleStr.isEmpty()) {
            TextView subTv = text(act, subtitleStr, 13.5f, sub, false);
            subTv.setGravity(Gravity.CENTER);
            subTv.setLineSpacing(0, 1.25f);
            box.addView(subTv, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 8), 0));
        }

        if (detailNotes != null && !detailNotes.isEmpty()) {
            ScrollView noteScroll = new ScrollView(act);
            int notePad = dp(act, 14);
            noteScroll.setPadding(notePad, dp(act, 12), notePad, dp(act, 12));
            noteScroll.setBackground(roundRing(chip, dp(act, coui ? 12 : 16), 0, 0));
            TextView noteTv = text(act, detailNotes, 13.5f, text, false);
            noteTv.setLineSpacing(0, 1.32f);
            noteScroll.addView(noteTv);
            box.addView(noteScroll, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 14), 0));
        }

        LinearLayout btnRow = new LinearLayout(act);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancelBtn = dialogPillButton(act, negLabel == null ? "稍后" : negLabel, 0,
                v -> dialog.dismiss());
        TextView confirmBtn = dialogPillButton(act, posLabel == null ? "确定" : posLabel, 2, v -> {
            dialog.dismiss();
            if (onPositive != null) onPositive.run();
        });
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        leftLp.rightMargin = dp(act, 10);
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        btnRow.addView(cancelBtn, leftLp);
        btnRow.addView(confirmBtn, rightLp);
        box.addView(btnRow, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 20), 0));

        dialog.show();
        return dialog;
    }

    Dialog showOptionsDialog(Activity act, String titleStr, String subtitleStr,
                             String[] titles, String[] descs, int recommendedIdx,
                             OptionCallback cb) {
        LinearLayout box = new LinearLayout(act);
        final Dialog dialog = createBaseDialog(act, box, true);

        TextView title = text(act, titleStr, 19f, text, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        if (subtitleStr != null && !subtitleStr.isEmpty()) {
            TextView subTv = text(act, subtitleStr, 12.5f, sub, false);
            subTv.setGravity(Gravity.CENTER);
            box.addView(subTv, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 6), dp(act, 8)));
        }

        float itemRadius = dp(act, coui ? 13 : 18);
        for (int i = 0; i < titles.length; i++) {
            final int idx = i;
            boolean rec = (i == recommendedIdx);

            LinearLayout item = new LinearLayout(act);
            item.setOrientation(LinearLayout.VERTICAL);
            int ipH = dp(act, 16);
            int ipV = dp(act, 13);
            item.setPadding(ipH, ipV, ipH, ipV);
            item.setBackground(rec
                    ? roundRing(accentSoft, itemRadius, Math.max(1, dp(act, 1f)), accentBorder)
                    : roundRing(chip, itemRadius, 0, 0));

            LinearLayout head = new LinearLayout(act);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);

            TextView t = text(act, titles[i], 15.5f, rec ? accent : text, true);
            head.addView(t, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            if (rec) {
                TextView badge = text(act, "推荐", 11f, 0xFFFFFFFF, true);
                badge.setPadding(dp(act, 8), dp(act, 2), dp(act, 8), dp(act, 2));
                badge.setBackground(roundRing(accentFill, dp(act, 10), 0, 0));
                head.addView(badge);
            }
            item.addView(head);

            if (descs != null && i < descs.length && descs[i] != null) {
                TextView d = text(act, descs[i], 12f, sub, false);
                d.setPadding(0, dp(act, 4), 0, 0);
                item.addView(d);
            }

            item.setOnClickListener(v -> {
                performClickHaptic(v);
                dialog.dismiss();
                if (cb != null) cb.onSelect(idx);
            });
            box.addView(item, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 10), 0));
        }

        TextView cancelBtn = dialogPillButton(act, "取消", 0, v -> dialog.dismiss());
        box.addView(cancelBtn, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 16), 0));

        dialog.show();
        return dialog;
    }

    /** 厚胶囊跑道进度视图（用于云更新实时下载百分比展示，视觉与设置页厚胶囊滑块同源统一）。 */
    private static final class CapsuleProgressView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF rect = new RectF();
        private float fraction = 0f;

        CapsuleProgressView(Context c, int trackColor, int fillColor) {
            super(c);
            trackPaint.setStyle(Paint.Style.FILL);
            trackPaint.setColor(trackColor);

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);

            dotPaint.setStyle(Paint.Style.FILL);
            dotPaint.setColor(0xE6FFFFFF);
        }

        void setFraction(float f) {
            float clamped = f < 0f ? 0f : (f > 1f ? 1f : f);
            if (Math.abs(clamped - this.fraction) > 0.0005f) {
                this.fraction = clamped;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float r = h * 0.5f;
            rect.set(0f, 0f, w, h);
            canvas.drawRoundRect(rect, r, r, trackPaint);

            if (fraction <= 0.002f) return;

            int save = canvas.save();
            clipPath.reset();
            clipPath.addRoundRect(rect, r, r, Path.Direction.CW);
            canvas.clipPath(clipPath);

            float fillRight = Math.max(h, w * fraction);
            if (fraction < 1f && w * fraction < h) {
                fillRight = Math.max(dp(getContext(), 8), w * fraction);
            }
            rect.set(0f, 0f, fillRight, h);
            canvas.drawRoundRect(rect, r, r, fillPaint);

            if (fillRight >= h * 0.95f) {
                float dotR = h * 0.25f;
                canvas.drawCircle(fillRight - r, r, dotR, dotPaint);
            }
            canvas.restoreToCount(save);
        }
    }

    /** 云更新实时下载与静默安装弹窗句柄。 */
    static final class ProgressDialogHandle {
        final Dialog dialog;
        private final TextView titleTv;
        private final CapsuleProgressView barView;
        private final LinearLayout statsRow;
        private final TextView detailTv;
        private final TextView percentTv;
        private final ProgressBar installSpinner;
        private final TextView installNoteTv;

        ProgressDialogHandle(Dialog dialog, TextView titleTv, CapsuleProgressView barView,
                             LinearLayout statsRow, TextView detailTv, TextView percentTv,
                             ProgressBar installSpinner, TextView installNoteTv) {
            this.dialog = dialog;
            this.titleTv = titleTv;
            this.barView = barView;
            this.statsRow = statsRow;
            this.detailTv = detailTv;
            this.percentTv = percentTv;
            this.installSpinner = installSpinner;
            this.installNoteTv = installNoteTv;
        }

        void update(long downloaded, long total, String stageNote) {
            if (dialog == null || !dialog.isShowing()) return;
            if (total > 0L) {
                float frac = Math.min(1f, Math.max(0f, (float) downloaded / (float) total));
                barView.setFraction(frac);
                percentTv.setText(Math.round(frac * 100f) + "%");
                if (stageNote != null && !stageNote.isEmpty()) {
                    detailTv.setText(stageNote);
                } else {
                    detailTv.setText(formatBytes(downloaded) + " / " + formatBytes(total));
                }
            } else {
                barView.setFraction(downloaded > 0L ? 0.35f : 0.06f);
                percentTv.setText(downloaded > 0L ? formatBytes(downloaded) : "…");
                detailTv.setText((stageNote != null && !stageNote.isEmpty()) ? stageNote : "正在下载安装包…");
            }
        }

        void switchToInstalling(String newTitle, String note) {
            if (dialog == null || !dialog.isShowing()) return;
            titleTv.setText(newTitle);
            barView.setFraction(1f);
            percentTv.setText("100%");
            barView.setVisibility(View.GONE);
            statsRow.setVisibility(View.GONE);
            installSpinner.setVisibility(View.VISIBLE);
            installNoteTv.setText(note);
            installNoteTv.setVisibility(View.VISIBLE);
        }

        private static String formatBytes(long b) {
            if (b < 1024L) return b + " B";
            if (b < 1024L * 1024L) return String.format(Locale.US, "%.0f KB", b / 1024.0);
            return String.format(Locale.US, "%.2f MB", b / (1024.0 * 1024.0));
        }
    }

    ProgressDialogHandle showDownloadProgressDialog(Activity act, String titleStr, String initialDetail) {
        LinearLayout box = new LinearLayout(act);
        final Dialog dialog = createBaseDialog(act, box, false);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        ProgressBar spinner = new ProgressBar(act);
        if (Build.VERSION.SDK_INT >= 21) {
            spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(accent));
        }
        spinner.setVisibility(View.GONE);
        int spSize = dp(act, 34);
        box.addView(spinner, lp(spSize, spSize, 0, dp(act, 12)));

        TextView titleTv = text(act, titleStr, 18.5f, text, true);
        titleTv.setGravity(Gravity.CENTER);
        box.addView(titleTv, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        CapsuleProgressView barView = new CapsuleProgressView(
                act,
                dark ? 0x22FFFFFF : 0x1417171A,
                dark ? accent : accentFill);
        box.addView(barView, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                dp(act, 22), dp(act, 18), dp(act, 10)));

        LinearLayout statsRow = new LinearLayout(act);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView detailTv = text(act, initialDetail == null ? "准备下载…" : initialDetail, 12.5f, sub, false);
        detailTv.setSingleLine(true);
        if (Build.VERSION.SDK_INT >= 21) {
            detailTv.setFontFeatureSettings("tnum");
        }
        statsRow.addView(detailTv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView percentTv = text(act, "0%", 13.5f, accent, true);
        if (Build.VERSION.SDK_INT >= 21) {
            percentTv.setFontFeatureSettings("tnum");
        }
        statsRow.addView(percentTv);
        box.addView(statsRow, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, dp(act, 4)));

        TextView installNoteTv = text(act, "", 13f, sub, false);
        installNoteTv.setGravity(Gravity.CENTER);
        installNoteTv.setLineSpacing(0, 1.25f);
        installNoteTv.setVisibility(View.GONE);
        box.addView(installNoteTv, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 10), dp(act, 4)));

        dialog.show();
        return new ProgressDialogHandle(dialog, titleTv, barView, statsRow,
                detailTv, percentTv, spinner, installNoteTv);
    }

    static String versionOf(Context c, String pkg) {
        try {
            PackageInfo info = c.getPackageManager().getPackageInfo(pkg, 0);
            return info.versionName;
        } catch (Throwable t) {
            return null;
        }
    }

    static LinearLayout.LayoutParams half(Context c, boolean rightGap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (rightGap) {
            p.rightMargin = dp(c, 8);
        }
        return p;
    }

    static LinearLayout.LayoutParams equalCol(Context c, boolean rightGap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (rightGap) {
            p.rightMargin = dp(c, 8);
        }
        return p;
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams lp(int w, int h, int top, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = top;
        p.bottomMargin = bottom;
        return p;
    }

    static LinearLayout.LayoutParams lp(int w, int h, int top, int bottom, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.topMargin = top;
        p.bottomMargin = bottom;
        return p;
    }
}
