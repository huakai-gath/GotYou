package com.princess.ghfetch;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.princess.ghfetch.ui.Anim;
import com.princess.ghfetch.ui.GlassCard;
import com.princess.ghfetch.ui.SwipeRight;

import java.util.ArrayList;
import java.util.List;

/**
 * 榜单列表。
 *
 * 每条给三行信息：仓库名 + 收藏星、中文分类 + 细分小类、可用性角标 + 数据。
 * 左推整行会露出「不感兴趣」并触发隐藏；卡片本身还是点击进详情。
 */
public class RepoAdapter extends BaseAdapter {

    public static class Repo {
        public String fullName, url, descr, lang, topics, groups, avail, note;
        public int stars, forks, issues;
        public String pushedAt;
        public boolean archived;
        public boolean fav;
        public double score;
        public String catKey;
        public String subcat;
    }

    public interface OnRepoClick {
        void onClick(Repo r);
    }

    public interface OnSwipeHide {
        void onHide(Repo r, int position);
    }

    /** 列表里点星标直接收藏，不用进详情。 */
    public interface OnFavToggle {
        void onFav(Repo r, boolean fav);
    }

    private final Context ctx;
    private final Theme theme;
    private final List<Repo> data = new ArrayList<>();
    private OnRepoClick clickListener;
    private OnSwipeHide hideListener;
    private OnFavToggle favListener;
    private int animOffset = 0;

    public RepoAdapter(Context c, Theme t) {
        ctx = c;
        theme = t;
    }

    public void setOnRepoClick(OnRepoClick l) {
        clickListener = l;
    }

    public void setOnSwipeHide(OnSwipeHide l) {
        hideListener = l;
    }

    public void setOnFavToggle(OnFavToggle l) {
        favListener = l;
    }

    public void setData(List<Repo> list) {
        data.clear();
        if (list != null) data.addAll(list);
        animOffset = 0;
        notifyDataSetChanged();
    }

    public List<Repo> items() {
        return data;
    }

    public void removeAt(int pos) {
        if (pos < 0 || pos >= data.size()) return;
        data.remove(pos);
        notifyDataSetChanged();
    }

    public void setAnimOffset(int offset) {
        animOffset = offset;
    }

    @Override
    public int getCount() {
        return data.size();
    }

    @Override
    public Object getItem(int i) {
        return data.get(i);
    }

    @Override
    public long getItemId(int i) {
        return i;
    }

    static class Holder {
        GlassCard card;
        TextView name, favStar, cat, sub, desc, meta, availTag;
    }

