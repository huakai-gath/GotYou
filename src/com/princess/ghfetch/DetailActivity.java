package com.princess.ghfetch;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.princess.ghfetch.ui.Anim;
import com.princess.ghfetch.ui.FlowBackground;
import com.princess.ghfetch.ui.GlassCard;

/**
 * 详情页：点一下列表项就进来。
 *
 * 现在这里给的是中文答案 —— 干什么、谁在用、配哪个客户端、国内能不能用，
 * 下面再放完整的 README（markdown 真渲染，不是原始文本堆一坨）。
 */
public class DetailActivity extends Activity {

    public static final String EXTRA_FULL_NAME = "full_name";

    private Prefs prefs;
    private Theme theme;
    private DbHelper db;
    private String fullName;
    private String repoUrl;
    private boolean fav;

    private TextView favBtn;
    private LinearLayout readmeBox;
    private TextView readmeState;
    private TextView loadBtn;
    private boolean loadingReadme = false;

    @Override
    protected void onCreate(Bundle st) {
        super.onCreate(st);
        prefs = new Prefs(this);
        theme = new Theme(this, prefs);
        db = new DbHelper(this);
        fullName = getIntent().getStringExtra(EXTRA_FULL_NAME);
        if (fullName == null) {
            finish();
            return;
        }
        Theme.fullscreen(this);
        buildUi();
    }

    // ---------- 界面 ----------

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(theme.bg);

