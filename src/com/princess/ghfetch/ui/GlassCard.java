package com.princess.ghfetch.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/** 玻璃卡片：圆角 + 顶部高光 + 渐变描边，全部自绘，避免多层 View 叠加掉帧。 */
public class GlassCard extends FrameLayout {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF inner = new RectF();

    private int radius = 40;
    private int strokeW = 2;
    private int bgColor = 0x1AFFFFFF;
    private int strokeTop = 0x66FFFFFF;
    private int strokeBottom = 0x11FFFFFF;
    private int glowColor = 0x00000000;
    private float glowRadius = 0f;
    private boolean drawShadow = true;

    public GlassCard(Context c) {
        super(c);
        setWillNotDraw(false);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void config(int bg, int sTop, int sBottom, int radiusPx, int strokePx) {
        bgColor = bg;
        strokeTop = sTop;
        strokeBottom = sBottom;
        radius = radiusPx;
        strokeW = strokePx;
        invalidate();
    }

    public void setGlow(int color, float radiusPx) {
        glowColor = color;
        glowRadius = radiusPx;
        invalidate();
    }

    public void setShadow(boolean on) {
        drawShadow = on;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        rect.set(0, 0, w, h);
        inner.set(strokeW, strokeW, w - strokeW, h - strokeW);

        if (glowRadius > 0 && (glowColor >>> 24) != 0) {
            glow.setShader(new android.graphics.RadialGradient(
                    w / 2f, h / 2f, glowRadius,
                    new int[]{glowColor, 0x00000000}, new float[]{0f, 1f},
                    Shader.TileMode.CLAMP));
            cv.drawRoundRect(new RectF(rect), radius + glowRadius * 0.4f, radius + glowRadius * 0.4f, glow);
            glow.setShader(null);
        }

        if (drawShadow) {
            // 单层柔和阴影，不用 elevation 避免额外图层
            fill.setShader(null);
            fill.setColor(0x33000000);
            cv.drawRoundRect(new RectF(0, h * 0.06f, w, h + h * 0.04f), radius, radius, fill);
        }

        // 半透明玻璃底
        fill.setShader(null);
        fill.setColor(bgColor);
        cv.drawRoundRect(inner, radius, radius, fill);

        // 渐变描边：左上亮右下暗
        stroke.setShader(new LinearGradient(0, 0, w, h,
                strokeTop, strokeBottom, Shader.TileMode.CLAMP));
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeW);
        cv.drawRoundRect(inner, radius, radius, stroke);
        stroke.setShader(null);

        // 顶部内高光
        highlight.setColor(0x3DFFFFFF);
        highlight.setStyle(Paint.Style.STROKE);
        highlight.setStrokeWidth(strokeW);
        RectF top = new RectF(inner.left + radius * 0.35f, inner.top,
                inner.right - radius * 0.35f, inner.top + 2);
        cv.drawLine(top.left, top.top + 1, top.right, top.top + 1, highlight);
    }

    @Override
    public void setBackground(Drawable background) {
        // 不使用系统背景，全部自绘
    }
}
