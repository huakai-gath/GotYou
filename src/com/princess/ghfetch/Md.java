package com.princess.ghfetch;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 轻量 Markdown 渲染：标题、无序/有序列表、代码块、引用、表格、行内强调。
 *
 * 只做「看得清」这一件事，不追求完整规范。整段 README 下来会变成有层级的 View 树，
 * 而不是把带 ## 和 ** 的原始文本直接塞进一个 TextView。
 */
public class Md {

    private final Context ctx;
    private final Theme theme;
    private final LinearLayout root;

    public Md(Context c, Theme t, LinearLayout container) {
        ctx = c;
        theme = t;
        root = container;
    }

    public void render(String markdown) {
        if (markdown == null) markdown = "";
        String[] lines = markdown.replace("\r\n", "\n").replace("\r", "\n").split("\n");

        boolean inCode = false;
        StringBuilder codeBuf = new StringBuilder();
        List<String> tableRows = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];

            // 代码块围栏
            if (line.trim().startsWith("```")) {
                if (inCode) {
                    addCodeBlock(codeBuf.toString());
                    codeBuf.setLength(0);
                    inCode = false;
                } else {
                    flushTable(tableRows);
                    inCode = true;
                }
                continue;
            }
            if (inCode) {
                codeBuf.append(line).append('\n');
                continue;
            }

            String t = line.trim();

            // 表格：连续的 | 行
            if (t.startsWith("|") && t.endsWith("|")) {
                tableRows.add(t);
                continue;
            } else {
                flushTable(tableRows);
            }

            if (t.isEmpty()) {
                addSpacer(dp(6));
                continue;
            }

            // 分隔线
            if (t.matches("^[-*_]{3,}$")) {
                addDivider();
                continue;
            }

            // 标题
            int hashes = 0;
            while (hashes < t.length() && t.charAt(hashes) == '#') hashes++;
            if (hashes > 0 && hashes <= 6 && t.length() > hashes && t.charAt(hashes) == ' ') {
                addHeading(t.substring(hashes + 1).trim(), hashes);
                continue;
            }

            // 引用
            if (t.startsWith(">")) {
                addQuote(t.substring(1).trim());
                continue;
            }

            // 任务清单
            if (t.matches("^[-*+]\\s+\\[[ xX]\\].*")) {
                boolean checked = t.charAt(t.indexOf('[') + 1) != ' ';
                String body = t.substring(t.indexOf(']') + 1).trim();
                addBullet((checked ? "✓ " : "○ ") + body, 0);
                continue;
            }

            // 无序列表
            if (t.matches("^[-*+]\\s+.*")) {
                addBullet(t.replaceFirst("^[-*+]\\s+", ""), 0);
                continue;
            }

            // 有序列表
            if (t.matches("^\\d+[.)]\\s+.*")) {
                String num = t.substring(0, t.indexOf(' ') >= 0 ? t.indexOf(' ') : t.indexOf('.'));
                addBullet(num + ". " + t.replaceFirst("^\\d+[.)]\\s+", ""), 0);
                continue;
            }

