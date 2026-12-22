package com.hoshinocapsule;

import android.content.Context;
import android.graphics.Bitmap;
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

/**
 * 矢量图标绘制库：
 * - 顶栏极简细线条图标（gear / restart / back）
 * - 星河岛详情仪表盘高清玻璃质感徽章图标（星轨脉冲 star / 极光双流 flow / 原生应用图标 app）
 */
final class Icons {
    private Icons() {}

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

    /** 返回与当前主题色匹配的星河岛仪表盘强调色。 */
    static int dashboardAccentColor(String accentKey) {
        if ("violet".equals(accentKey)) return 0xFFA78BFA;
        if ("cyan".equals(accentKey)) return 0xFF2DD4BF;
        if ("pink".equals(accentKey)) return 0xFFF472B6;
        return 0xFF60A5FA;
    }

    /**
     * 将宿主应用（FlClash）的原生桌面图标渲染为与玻璃徽章同尺寸（r=69.5/80）的抗锯齿圆形位图。
     * 注意：星河岛 SDK 的 DetailsCard.setImage 禁止传入 IslandImage.appIcon()（会抛 IllegalArgumentException），
     * 必须通过 IslandImage.picture(Bitmap) 或不调用 setImage 投送。
     */
    static Bitmap appIconBadge(Context ctx) {
        if (ctx == null) return null;
        try {
            Drawable d = ctx.getPackageManager().getApplicationIcon(ctx.getApplicationInfo());
            if (d == null) return null;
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

    /**
     * 绘制 160x160 高清抗锯齿详情仪表盘左侧徽章（四角 alpha=0，绕过星流圆形白底填充）。
     * @param iconStyle "star"（星轨脉冲，默认）或 "flow"（极光双流）
     * @param accentKey "blue" / "violet" / "cyan" / "pink"
     */
    static Bitmap dashboardBadge(String iconStyle, String accentKey) {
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

        final float cx = 80f;
        final float cy = 80f;
        final float rOrb = 69.5f;

        // 1. 暗色磨砂极光玻璃球底
        Paint baseFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        baseFill.setStyle(Paint.Style.FILL);
        baseFill.setShader(new LinearGradient(
                14f, 14f, 146f, 146f,
                withAlpha(c1, 0x44),
                withAlpha(c2, 0x20),
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, rOrb, baseFill);

        // 2. 内部柔和环境径向辉光
        Paint innerGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerGlow.setStyle(Paint.Style.FILL);
        innerGlow.setShader(new RadialGradient(
                66f, 62f, 68f,
                new int[]{withAlpha(c1, 0x38), withAlpha(c2, 0x12), 0x00000000},
                new float[]{0f, 0.62f, 1f},
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, rOrb, innerGlow);

        // 3. 高光渐变玻璃描边环
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(3.6f);
        rim.setShader(new LinearGradient(
                14f, 14f, 146f, 146f,
                withAlpha(c1, 0xC4),
                withAlpha(c2, 0x44),
                Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, rOrb - 1.8f, rim);

        if ("flow".equals(iconStyle)) {
            drawDualFlowEmblem(cv, cx, cy, c1, c2, core);
        } else {
            drawStarOrbitEmblem(cv, cx, cy, c1, c2, core);
        }
        return bmp;
    }

    /** 「星轨脉冲」：倾斜星环轨道 + 轨道卫星光点 + 中心四芒圆弧星核。 */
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

    /** 「极光双流」：圆润上下行双流箭头徽章。 */
    private static void drawDualFlowEmblem(Canvas cv, float cx, float cy, int c1, int c2, int core) {
        float lx = cx - 15.2f;
        float rx = cx + 15.2f;
        float arm = 14.0f;

        Path upPath = new Path();
        upPath.moveTo(lx, cy + 23f);
        upPath.lineTo(lx, cy - 26f);
        upPath.moveTo(lx - arm, cy - 26f + arm);
        upPath.lineTo(lx, cy - 26f);
        upPath.lineTo(lx + arm * 0.72f, cy - 26f + arm * 0.72f);

        Path downPath = new Path();
        downPath.moveTo(rx, cy - 23f);
        downPath.lineTo(rx, cy + 26f);
        downPath.moveTo(rx - arm * 0.72f, cy + 26f - arm * 0.72f);
        downPath.lineTo(rx, cy + 26f);
        downPath.lineTo(rx + arm, cy + 26f - arm);

        Paint upHalo = new Paint(Paint.ANTI_ALIAS_FLAG);
        upHalo.setStyle(Paint.Style.STROKE);
        upHalo.setStrokeWidth(15.5f);
        upHalo.setStrokeCap(Paint.Cap.ROUND);
        upHalo.setStrokeJoin(Paint.Join.ROUND);
        upHalo.setColor(withAlpha(c1, 0x30));
        cv.drawPath(upPath, upHalo);

        Paint dnHalo = new Paint(upHalo);
        dnHalo.setColor(withAlpha(c2, 0x30));
        cv.drawPath(downPath, dnHalo);

        Paint upStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        upStroke.setStyle(Paint.Style.STROKE);
        upStroke.setStrokeWidth(9.2f);
        upStroke.setStrokeCap(Paint.Cap.ROUND);
        upStroke.setStrokeJoin(Paint.Join.ROUND);
        upStroke.setShader(new LinearGradient(
                lx, cy - 26f, lx, cy + 23f,
                core,
                mixColor(c1, core, 0.25f),
                Shader.TileMode.CLAMP));
        cv.drawPath(upPath, upStroke);

        Paint dnStroke = new Paint(upStroke);
        dnStroke.setShader(new LinearGradient(
                rx, cy - 23f, rx, cy + 26f,
                mixColor(c1, core, 0.20f),
                mixColor(c2, core, 0.25f),
                Shader.TileMode.CLAMP));
        cv.drawPath(downPath, dnStroke);
    }

    private static Paint strokePaint(int color, float scale) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.85f * scale);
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
}
