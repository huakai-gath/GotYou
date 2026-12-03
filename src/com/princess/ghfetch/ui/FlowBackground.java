package com.princess.ghfetch.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** 背景层：夜间液态渐变 + 漂浮光斑；或自定义图片 + 可调透明度。 */
public class FlowBackground extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint imgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();

    private boolean night = true;
    private Bitmap image;
    private int imageAlpha = 110;
    private BitmapShader imageShader;

    private RadialGradient glowA, glowB, glowC, baseGrad;
    private float phase = 0f;
    private long lastFrame = 0L;
    private boolean animating = false;
    private float w, h;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            if (lastFrame != 0L) {
                float dt = (now - lastFrame) / 1000f;
                phase += dt / 24f;            // 24 秒一个循环
                if (phase > 1f) phase -= 1f;
            }
            lastFrame = now;
            invalidate();
            if (animating) postOnAnimation(this);
        }
    };

    public FlowBackground(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setNight(boolean n) {
        night = n;
        rebuild();
        invalidate();
    }

    public void setImage(Bitmap bmp) {
        image = bmp;
        imageShader = null;
        invalidate();
    }

    public void setImageAlpha(int a) {
        imageAlpha = Math.max(0, Math.min(255, a));
        invalidate();
    }

    public void setAnimating(boolean on) {
        if (animating == on) return;
        animating = on;
        if (on) {
            lastFrame = 0L;
            postOnAnimation(ticker);
        } else {
            removeCallbacks(ticker);
        }
    }

    @Override
    protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        super.onSizeChanged(nw, nh, ow, oh);
        w = nw;
        h = nh;
        rebuild();
    }

    private void rebuild() {
        if (w <= 0 || h <= 0) return;
        // 底层渐变
        int c1 = night ? 0xFF0B1220 : 0xFFF2F5FA;
        int c2 = night ? 0xFF101B33 : 0xFFE3ECFA;
        int c3 = night ? 0xFF070A12 : 0xFFEDF2F9;
        baseGrad = new RadialGradient(w * 0.3f, h * 0.2f, Math.max(w, h) * 1.1f,
                new int[]{c2, c1, c3}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);

        // 三团漂浮光斑
        float r = Math.max(w, h) * 0.55f;
        if (night) {
            glowA = new RadialGradient(0, 0, r,
                    new int[]{0x3D79C0FF, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
            glowB = new RadialGradient(0, 0, r,
                    new int[]{0x3DBC8CFF, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
            glowC = new RadialGradient(0, 0, r,
                    new int[]{0x303FB950, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        } else {
            glowA = new RadialGradient(0, 0, r,
                    new int[]{0x3384B8FF, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
            glowB = new RadialGradient(0, 0, r,
                    new int[]{0x33C9A7FF, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
            glowC = new RadialGradient(0, 0, r,
                    new int[]{0x2A7FD4A0, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        }
    }

    @Override
    protected void onDraw(Canvas cv) {
        if (w <= 0 || h <= 0) return;

        if (image != null) {
            // 自定义图片背景：铺满并裁切
            if (imageShader == null) {
                imageShader = new BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            }
            float sx = w / image.getWidth();
            float sy = h / image.getHeight();
            float s = Math.max(sx, sy);
            cv.save();
            cv.scale(s, s);
            cv.translate((w / s - image.getWidth()) / 2f, (h / s - image.getHeight()) / 2f);
            imgPaint.setShader(imageShader);
            imgPaint.setAlpha(imageAlpha);
            cv.drawRect(0, 0, image.getWidth(), image.getHeight(), imgPaint);
            cv.restore();
            imgPaint.setShader(null);

            // 图之上铺一层主题底色，保证文字可读
            paint.setShader(null);
            paint.setColor(night ? 0x8C0B1220 : 0x66F2F5FA);
            cv.drawRect(0, 0, w, h, paint);
            return;
        }

        // 液态渐变
        paint.setShader(baseGrad);
        cv.drawRect(0, 0, w, h, paint);

        float t = (float) (phase * 2 * Math.PI);
        drawGlow(cv, glowA, w * (0.28f + 0.10f * (float) Math.sin(t)),
                h * (0.22f + 0.06f * (float) Math.cos(t)));
        drawGlow(cv, glowB, w * (0.72f + 0.09f * (float) Math.cos(t * 0.8f + 1.1f)),
                h * (0.62f + 0.08f * (float) Math.sin(t * 0.7f)));
        drawGlow(cv, glowC, w * (0.45f + 0.12f * (float) Math.sin(t * 0.55f + 2.2f)),
                h * (0.85f + 0.05f * (float) Math.cos(t * 0.6f)));

        paint.setShader(null);
    }

    private void drawGlow(Canvas cv, RadialGradient g, float cx, float cy) {
        if (g == null) return;
        cv.save();
        cv.translate(cx, cy);
        paint.setShader(g);
        float r = Math.max(w, h) * 0.55f;
        cv.drawCircle(0, 0, r, paint);
        cv.restore();
        paint.setShader(null);
    }

    public static Bitmap decode(Context c, String path, int maxSide) {
        if (path == null || path.isEmpty()) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            int s = 1;
            while (o.outWidth / s > maxSide || o.outHeight / s > maxSide) s *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = s;
            return BitmapFactory.decodeFile(path, o2);
        } catch (Exception e) {
            return null;
        }
    }

    static LinearGradient line(int color) {
        return new LinearGradient(0, 0, 0, 1, color, 0x00000000, Shader.TileMode.CLAMP);
    }
}