            addParagraph(t);
        }

        if (inCode && codeBuf.length() > 0) addCodeBlock(codeBuf.toString());
        flushTable(tableRows);
    }

    // ---------- 各元素 ----------

    private void addHeading(String text, int level) {
        TextView tv = new TextView(ctx);
        tv.setText(styled(text));
        float size = level == 1 ? 19f : level == 2 ? 16.5f : 14.5f;
        tv.setTextSize(size);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(theme.text);
        tv.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(level == 1 ? 14 : 12);
        lp.bottomMargin = dp(4);
        root.addView(tv, lp);
    }

    private void addParagraph(String text) {
        TextView tv = new TextView(ctx);
        tv.setText(styled(text));
        tv.setTextSize(13.5f);
        tv.setTextColor(theme.text);
        tv.setLineSpacing(dp(4), 1.12f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(3);
        root.addView(tv, lp);
    }

    private void addBullet(String text, int level) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView dot = new TextView(ctx);
        dot.setText("•");
        dot.setTextSize(13f);
        dot.setTextColor(theme.accent);
        dot.setPadding(0, 0, dp(8), 0);
        row.addView(dot, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView tv = new TextView(ctx);
        tv.setText(styled(text));
        tv.setTextSize(13f);
        tv.setTextColor(theme.text);
        tv.setLineSpacing(dp(3), 1.1f);
        row.addView(tv, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        lp.leftMargin = dp(2 + level * 10);
        root.addView(row, lp);
    }

    private void addQuote(String text) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.HORIZONTAL);

        View bar = new View(ctx);
        bar.setBackgroundColor(theme.accent);
        box.addView(bar, new LinearLayout.LayoutParams(dp(3),
                LinearLayout.LayoutParams.MATCH_PARENT));

        TextView tv = new TextView(ctx);
        tv.setText(styled(text));
        tv.setTextSize(13f);
        tv.setTextColor(theme.textDim);
        tv.setPadding(dp(10), dp(2), 0, dp(2));
        tv.setLineSpacing(dp(3), 1.1f);
        box.addView(tv, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(4);
        root.addView(box, lp);
    }

    private void addCodeBlock(String code) {
        TextView tv = new TextView(ctx);
        tv.setText(code);
        tv.setTextSize(12f);
        tv.setTextColor(theme.night ? 0xFFD6E2F0 : 0xFF24313F);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        tv.setLineSpacing(dp(3), 1.05f);

        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(theme.night ? 0xFF11181F : 0xFFEDF1F6);
        g.setCornerRadius(dp(12));
        g.setStroke(dp(1), theme.cardStroke);
        tv.setBackground(g);

        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(tv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        root.addView(hs, lp);
    }

    private void addDivider() {
        View v = new View(ctx);
        v.setBackgroundColor(theme.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.6f)));
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(6);
        root.addView(v, lp);
    }

    private void addSpacer(int h) {
        View v = new View(ctx);
        root.addView(v, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, h));
    }

    /** 表格：首行当表头，第二行是 --- 分隔时丢掉。 */
    private void flushTable(List<String> rows) {
        if (rows.isEmpty()) return;
        List<List<String>> cells = new ArrayList<>();
        for (String r : rows) {
            String body = r;
            if (body.startsWith("|")) body = body.substring(1);
            if (body.endsWith("|")) body = body.substring(0, body.length() - 1);
            String[] parts = body.split("\\|");
            List<String> one = new ArrayList<>();
            boolean sep = true;
            for (String p : parts) {
                String c = p.trim();
                if (!c.matches("^:?-{2,}:?$")) sep = false;
                one.add(c);
            }
            if (!sep) cells.add(one);
        }
        rows.clear();
        if (cells.isEmpty()) return;

        LinearLayout table = new LinearLayout(ctx);
        table.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(theme.night ? 0x14FFFFFF : 0x0F000000);
        g.setCornerRadius(dp(10));
        g.setStroke(dp(1), theme.cardStroke);
        table.setBackground(g);

        for (int i = 0; i < cells.size(); i++) {
            LinearLayout tr = new LinearLayout(ctx);
            tr.setOrientation(LinearLayout.HORIZONTAL);
            List<String> row = cells.get(i);
            for (String c : row) {
                TextView cell = new TextView(ctx);
                cell.setText(styled(c));
                cell.setTextSize(12f);
                cell.setTextColor(i == 0 ? theme.text : theme.textDim);
                if (i == 0) cell.setTypeface(Typeface.DEFAULT_BOLD);
                cell.setPadding(dp(9), dp(7), dp(9), dp(7));
                cell.setGravity(Gravity.START);
                tr.addView(cell, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            }
            table.addView(tr, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            if (i < cells.size() - 1) {
                View line = new View(ctx);
                line.setBackgroundColor(theme.divider);
                table.addView(line, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f))));
            }
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        root.addView(table, lp);
    }

    // ---------- 行内样式 ----------

    /** 处理 **粗体**、`代码`、[文字](链接)、~~删除线~~。 */
    static CharSequence styled(String text) {
        if (text == null) return "";
        SpannableStringBuilder sb = new SpannableStringBuilder();
        int i = 0;
        while (i < text.length()) {
            // 链接 [t](u) → 只留 t，链接本身在详情页顶部有按钮
            if (text.charAt(i) == '[') {
                int close = text.indexOf(']', i);
                if (close > 0 && close + 1 < text.length() && text.charAt(close + 1) == '(') {
                    int end = text.indexOf(')', close + 1);
                    if (end > 0) {
                        sb.append(text, i + 1, close);
                        i = end + 1;
                        continue;
                    }
                }
            }
            // 行内代码
            if (text.charAt(i) == '`') {
                int close = text.indexOf('`', i + 1);
                if (close > 0) {
                    int start = sb.length();
                    sb.append(text, i + 1, close);
                    sb.setSpan(new TypefaceSpan("monospace"), start, sb.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new BackgroundColorSpan(0x22808080), start, sb.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 1;
                    continue;
                }
            }
            // 粗体 / 斜体
            if (i + 1 < text.length() && text.charAt(i) == '*' && text.charAt(i + 1) == '*') {
                int close = text.indexOf("**", i + 2);
                if (close > 0) {
                    int start = sb.length();
                    sb.append(text, i + 2, close);
                    sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 2;
                    continue;
                }
            }
            if (text.charAt(i) == '*' || text.charAt(i) == '_') {
                char mark = text.charAt(i);
                int close = text.indexOf(mark, i + 1);
                if (close > i + 1) {
                    int start = sb.length();
                    sb.append(text, i + 1, close);
                    sb.setSpan(new StyleSpan(Typeface.ITALIC), start, sb.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 1;
                    continue;
                }
            }
            // 删除线
            if (i + 1 < text.length() && text.charAt(i) == '~' && text.charAt(i + 1) == '~') {
                int close = text.indexOf("~~", i + 2);
                if (close > 0) {
                    int start = sb.length();
                    sb.append(text, i + 2, close);
                    sb.setSpan(new android.text.style.StrikethroughSpan(), start, sb.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 2;
                    continue;
                }
            }
            // 高亮 ==文字==
            if (i + 1 < text.length() && text.charAt(i) == '=' && text.charAt(i + 1) == '=') {
                int close = text.indexOf("==", i + 2);
                if (close > 0) {
                    int start = sb.length();
                    sb.append(text, i + 2, close);
                    sb.setSpan(new BackgroundColorSpan(0x33FFD54F), start, sb.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 2;
                    continue;
                }
            }
            // 去掉 <html> 标签
            if (text.charAt(i) == '<') {
                int close = text.indexOf('>', i);
                if (close > i && close - i < 40) {
                    i = close + 1;
                    continue;
                }
            }
            sb.append(text.charAt(i));
            i++;
        }
        return sb;
    }

    /** 给一段纯文本做人话摘要：去掉标记、截断到 n 字。 */
    public static String plain(String markdown, int maxChars) {
        if (markdown == null) return "";
        String s = markdown;
        // 去掉围栏代码块，摘要里不要出现大段代码
        s = s.replaceAll("(?s)```.*?```", " ");
        s = s.replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", " ");
        s = s.replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1");
        s = s.replaceAll("<[^>]{1,40}>", " ");
        s = s.replaceAll("[#>*_`~|-]{1,}", " ");
        s = s.replaceAll("\\s+", " ").trim();
        if (s.length() > maxChars) s = s.substring(0, maxChars).trim() + "…";
        return s;
    }

    private int dp(float v) {
        return (int) (v * ctx.getResources().getDisplayMetrics().density + 0.5f);
    }
}