    @Override
    public View getView(int pos, View convert, ViewGroup parent) {
        Holder h;
        SwipeRight row;
        if (convert == null) {
            h = new Holder();
            row = new SwipeRight(ctx);

            // 背后的删除层
            LinearLayout back = new LinearLayout(ctx);
            back.setOrientation(LinearLayout.HORIZONTAL);
            back.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            back.setPadding(0, 0, dp(16), 0);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFFF85149);
            bg.setCornerRadius(dp(18));
            back.setBackground(bg);
            TextView hint = new TextView(ctx);
            hint.setText("不感兴趣");
            hint.setTextSize(12.5f);
            hint.setTextColor(0xFFFFFFFF);
            hint.setGravity(Gravity.CENTER);
            back.addView(hint);
            row.addView(back, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            // 前景卡片
            LinearLayout wrap = new LinearLayout(ctx);
            wrap.setOrientation(LinearLayout.VERTICAL);
            int pad = dp(7);
            wrap.setPadding(pad, 0, pad, dp(10));

            h.card = new GlassCard(ctx);
            h.card.config(theme.cardBg, theme.cardStroke, 0x11FFFFFF, dp(20), dp(1));
            h.card.setShadow(true);

            LinearLayout inner = new LinearLayout(ctx);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(dp(16), dp(13), dp(16), dp(12));

            // 第一行：名字 + 收藏星
            LinearLayout top = new LinearLayout(ctx);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            h.favStar = new TextView(ctx);
            h.favStar.setTextSize(12f);
            h.favStar.setPadding(0, 0, dp(5), 0);
            h.favStar.setVisibility(View.GONE);
            top.addView(h.favStar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            h.name = new TextView(ctx);
            h.name.setTextSize(14.5f);
            h.name.setSingleLine(true);
            h.name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            top.addView(h.name, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            h.availTag = new TextView(ctx);
            h.availTag.setTextSize(10.5f);
            h.availTag.setGravity(Gravity.CENTER);
            h.availTag.setPadding(dp(7), dp(3), dp(7), dp(3));
            top.addView(h.availTag, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // 第二行：分类 + 细分
            LinearLayout catRow = new LinearLayout(ctx);
            catRow.setOrientation(LinearLayout.HORIZONTAL);
            catRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams crlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            crlp.topMargin = dp(5);

            h.cat = new TextView(ctx);
            h.cat.setTextSize(11.5f);
            h.cat.setSingleLine(true);
            catRow.addView(h.cat, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            h.sub = new TextView(ctx);
            h.sub.setTextSize(11f);
            h.sub.setSingleLine(true);
            h.sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            h.sub.setPadding(dp(8), 0, 0, 0);
            catRow.addView(h.sub, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            // 第三行：一句人话说明
            h.desc = new TextView(ctx);
            h.desc.setTextSize(12f);
            h.desc.setMaxLines(2);
            h.desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = dp(6);

            // 第四行：数据
            h.meta = new TextView(ctx);
            h.meta.setTextSize(11f);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.topMargin = dp(7);

            inner.addView(top, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            inner.addView(catRow, crlp);
            inner.addView(h.desc, dlp);
            inner.addView(h.meta, mlp);

            h.card.addView(inner, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            wrap.addView(h.card, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            row.setContent(wrap);
            row.setTag(h);
            convert = row;

            final Holder fh = h;
            h.card.setOnTouchListener((v, e) -> {
                int a = e.getAction();
                if (a == MotionEvent.ACTION_DOWN) Anim.pressDown(fh.card);
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                    Anim.pressUp(fh.card);
                return false;
            });
        } else {
            row = (SwipeRight) convert;
            h = (Holder) convert.getTag();
            row.reset();
        }

        Repo r = data.get(pos);
        h.name.setText(r.fullName);
        h.name.setTextColor(theme.text);
        h.name.setTypeface(r.fav ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);

        // 星标常显：实心=已收藏，空心=可点收藏
        h.favStar.setText(r.fav ? "★" : "☆");
        h.favStar.setTextColor(r.fav ? 0xFFFFB020 : theme.textDim);
        h.favStar.setVisibility(View.VISIBLE);
        h.favStar.setPadding(dp(4), dp(2), dp(9), dp(2));
        h.favStar.setOnClickListener(v -> {
            r.fav = !r.fav;
            h.favStar.setText(r.fav ? "★" : "☆");
            h.favStar.setTextColor(r.fav ? 0xFFFFB020 : theme.textDim);
            h.name.setTypeface(r.fav ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            Anim.pressUp(v);
            if (favListener != null) favListener.onFav(r, r.fav);
        });

        h.cat.setText(Classifier.label(r.catKey));
        h.cat.setTextColor(theme.chipOn);
        h.sub.setText(r.subcat == null ? "" : r.subcat);
        h.sub.setTextColor(theme.textDim);

        // 说明：优先用 README 摘要，没有就用分类的人话解释
        String line = r.note != null && !r.note.isEmpty()
                ? r.note
                : Classifier.whatOf(r.catKey);
        h.desc.setText(line);
        h.desc.setTextColor(theme.textDim);

        String avail = r.avail == null ? Availability.UNKNOWN : r.avail;
        h.availTag.setText(Availability.label(avail));
        GradientDrawable tg = new GradientDrawable();
        tg.setColor((Availability.color(avail) & 0x00FFFFFF) | 0x33000000);
        tg.setCornerRadius(dp(8));
        h.availTag.setBackground(tg);
        h.availTag.setTextColor(Availability.color(avail));

        String d7 = r.score > 0
                ? String.format(java.util.Locale.CHINA, "%.2f", r.score) : "--";
        h.meta.setText("★ " + fmt(r.stars) + "  ·  " + d7 + "  ·  " + langOr(r.lang));
        h.meta.setTextColor(theme.textDim);

        h.card.config(theme.cardBg, theme.cardStroke, 0x11FFFFFF, dp(20), dp(1));

        final Repo fr = r;
        final int fpos = pos;
        h.card.setOnClickListener(v -> {
            if (clickListener != null) clickListener.onClick(fr);
        });
        row.setOnHidden(v -> {
            if (hideListener != null) hideListener.onHide(fr, fpos);
        });

        int local = pos - animOffset;
        if (local >= 0 && local < 12 && convert.getAlpha() == 0f) {
            Anim.enter(convert, local * Anim.ITEM_STAGGER);
        } else if (convert.getAlpha() == 0f) {
            convert.setAlpha(1f);
        }

        return convert;
    }

    private String langOr(String lang) {
        return lang == null || lang.isEmpty() ? "—" : lang;
    }

    private String fmt(int n) {
        if (n >= 10000) return String.format(java.util.Locale.CHINA, "%.1f万", n / 10000.0);
        return String.valueOf(n);
    }

    private int dp(float v) {
        return (int) (v * ctx.getResources().getDisplayMetrics().density + 0.5f);
    }
}
