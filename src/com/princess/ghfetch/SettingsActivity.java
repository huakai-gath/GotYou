package com.princess.ghfetch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.princess.ghfetch.ui.Anim;
import com.princess.ghfetch.ui.FlowBackground;
import com.princess.ghfetch.ui.GlassCard;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 设置：主题 / 背景图与透明度 / 令牌 / 定时 / 自定义分类 / 导入导出。 */
public class SettingsActivity extends Activity {
    private static final int REQ_IMAGE = 4001;
    private static final int REQ_IMPORT = 4002;
    private static final int REQ_EXPORT = 4003;
    private static final String KEY_SCROLL = "scroll_y";
    private static final String KEY_EXPORT_FORMAT = "export_format";
    private static final String KEY_EXPORT_SCOPE = "export_scope";

    static final String EXTRA_CURRENT_NAMES = "current_names";

    private static final int FORMAT_HTML = 0;
    private static final int FORMAT_DOCX = 1;
    private static final int FORMAT_TXT = 2;
    private static final int SCOPE_ALL = 0;
    private static final int SCOPE_FAV = 1;
    private static final int SCOPE_CURRENT = 2;

    private Prefs prefs;
    private Theme theme;
    private DbHelper db;
    private FlowBackground background;
    private FrameLayout root;
    private LinearLayout content;
    private ScrollView scroller;
    /** MCP 状态文字，保存后原地刷新用 */
    private TextView mcpState;
    /** 重建前的滚动位置，buildUi 完成后再还原 */
    private int pendingScroll = -1;
    /** 导出文件选择器返回前，记住格式和范围 */
    private int pendingExportFormat = -1;
    private int pendingExportScope = -1;
    /** 主界面当前列表，导出「当前列表」时用；从外部直接进设置则为空 */
    private String[] currentNames = new String[0];

    @Override
    protected void onCreate(Bundle st) {
        super.onCreate(st);
        prefs = new Prefs(this);
        theme = new Theme(this, prefs);
        db = new DbHelper(this);
        Theme.fullscreen(this);
        // 旋转 / 重建时把滚动位置捞回来
        if (st != null) {
            pendingScroll = st.getInt(KEY_SCROLL, -1);
            pendingExportFormat = st.getInt(KEY_EXPORT_FORMAT, -1);
            pendingExportScope = st.getInt(KEY_EXPORT_SCOPE, -1);
        }
        String[] names = getIntent().getStringArrayExtra(EXTRA_CURRENT_NAMES);
        if (names != null) currentNames = names;
        buildUi();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (scroller != null) out.putInt(KEY_SCROLL, scroller.getScrollY());
        out.putInt(KEY_EXPORT_FORMAT, pendingExportFormat);
        out.putInt(KEY_EXPORT_SCOPE, pendingExportScope);
    }