        FlowBackground bg = new FlowBackground(this);
        bg.setNight(theme.night);
        bg.setAnimating(false);
        root.addView(bg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(16), dp(14), dp(40));
        sc.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sc, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 顶栏
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(4), 0, dp(4), dp(11));

        TextView back = pill("返回", theme.chipBg, theme.text);
        back.setOnClickListener(v -> { Anim.pressUp(v); finish(); });
        head.addView(back);

        TextView spacer = new TextView(this);
        head.addView(spacer, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        favBtn = pill("收藏", theme.chipBg, theme.text);
        favBtn.setOnClickListener(v -> { Anim.pressUp(v); toggleFav(); });
        head.addView(favBtn);

        TextView copy = pill("复制链接", theme.accent, 0xFFFFFFFF);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(8);
        copy.setLayoutParams(clp);
        copy.setOnClickListener(v -> { Anim.pressUp(v); copyLink(); });
        head.addView(copy);
        content.addView(head);

        // 从库里取这一行
        String title = fullName;
        String descr = "";
        String lang = "";
        String topics = "";
        String groups = "";
        String avail = "";
        String note = "";
        int stars = 0, forks = 0, issues = 0;
        double score = 0;

        try (android.database.Cursor c = db.db().rawQuery(
                "SELECT url,descr,lang,topics,groups,stars,forks,issues,score,avail,note,fav" +
                        " FROM repo WHERE full_name=?", new String[]{fullName})) {
            if (c.moveToFirst()) {
                repoUrl = c.getString(0);
                descr = c.getString(1);
                lang = c.getString(2);
                topics = c.getString(3);
                groups = c.getString(4);
                stars = c.getInt(5);
                forks = c.getInt(6);
                issues = c.getInt(7);
                score = c.getDouble(8);
                avail = c.getString(9);
                note = c.getString(10);
                fav = c.getInt(11) == 1;
            }
        }
        if (repoUrl == null || repoUrl.isEmpty()) {
            repoUrl = "https://github.com/" + fullName;
        }
        if (avail == null || avail.isEmpty()) {
            avail = Availability.judge(fullName, descr, topics, lang);
        }
        refreshFavBtn();

        // 标题卡
        GlassCard titleCard = card();
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setPadding(dp(16), dp(15), dp(16), dp(15));

        TextView name = new TextView(this);
        name.setText(title);
        name.setTextSize(17f);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(theme.text);
        titleBox.addView(name);

        String catKey = Classifier.classify(fullName, descr, topics, groups);
        String subcat = Classifier.subcat(catKey, fullName, descr, topics);

        LinearLayout catRow = new LinearLayout(this);
        catRow.setOrientation(LinearLayout.HORIZONTAL);
        catRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams crlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crlp.topMargin = dp(9);
        catRow.addView(tag(Classifier.label(catKey), theme.chipOn, 0xFFFFFFFF));
        catRow.addView(tag(subcat, theme.chipBg, theme.textDim));
        catRow.addView(tag(Availability.label(avail), Availability.color(avail) & 0x33FFFFFF | 0x33000000,
                0xFFFFFFFF));
        titleBox.addView(catRow, crlp);

        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(10);
        String metaText = "★ " + fmt(stars) + "   ⑂ " + fmt(forks)
                + "   ⚑ " + fmt(issues) + "   " + (lang == null || lang.isEmpty() ? "—" : lang)
                + "   评分 " + (score > 0 ? String.format(java.util.Locale.CHINA, "%.2f", score) : "--");
        TextView meta = new TextView(this);
        meta.setText(metaText);
        meta.setTextSize(11.5f);
        meta.setTextColor(theme.textDim);
        metaRow.addView(meta, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleBox.addView(metaRow, mlp);

        titleCard.addView(titleBox);
        content.addView(titleCard, cardLp());

        // 中文说明卡：干什么 / 给谁用 / 配什么客户端 / 国内能不能用
        GlassCard explain = card();
        LinearLayout exBox = new LinearLayout(this);
        exBox.setOrientation(LinearLayout.VERTICAL);
        exBox.setPadding(dp(16), dp(15), dp(16), dp(16));

        exBox.addView(sectionTitle("这是什么"));
        exBox.addView(bodyText(whatItDoes(fullName, descr, catKey, subcat)));

        exBox.addView(sectionTitle("给谁用"));
        exBox.addView(bodyText(whoFor(catKey, groups)));

        exBox.addView(sectionTitle("能配什么客户端 / 软件"));
        exBox.addView(bodyText(clientsFor(catKey, fullName, topics)));

        exBox.addView(sectionTitle("国内能不能用"));
        exBox.addView(bodyText(Availability.reason(avail) + "\n"
                + sceneHint(avail, prefs.sceneCnOnly())));

        if (note != null && !note.isEmpty()) {
            exBox.addView(sectionTitle("README 摘要"));
            exBox.addView(bodyText(note));
        }
        explain.addView(exBox);
        content.addView(explain, cardLp());

        // 操作行
        GlassCard actions = card();
        LinearLayout actRow = new LinearLayout(this);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        actRow.setPadding(dp(14), dp(14), dp(14), dp(14));

        TextView open = pill("在浏览器打开", theme.chipOn, theme.chipOnText);
        open.setOnClickListener(v -> { Anim.pressUp(v); openUrl(); });
        actRow.addView(open, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView hide = pill("不感兴趣", theme.chipBg, theme.text);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.leftMargin = dp(8);
        hide.setLayoutParams(hlp);
        hide.setOnClickListener(v -> { Anim.pressUp(v); hideIt(); });
        actRow.addView(hide);

        actions.addView(actRow);
        content.addView(actions, cardLp());

        // README
        GlassCard mdCard = card();
        LinearLayout mdBox = new LinearLayout(this);
        mdBox.setOrientation(LinearLayout.VERTICAL);
        mdBox.setPadding(dp(16), dp(15), dp(16), dp(18));
        mdBox.addView(sectionTitle("README"));

        readmeState = new TextView(this);
        readmeState.setText("点下面按钮加载完整说明");
        readmeState.setTextSize(12f);
        readmeState.setTextColor(theme.textDim);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        mdBox.addView(readmeState, slp);

        TextView load = pill("加载 README", theme.accent, 0xFFFFFFFF);
        loadBtn = load;
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(10);
        llp.gravity = Gravity.START;
        load.setLayoutParams(llp);
        load.setOnClickListener(v -> { Anim.pressUp(v); loadReadme(); });
        mdBox.addView(load);

        readmeBox = new LinearLayout(this);
        readmeBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        mdBox.addView(readmeBox, rlp);

        mdCard.addView(mdBox);
        content.addView(mdCard, cardLp());

        Theme.keepImmersive(getWindow());
        setContentView(root);
    }

    // ---------- 文案生成 ----------

    private String whatItDoes(String fullName, String descr, String catKey, String subcat) {
        StringBuilder sb = new StringBuilder();
        sb.append("归类到「").append(Classifier.label(catKey)).append("」，细分是「")
                .append(subcat).append("」。\n");
        sb.append(Classifier.whatOf(catKey)).append("。\n");
        if (descr != null && !descr.trim().isEmpty()) {
            sb.append("\n官方简介原文：").append(descr.trim());
        } else {
            sb.append("\n作者没写简介，从这个仓库的名字和标签看，用途就是上面这条。");
        }
        return sb.toString();
    }

    private String whoFor(String catKey, String groups) {
        String g = groups == null ? "" : groups;
        StringBuilder sb = new StringBuilder();
        switch (catKey == null ? "" : catKey) {
            case "mobile-re":
                sb.append("给做安卓逆向、想拆 APK、抓接口、做 Hook 的人。");
                break;
            case "reverse-eng":
                sb.append("给搞二进制逆向、要恢复符号和看调用链的人。");
                break;
            case "crack-tool":
                sb.append("给做授权分析、脱壳、内存补丁的人。");
                break;
            case "ai-pentest":
                sb.append("给做渗透测试、红队、漏洞验证的安全人员。");
                break;
            case "crawler":
                sb.append("给需要批量拿网页数据、做数据采集的人。");
                break;
            case "llm-gateway":
                sb.append("给手里有好几个模型接口、想合成一个入口的人。");
                break;
            case "mcp-server":
                sb.append("给想给 AI 加外部工具能力、接自建服务的人。");
                break;
            case "claude-skill":
                sb.append("给用 Claude Code / CLI 编码代理、想装现成技能包的人。");
                break;
            case "rag":
                sb.append("给要做私有知识库问答、让模型先查资料再答的人。");
                break;
            case "image-gen":
                sb.append("给要做文生图、搭生图工作流的人。");
                break;
            case "audio-tts":
                sb.append("给要做配音、音色克隆、语音合成的人。");
                break;
            case "asr":
                sb.append("给要做语音转文字、自动字幕的人。");
                break;
            case "workflow":
                sb.append("给想把多个服务串成自动化流程的人。");
                break;
            case "ocr":
                sb.append("给要批量解析 PDF、图片转结构化文字的人。");
                break;
            case "vm":
                sb.append("给要在本机跑别的系统、做多开隔离的人。");
                break;
            case "proxy-vpn":
                sb.append("给要把内网服务暴露出去、做流量转发的人。");
                break;
            case "quant":
                sb.append("给做量化回测、行情接入、策略验证的人。");
                break;
            case "uncensored-model":
                sb.append("给要本地跑无审查模型、自己改模型倾向的人。");
                break;
            case "prompt-collection":
                sb.append("给要现成提示词、想抄别人系统提示词的人。");
                break;
            case "ai-ide":
                sb.append("给想把 AI 接进编辑器、让 AI 直接改代码的人。");
                break;
            default:
                sb.append("给在这个方向上有具体活要干的人；");
                sb.append("不熟这个方向的话，先看下面的 README 再决定要不要动手。");
        }
        if (g.contains("破甲") || g.contains("提示词")) {
            sb.append("\n抓取来源标记在「").append(g).append("」分组下。");
        }
        return sb.toString();
    }

    private String clientsFor(String catKey, String fullName, String topics) {
        String hay = (fullName + " " + (topics == null ? "" : topics)).toLowerCase();
        switch (catKey == null ? "" : catKey) {
            case "mcp-server":
                if (hay.contains("claude")) return "Claude Desktop、Claude Code、Cline、Cursor 里都能挂。";
                if (hay.contains("vscode")) return "VS Code 里的 Copilot / Cline / Continue 插件。";
                return "任何支持 MCP 协议的客户端：Claude Desktop、Cursor、Cline、Continue、自建 Agent。";
            case "claude-skill":
                return "Claude Code、Cursor、以及兼容 SKILL.md 的 CLI 代理。";
            case "ai-ide":
                return "VS Code、JetBrains 系列，或终端里直接跑。";
            case "llm-gateway":
                return "任何 OpenAI 兼容客户端：ChatBox、LobeChat、NextChat、Cherry Studio、自建前端。";
            case "chat-ui":
                return "浏览器直接开，或打包成桌面 / 手机壳。";
            case "mobile-re":
                return "配合 Frida、jadx、apktool、IDA、adb，在电脑或带 root 的手机上跑。";
            case "reverse-eng":
                return "IDA Pro、Ghidra、radare2、x64dbg 等逆向工具链。";
            case "crawler":
                return "独立命令行工具，或作为库接进你自己的 Python / Node 项目。";
            case "rag":
                return "配 Ollama、vLLM 或任意 OpenAI 兼容接口，前端常见 Dify、FastGPT、LobeChat。";
            case "image-gen":
                return "ComfyUI、Stable Diffusion WebUI，或独立推理脚本。";
            case "asr":
                return "命令行、Python 库，或接进剪映类字幕流程。";
            case "ocr":
                return "命令行批处理，或作为库接进文档处理流水线。";
            case "uncensored-model":
                return "Ollama、llama.cpp、LM Studio、vLLM 加载权重后直接用。";
            default:
                return "按 README 里的安装方式接进你自己的环境；多数是命令行或 Python 库。";
        }
    }

    private String sceneHint(String avail, boolean cnOnly) {
        if (Availability.OK.equals(avail)) {
            return "你的场景开关打开时，这类会优先排前面。";
        }
        if (Availability.BLOCK.equals(avail)) {
            return cnOnly
                    ? "你开了「只留国内可用」，这条默认不出现在列表里。"
                    : "你没开场景过滤，所以它还在列表里，但要有境外服务才能跑通。";
        }
        return "能不能用得看具体那一步依赖什么，README 里会写。";
    }

    // ---------- 交互 ----------

    private void toggleFav() {
        fav = !fav;
        db.setFav(fullName, fav);
        refreshFavBtn();
        Toast.makeText(this, fav ? "已收藏" : "已取消收藏", Toast.LENGTH_SHORT).show();
    }

    private void refreshFavBtn() {
        if (favBtn == null) return;
        favBtn.setText(fav ? "已收藏" : "收藏");
        favBtn.setTextColor(fav ? 0xFFFFFFFF : theme.text);
        GradientDrawable g = new GradientDrawable();
        g.setColor(fav ? theme.chipOn : theme.chipBg);
        g.setCornerRadius(dp(20));
        favBtn.setBackground(g);
    }

    private void copyLink() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText("repo", repoUrl));
        Toast.makeText(this, "链接已复制", Toast.LENGTH_SHORT).show();
    }

    private void openUrl() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl)));
        } catch (Exception e) {
            Toast.makeText(this, "没有可用的浏览器", Toast.LENGTH_SHORT).show();
        }
    }

    private void hideIt() {
        db.setHidden(fullName, true);
        Toast.makeText(this, "已从列表移除，设置页能恢复", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void loadReadme() {
        if (loadingReadme) return;
        loadingReadme = true;
        if (loadBtn != null) {
            loadBtn.setEnabled(false);
            loadBtn.setText("读取中…");
        }
        readmeState.setText("正在读取…");
        new Thread(() -> {
            try {
                Fetcher f = new Fetcher(db, prefs);
                String md = f.readme(fullName);
                runOnUiThread(() -> {
                    if (md == null || md.trim().isEmpty()) {
                        readmeState.setText("这个仓库没有 README，或读取失败");
                        return;
                    }
                    readmeState.setText("共 " + md.length() + " 字符");
                    readmeBox.removeAllViews();
                    new Md(this, theme, readmeBox).render(md);
                    // 顺手把摘要存下来，列表和下次进来直接用
                    db.setNote(fullName, Md.plain(md, 160));
                });
            } catch (Exception e) {
                runOnUiThread(() -> readmeState.setText("读取失败：" + e.getMessage()));
            } finally {
                runOnUiThread(() -> {
                    loadingReadme = false;
                    if (loadBtn != null) {
                        loadBtn.setEnabled(true);
                        loadBtn.setText("重新加载");
                    }
                });
            }
        }, "readme").start();
    }

    // ---------- 工具 ----------

    private GlassCard card() {
        GlassCard c = new GlassCard(this);
        c.config(theme.cardBg, theme.cardStroke, 0x11FFFFFF, dp(20), dp(1));
        c.setShadow(true);
        return c;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        return lp;
    }

    private TextView sectionTitle(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(12.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(theme.accent);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(13);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView bodyText(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(13f);
        tv.setTextColor(theme.text);
        tv.setLineSpacing(dp(4), 1.15f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(5);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView tag(String text, int bg, int fg) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(fg);
        tv.setPadding(dp(9), dp(4), dp(9), dp(4));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(9));
        tv.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView pill(String text, int bg, int fg) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12f);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(fg);
        tv.setPadding(dp(12), dp(7), dp(12), dp(7));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(20));
        tv.setBackground(g);
        return tv;
    }

    private String fmt(int n) {
        if (n >= 10000) return String.format(java.util.Locale.CHINA, "%.1f万", n / 10000.0);
        return String.valueOf(n);
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
