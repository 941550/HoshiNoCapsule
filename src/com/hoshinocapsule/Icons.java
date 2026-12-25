package com.hoshinocapsule;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import io.github.libxposed.api.XposedModule;
import java.io.InputStream;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 图标与重工掐丝珐琅徽章加载库（v54）：
 * - 顶栏与 Bento 快捷磁贴极简细线条图标（gear / restart / back / unfoldMore / chevronDown / flash / compassOrb）
 * - 星河岛胶囊与展开大卡片五款全透明异形镂空重工掐丝珐琅徽章（云鹤衔星 crane / 九尾星狐 fox / 沧溟云龙 loong / 琉璃灵蝶 butterfly / 金鸾流火 phoenix）
 *   支持模块本进程 AssetManager、LSPosed ClassLoader 资源流与模块 APK 路径 ZipFile 三重跨进程零失败解码缓存
 */
final class Icons {
    private static final ConcurrentHashMap<String, Bitmap> BADGE_CACHE = new ConcurrentHashMap<String, Bitmap>();

    private Icons() {}

    /** 页面全部退至后台或收到系统内存收缩通知时清空静态位图引用，交由 GC 回收。 */
    static void clearCache() {
        BADGE_CACHE.clear();
    }

    /** 按设置页转盘实际显示像素加载缩略徽章，减少多图同屏时的峰值位图内存。 */
    static Bitmap dashboardBadgeThumb(Context ctx, String iconStyle, String accentKey, int maxPx) {
        int target = Math.max(96, Math.min(224, maxPx));
        if (isClassicBadgeKey(iconStyle)) {
            if (target >= 160) {
                return dashboardBadge(ctx, null, iconStyle, accentKey);
            }
            String cleanAcc = normalizeAccentKey(accentKey);
            String cacheKey = "thumb:" + iconStyle + "|" + cleanAcc + "|" + target;
            Bitmap cached = BADGE_CACHE.get(cacheKey);
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
            Bitmap full = renderClassicVectorBadge(iconStyle, cleanAcc);
            Bitmap scaled = scaleBitmapDown(full, target, true);
            if (scaled != null) {
                BADGE_CACHE.put(cacheKey, scaled);
                return scaled;
            }
            return buildFallbackGoldStar();
        }
        String cleanKey = normalizeEnamelKey(iconStyle);
        if (target >= 224) {
            return dashboardBadge(ctx, null, cleanKey, accentKey);
        }
        String cacheKey = "thumb:" + cleanKey + "|" + target;
        Bitmap cached = BADGE_CACHE.get(cacheKey);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        Bitmap raw = BADGE_CACHE.get(cleanKey);
        boolean recycleRaw = false;
        if (raw == null || raw.isRecycled()) {
            raw = decodeEnamelAsset(ctx, null, cleanKey);
            recycleRaw = true;
        }
        Bitmap scaled = scaleBitmapDown(raw, target, recycleRaw);
        if (scaled != null) {
            BADGE_CACHE.put(cacheKey, scaled);
            return scaled;
        }
        return buildFallbackGoldStar();
    }

    private static Bitmap scaleBitmapDown(Bitmap src, int target, boolean recycleSrc) {
        if (src == null || src.isRecycled()) return src;
        if (src.getWidth() <= target && src.getHeight() <= target) {
            return src;
        }
        try {
            Bitmap scaled = Bitmap.createScaledBitmap(src, target, target, true);
            if (scaled != null && scaled != src) {
                if (recycleSrc) {
                    src.recycle();
                }
                return scaled;
            }
        } catch (Throwable ignored) {
        }
        return src;
    }

    /** 返回与当前主题色匹配的星河岛卡片强调色。 */
    static int dashboardAccentColor(String accentKey) {
        if ("violet".equals(accentKey)) return 0xFFA78BFA;
        if ("cyan".equals(accentKey)) return 0xFF2DD4BF;
        if ("pink".equals(accentKey)) return 0xFFF472B6;
        return 0xFF60A5FA;
    }

