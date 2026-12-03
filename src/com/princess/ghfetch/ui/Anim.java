package com.princess.ghfetch.ui;

import android.animation.TimeInterpolator;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** 统一动效参数：只动 translation/scale/alpha，绝不改 LayoutParams。 */
public class Anim {
    public static final int IN_MS = 280;
    public static final int ITEM_MS = 260;
    public static final int ITEM_STAGGER = 28;
    public static final int PRESS_DOWN_MS = 90;
    public static final int PRESS_UP_MS = 160;
    public static final int FILTER_MS = 240;
    public static final int FAB_MS = 220;

    public static final TimeInterpolator DECEL = new DecelerateInterpolator(1.8f);
    public static final TimeInterpolator DECEL_SOFT = new DecelerateInterpolator(1.6f);
    public static final TimeInterpolator OVERSHOOT = new OvershootInterpolator(1.4f);
    public static final TimeInterpolator OVERSHOOT_SOFT = new OvershootInterpolator(1.2f);

    /** 入场：淡入 + 轻微上浮。 */
    public static void enter(View v, int delayMs) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationY(dp(v, 14));
        v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(IN_MS)
                .setInterpolator(DECEL)
                .start();
    }

    /** 列表项错峰入场。 */
    public static void enterStaggered(View v, int index) {
        enter(v, Math.min(index, 12) * ITEM_STAGGER);
    }

    /** 按下反馈。 */
    public static void pressDown(View v) {
        v.animate().cancel();
        v.animate().scaleX(0.97f).scaleY(0.97f)
                .setDuration(PRESS_DOWN_MS).setInterpolator(DECEL).start();
    }

    /** 抬起回弹。 */
    public static void pressUp(View v) {
        v.animate().cancel();
        v.animate().scaleX(1f).scaleY(1f)
                .setDuration(PRESS_UP_MS).setInterpolator(OVERSHOOT).start();
    }

    /** 弹出（浮层 / 悬浮按钮）。 */
    public static void popIn(View v) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.setScaleX(0.9f);
        v.setScaleY(0.9f);
        v.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(FAB_MS).setInterpolator(OVERSHOOT_SOFT).start();
    }

    /** 收起。 */
    public static void popOut(View v, Runnable after) {
        v.animate().cancel();
        v.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f)
                .setDuration(FAB_MS).setInterpolator(DECEL)
                .withEndAction(after).start();
    }

    /** 淡出。 */
    public static void fadeOut(View v, Runnable after) {
        v.animate().cancel();
        v.animate().alpha(0f).setDuration(FILTER_MS).setInterpolator(DECEL)
                .withEndAction(after).start();
    }

    public static void fadeIn(View v) {
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(FILTER_MS).setInterpolator(DECEL).start();
    }

    public static int dp(View v, float value) {
        return (int) (value * v.getResources().getDisplayMetrics().density + 0.5f);
    }
}
