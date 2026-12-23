package com.hoshinocapsule;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Insets;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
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

/**
 * 极光棱镜（Aurora Prism）原生液态玻璃界面引擎、触感微震、液态开关、悬浮弹出菜单与组件库（v44）：
 * - 动态三色呼吸极光底幕（LiquidAmbientView，仅窗口可见时绘制，后台/息屏 0% 开销）
 * - 138° 三段棱镜渐变填充 + 左上极光径向折射辉光 + 菲涅尔高光渐变描边（PrismGlassDrawable）
 * - 原地无缝切换外观（状态栏深浅图标即时翻转 + 首帧绘制前精确锁定原滚动位置，零跳顶零闪屏）
 * - Android 12+ 弹窗硬件级窗口高斯背景模糊渐进增强
 */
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

    static final String[] CAPSULE_ALIGN_KEYS = {"balanced", "compact"};
    static final String[] CAPSULE_ALIGN_NAMES = {"挖孔对称居中", "紧凑贴边"};

    static final String[] CARD_STYLE_KEYS = {"compact", "dashboard", "mirror"};
    static final String[] CARD_STYLE_NAMES = {"紧凑单行", "详情仪表盘", "双栏大字卡"};

    static final String[] DASH_METRIC_KEYS = {"all", "both"};
    static final String[] DASH_METRIC_NAMES = {"全部显示", "上传 + 下载"};
    static final String[] DASH_METRIC_POPUP_NAMES = {
            "全部显示（含 CPU · 内存）",
            "上传 + 下载"
    };

    static final String[] DASH_ICON_KEYS = {
            "crane", "fox", "loong", "butterfly", "phoenix",
            "star", "neko", "vortex", "kitsune", "dango",
            "app"
    };
    static final String[] DASH_ICON_SHORTS = {
            "云鹤", "星狐", "云龙", "灵蝶", "金鸾",
            "星轨", "灵猫", "星漩", "狐面", "团子",
            "原生"
    };
    static final String[] DASH_ICON_NAMES = {
            "云鹤衔星", "九尾星狐", "沧溟云龙", "琉璃灵蝶", "金鸾流火",
            "星轨脉冲", "星芒灵猫", "跃迁星漩", "花火狐面", "幻星团子",
            "应用图标"
    };
    static final String[] DASH_ICON_SERIES = {
            "重工珐琅", "重工珐琅", "重工珐琅", "重工珐琅", "重工珐琅",
            "经典极光", "经典极光", "经典极光", "经典二次元", "经典二次元",
            "宿主原生"
    };
    static final String[] DASH_ICON_DESCS = {
            "星宿金环流云瑞鹤",
            "九尾金焰环抱星璇",
            "青玉瑞龙踏浪戏星",
            "紫晶彩绘燕尾星冠",
            "孔雀翠翎鎏金星钻",
            "星环与发光四芒星",
            "猫耳剪影微星徽章",
            "三叶旋涡星核脉冲",
            "祭典灵狐笑颜假面",
            "呆毛星冠软萌团子",
            "FlClash 原生图标"
    };
    static final String[] DASH_ICON_CRAFTS = {
            "重工掐丝珐琅 · 异形镂空微雕",
            "重工掐丝珐琅 · 异形镂空微雕",
            "重工掐丝珐琅 · 异形镂空微雕",
            "重工掐丝珐琅 · 异形镂空微雕",
            "重工掐丝珐琅 · 异形镂空微雕",
            "磨砂极光玻璃 · 随主题色动态换肤",
            "磨砂极光玻璃 · 随主题色动态换肤",
            "磨砂极光玻璃 · 随主题色动态换肤",
            "二次元极光圆章 · 随主题色动态换肤",
            "二次元极光圆章 · 随主题色动态换肤",
            "宿主原生图标 · 抗锯齿圆章"
    };
    static final String[] DASH_ICON_LORES = {
            "鎏金掐丝勾勒展翼瑞鹤与星宿金环，幽蓝流云填彩，寓意扶摇万里、星途畅达。",
            "赤金掐丝细雕九尾灵狐环抱曜石星璇，暖珀流火点染尾尖，灵动轻盈而流光溢彩。",
            "青玉碧髓珐琅铺陈盘桓瑞龙，金丝精雕鳞爪踏浪戏星，沉稳威严且气韵生动。",
            "紫晶幻彩透明珐琅晕染燕尾双翼，细金丝勾出翅脉与星冠，通透如琉璃凝光。",
            "孔雀翠翎与鎏金尾羽交织成环，金丝嵌星钻点亮羽冠，华美绚烂如流火凌空。",
            "经典初代极光玻璃圆章：26° 倾角流光星环伴随卫星光点，中央四芒星核随 4 套主题色实时折射变色。",
            "人气灵猫极光圆章：圆润猫耳剪影配弯弯笑眼与额间四芒星印记，随主题色切换星河蓝、紫、青、粉。",
            "三旋臂流光羽翼围绕高光星珠旋转，在小尺寸状态栏主副胶囊中拥有极高的几何辨识度。",
            "夏日祭典尖耳灵狐假面：额间星焰纹、弯月笑眼与俏皮狐须随当前所选主题强调色同步点亮。",
            "软萌 Q 弹团子造型：头顶翘起白色呆毛与悬浮四芒星冠，脸颊红晕与猫嘴随主题色彩灵动呼应。",
            "直接提取本机已安装的 FlClash 原生桌面图标并裁切为抗锯齿圆章，保持极简原厂辨识度。"
    };

    /** 展开卡片文字水平位置（万分比基点：0 = 0.00%，5000 = 50.00% 整卡正中，10000 = 100.00%）。 */
    static final int MIN_CARD_TEXT_POS_BP = 0;
    static final int MAX_CARD_TEXT_POS_BP = 10000;
    static final int DEFAULT_CARD_TEXT_POS_BP = 5000;

    // 极光棱镜（Preset 3）底层三团呼吸光球色盘（浅色 / 深色 × 4 主题色）
    private static final int[][] ORBS_LIGHT = {
            {0x8E688EFF, 0x72B68CFF, 0x6E5CDEFA}, // 星河蓝
            {0x8AA26CFF, 0x6EF47ED2, 0x6E729AFF}, // 星云紫
            {0x8A38C6F8, 0x7234E1BA, 0x6A7AA2FF}, // 极光青
            {0x8AFA78B2, 0x70C484FC, 0x6AFFAC8A}  // 樱花粉
    };
    private static final int[][] ORBS_DARK = {
            {0x6A4468F5, 0x56804AEB, 0x4C24A8E1}, // 星河蓝
            {0x6A8448F6, 0x52C444B0, 0x4C4C68EB}, // 星云紫
            {0x6A109EDA, 0x5618BA9C, 0x47406EEB}, // 极光青
            {0x6ADE3884, 0x52984AE8, 0x47EB6C70}  // 樱花粉
    };

    interface OptionCallback {
        void onSelect(int index);
    }

    final boolean dark;
    final boolean coui;
    final int bgBase;
    final int card, chip, text, sub, accent, accentFill, accentSoft, accentBorder, divider;
    final int[] orbColors;
    final float radius;
    final float innerRadius;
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
        radius = dp(c, coui ? 16 : 26);
        innerRadius = dp(c, coui ? 12 : 18);

        int accentIdx = accentIndex(accentKey);
        accentFill = ACCENT_LIGHT[accentIdx];
        if (dark) {
            bgBase = 0xFF0C0E16;
            orbColors = ORBS_DARK[accentIdx];
            card = 0xD81B1E2E;
            chip = 0x1AFFFFFF;
            text = 0xFFF4F5FA;
            sub = 0x99E2E6F8;
            accent = ACCENT_DARK[accentIdx];
            accentSoft = withAlpha(ACCENT_DARK[accentIdx], 0x2C);
            accentBorder = withAlpha(ACCENT_DARK[accentIdx], 0x5C);
            divider = 0x1AFFFFFF;
        } else {
            bgBase = 0xFFEDF1FC;
            orbColors = ORBS_LIGHT[accentIdx];
            card = 0xD6FFFFFF;
            chip = 0x85FFFFFF;
            text = 0xFF131624;
            sub = 0x94161B2E;
            accent = ACCENT_LIGHT[accentIdx];
            accentSoft = withAlpha(ACCENT_LIGHT[accentIdx], 0x1E);
            accentBorder = withAlpha(ACCENT_LIGHT[accentIdx], 0x4C);
            divider = 0x151B2340;
        }
    }

    static int withAlpha(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0x00FFFFFF);
    }

    static int mixRgb(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(((c1 >> 16) & 0xFF) * inv + ((c2 >> 16) & 0xFF) * ratio);
        int g = Math.round(((c1 >> 8) & 0xFF) * inv + ((c2 >> 8) & 0xFF) * ratio);
        int b = Math.round((c1 & 0xFF) * inv + (c2 & 0xFF) * ratio);
        return ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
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

    static String normalizeCapsuleAlign(String a) {
        return "compact".equals(a) ? "compact" : "balanced";
    }

    static String getCapsuleAlign(Context c) {
        String a = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("capsule_align", "balanced");
        return normalizeCapsuleAlign(a);
    }

    static void setCapsuleAlign(Context c, String align) {
        String clean = normalizeCapsuleAlign(align);
        c.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .edit()
                .putString("capsule_align", clean)
                .apply();
        broadcastIslandConfig(c);
    }

    static String normalizeCardStyle(String s) {
        if ("dashboard".equals(s) || "mirror".equals(s)) return s;
        return "compact";
    }

    static String getCardStyle(Context c) {
        String s = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("card_style", "compact");
        return normalizeCardStyle(s);
    }

    static void setCardStyle(Context c, String cardStyle) {
        String clean = normalizeCardStyle(cardStyle);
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
        return "crane";
    }

    static String getDashboardIcon(Context c) {
        String s = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("dashboard_icon", "crane");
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



    /**
     * 进程内可见页面订阅引用计数：
     * 解决首页与设置页相互跳转时（目标页 onStart 先于旧页 onStop 执行）旧页误发 subscribe=false 掐断实时流的问题，
     * 同时确保从任意页面退回桌面或锁屏（计数归零）时第 0 毫秒立即退订后台每秒广播。
     */
    private static int activeUiSubscribers = 0;

    static synchronized void retainLiveSubscription() {
        activeUiSubscribers++;
    }

    static synchronized boolean releaseLiveSubscription() {
        if (activeUiSubscribers > 0) {
            activeUiSubscribers--;
        }
        return activeUiSubscribers == 0;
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
        i.putExtra("capsule_align", getCapsuleAlign(c));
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
        Window w = act.getWindow();
        if (w == null) return;
        w.setBackgroundDrawable(new ColorDrawable(bgBase));
        if (Build.VERSION.SDK_INT >= 23) {
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
            if (!dark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            }
            w.getDecorView().setSystemUiVisibility(flags);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                WindowInsetsController ic = w.getInsetsController();
                if (ic != null) {
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ic.setSystemBarsAppearance(dark ? 0 : mask, mask);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    static void applySystemBarsPadding(ScrollView scroll) {
        scroll.setClipToPadding(false);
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

    /** 在新视图树完成布局后、第一帧上屏绘制前立即锁定原滚动位置，彻底消除切换外观回顶与闪烁。 */
    static void restoreScrollBeforeDraw(final ScrollView sv, final int targetY) {
        if (sv == null || targetY <= 0) return;
        sv.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            private int tries = 0;

            @Override
            public boolean onPreDraw() {
                tries++;
                if (sv.getHeight() <= 0 && tries < 4) {
                    return true;
                }
                if (sv.getViewTreeObserver().isAlive()) {
                    sv.getViewTreeObserver().removeOnPreDrawListener(this);
                }
                int maxY = 0;
                if (sv.getChildCount() > 0) {
                    int childH = sv.getChildAt(0).getHeight();
                    int availH = Math.max(0, sv.getHeight() - sv.getPaddingTop() - sv.getPaddingBottom());
                    maxY = Math.max(0, childH - availH);
                }
                sv.scrollTo(0, Math.min(targetY, maxY));
                return true;
            }
        });
    }

    // ─────────────────────── 极光棱镜（Preset 3）底层动态极光底幕 & 光学玻璃渲染 ───────────────────────

    /** 将页面 ScrollView 挂载到带三色呼吸流动极光球的液态底幕容器中。 */
    FrameLayout wrapWithAmbientStage(Context c, ScrollView scroll) {
        FrameLayout stage = new FrameLayout(c);
        stage.setBackgroundColor(bgBase);
        LiquidAmbientView ambient = new LiquidAmbientView(c, bgBase, orbColors);
        stage.addView(ambient, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        scroll.setBackgroundColor(Color.TRANSPARENT);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(false);
        stage.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        return stage;
    }

    /**
     * 进程内共享实时状态快照（纯内存零磁盘 I/O）：
     * 从首页点进设置页时第 0 帧即可直接渲染已缓存的真实节点与实时网速，彻底消除等待跨进程广播的首帧闪烁。
     */
    static final class LiveSnapshot {
        static volatile boolean hasSysUi = false;
        static volatile int sysuiState = -1;
        static volatile boolean hasFlClash = false;
        static volatile boolean running = false;
        static volatile String islandState = null;
        static volatile String title = "";
        static volatile String text = "";
        static volatile String uptime = "";
        static volatile String cpu = "";
        static volatile String mem = "";
        static volatile String actionLabel = "";

        private LiveSnapshot() {}

        static boolean hasAny() {
            return hasSysUi || hasFlClash;
        }

        static void clear() {
            hasSysUi = false;
            sysuiState = -1;
            clearFlClash();
        }

        static void clearFlClash() {
            hasFlClash = false;
            running = false;
            islandState = null;
            title = "";
            text = "";
            uptime = "";
            cpu = "";
            mem = "";
            actionLabel = "";
        }

        static void updateFromStatusIntent(Intent intent) {
            if (intent == null) return;
            if (intent.hasExtra("sysui")) {
                int s = intent.getIntExtra("sysui", -1);
                if (s == 0 || s == 1) {
                    sysuiState = s;
                    hasSysUi = true;
                }
            }
            if (!intent.hasExtra("running")
                    && intent.getStringExtra("state") == null
                    && intent.getStringExtra("text") == null) {
                return; // 仅来自 SystemUI 的状态回执已记录 sysuiState
            }
            String st = intent.getStringExtra("state");
            if (st != null && !st.trim().isEmpty()) {
                islandState = st.trim();
            }
            String rawText = intent.getStringExtra("text");
            boolean isRun = intent.hasExtra("running")
                    ? intent.getBooleanExtra("running", false)
                    : (rawText != null && !rawText.trim().isEmpty());
            running = isRun;
            if (isRun) {
                String t = intent.getStringExtra("title");
                if (t != null && !t.trim().isEmpty()) {
                    title = t.trim();
                }
                text = (rawText != null) ? rawText.trim() : "";
                String up = intent.getStringExtra("uptime");
                if (up != null && !up.trim().isEmpty()) {
                    uptime = up.trim();
                }
                String c = intent.getStringExtra("cpu");
                if (c != null && !c.trim().isEmpty()) {
                    cpu = c.trim();
                }
                String m = intent.getStringExtra("mem");
                if (m != null && !m.trim().isEmpty()) {
                    mem = m.trim();
                }
                String act = intent.getStringExtra("action_label");
                if (act != null && !act.trim().isEmpty()) {
                    actionLabel = act.trim();
                }
            } else {
                text = "";
                uptime = "";
            }
            hasFlClash = true;
        }
    }

    /** 底层三色呼吸液态极光球：仅在前台可见且未开启省电模式/关闭系统动画时缓动，其余场景自动定格为零功耗静态极光。 */
    private static final class LiquidAmbientView extends View {
        private final int baseColor;
        private final int[] orbs;
        private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final long birthElapsed = SystemClock.elapsedRealtime();
        private boolean running = false;
        private boolean powerReceiverRegistered = false;
        private float frozenPhaseSec = 0f;

        private float r1, r2, r3;
        private RadialGradient g1, g2, g3;
        private int lastW = -1;

        private final BroadcastReceiver powerSaveReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                updateRunning();
            }
        };

        LiquidAmbientView(Context c, int baseColor, int[] orbs) {
            super(c);
            this.baseColor = baseColor;
            this.orbs = orbs;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        private static boolean shouldAnimateAmbient(Context c) {
            try {
                if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) {
                    return false;
                }
            } catch (Throwable ignored) {
            }
            if (c != null && Build.VERSION.SDK_INT >= 21) {
                try {
                    PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
                    if (pm != null && pm.isPowerSaveMode()) {
                        return false;
                    }
                } catch (Throwable ignored) {
                }
            }
            return true;
        }

        private void ensureShaders(int w) {
            if (w == lastW && g1 != null) return;
            lastW = w;
            r1 = Math.max(dp(getContext(), 210), w * 0.62f);
            r2 = Math.max(dp(getContext(), 195), w * 0.56f);
            r3 = Math.max(dp(getContext(), 225), w * 0.66f);
            g1 = new RadialGradient(0f, 0f, r1,
                    new int[]{orbs[0], withAlpha(orbs[0], ((orbs[0] >>> 24) * 38) / 100), 0x00000000},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            g2 = new RadialGradient(0f, 0f, r2,
                    new int[]{orbs[1], withAlpha(orbs[1], ((orbs[1] >>> 24) * 36) / 100), 0x00000000},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            g3 = new RadialGradient(0f, 0f, r3,
                    new int[]{orbs[2], withAlpha(orbs[2], ((orbs[2] >>> 24) * 36) / 100), 0x00000000},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!powerReceiverRegistered && Build.VERSION.SDK_INT >= 21) {
                try {
                    IntentFilter f = new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
                    getContext().registerReceiver(powerSaveReceiver, f);
                    powerReceiverRegistered = true;
                } catch (Throwable ignored) {
                }
            }
            updateRunning();
        }

        @Override
        protected void onDetachedFromWindow() {
            running = false;
            if (powerReceiverRegistered) {
                try {
                    getContext().unregisterReceiver(powerSaveReceiver);
                } catch (Throwable ignored) {
                }
                powerReceiverRegistered = false;
            }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            updateRunning();
        }

        private void updateRunning() {
            boolean shouldRun = isAttachedToWindow()
                    && getWindowVisibility() == VISIBLE
                    && shouldAnimateAmbient(getContext());
            if (shouldRun && !running) {
                running = true;
                postInvalidateOnAnimation();
            } else if (!shouldRun && running) {
                frozenPhaseSec = (SystemClock.elapsedRealtime() - birthElapsed) / 1000f;
                running = false;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(baseColor);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            ensureShaders(w);

            boolean allowAnim = running && shouldAnimateAmbient(getContext());
            if (!allowAnim && running) {
                frozenPhaseSec = (SystemClock.elapsedRealtime() - birthElapsed) / 1000f;
                running = false;
            }

            float t = allowAnim ? ((SystemClock.elapsedRealtime() - birthElapsed) / 1000f) : frozenPhaseSec;
            float s1 = (float) (0.5 + 0.5 * Math.sin(t * (Math.PI / 5.5)));
            float s2 = (float) (0.5 + 0.5 * Math.sin(t * (Math.PI / 6.5) + 1.3));
            float s3 = (float) (0.5 + 0.5 * Math.sin(t * (Math.PI / 7.5) + 2.6));

            drawOrb(canvas, g1, r1,
                    w * 0.08f + dp(getContext(), 58) * s1,
                    h * 0.06f + dp(getContext(), 72) * s1,
                    1.0f + 0.11f * s1);
            drawOrb(canvas, g2, r2,
                    w * 0.94f - dp(getContext(), 66) * s2,
                    h * 0.42f + dp(getContext(), 56) * s2,
                    1.02f - 0.08f * s2);
            drawOrb(canvas, g3, r3,
                    w * 0.24f + dp(getContext(), 48) * s3,
                    h * 0.90f - dp(getContext(), 68) * s3,
                    1.0f + 0.10f * s3);

            if (running) {
                postInvalidateDelayed(36L);
            }
        }

        private void drawOrb(Canvas canvas, RadialGradient grad, float radius,
                             float cx, float cy, float scale) {
            int save = canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(scale, scale);
            orbPaint.setShader(grad);
            canvas.drawCircle(0f, 0f, radius, orbPaint);
            canvas.restoreToCount(save);
        }
    }

    /**
     * 极光棱镜（Preset 3）多层光学玻璃卡片 Drawable：
     * 1) 138° 三段半透明主题棱镜底填充
     * 2) 左上角 12% 极光径向折射辉光（prism-glow）
     * 3) 顶部镜面内高光漫反射层
     * 4) 138° 菲涅尔三段高光渐变描边（亮白 -> 主题折射色 -> 通透白）
     */
    static final class PrismGlassDrawable extends Drawable {
        private final boolean dark;
        private final int accentRgb;
        private final float cornerRadius;
        private final float strokeWidth;
        private final float sheenHeight;
        private final boolean elevated;

        private final Paint baseTintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint prismGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint topSheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF fillRect = new RectF();
        private final RectF rimRect = new RectF();
        private final Path clipPath = new Path();

        PrismGlassDrawable(Context c, boolean dark, int accentColor,
                           float cornerRadiusPx, boolean elevated) {
            this.dark = dark;
            this.accentRgb = accentColor & 0x00FFFFFF;
            this.cornerRadius = cornerRadiusPx;
            this.strokeWidth = Math.max(1.5f, TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 1.15f, c.getResources().getDisplayMetrics()));
            this.sheenHeight = dp(c, 22);
            this.elevated = elevated;

            baseTintPaint.setStyle(Paint.Style.FILL);
            if (elevated) {
                baseTintPaint.setColor(dark ? 0xEE181B2A : 0xEBFFFFFF);
            } else {
                baseTintPaint.setColor(dark ? 0xA8131624 : 0x7EFFFFFF);
            }

            fillPaint.setStyle(Paint.Style.FILL);
            prismGlowPaint.setStyle(Paint.Style.FILL);
            topSheenPaint.setStyle(Paint.Style.FILL);

            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(strokeWidth);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            float w = b.width();
            float h = b.height();
            if (w <= 0f || h <= 0f) return;

            fillRect.set(b.left, b.top, b.right, b.bottom);
            float half = strokeWidth * 0.5f;
            rimRect.set(b.left + half, b.top + half, b.right - half, b.bottom - half);

            clipPath.reset();
            clipPath.addRoundRect(fillRect, cornerRadius, cornerRadius, Path.Direction.CW);

            int[] fillStops;
            if (dark) {
                fillStops = elevated
                        ? new int[]{withAlpha(accentRgb, 0x30), 0x16FFFFFF, withAlpha(accentRgb, 0x1A)}
                        : new int[]{withAlpha(accentRgb, 0x38), 0x10FFFFFF, withAlpha(accentRgb, 0x1E)};
            } else {
                fillStops = elevated
                        ? new int[]{0xD8FFFFFF, withAlpha(accentRgb, 0x1C), 0xBEFFFFFF}
                        : new int[]{0xBCFFFFFF, withAlpha(accentRgb, 0x20), 0x92FFFFFF};
            }
            fillPaint.setShader(new LinearGradient(
                    b.left, b.top, b.left + w * 0.92f, b.bottom,
                    fillStops, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));

            float glowRadius = Math.max(w, h) * 0.92f;
            prismGlowPaint.setShader(new RadialGradient(
                    b.left + w * 0.12f, b.top, Math.max(1f, glowRadius),
                    new int[]{withAlpha(accentRgb, dark ? 0x34 : 0x2A), 0x00000000},
                    new float[]{0f, 0.72f}, Shader.TileMode.CLAMP));

            topSheenPaint.setShader(new LinearGradient(
                    b.left, b.top, b.left, b.top + Math.min(h, sheenHeight),
                    dark ? 0x24FFFFFF : 0x80FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));

            int[] rimStops = dark
                    ? new int[]{0x92FFFFFF, withAlpha(accentRgb, 0x4C), 0x4EFFFFFF}
                    : new int[]{0xFFFFFFFF, withAlpha(accentRgb, 0x64), 0xE2FFFFFF};
            rimPaint.setShader(new LinearGradient(
                    b.left, b.top, b.right, b.bottom,
                    rimStops, new float[]{0f, 0.46f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas canvas) {
            if (fillRect.isEmpty()) return;
            canvas.drawRoundRect(fillRect, cornerRadius, cornerRadius, baseTintPaint);
            canvas.drawRoundRect(fillRect, cornerRadius, cornerRadius, fillPaint);

            int save = canvas.save();
            canvas.clipPath(clipPath);
            canvas.drawRect(fillRect, prismGlowPaint);
            canvas.drawRect(fillRect.left, fillRect.top,
                    fillRect.right, Math.min(fillRect.bottom, fillRect.top + sheenHeight), topSheenPaint);
            canvas.restoreToCount(save);

            float rimR = Math.max(0f, cornerRadius - strokeWidth * 0.5f);
            canvas.drawRoundRect(rimRect, rimR, rimR, rimPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            baseTintPaint.setAlpha(alpha);
            fillPaint.setAlpha(alpha);
            prismGlowPaint.setAlpha(alpha);
            topSheenPaint.setAlpha(alpha);
            rimPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
            rimPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** 液态玻璃平滑跑道开关（取代系统老旧原生 Switch，带流体动画与触感微震）。 */
    static final class LiquidSwitchView extends View {
        interface OnChangeListener {
            void onChanged(boolean checked);
        }

        private final boolean dark;
        private final int accentColor;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint knobShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        private boolean checked;
        private float progress;
        private ValueAnimator anim;
        private OnChangeListener listener;

        LiquidSwitchView(Context c, boolean dark, int accentColor, boolean initialChecked) {
            super(c);
            this.dark = dark;
            this.accentColor = accentColor;
            this.checked = initialChecked;
            this.progress = initialChecked ? 1f : 0f;

            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(Math.max(1f, dp(c, 0.9f)));

            knobShadowPaint.setStyle(Paint.Style.FILL);
            knobShadowPaint.setColor(0x2A000000);

            knobPaint.setStyle(Paint.Style.FILL);
            knobPaint.setColor(0xFFFFFFFF);

            setClickable(true);
            setOnClickListener(v -> toggle());
        }

        void setOnChangeListener(OnChangeListener l) {
            this.listener = l;
        }

        boolean isChecked() {
            return checked;
        }

        void toggle() {
            setChecked(!checked, true, true);
        }

        void setChecked(boolean target, boolean animate, boolean notify) {
            if (this.checked == target) return;
            this.checked = target;
            if (anim != null) {
                anim.cancel();
                anim = null;
            }
            if (animate) {
                anim = ValueAnimator.ofFloat(progress, target ? 1f : 0f);
                anim.setDuration(190L);
                anim.setInterpolator(new DecelerateInterpolator());
                anim.addUpdateListener(a -> {
                    progress = (Float) a.getAnimatedValue();
                    invalidate();
                });
                anim.start();
            } else {
                progress = target ? 1f : 0f;
                invalidate();
            }
            if (notify && listener != null) {
                listener.onChanged(target);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(dp(getContext(), 47), dp(getContext(), 27));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float r = h * 0.5f;
            int offTrack = dark ? 0x28FFFFFF : 0x20131624;
            int onTrack = accentColor;
            int trackRgb = mixRgb(offTrack, onTrack, progress);
            int offA = (offTrack >>> 24) & 0xFF;
            int onA = 0xEE;
            int curA = Math.round(offA + (onA - offA) * progress);

            trackPaint.setColor((curA << 24) | (trackRgb & 0x00FFFFFF));
            rect.set(0f, 0f, w, h);
            canvas.drawRoundRect(rect, r, r, trackPaint);

            borderPaint.setColor(dark ? 0x34FFFFFF : 0x58FFFFFF);
            float half = borderPaint.getStrokeWidth() * 0.5f;
            rect.set(half, half, w - half, h - half);
            canvas.drawRoundRect(rect, r - half, r - half, borderPaint);

            float pad = dp(getContext(), 2.8f);
            float knobR = (h - pad * 2f) * 0.5f;
            float startX = pad + knobR;
            float endX = w - pad - knobR;
            float cx = startX + (endX - startX) * progress;
            float cy = h * 0.5f;

            canvas.drawCircle(cx, cy + dp(getContext(), 0.8f), knobR + 0.6f, knobShadowPaint);
            canvas.drawCircle(cx, cy, knobR, knobPaint);
        }
    }

    GradientDrawable bg() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{bgBase, bgBase});
    }

    Drawable cardBg(Context c) {
        return new PrismGlassDrawable(c, dark, accent, radius, false);
    }

    Drawable prismSurface(Context c, float cornerRadiusDp, boolean elevated) {
        return new PrismGlassDrawable(c, dark, accent, dp(c, cornerRadiusDp), elevated);
    }

    /** 卡片内部磨砂小舱（用于双速率舱、2x2 状态矩阵、本机环境标签与可展开更新日志小胶囊）。 */
    GradientDrawable podBg(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                dark ? new int[]{0x1DFFFFFF, 0x11FFFFFF} : new int[]{0x9EFFFFFF, 0x74FFFFFF});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, 0.85f)), dark ? 0x22FFFFFF : 0xBDFFFFFF);
        return g;
    }

    GradientDrawable chipBg() {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(innerRadius);
        g.setColor(chip);
        return g;
    }

    Drawable topCircleBg(Context c) {
        return new PrismGlassDrawable(c, dark, accent, dp(c, 20), false);
    }

    ImageView topIconButton(Context c, String desc, Drawable icon, View.OnClickListener click) {
        ImageView iv = new ImageView(c);
        iv.setImageDrawable(icon);
        iv.setContentDescription(desc);
        iv.setBackground(topCircleBg(c));
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int size = dp(c, 40);
        int pad = dp(c, 10);
        iv.setPadding(pad, pad, pad, pad);
        if (Build.VERSION.SDK_INT >= 21) {
            iv.setElevation(dp(c, 2f));
        }
        iv.setOnClickListener(v -> {
            performClickHaptic(v);
            if (click != null) click.onClick(v);
        });
        iv.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return iv;
    }

    int topIconColor() {
        return dark ? 0xFFF2F4FA : 0xFF1F2438;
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

    Drawable glass(Context c, float r) {
        return new PrismGlassDrawable(c, dark, accent, r, false);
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
        TextView tv = text(c, s, 13f, sub, true);
        tv.setPadding(dp(c, 5), dp(c, 14), 0, dp(c, 7));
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
        int pH = dp(c, coui ? 14 : 15);
        int pV = dp(c, 3);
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
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f))));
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
        b.setBackground(glass(c, radius));
        b.setOnClickListener(v -> {
            performClickHaptic(v);
            if (click != null) click.onClick(v);
        });
        return b;
    }

    // ─────────────────────── 极光棱镜悬浮圆角弹出选择菜单 ───────────────────────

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

        float menuRadiusDp = coui ? 16f : 22f;
        menuCard.setBackground(prismSurface(ctx, menuRadiusDp, true));
        if (Build.VERSION.SDK_INT >= 21) {
            menuCard.setElevation(dp(ctx, 16));
        }

        Paint measurePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        measurePaint.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 15f, ctx.getResources().getDisplayMetrics()));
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
                Math.max(dp(ctx, 178), Math.round(maxTextW) + dp(ctx, 52)));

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
            TextView item = text(ctx, options[i], 15f, sel ? accent : text, sel);
            item.setPadding(itemPadH, itemPadV, itemPadH, itemPadV);
            item.setSingleLine(true);
            if (sel) {
                item.setBackground(roundRing(accentSoft, itemRadius, Math.max(1, dp(ctx, 0.8f)), accentBorder));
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

        final Drawable prevBg = anchorRow.getBackground();
        anchorRow.setBackground(roundRing(
                dark ? 0x16FFFFFF : 0x104C6DF7, dp(ctx, 12), 0, 0));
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

    // ─────────────────────── 极光棱镜液态玻璃模态弹窗系统（Android 12+ 硬件背景模糊增强） ───────────────────────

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

        float dlgRadiusDp = coui ? 20f : 28f;
        contentBox.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(act, 22);
        contentBox.setPadding(pad, dp(act, 24), pad, pad);
        contentBox.setBackground(prismSurface(act, dlgRadiusDp, true));
        if (Build.VERSION.SDK_INT >= 21) {
            contentBox.setElevation(dp(act, 18));
        }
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
            w.setDimAmount(dark ? 0.56f : 0.34f);
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    WindowManager.LayoutParams attrs = w.getAttributes();
                    attrs.setBlurBehindRadius(dp(act, 22));
                    w.setAttributes(attrs);
                } catch (Throwable ignored) {
                }
            }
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
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        btn.getPaint().setFakeBoldText(true);
        btn.setGravity(Gravity.CENTER);
        int hPad = dp(c, 16);
        int vPad = dp(c, 12.5f);
        btn.setPadding(hPad, vPad, hPad, vPad);

        float pillRadius = dp(c, coui ? 14 : 22);
        if (mode == 2) {
            btn.setTextColor(0xFFFFFFFF);
            btn.setBackground(roundRing(accentFill, pillRadius, 0, 0));
        } else if (mode == 1) {
            btn.setTextColor(accent);
            btn.setBackground(roundRing(accentSoft, pillRadius, Math.max(1, dp(c, 0.8f)), accentBorder));
        } else {
            btn.setTextColor(sub);
            btn.setBackground(podBg(c, coui ? 14 : 22));
        }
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

        TextView title = text(act, titleStr, 18.5f, text, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView msg = text(act, messageStr, 14f, sub, false);
        msg.setGravity(Gravity.CENTER);
        msg.setLineSpacing(0, 1.3f);
        box.addView(msg, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 12), dp(act, 20)));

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

        TextView title = text(act, titleStr, 18.5f, text, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        if (subtitleStr != null && !subtitleStr.isEmpty()) {
            TextView subTv = text(act, subtitleStr, 13f, sub, false);
            subTv.setGravity(Gravity.CENTER);
            subTv.setLineSpacing(0, 1.25f);
            box.addView(subTv, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 8), 0));
        }

        if (detailNotes != null && !detailNotes.isEmpty()) {
            ScrollView noteScroll = new ScrollView(act);
            int notePad = dp(act, 14);
            noteScroll.setPadding(notePad, dp(act, 12), notePad, dp(act, 12));
            noteScroll.setBackground(podBg(act, coui ? 12 : 16));
            TextView noteTv = text(act, detailNotes, 13f, text, false);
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

        TextView title = text(act, titleStr, 18.5f, text, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        if (subtitleStr != null && !subtitleStr.isEmpty()) {
            TextView subTv = text(act, subtitleStr, 12.5f, sub, false);
            subTv.setGravity(Gravity.CENTER);
            box.addView(subTv, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 6), dp(act, 8)));
        }

        float itemRadiusDp = coui ? 13f : 18f;
        float itemRadiusPx = dp(act, itemRadiusDp);
        for (int i = 0; i < titles.length; i++) {
            final int idx = i;
            boolean rec = (i == recommendedIdx);

            LinearLayout item = new LinearLayout(act);
            item.setOrientation(LinearLayout.VERTICAL);
            int ipH = dp(act, 15);
            int ipV = dp(act, 12.5f);
            item.setPadding(ipH, ipV, ipH, ipV);
            item.setBackground(rec
                    ? roundRing(accentSoft, itemRadiusPx, Math.max(1, dp(act, 1f)), accentBorder)
                    : podBg(act, itemRadiusDp));

            LinearLayout head = new LinearLayout(act);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);

            TextView t = text(act, titles[i], 15f, rec ? accent : text, true);
            head.addView(t, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            if (rec) {
                TextView badge = text(act, "推荐", 10.8f, 0xFFFFFFFF, true);
                badge.setPadding(dp(act, 8), dp(act, 2), dp(act, 8), dp(act, 2));
                badge.setBackground(roundRing(accentFill, dp(act, 10), 0, 0));
                head.addView(badge);
            }
            item.addView(head);

            if (descs != null && i < descs.length && descs[i] != null) {
                TextView d = text(act, descs[i], 11.8f, sub, false);
                d.setPadding(0, dp(act, 3.5f), 0, 0);
                item.addView(d);
            }

            item.setOnClickListener(v -> {
                performClickHaptic(v);
                dialog.dismiss();
                if (cb != null) cb.onSelect(idx);
            });
            box.addView(item, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 9), 0));
        }

        TextView cancelBtn = dialogPillButton(act, "取消", 0, v -> dialog.dismiss());
        box.addView(cancelBtn, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 15), 0));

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

    /** 星尘珐琅徽章高清微雕大图鉴赏弹窗（本地复用 224x224 原图，深邃星夜展台衬托金丝与半透明珐琅光泽）。 */
    Dialog showBadgeInspectDialog(Activity act, Bitmap badgeBmp, String craftTag,
                                  String badgeName, String loreText,
                                  boolean isSelected, Runnable onApply) {
        LinearLayout box = new LinearLayout(act);
        final Dialog dialog = createBaseDialog(act, box, true);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout pedestal = new FrameLayout(act);
        int pedSize = dp(act, 174);
        int topGlow = 0xFF000000 | mixRgb(0x141B34, accent, 0.28f);
        GradientDrawable pedBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{topGlow, 0xFF0E1326, 0xFF090C16});
        pedBg.setCornerRadius(dp(act, coui ? 28 : 40));
        pedBg.setStroke(Math.max(1, dp(act, 1.2f)), withAlpha(accent, 0x6E));
        pedestal.setBackground(pedBg);
        if (Build.VERSION.SDK_INT >= 21) {
            pedestal.setElevation(dp(act, 6));
        }

        ImageView badgeIv = new ImageView(act);
        badgeIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (badgeBmp != null) {
            badgeIv.setImageBitmap(badgeBmp);
        }
        int imgSize = dp(act, 144);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(imgSize, imgSize, Gravity.CENTER);
        pedestal.addView(badgeIv, ilp);

        LinearLayout.LayoutParams plp = lp(pedSize, pedSize, dp(act, 2), 0);
        plp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(pedestal, plp);

        badgeIv.setScaleX(0.86f);
        badgeIv.setScaleY(0.86f);
        badgeIv.setAlpha(0f);
        badgeIv.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(230L)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        if (craftTag != null && !craftTag.isEmpty()) {
            TextView tagTv = text(act, craftTag, 10.8f, accent, true);
            tagTv.setSingleLine(true);
            tagTv.setPadding(dp(act, 10.5f), dp(act, 3f), dp(act, 10.5f), dp(act, 3f));
            tagTv.setBackground(roundRing(accentSoft, dp(act, 99), Math.max(1, dp(act, 0.8f)), accentBorder));
            LinearLayout.LayoutParams tlp = lp(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(act, 14), 0);
            tlp.gravity = Gravity.CENTER_HORIZONTAL;
            box.addView(tagTv, tlp);
        }

        TextView titleTv = text(act, badgeName, 19f, text, true);
        titleTv.setGravity(Gravity.CENTER);
        box.addView(titleTv, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 9), 0));

        if (loreText != null && !loreText.isEmpty()) {
            TextView loreTv = text(act, loreText, 13.2f, sub, false);
            loreTv.setGravity(Gravity.CENTER);
            loreTv.setLineSpacing(0, 1.35f);
            box.addView(loreTv, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 8), 0));
        }

        if (isSelected) {
            TextView closeBtn = dialogPillButton(act, "当前使用中 · 关闭", 1, v -> dialog.dismiss());
            box.addView(closeBtn, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 18), 0));
        } else {
            LinearLayout btnRow = new LinearLayout(act);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            TextView closeBtn = dialogPillButton(act, "关闭", 0, v -> dialog.dismiss());
            TextView applyBtn = dialogPillButton(act, "设为当前徽章", 2, v -> {
                dialog.dismiss();
                if (onApply != null) onApply.run();
            });
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            leftLp.rightMargin = dp(act, 10);
            LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            btnRow.addView(closeBtn, leftLp);
            btnRow.addView(applyBtn, rightLp);
            box.addView(btnRow, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 18), 0));
        }

        dialog.show();
        return dialog;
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
        private final TextView cancelBtn;

        ProgressDialogHandle(Dialog dialog, TextView titleTv, CapsuleProgressView barView,
                             LinearLayout statsRow, TextView detailTv, TextView percentTv,
                             ProgressBar installSpinner, TextView installNoteTv, TextView cancelBtn) {
            this.dialog = dialog;
            this.titleTv = titleTv;
            this.barView = barView;
            this.statsRow = statsRow;
            this.detailTv = detailTv;
            this.percentTv = percentTv;
            this.installSpinner = installSpinner;
            this.installNoteTv = installNoteTv;
            this.cancelBtn = cancelBtn;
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
            if (cancelBtn != null) {
                cancelBtn.setVisibility(View.GONE);
            }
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
        return showDownloadProgressDialog(act, titleStr, initialDetail, null);
    }

    ProgressDialogHandle showDownloadProgressDialog(Activity act, String titleStr,
                                                    String initialDetail, Runnable onCancel) {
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
                dark ? 0x24FFFFFF : 0x16131624,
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

        TextView cancelBtn = null;
        if (onCancel != null) {
            cancelBtn = dialogPillButton(act, "取消下载", 0, v -> onCancel.run());
            box.addView(cancelBtn, lp(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(act, 16), 0));
        }

        dialog.show();
        return new ProgressDialogHandle(dialog, titleTv, barView, statsRow,
                detailTv, percentTv, spinner, installNoteTv, cancelBtn);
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
            p.rightMargin = dp(c, 9);
        }
        return p;
    }

    static LinearLayout.LayoutParams equalCol(Context c, boolean rightGap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (rightGap) {
            p.rightMargin = dp(c, 7);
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
