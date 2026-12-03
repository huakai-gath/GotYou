package com.princess.ghfetch.ui;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * 右滑删除容器。
 *
 * 动作方向照用户说的来：手指往左推（内容向右露出「删除/隐藏」），
 * 判定阈值取系统 touch slop，超过卡片宽度的 28% 或松手速度够快就触发。
 * 触发后只打隐藏标记，数据还在库里，设置页一键恢复。
 */
public class SwipeRight extends FrameLayout {

    public interface OnHidden {
        void onHidden(View row);
    }

    private final int slop;
    private final int minFling;
    private float downX, downY;
    private boolean dragging;
    private boolean lockedVertical;
    private View content;
    private OnHidden listener;
    private android.view.VelocityTracker tracker;
    private float lastVx;

    private final int actionWidth;

    public SwipeRight(Context c) {
        super(c);
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop();
        minFling = vc.getScaledMinimumFlingVelocity();
        actionWidth = dp(96);
        setClipChildren(true);
    }

    public void setContent(View v) {
        content = v;
        removeAllViews();
        addView(v, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public void setOnHidden(OnHidden l) {
        listener = l;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                dragging = false;
                lockedVertical = false;
                lastVx = 0;
                if (tracker == null) tracker = android.view.VelocityTracker.obtain();
                tracker.clear();
                tracker.addMovement(e);
                break;
            case MotionEvent.ACTION_MOVE: {
                if (lockedVertical) return false;
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                    dragging = true;
                    return true;
                }
                if (Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx)) {
                    lockedVertical = true;
                }
                break;
            }
            default:
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (content == null) return false;
        if (tracker == null) tracker = android.view.VelocityTracker.obtain();
        tracker.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getX() - downX;
                // 只允许往左推（内容右移），右边露出操作区
                float shift = Math.max(-actionWidth, Math.min(0, dx));
                content.setTranslationX(shift);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                float dx = e.getX() - downX;
                tracker.computeCurrentVelocity(1000);
                lastVx = tracker.getXVelocity();
                boolean far = Math.abs(dx) > getWidth() * 0.28f;
                boolean fast = Math.abs(lastVx) > minFling && Math.abs(dx) > slop * 2;
                if (dragging && (far || fast)) {
                    content.animate().translationX(-actionWidth).setDuration(120)
                            .withEndAction(this::fire).start();
                } else {
                    content.animate().translationX(0).setDuration(150).start();
                }
                dragging = false;
                tracker.recycle();
                tracker = null;
                return true;
            }
            default:
                break;
        }
        return super.onTouchEvent(e);
    }

    private void fire() {
        if (listener != null) listener.onHidden(this);
    }

    /** 被复用时把位移清掉，避免错行。 */
    public void reset() {
        if (content != null) {
            content.animate().cancel();
            content.setTranslationX(0);
        }
        dragging = false;
        lockedVertical = false;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