    /** 将当前宿主应用（FlClash）的原生桌面图标渲染为 128x128 抗锯齿圆形上岛位图（省跨进程纹理开销）。 */
    static Bitmap appIconBadge(Context ctx) {
        if (ctx == null) return null;
        try {
            Drawable d = ctx.getPackageManager().getApplicationIcon(ctx.getApplicationInfo());
            return scaleToIslandSize(renderDrawableCircle(d));
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 专供 FlClash 后台进程（Bridge）上岛使用：
     * 不向静态 BADGE_CACHE 累积试用过的历史位图，并将 224x224 / 160x160 徽章无损抗锯齿缩放至 128x128，
     * 使常驻堆内存与跨 Binder 传输的位图字节数降低 67% 以上。
     */
    static Bitmap islandBadgeForBridge(Context ctx, XposedModule mod, String iconStyle, String accentKey) {
        Bitmap raw;
        if (isClassicBadgeKey(iconStyle)) {
            raw = renderClassicVectorBadge(iconStyle, normalizeAccentKey(accentKey));
        } else {
            raw = decodeEnamelAsset(ctx, mod, normalizeEnamelKey(iconStyle));
        }
        if (raw == null) {
            raw = buildFallbackGoldStar();
        }
        return scaleToIslandSize(raw);
    }

    private static Bitmap scaleToIslandSize(Bitmap src) {
        if (src == null || src.isRecycled()) return src;
        final int target = 128;
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= target && h <= target) {
            return src;
        }
        try {
            Bitmap scaled = Bitmap.createScaledBitmap(src, target, target, true);
            if (scaled != null && scaled != src) {
                src.recycle();
                return scaled;
            }
        } catch (Throwable ignored) {
        }
        return src;
    }

    /** 供模块设置页跨包预览目标应用（优先 FlClash，未安装时回退自身图标）的圆形桌面图标。 */
    static Bitmap appIconBadgeForPreview(Context ctx, String targetPkg, String fallbackAccent) {
        if (ctx == null) return dashboardBadge(null, null, "crane", fallbackAccent);
        Drawable d = null;
        try {
            if (targetPkg != null && !targetPkg.isEmpty()) {
                d = ctx.getPackageManager().getApplicationIcon(targetPkg);
            }
        } catch (Throwable ignored) {
        }
        if (d == null) {
            try {
                d = ctx.getPackageManager().getApplicationIcon(ctx.getApplicationInfo());
            } catch (Throwable ignored) {
            }
        }
        Bitmap bmp = renderDrawableCircle(d);
        return bmp != null ? bmp : dashboardBadge(ctx, null, "crane", fallbackAccent);
    }

    private static Bitmap renderDrawableCircle(Drawable d) {
        if (d == null) return null;
        try {
            final int size = 160;
            if (Build.VERSION.SDK_INT >= 26 && d instanceof AdaptiveIconDrawable) {
                Bitmap raw = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas rawCv = new Canvas(raw);
                d.setBounds(0, 0, size, size);
                d.draw(rawCv);

                Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                out.eraseColor(0x00000000);
                Canvas cv = new Canvas(out);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                p.setShader(new BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                cv.drawCircle(80f, 80f, 69.5f, p);
                raw.recycle();
                return out;
            } else {
                Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                out.eraseColor(0x00000000);
                Canvas cv = new Canvas(out);
                d.setBounds(11, 11, size - 11, size - 11);
                d.draw(cv);
                return out;
            }
        } catch (Throwable t) {
            return null;
        }
    }

    private static int withAlpha(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0x00FFFFFF);
    }

    private static int mixColor(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(((c1 >> 16) & 0xFF) * inv + ((c2 >> 16) & 0xFF) * ratio);
        int g = Math.round(((c1 >> 8) & 0xFF) * inv + ((c2 >> 8) & 0xFF) * ratio);
        int b = Math.round((c1 & 0xFF) * inv + (c2 & 0xFF) * ratio);
        return 0xFF000000 | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    static boolean isEnamelBadgeKey(String raw) {
        return "crane".equals(raw) || "fox".equals(raw) || "loong".equals(raw)
                || "butterfly".equals(raw) || "phoenix".equals(raw);
    }

    static boolean isClassicBadgeKey(String raw) {
        return "star".equals(raw) || "neko".equals(raw) || "vortex".equals(raw)
                || "kitsune".equals(raw) || "dango".equals(raw);
    }

    static String normalizeEnamelKey(String raw) {
        if (isEnamelBadgeKey(raw)) {
            return raw;
        }
        return "crane";
    }

    private static String normalizeAccentKey(String accentKey) {
        if ("violet".equals(accentKey) || "cyan".equals(accentKey) || "pink".equals(accentKey)) {
            return accentKey;
        }
        return "blue";
    }

    static Bitmap dashboardBadge(Context ctx, String iconStyle, String accentKey) {
        return dashboardBadge(ctx, null, iconStyle, accentKey);
    }

    /**
     * 统一解析全系徽章位图（带线程安全内存缓存）：
     * - 5 款重工掐丝珐琅徽章（crane / fox / loong / butterfly / phoenix）：加载 224x224 全透明异形镂空微雕图层；
     * - 5 款经典极光与二次元徽章（star / neko / vortex / kitsune / dango）：绘制 160x160 磨砂极光玻璃圆章并随主题色动态换肤。
     */
    static Bitmap dashboardBadge(Context ctx, XposedModule mod, String iconStyle, String accentKey) {
        if (isClassicBadgeKey(iconStyle)) {
            String cleanAcc = normalizeAccentKey(accentKey);
            String cacheKey = "classic:" + iconStyle + "|" + cleanAcc;
            Bitmap cached = BADGE_CACHE.get(cacheKey);
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
            Bitmap rendered = renderClassicVectorBadge(iconStyle, cleanAcc);
            if (rendered != null) {
                BADGE_CACHE.put(cacheKey, rendered);
                return rendered;
            }
            return buildFallbackGoldStar();
        }

        String cleanKey = normalizeEnamelKey(iconStyle);
        Bitmap cached = BADGE_CACHE.get(cleanKey);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }

        Bitmap decoded = decodeEnamelAsset(ctx, mod, cleanKey);
        if (decoded != null) {
            BADGE_CACHE.put(cleanKey, decoded);
            return decoded;
        }
        return buildFallbackGoldStar();
    }

    /** 绘制原版 160x160 高清抗锯齿磨砂极光玻璃与二次元徽章（星轨 / 灵猫 / 星漩 / 狐面 / 团子，随 4 套主题色动态变色）。 */
    private static Bitmap renderClassicVectorBadge(String iconStyle, String accentKey) {
        final int size = 160;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(0x00000000);
        Canvas cv = new Canvas(bmp);

        int c1;
        int c2;
        int core;
        if ("violet".equals(accentKey)) {
            c1 = 0xFFC084FC;
            c2 = 0xFF818CF8;
            core = 0xFFFAF5FF;
        } else if ("cyan".equals(accentKey)) {
            c1 = 0xFF2DD4BF;
            c2 = 0xFF38BDF8;
            core = 0xFFF0FDFA;
        } else if ("pink".equals(accentKey)) {
            c1 = 0xFFF9A8D4;
            c2 = 0xFFF43F5E;
            core = 0xFFFFF1F2;
        } else {
            c1 = 0xFF38BDF8;
            c2 = 0xFF818CF8;
            core = 0xFFF0F9FF;
        }
        int vividAccent = dashboardAccentColor(accentKey);

        final float cx = 80f;
        final float cy = 80f;
        final float rOrb = 69.5f;

        Paint darkGlass = new Paint(Paint.ANTI_ALIAS_FLAG);
        darkGlass.setStyle(Paint.Style.FILL);
        darkGlass.setColor(0xB80D0F18);
        cv.drawCircle(cx, cy, rOrb, darkGlass);

        Paint baseFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        baseFill.setStyle(Paint.Style.FILL);
        baseFill.setShader(new LinearGradient(
                14f, 14f, 146f, 146f,
                withAlpha(c1, 0x56),
                withAlpha(c2, 0x28),
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, rOrb, baseFill);

        Paint innerGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerGlow.setStyle(Paint.Style.FILL);
        innerGlow.setShader(new RadialGradient(
                60f, 56f, 72f,
                new int[]{withAlpha(c1, 0x52), withAlpha(c2, 0x1A), 0x00000000},
                new float[]{0f, 0.62f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, rOrb, innerGlow);

        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(3.6f);
        rim.setShader(new LinearGradient(
                14f, 14f, 146f, 146f,
                new int[]{withAlpha(c1, 0xE0), withAlpha(core, 0x62), withAlpha(c2, 0x56)},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, rOrb - 1.8f, rim);

        if ("neko".equals(iconStyle)) {
            drawNekoEmblem(cv, cx, cy, c1, c2, core);
        } else if ("vortex".equals(iconStyle)) {
            drawVortexEmblem(cv, cx, cy, c1, c2, core);
        } else if ("kitsune".equals(iconStyle)) {
            drawKitsuneEmblem(cv, cx, cy, c1, c2, core, vividAccent);
        } else if ("dango".equals(iconStyle)) {
            drawDangoEmblem(cv, cx, cy, c1, c2, core, vividAccent);
        } else {
            drawStarOrbitEmblem(cv, cx, cy, c1, c2, core);
        }
        return bmp;
    }

    private static void drawStarOrbitEmblem(Canvas cv, float cx, float cy, int c1, int c2, int core) {
        cv.save();
        cv.rotate(-26f, cx, cy);

        float rx = 45.5f;
        float ry = 18.8f;
        RectF oval = new RectF(cx - rx, cy - ry, cx + rx, cy + ry);

        Paint orbitHalo = new Paint(Paint.ANTI_ALIAS_FLAG);
        orbitHalo.setStyle(Paint.Style.STROKE);
        orbitHalo.setStrokeCap(Paint.Cap.ROUND);
        orbitHalo.setStrokeWidth(10.5f);
        orbitHalo.setColor(withAlpha(c1, 0x2C));
        cv.drawArc(oval, 30f, 308f, false, orbitHalo);

        Paint orbit = new Paint(Paint.ANTI_ALIAS_FLAG);
        orbit.setStyle(Paint.Style.STROKE);
        orbit.setStrokeCap(Paint.Cap.ROUND);
        orbit.setStrokeWidth(5.4f);
        orbit.setShader(new LinearGradient(
                cx - rx, cy, cx + rx, cy,
                mixColor(c2, core, 0.25f),
                mixColor(c1, core, 0.35f),
                Shader.TileMode.CLAMP));
        cv.drawArc(oval, 30f, 308f, false, orbit);

        double satRad = Math.toRadians(4.0);
        float sx = (float) (cx + rx * Math.cos(satRad));
        float sy = (float) (cy + ry * Math.sin(satRad));

        Paint satHalo = new Paint(Paint.ANTI_ALIAS_FLAG);
        satHalo.setStyle(Paint.Style.FILL);
        satHalo.setColor(withAlpha(c1, 0x48));
        cv.drawCircle(sx, sy, 9.2f, satHalo);

        Paint satCore = new Paint(Paint.ANTI_ALIAS_FLAG);
        satCore.setStyle(Paint.Style.FILL);
        satCore.setColor(core);
        cv.drawCircle(sx, sy, 5.5f, satCore);

        cv.restore();

        Paint starGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        starGlow.setStyle(Paint.Style.FILL);
        starGlow.setShader(new RadialGradient(
                cx, cy, 38f,
                new int[]{withAlpha(c1, 0x62), withAlpha(c2, 0x20), 0x00000000},
                new float[]{0f, 0.58f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, 38f, starGlow);

        Path outerBloom = buildFourPointStar(cx, cy, 37.5f, 7.2f);
        Paint bloomPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bloomPaint.setStyle(Paint.Style.FILL);
        bloomPaint.setColor(withAlpha(c1, 0x34));
        cv.drawPath(outerBloom, bloomPaint);

        Path star = buildFourPointStar(cx, cy, 33.8f, 5.8f);
        Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        starPaint.setStyle(Paint.Style.FILL);
        starPaint.setShader(new LinearGradient(
                cx, cy - 34f, cx, cy + 34f,
                core,
                mixColor(core, c1, 0.22f),
                Shader.TileMode.CLAMP));
        cv.drawPath(star, starPaint);
    }

    private static Path buildFourPointStar(float cx, float cy, float rOut, float rCtrl) {
        Path p = new Path();
        p.moveTo(cx, cy - rOut);
        p.quadTo(cx + rCtrl, cy - rCtrl, cx + rOut, cy);
        p.quadTo(cx + rCtrl, cy + rCtrl, cx, cy + rOut);
        p.quadTo(cx - rCtrl, cy + rCtrl, cx - rOut, cy);
        p.quadTo(cx - rCtrl, cy - rCtrl, cx, cy - rOut);
        p.close();
        return p;
    }

    private static void drawNekoEmblem(Canvas cv, float cx, float cy, int c1, int c2, int core) {
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.FILL);
        glow.setShader(new RadialGradient(
                cx, cy + 2f, 46f,
                new int[]{withAlpha(c1, 0x6B), 0x00000000},
                new float[]{0.12f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy + 2f, 46f, glow);

        Path cat = new Path();
        cat.moveTo(64f, 58f);
        cat.lineTo(47f, 39f);
        cat.quadTo(44f, 37f, 43f, 42f);
        cat.quadTo(40f, 68f, 43f, 86f);
        cat.quadTo(47f, 115f, 80f, 116f);
        cat.quadTo(113f, 115f, 117f, 86f);
        cat.quadTo(120f, 68f, 117f, 42f);
        cat.quadTo(116f, 37f, 113f, 39f);
        cat.lineTo(96f, 58f);
        cat.quadTo(80f, 53f, 64f, 58f);
        cat.close();

        Paint catFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        catFill.setStyle(Paint.Style.FILL);
        catFill.setShader(new LinearGradient(
                80f, 38f, 80f, 118f,
                core,
                mixColor(core, c1, 0.28f),
                Shader.TileMode.CLAMP));
        cv.drawPath(cat, catFill);

        Paint eyePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        eyePaint.setStyle(Paint.Style.STROKE);
        eyePaint.setStrokeWidth(5.0f);
        eyePaint.setStrokeCap(Paint.Cap.ROUND);
        eyePaint.setColor(0xFF151828);
        cv.drawArc(new RectF(64f - 7.5f, 86f - 7.5f, 64f + 7.5f, 86f + 7.5f), 207f, 126f, false, eyePaint);
        cv.drawArc(new RectF(96f - 7.5f, 86f - 7.5f, 96f + 7.5f, 86f + 7.5f), 207f, 126f, false, eyePaint);

        Path mark = buildFourPointStar(80f, 70f, 8.5f, 2.2f);
        Paint markPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        markPaint.setStyle(Paint.Style.FILL);
        markPaint.setColor(mixColor(c1, c2, 0.35f));
        cv.drawPath(mark, markPaint);
    }

    private static void drawVortexEmblem(Canvas cv, float cx, float cy, int c1, int c2, int core) {
        Path blade = new Path();
        blade.moveTo(6f, -13f);
        blade.quadTo(32f, -14f, 43f, -34f);
        blade.quadTo(46f, -10f, 23f, 6f);
        blade.quadTo(13f, 12f, 6f, -13f);
        blade.close();

        Paint bladePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bladePaint.setStyle(Paint.Style.FILL);
        bladePaint.setShader(new LinearGradient(
                0f, -10f, 38f, -36f,
                new int[]{core, mixColor(c1, core, 0.35f), withAlpha(c2, 0xD9)},
                new float[]{0f, 0.65f, 1f},
                Shader.TileMode.CLAMP));

        for (int i = 0; i < 3; i++) {
            cv.save();
            cv.translate(cx, cy);
            cv.rotate(i * 120f - 15f);
            cv.drawPath(blade, bladePaint);
            cv.restore();
        }

        Paint cGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        cGlow.setStyle(Paint.Style.FILL);
        cGlow.setShader(new RadialGradient(
                cx, cy, 20f,
                new int[]{withAlpha(c1, 0xA6), 0x00000000},
                new float[]{0.10f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, 20f, cGlow);

        Paint pearl = new Paint(Paint.ANTI_ALIAS_FLAG);
        pearl.setStyle(Paint.Style.FILL);
        pearl.setColor(core);
        cv.drawCircle(cx, cy, 9.2f, pearl);
    }

    private static void drawKitsuneEmblem(Canvas cv, float cx, float cy, int c1, int c2, int core, int vividAccent) {
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.FILL);
        glow.setShader(new RadialGradient(
                cx, cy + 2f, 48f,
                new int[]{withAlpha(c1, 0x66), 0x00000000},
                new float[]{0.12f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy + 2f, 48f, glow);

        final float s = 1.6f;
        Path mask = new Path();
        mask.moveTo(25f * s, 48f * s);
        mask.lineTo(26f * s, 22f * s);
        mask.lineTo(41f * s, 35f * s);
        mask.quadTo(50f * s, 32.5f * s, 59f * s, 35f * s);
        mask.lineTo(74f * s, 22f * s);
        mask.lineTo(75f * s, 48f * s);
        mask.quadTo(73f * s, 66f * s, 50f * s, 76f * s);
        mask.quadTo(27f * s, 66f * s, 25f * s, 48f * s);
        mask.close();

        Paint maskFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        maskFill.setStyle(Paint.Style.FILL);
        maskFill.setShader(new LinearGradient(
                80f, 35f, 80f, 122f,
                0xFFFFFFFF,
                mixColor(core, c1, 0.14f),
                Shader.TileMode.CLAMP));
        cv.drawPath(mask, maskFill);

        int crestColor = mixColor(vividAccent, 0xFF14182B, 0.12f);

        Path crest = new Path();
        crest.moveTo(50f * s, 36.5f * s);
        crest.quadTo(51.4f * s, 41.5f * s, 55.5f * s, 42.8f * s);
        crest.quadTo(51.4f * s, 44.1f * s, 50f * s, 49.2f * s);
        crest.quadTo(48.6f * s, 44.1f * s, 44.5f * s, 42.8f * s);
        crest.quadTo(48.6f * s, 41.5f * s, 50f * s, 36.5f * s);
        crest.close();

        Paint crestPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        crestPaint.setStyle(Paint.Style.FILL);
        crestPaint.setColor(crestColor);
        cv.drawPath(crest, crestPaint);

        Paint eyeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        eyeStroke.setStyle(Paint.Style.STROKE);
        eyeStroke.setStrokeCap(Paint.Cap.ROUND);
        eyeStroke.setStrokeJoin(Paint.Join.ROUND);
        eyeStroke.setStrokeWidth(3.3f * s);
        eyeStroke.setColor(crestColor);

        Path eyes = new Path();
        eyes.moveTo(32.5f * s, 53.5f * s);
        eyes.quadTo(38.5f * s, 47.5f * s, 44f * s, 52.5f * s);
        eyes.moveTo(56f * s, 52.5f * s);
        eyes.quadTo(61.5f * s, 47.5f * s, 67.5f * s, 53.5f * s);
        cv.drawPath(eyes, eyeStroke);

        Paint whiskerStroke = new Paint(eyeStroke);
        whiskerStroke.setStrokeWidth(2.3f * s);
        Path whiskers = new Path();
        whiskers.moveTo(30.5f * s, 60.5f * s);
        whiskers.lineTo(36.5f * s, 59.2f * s);
        whiskers.moveTo(69.5f * s, 60.5f * s);
        whiskers.lineTo(63.5f * s, 59.2f * s);
        cv.drawPath(whiskers, whiskerStroke);
    }

    private static void drawDangoEmblem(Canvas cv, float cx, float cy, int c1, int c2, int core, int vividAccent) {
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.FILL);
        glow.setShader(new RadialGradient(
                cx, cy + 5f, 48f,
                new int[]{withAlpha(c1, 0x66), 0x00000000},
                new float[]{0.12f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy + 5f, 48f, glow);

        final float s = 1.6f;

        Paint ahogePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ahogePaint.setStyle(Paint.Style.STROKE);
        ahogePaint.setStrokeCap(Paint.Cap.ROUND);
        ahogePaint.setStrokeWidth(3.2f * s);
        ahogePaint.setColor(0xFFFFFFFF);
        Path ahoge = new Path();
        ahoge.moveTo(49f * s, 36f * s);
        ahoge.quadTo(49f * s, 22f * s, 59f * s, 22f * s);
        cv.drawPath(ahoge, ahogePaint);

        Path crownStar = new Path();
        crownStar.moveTo(65f * s, 16f * s);
        crownStar.quadTo(66.2f * s, 20.8f * s, 71f * s, 22f * s);
        crownStar.quadTo(66.2f * s, 23.2f * s, 65f * s, 28f * s);
        crownStar.quadTo(63.8f * s, 23.2f * s, 59f * s, 22f * s);
        crownStar.quadTo(63.8f * s, 20.8f * s, 65f * s, 16f * s);
        crownStar.close();
        Paint crownPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        crownPaint.setStyle(Paint.Style.FILL);
        crownPaint.setColor(vividAccent);
        cv.drawPath(crownStar, crownPaint);

        Path body = new Path();
        body.moveTo(50f * s, 35f * s);
        body.cubicTo(68f * s, 35f * s, 76f * s, 48f * s, 75f * s, 60f * s);
        body.cubicTo(74f * s, 70f * s, 64f * s, 73f * s, 50f * s, 73f * s);
        body.cubicTo(36f * s, 73f * s, 26f * s, 70f * s, 25f * s, 60f * s);
        body.cubicTo(24f * s, 48f * s, 32f * s, 35f * s, 50f * s, 35f * s);
        body.close();

        Paint bodyFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        bodyFill.setStyle(Paint.Style.FILL);
        bodyFill.setShader(new LinearGradient(
                80f, 54f, 80f, 118f,
                0xFFFFFFFF,
                mixColor(core, c1, 0.15f),
                Shader.TileMode.CLAMP));
        cv.drawPath(body, bodyFill);

        Paint eyePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        eyePaint.setStyle(Paint.Style.FILL);
        eyePaint.setColor(0xFF161928);
        cv.drawOval(new RectF((40f - 2.9f) * s, (54.5f - 4.6f) * s, (40f + 2.9f) * s, (54.5f + 4.6f) * s), eyePaint);
        cv.drawOval(new RectF((60f - 2.9f) * s, (54.5f - 4.6f) * s, (60f + 2.9f) * s, (54.5f + 4.6f) * s), eyePaint);

        int cheekColor = mixColor(vividAccent, 0xFF14182B, 0.10f);
        Paint blushPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        blushPaint.setStyle(Paint.Style.FILL);
        blushPaint.setColor(cheekColor);
        cv.drawOval(new RectF((32f - 4.0f) * s, (59.5f - 2.3f) * s, (32f + 4.0f) * s, (59.5f + 2.3f) * s), blushPaint);
        cv.drawOval(new RectF((68f - 4.0f) * s, (59.5f - 2.3f) * s, (68f + 4.0f) * s, (59.5f + 2.3f) * s), blushPaint);

        Paint mouthPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mouthPaint.setStyle(Paint.Style.STROKE);
        mouthPaint.setStrokeCap(Paint.Cap.ROUND);
        mouthPaint.setStrokeJoin(Paint.Join.ROUND);
        mouthPaint.setStrokeWidth(2.3f * s);
        mouthPaint.setColor(cheekColor);
        Path mouth = new Path();
        mouth.moveTo(45.8f * s, 58.2f * s);
        mouth.quadTo(48f * s, 61.2f * s, 50f * s, 58.6f * s);
        mouth.quadTo(52f * s, 61.2f * s, 54.2f * s, 58.2f * s);
        cv.drawPath(mouth, mouthPaint);
    }

    private static Bitmap decodeEnamelAsset(Context ctx, XposedModule mod, String cleanKey) {
        final String relAsset = "badges/" + cleanKey + ".webp";
        final String zipEntryName = "assets/" + relAsset;

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        opts.inScaled = false;

        // 1. 模块自身 UI 进程直接通过 AssetManager 解码
        if (ctx != null && IslandModule.PACKAGE.equals(ctx.getPackageName())) {
            try (InputStream in = ctx.getAssets().open(relAsset)) {
                Bitmap b = BitmapFactory.decodeStream(in, null, opts);
                if (b != null) return b;
            } catch (Throwable ignored) {
            }
        }

        // 2. 通过模块 ClassLoader 直接从 APK 资源流读取（兼容本进程与常规 PathClassLoader）
        try {
            ClassLoader cl = Icons.class.getClassLoader();
            if (cl != null) {
                try (InputStream in = cl.getResourceAsStream(zipEntryName)) {
                    if (in != null) {
                        Bitmap b = BitmapFactory.decodeStream(in, null, opts);
                        if (b != null) return b;
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        // 3. 在被 Hook 的 FlClash 进程内通过 libxposed getModuleApplicationInfo().sourceDir 直接读取模块 APK
        if (mod != null) {
            try {
                ApplicationInfo ai = mod.getModuleApplicationInfo();
                if (ai != null && ai.sourceDir != null && !ai.sourceDir.isEmpty()) {
                    Bitmap b = decodeFromApkZip(ai.sourceDir, zipEntryName, opts);
                    if (b != null) return b;
                }
            } catch (Throwable ignored) {
            }
        }

        // 4. 跨包 PackageManager sourceDir 兜底
        if (ctx != null) {
            try {
                ApplicationInfo ai = ctx.getPackageManager().getApplicationInfo(IslandModule.PACKAGE, 0);
                if (ai != null && ai.sourceDir != null && !ai.sourceDir.isEmpty()) {
                    Bitmap b = decodeFromApkZip(ai.sourceDir, zipEntryName, opts);
                    if (b != null) return b;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Bitmap decodeFromApkZip(String apkPath, String entryName, BitmapFactory.Options opts) {
        try (ZipFile zf = new ZipFile(apkPath)) {
            ZipEntry ze = zf.getEntry(entryName);
            if (ze == null) return null;
            try (InputStream in = zf.getInputStream(ze)) {
                return BitmapFactory.decodeStream(in, null, opts);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    /** 极端异常兜底：绘制鎏金四芒星徽章，确保永不返回 null。 */
    private static Bitmap buildFallbackGoldStar() {
        final int size = 160;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(0x00000000);
        Canvas cv = new Canvas(bmp);

        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setShader(new RadialGradient(80f, 80f, 64f,
                new int[]{0x88F6D88E, 0x22254690, 0x00000000},
                new float[]{0f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(80f, 80f, 64f, glow);

        Path star = new Path();
        for (int i = 0; i < 8; i++) {
            float r = (i % 2 == 0) ? 54f : 18f;
            double a = (i * Math.PI) / 4.0;
            float x = (float) (80.0 + Math.cos(a) * r);
            float y = (float) (80.0 + Math.sin(a) * r);
            if (i == 0) star.moveTo(x, y);
            else star.lineTo(x, y);
        }
        star.close();

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(26f, 26f, 134f, 134f,
                0xFFFFF5C8, 0xFFD49A38, Shader.TileMode.CLAMP));
        cv.drawPath(star, fill);
        return bmp;
    }

    private static Paint strokePaint(int color, float scale) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.9f * scale);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    /** 平滑 6 齿镂空线条齿轮 + 中心圆孔。 */
    static BitmapDrawable gear(Context c, int color, int px) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float s = px / 24f;
        Paint p = strokePaint(color, s);

        Path outer = new Path();
        double norm = Math.tanh(2.1);
        int steps = 180;
        for (int i = 0; i <= steps; i++) {
            double th = Math.toRadians(i * (360.0 / steps));
            double wave = Math.tanh(2.1 * Math.cos(6.0 * th)) / norm;
            double r = 8.35 + 1.35 * wave;
            float x = (float) ((12.0 + r * Math.cos(th)) * s);
            float y = (float) ((12.0 + r * Math.sin(th)) * s);
            if (i == 0) outer.moveTo(x, y);
            else outer.lineTo(x, y);
        }
        outer.close();
        cv.drawPath(outer, p);
        cv.drawCircle(12f * s, 12f * s, 3.1f * s, p);
        return new BitmapDrawable(c.getResources(), bmp);
    }

    /** 顺时针圆弧 + 开放式直角折线箭头（快捷重启）。 */
    static BitmapDrawable restart(Context c, int color, int px) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float s = px / 24f;
        Paint p = strokePaint(color, s);

        float r = 8.0f * s;
        float cx = 12f * s;
        float cy = 12f * s;
        RectF oval = new RectF(cx - r, cy - r, cx + r, cy + r);
        Path arc = new Path();
        arc.addArc(oval, 28f, 310f);
        cv.drawPath(arc, p);

        double endRad = Math.toRadians(-22.0);
        float ex = (float) (cx + r * Math.cos(endRad));
        float ey = (float) (cy + r * Math.sin(endRad));
        float arm = 4.6f * s;

        Path chevron = new Path();
        chevron.moveTo(ex, ey - arm);
        chevron.lineTo(ex, ey);
        chevron.lineTo(ex - arm, ey);
        cv.drawPath(chevron, p);

        return new BitmapDrawable(c.getResources(), bmp);
    }

    /** 设置页返回左箭头。 */
    static BitmapDrawable back(Context c, int color, int px) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float s = px / 24f;
        Paint p = strokePaint(color, s);

        Path path = new Path();
        path.moveTo(14.5f * s, 6.5f * s);
        path.lineTo(9.0f * s, 12.0f * s);
        path.lineTo(14.5f * s, 17.5f * s);
        cv.drawPath(path, p);

        return new BitmapDrawable(c.getResources(), bmp);
    }

    /** 单行下拉选择器右侧上下双折线展开箭头（⌃ + ⌄）。 */
    static BitmapDrawable unfoldMore(Context c, int color, int px) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float s = px / 24f;
        Paint p = strokePaint(color, s);

        Path path = new Path();
        path.moveTo(7.8f * s, 9.2f * s);
        path.lineTo(12.0f * s, 4.9f * s);
        path.lineTo(16.2f * s, 9.2f * s);

        path.moveTo(7.8f * s, 14.8f * s);
        path.lineTo(12.0f * s, 19.1f * s);
        path.lineTo(16.2f * s, 14.8f * s);
        cv.drawPath(path, p);

        return new BitmapDrawable(c.getResources(), bmp);
    }

    /** 折叠抽屉右侧单向下折线箭头（⌄，配合旋转动画切换收起/展开）。 */
    static BitmapDrawable chevronDown(Context c, int color, int px) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float s = px / 24f;
        Paint p = strokePaint(color, s);
        p.setStrokeWidth(2.05f * s);

        Path path = new Path();
        path.moveTo(6.2f * s, 9.2f * s);
        path.lineTo(12.0f * s, 15.0f * s);
        path.lineTo(17.8f * s, 9.2f * s);
        cv.drawPath(path, p);
        return new BitmapDrawable(c.getResources(), bmp);
    }

    /** Bento 快捷磁贴：打开 FlClash（闪电线条图标）。 */
    static BitmapDrawable flash(Context c, int color, int px) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float s = px / 24f;
        Paint p = strokePaint(color, s);

        Path path = new Path();
        path.moveTo(13.0f * s, 2.5f * s);
        path.lineTo(4.0f * s, 13.8f * s);
        path.lineTo(12.0f * s, 13.8f * s);
        path.lineTo(11.0f * s, 21.5f * s);
        path.lineTo(20.0f * s, 10.2f * s);
        path.lineTo(12.0f * s, 10.2f * s);
        path.close();
        cv.drawPath(path, p);
        return new BitmapDrawable(c.getResources(), bmp);
    }

    /** Bento 快捷磁贴：打开星流（圆环星核十字图标）。 */
    static BitmapDrawable compassOrb(Context c, int color, int px) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float s = px / 24f;
        Paint p = strokePaint(color, s);

        cv.drawCircle(12.0f * s, 12.0f * s, 8.6f * s, p);
        Path cross = new Path();
        cross.moveTo(12.0f * s, 8.0f * s);
        cross.lineTo(12.0f * s, 16.0f * s);
        cross.moveTo(8.0f * s, 12.0f * s);
        cross.lineTo(16.0f * s, 12.0f * s);
        cv.drawPath(cross, p);
        return new BitmapDrawable(c.getResources(), bmp);
    }

}
