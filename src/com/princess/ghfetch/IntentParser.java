package com.princess.ghfetch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 把用户的一句大白话拆成 GitHub 搜索条件。
 *
 * 例：\"找个手机能跑的安卓逆向工具，要能脱壳，别给我要境外卡的\"
 *  → 关键词 [android reverse, unpack, frida]，倾向分类 移动端逆向，
 *    否定词 [境外卡]，并要求走国内可用性过滤。
 *
 * 纯本地规则，不联网、不耗额度；只有用户勾了「AI 细分」才把命中的类别名当子类。
 */
public class IntentParser {

    public static class Intent {
        /** 拼给 GitHub 搜索的查询串 */
        public final List<String> keywords = new ArrayList<>();
        /** 命中的 Classifier 分类 key，按得分排序 */
        public final List<String> cats = new ArrayList<>();
        /** 用户明确说不要的词 */
        public final List<String> negatives = new ArrayList<>();
        /** 是否要求国内可用 */
        public boolean wantCn = false;
        /** 是否表达了「能自己部署 / 开源可跑」 */
        public boolean wantSelfHost = false;
        /** 整理后的一句中文回执，让用户确认 AI 没理解歪 */
        public String echo = "";

        public boolean isEmpty() {
            return keywords.isEmpty() && cats.isEmpty();
        }
    }

    /**
     * 口语 → 检索词 → 分类 key。左边是用户可能说的，中间是 GitHub 上真能搜到的，
     * 右边直接给出该词所属分类，免得再靠反查猜。
     */
    private static final String[][] DICT = {
            {"脱壳", "unpack", "android unpack", "mobile-re"},
            {"逆向", "reverse engineering", "", "reverse-eng"},
            {"反编译", "decompiler", "", "reverse-eng"},
            {"安卓", "android", "", "mobile-re"},
            {"手机", "android", "", "mobile-re"},
            {"抓包", "packet capture", "mitmproxy", "mobile-re"},
            {"外挂", "game cheat", "", ""},
            {"破解", "crack", "keygen", "crack-tool"},
            {"注册机", "keygen", "", "crack-tool"},
            {"卡密", "license", "activation", "crack-tool"},
            {"注入", "inject", "", ""},
            {"内存", "memory", "", ""},
            {"越狱", "jailbreak", "", "jailbreak-prompt"},
            {"破甲", "jailbreak", "uncensored", "uncensored-model"},
            {"无审查", "uncensored", "", "uncensored-model"},
            {"提示词", "prompt", "", "prompt-collection"},
            {"系统提示词", "system prompt", "", "prompt-leak"},
            {"技能", "skill", "agent skill", "claude-skill"},
            {"插件", "plugin", "", "claude-skill"},
            {"代理", "proxy", "", "proxy-vpn"},
            {"反代", "llm gateway", "openai proxy", "llm-gateway"},
            {"中转", "llm gateway", "", "llm-gateway"},
            {"网关", "gateway", "", "llm-gateway"},
            {"爬虫", "crawler", "scraper", "crawler"},
            {"抓取", "scraper", "crawler", "crawler"},
            {"采集", "scraper", "", "crawler"},
            {"渗透", "pentest", "penetration testing", "ai-pentest"},
            {"漏扫", "vulnerability scanner", "", "ai-pentest"},
            {"免杀", "av bypass", "edr bypass", ""},
            {"样本分析", "malware analysis", "", ""},
            {"语音合成", "tts", "text to speech", "audio-tts"},
            {"配音", "tts", "", "audio-tts"},
            {"语音识别", "asr", "whisper", "asr"},
            {"字幕", "subtitle", "whisper", "asr"},
            {"生图", "text to image", "stable diffusion", "image-gen"},
            {"画图", "image generation", "", "image-gen"},
            {"视频生成", "text to video", "", "video-gen"},
            {"知识库", "rag", "retrieval augmented", "rag"},
            {"问答", "rag", "", "rag"},
            {"检索", "rag", "vector database", "rag"},
            {"微调", "fine-tuning", "lora", "finetune"},
            {"量化", "quantization", "gguf", "gguf-tool"},
            {"部署", "inference", "serving", "deploy-accel"},
            {"加速", "inference acceleration", "", "deploy-accel"},
            {"聊天", "chat ui", "chatbot", "chat-ui"},
            {"前端", "webui", "", "chat-ui"},
            {"工作流", "workflow automation", "", "workflow"},
            {"自动化", "automation", "", "workflow"},
            {"量化交易", "quantitative trading", "", "quant"},
            {"股票", "stock", "trading", "quant"},
            {"行情", "market data", "", "quant"},
            {"虚拟", "virtual machine", "emulator", "vm"},
            {"模拟器", "emulator", "", "vm"},
            {"多开", "multi instance", "", "vm"},
            {"固件", "firmware", "", "hardware-firmware"},
            {"刷机", "flash", "bootloader", "hardware-firmware"},
            {"路由", "router", "openwrt", "hardware-firmware"},
            {"内网穿透", "tunnel", "frp", "proxy-vpn"},
            {"文档", "document parsing", "ocr", "ocr"},
            {"识别", "ocr", "", "ocr"},
            {"评测", "benchmark", "evaluation", "eval-bench"},
            {"编码助手", "ai coding assistant", "code assistant", "ai-ide"},
            {"编辑器", "vscode extension", "", "ai-ide"},
            {"智能体", "ai agent", "multi-agent", "agent-framework"},
            {"多智能体", "multi-agent", "agent framework", "agent-framework"},
            {"浏览器", "browser automation", "browser agent", "browser-agent"},
            {"模型安全", "llm security", "prompt injection", "llm-security"},
            {"推理引擎", "inference engine", "llm serving", "llm-runtime"},
    };