    /** 物理返回键同样回主界面，不掉桌面。 */
    @Override
    public void onBackPressed() {
        Intent main = new Intent(this, MainActivity.class);
        main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(main);
        finish();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_IMAGE && res == RESULT_OK && data != null && data.getData() != null) {
            copyImage(data.getData());
            return;
        }
        if (req == REQ_EXPORT) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                handleExport(data.getData());
            } else {
                pendingExportFormat = -1;
                pendingExportScope = -1;
            }
            return;
        }
        if (req == REQ_IMPORT && res == RESULT_OK && data != null && data.getData() != null) {
            handleImport(data.getData());
        }
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(theme.bg);

        background = new FlowBackground(this);
        background.setNight(theme.night);
        background.setImageAlpha(prefs.bgAlpha());
        String p = prefs.bgMode() == 1 ? prefs.bgImage() : "";
        if (p != null && !p.isEmpty() && new File(p).exists()) {
            background.setImage(FlowBackground.decode(this, p, 1440));
        }
        root.addView(background, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        scroller = sc;
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(20), dp(14), dp(40));
        sc.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sc, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 标题
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(4), 0, dp(4), dp(12));

        TextView t = new TextView(this);
        t.setText("设置");
        t.setTextSize(21);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(theme.text);
        head.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView back = pill("返回", theme.chipBg, theme.text);
        back.setOnClickListener(v -> {
            Anim.pressUp(v);
            // 从外部入口（通知 / am start）进来时任务栈里未必有 MainActivity，
            // 直接 finish 会掉到桌面，所以显式把主界面拉回来
            Intent main = new Intent(this, MainActivity.class);
            main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(main);
            finish();
        });
        head.addView(back);
        content.addView(head);

        addThemeCard();
        addBackgroundCard();
        addTokenCard();
        addPoolCard();
        addSceneCard();
        addTierCard();
        addMcpCard();
        addIntervalCard();
        addCustomGroupCard();
        addDataCard();

        Theme.keepImmersive(getWindow());
        setContentView(root);

        // 重建后把滚动位置还原，不回到顶部
        if (pendingScroll > 0 && scroller != null) {
            final int target = pendingScroll;
            scroller.post(() -> scroller.scrollTo(0, target));
            pendingScroll = -1;
        }
    }

    // ---------- 主题 ----------

    private void addThemeCard() {
        GlassCard card = card("显示模式");
        LinearLayout row = row();
        String[] labels = {"跟随系统", "白天", "夜晚"};
        for (int i = 0; i < labels.length; i++) {
            final int mode = i;
            TextView b = pill(labels[i],
                    prefs.themeMode() == i ? theme.chipOn : theme.chipBg,
                    prefs.themeMode() == i ? theme.chipOnText : theme.text);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = dp(8);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                Anim.pressUp(v);
                prefs.setThemeMode(mode);
                recreate();
            });
            row.addView(b);
        }
        inner(card, row);
        content.addView(card, cardLp());
    }

    // ---------- 背景 ----------

    private void addBackgroundCard() {
        GlassCard card = card("背景");

        // 模式切换：渐变 / 图片，两者可随时来回切，图片不丢
        LinearLayout modeRow = row();
        TextView grad = pill("液态渐变",
                prefs.bgMode() == 0 ? theme.chipOn : theme.chipBg,
                prefs.bgMode() == 0 ? theme.chipOnText : theme.text);
        grad.setOnClickListener(v -> {
            Anim.pressUp(v);
            prefs.useGradient();
            background.setImage(null);
            recreate();
        });
        modeRow.addView(grad, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView img = pill("自定义图片",
                prefs.bgMode() == 1 ? theme.chipOn : theme.chipBg,
                prefs.bgMode() == 1 ? theme.chipOnText : theme.text);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.leftMargin = dp(8);
        img.setLayoutParams(ilp);
        img.setOnClickListener(v -> {
            Anim.pressUp(v);
            String last = prefs.useImage();
            if (last.isEmpty() || !new File(last).exists()) {
                // 没存过图，直接弹选择器
                prefs.setBgMode(1);
                pickImage();
                return;
            }
            Bitmap b = FlowBackground.decode(this, last, 1440);
            background.setImage(b);
            recreate();
        });
        modeRow.addView(img);
        inner(card, modeRow);

        LinearLayout row1 = row();
        LinearLayout.LayoutParams r1lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1lp.topMargin = dp(12);

        TextView pick = pill("选择/更换图片", theme.accent, 0xFFFFFFFF);
        pick.setOnClickListener(v -> { Anim.pressUp(v); pickImage(); });
        row1.addView(pick, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        inner(card, row1, r1lp);

        String lastPath = prefs.bgLastImage();
        TextView state = new TextView(this);
        state.setText(lastPath.isEmpty() || !new File(lastPath).exists()
                ? "当前：液态渐变（尚未选过图片）"
                : "当前：" + (prefs.bgMode() == 1 ? "自定义图片" : "液态渐变")
                  + "  ·  已保存图片，可随时切回");
        state.setTextSize(11.5f);
        state.setTextColor(theme.textDim);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        inner(card, state, slp);

        TextView lab = new TextView(this);
        lab.setText("图片不透明度  " + Math.round(prefs.bgAlpha() * 100f / 255f) + "%");
        lab.setTextSize(12.5f);
        lab.setTextColor(theme.textDim);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(14);
        inner(card, lab, llp);

        SeekBar bar = new SeekBar(this);
        bar.setMax(255);
        bar.setProgress(prefs.bgAlpha());
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                prefs.setBgAlpha(p);
                background.setImageAlpha(p);
                lab.setText("图片不透明度  " + Math.round(p * 100f / 255f) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        inner(card, bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(card, cardLp());
    }

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "选择背景图"), REQ_IMAGE);
        } catch (Exception e) {
            Toast.makeText(this, "没有可用的图片选择器", Toast.LENGTH_SHORT).show();
        }
    }

    private void copyImage(Uri uri) {
        try {
            File dir = new File(getFilesDir(), "bg");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, "background.img");
            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream fo = new FileOutputStream(out)) {
                byte[] buf = new byte[32768];
                int n;
                while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
            }
            prefs.rememberImage(out.getAbsolutePath());
            Bitmap b = FlowBackground.decode(this, out.getAbsolutePath(), 1440);
            background.setImage(b);
            Toast.makeText(this, "背景已更新", Toast.LENGTH_SHORT).show();
            recreate();
        } catch (Exception e) {
            Toast.makeText(this, "读取图片失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ---------- 令牌 ----------

    private void addTokenCard() {
        GlassCard card = card("GitHub 令牌");

        EditText et = new EditText(this);
        et.setHint("github_pat_…");
        et.setHintTextColor(theme.textDim);
        et.setTextColor(theme.text);
        et.setTextSize(13f);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        et.setBackground(roundBg(theme.chipBg));
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (prefs.hasToken()) et.setText(prefs.token());
        inner(card, et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout row = row();
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(12);

        TextView save = pill("保存令牌", theme.accent, 0xFFFFFFFF);
        save.setOnClickListener(v -> {
            Anim.pressUp(v);
            String t = et.getText().toString().trim();
            prefs.setToken(t);
            if (!t.isEmpty()) new TokenPool(this, prefs).add(t);
            Toast.makeText(this, "令牌已加密保存", Toast.LENGTH_SHORT).show();
        });
        row.addView(save, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView test = pill("测试连接", theme.chipBg, theme.text);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(8);
        test.setLayoutParams(tlp);
        test.setOnClickListener(v -> { Anim.pressUp(v); testToken(); });
        row.addView(test);
        inner(card, row, rlp);

        content.addView(card, cardLp());
    }

    private void testToken() {
        TokenPool pool = new TokenPool(this, prefs);
        if (pool.isEmpty()) {
            Toast.makeText(this, "先保存令牌", Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(() -> {
            try {
                Fetcher f = new Fetcher(db, prefs);
                JSONObject o = f.rateLimit();
                int remain = o.optInt("total");
                int count = o.optInt("count");
                runOnUiThread(() -> Toast.makeText(this,
                        "连接正常，\n" + count + " 个令牌合计搜索剩余 " + remain,
                        Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "连接失败：" + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }, "test-token").start();
    }

    // ---------- 令牌池（不花钱提额度的核心） ----------

    private void addPoolCard() {
        GlassCard card = card("令牌池 · 多账号轮换");
        TokenPool pool = new TokenPool(this, prefs);

        TextView desc = new TextView(this);
        desc.setText("一个账号自己的细粒度令牌给 30 次/分的搜索额度，"
                + "把自己手上的几个账号令牌都加进来轮着用，等效额度就是 30 × 账号数。"
                + "全部免费，不用付费也不用额外认证。\n"
                + "不填令牌也能跑，只是匿名搜索只有 10 次/分。");
        desc.setTextSize(11.5f);
        desc.setTextColor(theme.textDim);
        desc.setLineSpacing(dp(3), 1.1f);
        inner(card, desc);

        TextView stat = new TextView(this);
        stat.setText("当前池：" + pool.size() + " 个令牌  ·  理论上限 "
                + (pool.size() * 30) + " 次/分钟");
        stat.setTextSize(12.5f);
        stat.setTextColor(theme.text);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        inner(card, stat, slp);

        // 已有令牌列表
        java.util.List<String> toks = pool.tokens();
        for (int i = 0; i < toks.size(); i++) {
            final int idx = i;
            final LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);

            TextView n = new TextView(this);
            n.setText("#" + (i + 1) + "  " + TokenPool.mask(toks.get(i)));
            n.setTextSize(12f);
            n.setTextColor(theme.text);
            line.addView(n, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView del = pill("移除", theme.chipBg, theme.text);
            del.setOnClickListener(v -> {
                Anim.pressUp(v);
                pool.remove(idx);
                Toast.makeText(this, "已移除该令牌", Toast.LENGTH_SHORT).show();
                // 重建整页：池统计、后续编号、主令牌同步都要跟着变
                recreate();
            });
            line.addView(del);

            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.topMargin = dp(8);
            inner(card, line, llp);
        }

        LinearLayout row = row();
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(12);

        TextView add = pill("添加一个令牌", theme.accent, 0xFFFFFFFF);
        add.setOnClickListener(v -> { Anim.pressUp(v); addTokenDialog(); });
        row.addView(add, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView test = pill("测全部额度", theme.chipBg, theme.text);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(8);
        test.setLayoutParams(tlp);
        test.setOnClickListener(v -> { Anim.pressUp(v); testToken(); });
        row.addView(test);
        inner(card, row, rlp);

        content.addView(card, cardLp());
    }

    private void addTokenDialog() {
        EditText et = new EditText(this);
        et.setHint("github_pat_… 或 ghp_…");
        et.setHintTextColor(theme.textDim);
        et.setTextColor(theme.text);
        et.setTextSize(13f);
        et.setSingleLine(true);
        et.setPadding(dp(20), dp(14), dp(20), dp(14));

        new AlertDialog.Builder(this)
                .setTitle("添加令牌")
                .setMessage("填另一个 GitHub 账号的细粒度令牌（只用 Public repositories 只读权限即可），"
                        + "加进来就能把额度翻倍。")
                .setView(et)
                .setPositiveButton("加入池", (d, w) -> {
                    String t = et.getText().toString().trim();
                    if (t.isEmpty()) {
                        Toast.makeText(this, "令牌不能为空", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    new TokenPool(this, prefs).add(t);
                    Toast.makeText(this, "已加入令牌池", Toast.LENGTH_SHORT).show();
                    recreate();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------- 使用场景 ----------

    private void addSceneCard() {
        GlassCard card = card("使用场景 · 只抓跟我有关的");

        inner(card, switchRow("只留国内能直连的",
                "像 Claude 这种国内用不了的工具，直接不进列表",
                prefs.sceneCnOnly(), prefs::setSceneCnOnly));

        LinearLayout row2 = row();
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2lp.topMargin = dp(10);
        inner(card, switchRow("过滤必须境外卡的",
                "要境外手机号或信用卡才能用的，默认不优先",
                prefs.sceneNoForeignKey(), prefs::setSceneNoForeignKey), r2lp);

        LinearLayout.LayoutParams r3lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r3lp.topMargin = dp(10);
        inner(card, switchRow("优先能自己部署的",
                "本地跑 / 离线 / 开源可改的排前面",
                prefs.sceneSelfHost(), prefs::setSceneSelfHost), r3lp);

        TextView quick = pill("重新判定全库可用性（零额度）", theme.chipBg, theme.text);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qlp.topMargin = dp(12);
        quick.setOnClickListener(v -> {
            Anim.pressUp(v);
            new Thread(() -> {
                int n = new Fetcher(db, prefs).refreshAvailability();
                runOnUiThread(() -> Toast.makeText(this,
                        "已重判 " + n + " 条", Toast.LENGTH_SHORT).show());
            }, "avail").start();
        });
        inner(card, quick, qlp);

        content.addView(card, cardLp());
    }

    // ---------- 精筛档位 ----------

    private void addTierCard() {
        GlassCard card = card("精筛档位");

        LinearLayout row = row();
        String[] labels = {"一档 · 看标签", "二档 · 读 README"};
        String[] descs = {"只比对标签和简介，快，不耗额度",
                "把 README 读完整再决定，准；README 走 raw 通道，不扣搜索额度"};
        final TextView[] btns = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int tier = i;
            boolean on = prefs.filterTier() == i;
            TextView b = pill(labels[i],
                    on ? theme.chipOn : theme.chipBg,
                    on ? theme.chipOnText : theme.text);
            btns[i] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i == 1) lp.leftMargin = dp(8);
            else lp.rightMargin = dp(8);
            b.setLayoutParams(lp);
            row.addView(b);
        }
        inner(card, row);

        TextView cur = new TextView(this);
        cur.setText(descs[prefs.filterTier()]);
        cur.setTextSize(11.5f);
        cur.setTextColor(theme.textDim);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        inner(card, cur, clp);

        // 二档预算行常驻：切到一档时隐藏，切回来即时出现，不用重建整页
        final LinearLayout brow = row();
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(12);

        final TextView budgetLab = new TextView(this);
        final Runnable syncBudget = () -> budgetLab.setText(
                "每次最多读 " + prefs.deepBudget() + " 个 README（不扣搜索额度）");
        syncBudget.run();
        budgetLab.setTextSize(12f);
        budgetLab.setTextColor(theme.text);

        TextView minus = pill("−20", theme.chipBg, theme.text);
        minus.setOnClickListener(v -> {
            Anim.pressUp(v);
            prefs.setDeepBudget(prefs.deepBudget() - 20);
            syncBudget.run();
        });
        TextView plus = pill("+20", theme.chipBg, theme.text);
        plus.setOnClickListener(v -> {
            Anim.pressUp(v);
            prefs.setDeepBudget(prefs.deepBudget() + 20);
            syncBudget.run();
        });

        brow.addView(budgetLab, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        brow.addView(minus);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.leftMargin = dp(6);
        plus.setLayoutParams(plp);
        brow.addView(plus);
        brow.setVisibility(prefs.filterTier() == 1 ? View.VISIBLE : View.GONE);
        inner(card, brow, blp);

        // 点档位只换选中态与说明文字，不重建页面
        for (int i = 0; i < btns.length; i++) {
            final int tier = i;
            btns[i].setOnClickListener(v -> {
                Anim.pressUp(v);
                prefs.setFilterTier(tier);
                for (int k = 0; k < btns.length; k++) {
                    boolean sel = k == tier;
                    btns[k].setTextColor(sel ? theme.chipOnText : theme.text);
                    GradientDrawable g = new GradientDrawable();
                    g.setColor(sel ? theme.chipOn : theme.chipBg);
                    g.setCornerRadius(dp(20));
                    btns[k].setBackground(g);
                }
                cur.setText(descs[tier]);
                brow.setVisibility(tier == 1 ? View.VISIBLE : View.GONE);
                Toast.makeText(this, tier == 1
                        ? "二档已开：抓完会读 README 再筛"
                        : "一档已开：只比对标签与简介", Toast.LENGTH_SHORT).show();
            });
        }

        content.addView(card, cardLp());
    }

    // ---------- MCP / 中转端点 ----------

    private void addMcpCard() {
        GlassCard card = card("MCP / 反代端点");

        TextView desc = new TextView(this);
        desc.setText("填一个跑起来的 GitHub MCP Server 的 HTTP 端点，App 改走 MCP 通道拿数据，"
                + "不占 REST 搜索额度。自建方式：\n"
                + "  github-mcp-server http --port 8082 --read-only\n"
                + "然后用反代把内网端口映射成公网地址，填到下面。留空就直连 api.github.com。");
        desc.setTextSize(11.5f);
        desc.setTextColor(theme.textDim);
        desc.setLineSpacing(dp(3), 1.1f);
        inner(card, desc);

        EditText et = new EditText(this);
        et.setHint("http://127.0.0.1:8082");
        et.setHintTextColor(theme.textDim);
        et.setTextColor(theme.text);
        et.setTextSize(13f);
        et.setSingleLine(true);
        et.setBackground(roundBg(theme.chipBg));
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        et.setText(prefs.mcpEndpoint());
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(10);
        inner(card, et, elp);

        LinearLayout row = row();
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(10);

        TextView save = pill("保存并启用", theme.accent, 0xFFFFFFFF);
        save.setOnClickListener(v -> {
            Anim.pressUp(v);
            String url = et.getText().toString().trim();
            prefs.setMcpEndpoint(url);
            prefs.setMcpEnabled(!url.isEmpty());
            // 原地刷新状态行，不重建页面
            if (mcpState != null) {
                mcpState.setText(url.isEmpty()
                        ? "当前：直连 api.github.com"
                        : "当前：走 MCP 端点 " + url);
            }
            Toast.makeText(this, url.isEmpty() ? "已改回直连" : "已启用 MCP 端点",
                    Toast.LENGTH_SHORT).show();
        });
        row.addView(save, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView off = pill("用直连", theme.chipBg, theme.text);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        olp.leftMargin = dp(8);
        off.setLayoutParams(olp);
        off.setOnClickListener(v -> {
            Anim.pressUp(v);
            prefs.setMcpEndpoint("");
            prefs.setMcpEnabled(false);
            et.setText("");
            if (mcpState != null) mcpState.setText("当前：直连 api.github.com");
            Toast.makeText(this, "已切回 api.github.com", Toast.LENGTH_SHORT).show();
        });
        row.addView(off);
        inner(card, row, rlp);

        TextView state = new TextView(this);
        mcpState = state;
        state.setText(prefs.mcpEnabled() && !prefs.mcpEndpoint().isEmpty()
                ? "当前：走 MCP 端点 " + prefs.mcpEndpoint()
                : "当前：直连 api.github.com");
        state.setTextSize(11f);
        state.setTextColor(theme.textDim);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        inner(card, state, slp);

        TextView probe = pill("测端点连通性", theme.chipBg, theme.text);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(10);
        probe.setOnClickListener(v -> {
            Anim.pressUp(v);
            final String ep = et.getText().toString().trim();
            if (ep.isEmpty()) {
                Toast.makeText(this, "先填端点地址", Toast.LENGTH_SHORT).show();
                return;
            }
            new Thread(() -> {
                try {
                    Fetcher f = new Fetcher(db, prefs);
                    String tk = new TokenPool(this, prefs).isEmpty()
                            ? "" : new TokenPool(this, prefs).tokens().get(0);
                    int n = f.probeMcp(ep, tk);
                    runOnUiThread(() -> Toast.makeText(this,
                            "端点正常，可用工具 " + n + " 个", Toast.LENGTH_LONG).show());
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this,
                            "端点不通：" + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }, "probe-mcp").start();
        });
        inner(card, probe, plp);

        content.addView(card, cardLp());
    }

    /** 开关行：标题 + 副标题 + 右侧开关按钮。 */
    private LinearLayout switchRow(String title, String sub, boolean on, Setter setter) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(13f);
        t.setTextColor(theme.text);
        texts.addView(t);

        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextSize(11f);
        s.setTextColor(theme.textDim);
        texts.addView(s);

        line.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView sw = pill(on ? "开" : "关",
                on ? theme.chipOn : theme.chipBg,
                on ? theme.chipOnText : theme.text);
        final boolean[] cur = {on};
        sw.setOnClickListener(v -> {
            Anim.pressUp(v);
            cur[0] = !cur[0];
            setter.set(cur[0]);
            // 原地更新按钮，不重建页面，滚动位置和输入框内容都不会丢
            sw.setText(cur[0] ? "开" : "关");
            sw.setTextColor(cur[0] ? theme.chipOnText : theme.text);
            GradientDrawable g = new GradientDrawable();
            g.setColor(cur[0] ? theme.chipOn : theme.chipBg);
            g.setCornerRadius(dp(20));
            sw.setBackground(g);
        });
        line.addView(sw);
        return line;
    }

    private interface Setter {
        void set(boolean on);
    }

    // ---------- 间隔 ----------

    private void addIntervalCard() {
        GlassCard card = card("定时抓取");
        LinearLayout row = row();
        int[] hours = {0, 6, 12, 24};
        String[] labels = {"关闭", "6h", "12h", "24h"};
        final TextView[] btns = new TextView[hours.length];
        for (int i = 0; i < hours.length; i++) {
            final int h = hours[i];
            boolean on = prefs.intervalHours() == h;
            TextView b = pill(labels[i],
                    on ? theme.chipOn : theme.chipBg,
                    on ? theme.chipOnText : theme.text);
            btns[i] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = dp(6);
            b.setLayoutParams(lp);
            row.addView(b);
        }
        // 选中态原地切换，不重建页面
        for (int i = 0; i < btns.length; i++) {
            final int h = hours[i];
            final int idx = i;
            btns[i].setOnClickListener(v -> {
                Anim.pressUp(v);
                prefs.setIntervalHours(h);
                AlarmReceiver.schedule(this, h);
                for (int k = 0; k < btns.length; k++) {
                    boolean sel = k == idx;
                    btns[k].setTextColor(sel ? theme.chipOnText : theme.text);
                    GradientDrawable g = new GradientDrawable();
                    g.setColor(sel ? theme.chipOn : theme.chipBg);
                    g.setCornerRadius(dp(20));
                    btns[k].setBackground(g);
                }
                Toast.makeText(this, h == 0
                        ? "已关闭定时抓取"
                        : ("已设为每 " + h + " 小时自动抓一次"), Toast.LENGTH_SHORT).show();
            });
        }
        inner(card, row);

        TextView hint = new TextView(this);
        hint.setText("到点自动抓一次，弹出通知；需要令牌有效");
        hint.setTextSize(11.5f);
        hint.setTextColor(theme.textDim);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(10);
        inner(card, hint, hlp);

        content.addView(card, cardLp());
    }

    // ---------- 自定义分类 ----------

    private void addCustomGroupCard() {
        GlassCard card = card("自定义分类");

        TextView add = pill("新增分类", theme.accent, 0xFFFFFFFF);
        add.setOnClickListener(v -> { Anim.pressUp(v); addGroupDialog(); });
        inner(card, add, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        List<DbHelper.CustomGroup> list = db.loadCustomGroups();
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没有自定义分类");
            empty.setTextSize(12f);
            empty.setTextColor(theme.textDim);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(12);
            inner(card, empty, lp);
        } else {
            for (DbHelper.CustomGroup g : list) {
                LinearLayout r = new LinearLayout(this);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = dp(12);

                LinearLayout texts = new LinearLayout(this);
                texts.setOrientation(LinearLayout.VERTICAL);
                TextView n = new TextView(this);
                n.setText(g.name);
                n.setTextSize(13f);
                n.setTextColor(theme.text);
                TextView k = new TextView(this);
                k.setText(g.keywords);
                k.setTextSize(11f);
                k.setTextColor(theme.textDim);
                k.setSingleLine(true);
                k.setEllipsize(android.text.TextUtils.TruncateAt.END);
                texts.addView(n);
                texts.addView(k);
                r.addView(texts, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView del = pill("删", theme.chipBg, theme.text);
                del.setOnClickListener(v -> {
                    Anim.pressUp(v);
                    new AlertDialog.Builder(this)
                            .setTitle("删除分类")
                            .setMessage("确定删掉「" + g.name + "」？相关仓库不会被删。")
                            .setPositiveButton("删除", (d, w) -> {
                                db.deleteCustomGroup(g.name);
                                recreate();
                            })
                            .setNegativeButton("取消", null)
                            .show();
                });
                r.addView(del);

                inner(card, r, rlp);
            }
        }

        content.addView(card, cardLp());
    }

    private void addGroupDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(4));

        EditText name = new EditText(this);
        name.setHint("分类名称，如：量化交易");
        name.setHintTextColor(theme.textDim);
        name.setTextColor(theme.text);
        name.setTextSize(13f);
        name.setSingleLine(true);
        box.addView(name);

        EditText kws = new EditText(this);
        kws.setHint("关键词，一行一个或逗号分隔");
        kws.setHintTextColor(theme.textDim);
        kws.setTextColor(theme.text);
        kws.setTextSize(13f);
        kws.setMinLines(3);
        kws.setGravity(Gravity.TOP);
        box.addView(kws);

        new AlertDialog.Builder(this)
                .setTitle("新增分类")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> {
                    String n = name.getText().toString().trim();
                    String k = kws.getText().toString().trim();
                    if (n.isEmpty() || k.isEmpty()) {
                        Toast.makeText(this, "名称和关键词都要填", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    db.saveCustomGroup(n, k);
                    recreate();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ---------- 导入 / 导出 ----------

    private void addDataCard() {
        GlassCard card = card("导入 / 导出");
        TextView hint = new TextView(this);
        hint.setText("导出只含名字、简介和仓库网址，隐藏项不导出。\n"
                + "HTML 是离线看板；Word 是真正的 .docx。\n"
                + "导入先读看板内嵌数据，读不到再扫页面里的 GitHub 链接。");
        hint.setTextSize(11.5f);
        hint.setTextColor(theme.textDim);
        hint.setLineSpacing(dp(3), 1f);
        inner(card, hint);

        LinearLayout first = row();
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(10);
        TextView html = pill("导出 HTML", theme.chipOn, theme.chipOnText);
        html.setOnClickListener(v -> { Anim.pressUp(v); askScope(FORMAT_HTML); });
        first.addView(html, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView word = pill("导出 Word", theme.chipBg, theme.text);
        word.setOnClickListener(v -> { Anim.pressUp(v); askScope(FORMAT_DOCX); });
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wlp.leftMargin = dp(8);
        first.addView(word, wlp);
        inner(card, first, flp);

        LinearLayout second = row();
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        TextView txt = pill("导出 TXT", theme.chipBg, theme.text);
        txt.setOnClickListener(v -> { Anim.pressUp(v); askScope(FORMAT_TXT); });
        second.addView(txt, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView imp = pill("导入 HTML", theme.accent, 0xFFFFFFFF);
        imp.setOnClickListener(v -> { Anim.pressUp(v); startImport(); });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.leftMargin = dp(8);
        second.addView(imp, ilp);
        inner(card, second, slp);

        content.addView(card, cardLp());
    }

    private void askScope(final int format) {
        final boolean hasCurrent = currentNames != null && currentNames.length > 0;
        final int[] scopes = hasCurrent
                ? new int[]{SCOPE_ALL, SCOPE_FAV, SCOPE_CURRENT}
                : new int[]{SCOPE_ALL, SCOPE_FAV};
        String[] labels = hasCurrent
                ? new String[]{"全部仓库", "收藏夹", "当前列表"}
                : new String[]{"全部仓库", "收藏夹"};
        new AlertDialog.Builder(this)
                .setTitle("导出范围")
                .setItems(labels, (d, which) -> startExport(format, scopes[which]))
                .setNegativeButton("取消", null)
                .show();
    }

    private void startExport(int format, int scope) {
        try {
            if (loadExportRows(scope).isEmpty()) {
                Toast.makeText(this, "这个范围没有可导出的数据", Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (Exception e) {
            Toast.makeText(this, "读取数据失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        pendingExportFormat = format;
        pendingExportScope = scope;
        String ext = format == FORMAT_HTML ? "html" : format == FORMAT_DOCX ? "docx" : "txt";
        String mime = format == FORMAT_HTML ? "text/html"
                : format == FORMAT_DOCX
                ? "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                : "text/plain";
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(mime);
        i.putExtra(Intent.EXTRA_TITLE, "gotyou-"
                + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA).format(new Date())
                + "." + ext);
        try {
            startActivityForResult(i, REQ_EXPORT);
        } catch (Exception e) {
            pendingExportFormat = -1;
            pendingExportScope = -1;
            Toast.makeText(this, "没有可用的文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    private void handleExport(Uri uri) {
        final int format = pendingExportFormat;
        final int scope = pendingExportScope;
        pendingExportFormat = -1;
        pendingExportScope = -1;
        if (format < 0 || scope < 0) return;
        final String day = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date());
        Toast.makeText(this, "正在生成…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                List<Backup.Row> rows = loadExportRows(scope);
                if (rows.isEmpty()) throw new Exception("没有可导出的数据");
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new Exception("无法写入文件");
                    if (format == FORMAT_HTML) {
                        out.write(Backup.html(rows, day).getBytes("UTF-8"));
                    } else if (format == FORMAT_TXT) {
                        out.write(Backup.txt(rows, day).getBytes("UTF-8"));
                    } else {
                        Backup.docx(out, rows, day + " · 共 " + rows.size() + " 个仓库");
                    }
                    out.flush();
                }
                final int n = rows.size();
                runOnUiThread(() -> Toast.makeText(this, "已导出 " + n + " 个仓库",
                        Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "导出失败：" + e.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        }, "export").start();
    }

    private List<Backup.Row> loadExportRows(int scope) {
        List<Backup.Row> all = new ArrayList<>();
        Map<String, Backup.Row> byName = new HashMap<>();
        try (Cursor c = db.db().rawQuery(
                "SELECT full_name,descr,url FROM repo WHERE IFNULL(hidden,0)=0"
                        + " ORDER BY score DESC, stars DESC", null)) {
            while (c.moveToNext()) {
                String full = c.getString(0);
                if (full == null || full.isEmpty()) continue;
                String url = c.getString(2);
                if (url == null || url.trim().isEmpty()) url = "https://github.com/" + full;
                Backup.Row r = new Backup.Row(full, c.getString(1), url);
                all.add(r);
                byName.put(full.toLowerCase(Locale.US), r);
            }
        }
        if (scope == SCOPE_FAV) {
            List<Backup.Row> out = new ArrayList<>();
            try (Cursor c = db.db().rawQuery(
                    "SELECT full_name FROM repo WHERE IFNULL(fav,0)=1"
                            + " AND IFNULL(hidden,0)=0 ORDER BY score DESC, stars DESC", null)) {
                while (c.moveToNext()) {
                    String n = c.getString(0);
                    Backup.Row r = n == null ? null : byName.get(n.toLowerCase(Locale.US));
                    if (r != null) out.add(r);
                }
            }
            return out;
        }
        if (scope == SCOPE_CURRENT) {
            List<Backup.Row> out = new ArrayList<>();
            for (String n : currentNames) {
                if (n == null) continue;
                Backup.Row r = byName.get(n.toLowerCase(Locale.US));
                if (r != null) out.add(r);
            }
            return out;
        }
        return all;
    }

    private void startImport() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "text/html", "text/plain", "application/octet-stream"});
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (Exception e) {
            Toast.makeText(this, "没有可用的文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    private void handleImport(Uri uri) {
        Toast.makeText(this, "正在读取…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new Exception("无法读取文件");
                String html = new String(readLimited(in, 10 * 1024 * 1024), "UTF-8");
                List<Backup.Row> rows = Backup.parseHtml(html);
                if (rows.isEmpty()) throw new Exception("没识别到 GitHub 仓库条目");
                int[] r = db.importRows(rows);
                final String msg = "识别 " + rows.size() + " 条\n新增 " + r[0] + " 条\n更新 "
                        + r[1] + " 条\n跳过 " + r[2] + " 条";
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    new AlertDialog.Builder(this)
                            .setTitle("导入完成")
                            .setMessage(msg)
                            .setPositiveButton("知道了", null)
                            .show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "导入失败：" + e.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        }, "import").start();
    }

    private static byte[] readLimited(InputStream in, int max) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > max) throw new Exception("文件超过 10MB");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    // ---------- 工具 ----------

    private GlassCard card(String title) {
        GlassCard c = new GlassCard(this);
        c.config(theme.cardBg, theme.cardStroke, 0x11FFFFFF, dp(20), dp(1));
        c.setShadow(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(15), dp(16), dp(16));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(13.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(theme.text);
        box.addView(t);

        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(12);
        box.addView(holder, hlp);

        c.addView(box, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        c.setTag(holder);
        return c;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        return lp;
    }

    @Override
    public void addContentView(View v, ViewGroup.LayoutParams p) {
        super.addContentView(v, p);
    }

    /** 把子 View 真正塞进卡片内部容器。 */
    private void inner(GlassCard c, View v) {
        ((LinearLayout) c.getTag()).addView(v);
    }

    private void inner(GlassCard c, View v, LinearLayout.LayoutParams lp) {
        ((LinearLayout) c.getTag()).addView(v, lp);
    }

    private GradientDrawable roundBg(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(14));
        return g;
    }

    private TextView pill(String text, int bg, int fg) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(fg);
        tv.setPadding(dp(13), dp(8), dp(13), dp(8));
        tv.setBackground(new GradientDrawable() {{
            setColor(bg);
            setCornerRadius(dp(20));
        }});
        return tv;
    }

    @Override
    public void setContentView(View view) {
        super.setContentView(view);
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
