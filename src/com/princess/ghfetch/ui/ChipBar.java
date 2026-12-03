package com.princess.ghfetch.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/**
 * 筛选标签条：最多两行、超长名字截断、可再次点击取消选中、可整体横滑。
 * 点击选中逻辑在这里闭环，外部只收回调。
 */
public class ChipBar extends LinearLayout {
    public interface OnChipClick {
        void onClick(String chip, boolean selected);
    }

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int accent = 0xFF3FB950;
    private int accentText = 0xFF05261A;
    private int idleBg = 0x14FFFFFF;
    private int idleText = 0xFF8B949E;
    private int strokeColor = 0x26FFFFFF;

    private String current = "";
    private OnChipClick listener;

    public ChipBar(Context c) {
        super(c);
        setOrientation(VERTICAL);
    }

    public void setPalette(int accentColor, int accentTextColor,
                           int idleBgColor, int idleTextColor, int stroke) {
        accent = accentColor;
        accentText = accentTextColor;
        idleBg = idleBgColor;
        idleText = idleTextColor;
        strokeColor = stroke;
        refreshAll();
    }

    public void setOnChipClick(OnChipClick l) {
        listener = l;
    }

    public String selected() {
        return current;
    }

    /** 外部清空或设定选中态，不触发回调。 */
    public void setSelectedSilently(String chip) {
        current = chip == null ? "" : chip;
        refreshAll();
    }

    /** 重建标签。maxRows = 2 表示最多两行，超出部分靠横滑看，不继续往下堆。 */
    public void bind(List<String> chips, int maxRows) {
        removeAllViews();
        if (chips == null || chips.isEmpty()) return;

        int rows = Math.max(1, maxRows);
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(HORIZONTAL);
            addView(row);
        }

        int total = chips.size();
        int firstRowCount = rows == 1 ? total : (total + 1) / 2;

        for (int i = 0; i < total; i++) {
            int rowIdx = i < firstRowCount ? 0 : Math.min(1, rows - 1);
            LinearLayout row = (LinearLayout) getChildAt(rowIdx);
            row.addView(makeChip(chips.get(i)));
        }

        refreshAll();
    }

    /** 控件自身最高两行的高度，给外部预知用的。 */
    public int contentHeightPx() {
        int chipH = dp(26) + dp(6);
        return getChildCount() * chipH;
    }

    private View makeChip(final String name) {
        TextView tv = new TextView(getContext()) {
            @Override
            protected void onDraw(Canvas cv) {
                rect.set(0, 0, getWidth(), getHeight());
                boolean on = name.equals(current);
                bgPaint.setColor(on ? accent : idleBg);
                float rr = getHeight() / 2f;
                cv.drawRoundRect(rect, rr, rr, bgPaint);
                if (!on) {
                    strokePaint.setStyle(Paint.Style.STROKE);
                    strokePaint.setStrokeWidth(dp(1));
                    strokePaint.setColor(strokeColor);
                    cv.drawRoundRect(rect, rr, rr, strokePaint);
                }
                super.onDraw(cv);
            }
        };
        tv.setTag(name);
        tv.setText(shortName(name));
        tv.setTextSize(11.5f);
        tv.setTextColor(name.equals(current) ? accentText : idleText);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setPadding(dp(10), dp(4), dp(10), dp(4));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        lp.bottomMargin = dp(4);
        tv.setLayoutParams(lp);

        tv.setOnClickListener(v -> {
            boolean willSelect = !name.equals(current);
            current = willSelect ? name : "";
            refreshAll();
            Anim.pressUp(v);
            if (listener != null) listener.onClick(current, willSelect);
        });
        tv.setOnTouchListener((v, e) -> {
            int a = e.getAction();
            if (a == MotionEvent.ACTION_DOWN) Anim.pressDown(v);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) Anim.pressUp(v);
            return false;
        });
        return tv;
    }

    private String shortName(String name) {
        String n = name == null ? "" : name.trim();
        if (n.length() <= 7) return n;
        return n.substring(0, 6) + "…";
    }

    private void refreshAll() {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (!(child instanceof ViewGroup)) continue;
            ViewGroup row = (ViewGroup) child;
            for (int j = 0; j < row.getChildCount(); j++) {
                TextView tv = (TextView) row.getChildAt(j);
                String full = tv.getTag() == null ? "" : (String) tv.getTag();
                boolean on = full.equals(current) && !full.isEmpty();
                tv.setTextColor(on ? accentText : idleText);
                tv.invalidate();
            }
        }
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** 把整个标签区包进一个横滑容器，两行超宽时可左右拖动。 */
    public static HorizontalScrollView wrap(Context c, ChipBar bar) {
        HorizontalScrollView h = new HorizontalScrollView(c);
        h.setHorizontalScrollBarEnabled(false);
        h.setOverScrollMode(OVER_SCROLL_NEVER);
        h.addView(bar, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return h;
    }
}