    /** 每个分类的补充检索词，让结果更贴分类而不是只靠原词。 */
    private static final Map<String, String[]> CAT_QUERY = new LinkedHashMap<>();

    static {
        CAT_QUERY.put("mobile-re", new String[]{"android reverse", "frida", "apk"});
        CAT_QUERY.put("reverse-eng", new String[]{"reverse engineering", "decompiler"});
        CAT_QUERY.put("crack-tool", new String[]{"keygen", "crackme"});
        CAT_QUERY.put("ai-pentest", new String[]{"pentest", "red team"});
        CAT_QUERY.put("crawler", new String[]{"crawler", "scraper"});
        CAT_QUERY.put("llm-gateway", new String[]{"llm gateway", "one-api"});
        CAT_QUERY.put("mcp-server", new String[]{"mcp server"});
        CAT_QUERY.put("claude-skill", new String[]{"agent skill", "claude code"});
        CAT_QUERY.put("rag", new String[]{"rag", "vector database"});
        CAT_QUERY.put("image-gen", new String[]{"stable diffusion", "comfyui"});
        CAT_QUERY.put("audio-tts", new String[]{"tts", "voice clone"});
        CAT_QUERY.put("asr", new String[]{"whisper", "speech recognition"});
        CAT_QUERY.put("workflow", new String[]{"workflow automation"});
        CAT_QUERY.put("ocr", new String[]{"ocr", "document parsing"});
        CAT_QUERY.put("vm", new String[]{"emulator", "qemu"});
        CAT_QUERY.put("proxy-vpn", new String[]{"tunnel", "frp"});
        CAT_QUERY.put("quant", new String[]{"quantitative trading"});
        CAT_QUERY.put("uncensored-model", new String[]{"uncensored", "abliteration"});
        CAT_QUERY.put("prompt-collection", new String[]{"awesome prompts"});
        CAT_QUERY.put("ai-ide", new String[]{"ai coding", "code assistant"});
        CAT_QUERY.put("finetune", new String[]{"lora", "fine-tuning"});
        CAT_QUERY.put("gguf-tool", new String[]{"gguf", "quantization"});
        CAT_QUERY.put("deploy-accel", new String[]{"inference", "onnx"});
        CAT_QUERY.put("chat-ui", new String[]{"chat ui", "webui"});
        CAT_QUERY.put("browser-agent", new String[]{"browser automation"});
        CAT_QUERY.put("hardware-firmware", new String[]{"firmware"});
    }

    private static final String[] NEG_MARK = {"不要", "别给", "别要", "排除", "除了", "去掉", "不需要", "不用"};

    // 场景词典：出现这些词就说明这条仓库对国内用户不可用
    private static final String[] BLOCK_HINTS = {
            "claude", "anthropic", "openai", "chatgpt", "gpt-4", "gemini api",
            "境外信用卡", "信用卡", "海外手机号", "手机号验证", "stripe"
    };

    /** 主入口：一句话 → 结构化意图。 */
    public static Intent parse(String text) {
        Intent it = new Intent();
        if (text == null) {
            return it;
        }
        String raw = text.trim();
        if (raw.isEmpty()) {
            return it;
        }
        String lower = raw.toLowerCase();

        // 1) 先切掉否定段，避免「别给我要境外卡的」这种被当成正向需求
        String positive = raw;
        for (String mark : NEG_MARK) {
            int idx = positive.indexOf(mark);
            if (idx >= 0) {
                String negPart = positive.substring(idx + mark.length()).trim();
                positive = positive.substring(0, idx).trim();
                collectNegatives(it, negPart);
                break;
            }
        }

        // 2) 词典命中
        Set<String> kws = new LinkedHashSet<>();
        Map<String, Integer> catScore = new LinkedHashMap<>();
        String pl = positive.toLowerCase();

        for (String[] row : DICT) {
            if (pl.contains(row[0].toLowerCase())) {
                for (int i = 1; i <= 2; i++) {
                    if (row[i] != null && !row[i].isEmpty()) kws.add(row[i]);
                }
                String cat = row[3];
                if (cat != null && !cat.isEmpty()) {
                    Integer old = catScore.get(cat);
                    catScore.put(cat, old == null ? 2 : old + 2);
                }
            }
        }

        // 3) 直接命中的分类名（用户会说「MCP 相关」「逆向的」）
        for (Classifier.Cat c : Classifier.all()) {
            if (pl.contains(c.name.toLowerCase()) || pl.contains(c.key)) {
                Integer old = catScore.get(c.key);
                catScore.put(c.key, old == null ? 3 : old + 3);
            }
        }

        // 4) 没命中任何东西就把原句整段当关键词，别丢用户输入
        if (kws.isEmpty() && catScore.isEmpty()) {
            kws.add(raw);
        }

        it.cats.addAll(sortByScore(catScore));

        // 5) 给最高的两个分类补充检索词
        int added = 0;
        for (String cat : it.cats) {
            String[] extra = CAT_QUERY.get(cat);
            if (extra == null) continue;
            for (String e : extra) kws.add(e);
            if (++added >= 2) break;
        }

        it.keywords.addAll(kws);

        // 6) 场景信号
        it.wantCn = pl.contains("国内") || pl.contains("能直连") || pl.contains("不用翻")
                || pl.contains("不翻墙") || pl.contains("国产") || pl.contains("免注册");
        it.wantSelfHost = pl.contains("自己部署") || pl.contains("自建") || pl.contains("本地跑")
                || pl.contains("离线") || pl.contains("开源");
        if (it.wantCn) {
            for (String h : new String[]{"境外卡", "信用卡", "手机号", "翻墙", "vpn"}) {
                if (!it.negatives.contains(h)) it.negatives.add(h);
            }
        }

        it.echo = buildEcho(it, raw);
        return it;
    }

    /**
     * 把否定段拆成具体名词。
     * "别给我要境外卡的" 要先划掉"要/给/我"这类虚词，只留"境外卡"。
     */
    private static void collectNegatives(Intent it, String negPart) {
        if (negPart == null || negPart.isEmpty()) return;
        String s = negPart.replaceAll("[要给让我都你他她它的了吧呢啊呀]+", " ");
        String[] parts = s.split("[，,、。\\s]+");
        for (String p : parts) {
            String t = p.trim();
            if (t.length() >= 2 && t.length() <= 12 && it.negatives.size() < 8) {
                if (!it.negatives.contains(t)) it.negatives.add(t);
            }
        }
    }

    private static List<String> sortByScore(Map<String, Integer> score) {
        List<String> keys = new ArrayList<>(score.keySet());
        keys.sort((a, b) -> Integer.compare(score.get(b), score.get(a)));
        return keys;
    }

    /** 回执：让用户一眼看出 AI 把你的话拆成了什么。 */
    private static String buildEcho(Intent it, String raw) {
        StringBuilder sb = new StringBuilder();
        if (!it.cats.isEmpty()) {
            sb.append("细分：");
            for (int i = 0; i < Math.min(3, it.cats.size()); i++) {
                if (i > 0) sb.append(" / ");
                sb.append(Classifier.label(it.cats.get(i)));
            }
        } else {
            sb.append("细分：未命中已知分类，按原句搜");
        }
        sb.append("\n检索词：");
        int n = 0;
        for (String k : it.keywords) {
            if (n++ >= 6) break;
            if (n > 1) sb.append("、");
            sb.append(k);
        }
        if (it.wantCn) sb.append("\n场景：只留国内可直连");
        if (it.wantSelfHost) sb.append("\n场景：可自己部署 / 离线");
        if (!it.negatives.isEmpty()) {
            sb.append("\n已排除：");
            sb.append(join(it.negatives, " "));
        }
        return sb.toString();
    }

    private static String join(List<String> list, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    /** 描述级命中判定：给一档筛选用的快速打分，0 表示完全不相关。 */
    public static int quickScore(String descr, String topics, Intent it) {
        if (it == null || it.isEmpty()) return 1;
        String hay = ((descr == null ? "" : descr) + " "
                + (topics == null ? "" : topics)).toLowerCase();

        int score = 0;
        for (String k : it.keywords) {
            if (k.length() < 2) continue;
            if (hay.contains(k.toLowerCase())) score += 3;
        }
        for (String cat : it.cats) {
            String[] extra = CAT_QUERY.get(cat);
            if (extra == null) continue;
            for (String e : extra) {
                if (hay.contains(e.toLowerCase())) {
                    score += 2;
                    break;
                }
            }
        }
        // 否定词命中直接判死，省得后面还去读 README
        for (String n : it.negatives) {
            if (n.length() >= 2 && hay.contains(n.toLowerCase())) {
                String why = n.toLowerCase();
                if (!isSceneNeg(why)) return -1;
            }
        }
        return score;
    }

    /** 场景词（境外卡、翻墙）由 Availability 处理，不当描述命中。 */
    private static boolean isSceneNeg(String w) {
        for (String h : BLOCK_HINTS) {
            if (h.contains(w) || w.contains(h)) return true;
        }
        return w.equals("翻墙") || w.equals("vpn") || w.equals("境外卡")
                || w.equals("信用卡") || w.equals("手机号");
    }
}
