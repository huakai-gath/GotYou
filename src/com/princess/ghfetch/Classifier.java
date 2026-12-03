package com.princess.ghfetch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 规则归类：name > desc > topics，topics 层要求至少 2 个命中。 */
public class Classifier {

    public static class Cat {
        public final String key, name, what;
        public Cat(String k, String n, String w) {
            key = k; name = n; what = w;
        }
    }

    private static final Map<String, Cat> CATS = new LinkedHashMap<>();
    private static final Map<String, String[]> NAME_RULES = new LinkedHashMap<>();
    private static final Map<String, String[]> DESC_RULES = new LinkedHashMap<>();
    private static final Map<String, String[]> TOPIC_RULES = new LinkedHashMap<>();

    private static void add(String key, String name, String what,
                            String[] nameKw, String[] descKw, String[] topicKw) {
        CATS.put(key, new Cat(key, name, what));
        if (nameKw != null) NAME_RULES.put(key, nameKw);
        if (descKw != null) DESC_RULES.put(key, descKw);
        if (topicKw != null) TOPIC_RULES.put(key, topicKw);
    }

    static {
        add("ai-pentest", "AI 渗透测试", "让 AI 自己跑渗透流程",
                new String[]{"pentest", "exploit", "vuln"},
                new String[]{"penetration test", "渗透测试", "漏洞扫描", "red team", "红队"},
                new String[]{"penetration-testing", "red-team", "security-tools"});
        add("reverse-eng", "逆向 / 二进制分析", "拆二进制、恢复符号、看调用链",
                new String[]{"ghidra", "ida", "radare", "disasm", "decompil"},
                new String[]{"reverse engineering", "disassembly", "decompiler", "逆向", "反编译"},
                new String[]{"reverse-engineering", "ghidra", "ida-plugin", "decompiler", "binary-analysis"});
        add("crack-tool", "破解 / 脱壳 / 注册机", "拆授权、脱壳、内存补丁",
                new String[]{"crack", "keygen", "unpack"},
                new String[]{"keygen", "crackme", "注册机", "授权", "patch", "脱壳"},
                new String[]{"crackme", "keygen", "reverse-engineering"});
        add("mobile-re", "移动端逆向", "APK / iOS 拆包与 Hook",
                new String[]{"frida", "apktool", "jadx"},
                new String[]{"apk", "frida", "xposed", "ssl pinning", "il2cpp", "android reverse"},
                new String[]{"frida", "android-reverse", "apk-analysis", "unity-il2cpp", "xposed"});
        add("prompt-leak", "系统提示词泄露", "把各家 AI 的隐藏提示词扒出来",
                new String[]{"prompt-leak", "system-prompt"},
                new String[]{"system prompt", "system prompt leak", "提示词泄露"},
                new String[]{"system-prompts", "prompt-leak"});
        add("uncensored-model", "无审查模型", "把模型的拒答倾向去掉",
                new String[]{"abliterat", "uncensor"},
                new String[]{"uncensored", "abliteration", "decensored", "无审查", "去审查"},
                new String[]{"uncensored", "abliteration", "uncensored-llm", "decensored"});
        add("jailbreak-prompt", "破狱提示词", "专门绕开模型护栏的提示词",
                new String[]{"jailbreak"},
                new String[]{"jailbreak", "越狱", "破狱", "bypass filter"},
                new String[]{"jailbreak", "red-teaming"});
        add("llm-security", "LLM 安全审计", "查 AI 应用本身的安全漏洞",
                new String[]{"llm-security", "garak"},
                new String[]{"prompt injection", "llm security", "模型安全"},
                new String[]{"llm-security", "prompt-injection"});
        add("agent-framework", "Agent 框架", "搭多步自主任务的骨架",
                new String[]{"autogen", "langgraph", "crewai", "smolagents"},
                new String[]{"agent framework", "multi-agent", "智能体框架"},
                new String[]{"ai-agent", "agent-framework", "multi-agent"});
        add("claude-skill", "Claude Code 技能包", "给 Claude Code 装的插件",
                new String[]{"skill"},
                new String[]{"claude code skill", "agent skill", "skills for claude"},
                new String[]{"agent-skills", "claude-skills", "claude-code", "agents-md"});
        add("mcp-server", "MCP 服务端", "给 AI 接外部工具的标准接口",
                new String[]{"mcp-server", "mcp-"},
                new String[]{"model context protocol", "mcp server", "mcp"},
                new String[]{"mcp", "mcp-server", "mcp-client", "model-context-protocol"});
        add("chat-ui", "本地聊天前端", "给模型套一个网页界面",
                new String[]{"open-webui", "lobe-chat", "chatbox", "sillytavern"},
                new String[]{"chat interface", "chat ui", "web ui for llm"},
                new String[]{"chat-ui", "webui", "llm-ui"});
        add("llm-runtime", "推理引擎 / 模型服务", "把模型挂成可调用的服务",
                new String[]{"vllm", "ollama", "llama.cpp", "sglang", "text-generation"},
                new String[]{"inference engine", "llm serving", "推理"},
                new String[]{"inference", "llm-serving", "llama-cpp", "ollama"});
        add("gguf-tool", "GGUF 模型工具", "量化、转换、挑模型",
                new String[]{"gguf", "quantize"},
                new String[]{"gguf", "quantization", "量化"},
                new String[]{"gguf", "quantization"});
        add("finetune", "微调框架", "用自己的数据改模型",
                new String[]{"unsloth", "axolotl", "peft", "lora"},
                new String[]{"fine-tune", "finetune", "lora", "微调"},
                new String[]{"fine-tuning", "lora", "peft"});
        add("rag", "RAG 检索增强", "让 AI 先查资料再回答",
                new String[]{"ragflow", "llamaindex", "haystack"},
                new String[]{"retrieval augmented", "rag", "知识库"},
                new String[]{"rag", "retrieval-augmented-generation"});
        add("image-gen", "图像生成", "文生图、图生图",
                new String[]{"stable-diffusion", "comfyui", "sdxl", "flux"},
                new String[]{"text to image", "image generation", "生图", "文生图"},
                new String[]{"stable-diffusion", "text-to-image", "image-generation"});
        add("video-gen", "视频生成", "文字或图片转视频",
                new String[]{"videogen", "animate-diff"},
                new String[]{"text to video", "video generation", "视频生成"},
                new String[]{"text-to-video", "video-generation"});
        add("audio-tts", "语音合成", "文字转语音、克隆音色",
                new String[]{"tts", "cosyvoice", "gpt-sovits", "bark"},
                new String[]{"text to speech", "voice clone", "语音合成", "音色克隆"},
                new String[]{"tts", "text-to-speech", "voice-cloning"});
        add("asr", "语音识别", "把声音转成文字",
                new String[]{"whisper", "funasr", "asr"},
                new String[]{"speech recognition", "transcribe", "语音识别"},
                new String[]{"asr", "speech-recognition", "whisper"});
        add("workflow", "工作流自动化", "把服务和 AI 串成流程",
                new String[]{"n8n", "dify", "flowise", "coze"},
                new String[]{"workflow automation", "工作流"},
                new String[]{"workflow", "low-code", "automation"});
        add("crawler", "爬虫 / 网页抓取", "把网页变成能吃的干净数据",
                new String[]{"crawl", "scrap", "spider", "crawler"},
                new String[]{"crawler", "scraper", "web scraping", "爬虫", "抓取"},
                new String[]{"crawler", "web-scraping", "scraper", "spider", "playwright", "browser-automation"});
        add("prompt-collection", "提示词合集", "现成的好用 prompt 库",
                new String[]{"awesome-prompts", "prompt-collection"},
                new String[]{"prompt collection", "awesome prompts", "提示词合集"},
                new String[]{"prompts", "prompt-engineering", "awesome-prompts"});
        add("tutorial", "教程 / 学习路线", "从零学 AI 的课程材料",
                new String[]{"tutorial", "course"},
                new String[]{"tutorial", "course", "learning path", "教程", "学习路线"},
                new String[]{"tutorial", "awesome", "learning"});
        add("awesome", "资源清单", "某一方向的仓库索引",
                new String[]{"awesome-"},
                new String[]{"awesome list", "curated list", "资源清单"},
                new String[]{"awesome", "awesome-list"});
        add("model-framework", "模型框架 / 权重库", "定义、托管、加载模型本身",
                new String[]{"transformers", "pytorch", "tensorflow"},
                new String[]{"deep learning framework", "model hub", "模型框架"},
                new String[]{"transformers", "pytorch", "deep-learning"});
        add("ai-ide", "AI 编码助手", "让 AI 直接改你的代码",
                new String[]{"cursor", "copilot", "aider", "cline", "continue"},
                new String[]{"ai coding", "code assistant", "编码助手"},
                new String[]{"ai-coding", "copilot", "code-generation"});
        add("llm-gateway", "模型网关 / 反代", "一个接口转发给所有模型",
                new String[]{"one-api", "new-api", "oneapi", "litellm", "openrouter"},
                new String[]{"api gateway", "llm gateway", "openai compatible", "反代", "中转"},
                new String[]{"llm-gateway", "api-gateway", "openai-proxy", "one-api", "new-api", "reverse-proxy"});
        add("eval-bench", "评测基准", "给模型打分排名",
                new String[]{"benchmark", "eval"},
                new String[]{"benchmark", "evaluation", "评测", "基准"},
                new String[]{"benchmark", "evaluation", "llm-evaluation"});
        add("embedding", "向量检索", "语义搜索的底座",
                new String[]{"faiss", "milvus", "qdrant", "chroma", "weaviate"},
                new String[]{"vector database", "embedding", "向量检索"},
                new String[]{"vector-database", "embedding", "semantic-search"});
        add("ocr", "文档解析 / OCR", "把 PDF 图片变成结构化文字",
                new String[]{"ocr", "paddleocr", "tesseract", "mineru"},
                new String[]{"ocr", "document parsing", "文档解析"},
                new String[]{"ocr", "document-parsing", "pdf"});
        add("browser-agent", "浏览器 Agent", "让 AI 自己操作网页",
                new String[]{"browser-use", "skyvern", "stagehand"},
                new String[]{"browser agent", "browser automation", "浏览器自动化"},
                new String[]{"browser-automation", "browser-agent", "playwright"});
        add("deploy-accel", "模型部署 / 加速", "把模型跑得更快、更省显存",
                new String[]{"tensorrt", "onnx", "ggml", "sglang"},
                new String[]{"inference acceleration", "模型加速", "部署"},
                new String[]{"inference", "acceleration", "onnx"});
        add("cv-model", "计算机视觉模型", "检测、分割、人脸识别",
                new String[]{"yolo", "opencv", "detectron", "sam"},
                new String[]{"object detection", "segmentation", "计算机视觉"},
                new String[]{"computer-vision", "object-detection", "image-segmentation"});
        add("ai-app", "AI 应用", "用大模型做具体产品功能的完整应用",
                new String[]{"chatbot", "ai-app"},
                new String[]{"ai application", "full stack ai", "ai 应用"},
                new String[]{"ai", "llm", "chatbot"});
        add("proxy-vpn", "内网穿透 / 代理工具", "把内网服务暴露到公网",
                new String[]{"frp", "ngrok", "v2ray", "clash", "trojan"},
                new String[]{"tunnel", "proxy", "内网穿透", "代理"},
                new String[]{"proxy", "tunnel", "vpn"});
        add("hardware-firmware", "硬件 / 固件", "硬件设备的固件魔改",
                new String[]{"firmware", "bootloader"},
                new String[]{"firmware", "固件", "bootloader"},
                new String[]{"firmware", "embedded"});
        add("vm", "虚拟机 / 模拟器", "在设备上跑别的系统",
                new String[]{"qemu", "virtualbox", "emulator"},
                new String[]{"virtual machine", "emulator", "虚拟机", "模拟器"},
                new String[]{"virtual-machine", "emulator", "qemu"});
        add("quant", "量化 / 金融", "用 AI 做行情分析",
                new String[]{"quant", "backtrader", "vnpy"},
                new String[]{"quantitative trading", "量化", "行情"},
                new String[]{"quantitative-finance", "trading", "stock"});
    }

    public static Cat get(String key) {
        return CATS.get(key);
    }

    public static List<Cat> all() {
        return new ArrayList<>(CATS.values());
    }

    /** 返回分类 key，null 表示未命中。 */
    public static String classify(String fullName, String descr,
                                  String topicsField, String groupsField) {
        String name = fullName == null ? "" : fullName.toLowerCase();
        String desc = descr == null ? "" : descr.toLowerCase();
        String topics = topicsField == null ? "" : topicsField.toLowerCase();
        String groups = groupsField == null ? "" : groupsField;

        // 1. 名称层：命中即定
        for (Map.Entry<String, String[]> e : NAME_RULES.entrySet()) {
            for (String kw : e.getValue()) {
                if (name.contains(kw)) return e.getKey();
            }
        }
        // 2. 描述层：命中即定
        for (Map.Entry<String, String[]> e : DESC_RULES.entrySet()) {
            for (String kw : e.getValue()) {
                if (desc.contains(kw.toLowerCase())) return e.getKey();
            }
        }
        // 3. topics 层：至少 2 个命中
        String best = null;
        int bestHit = 0;
        for (Map.Entry<String, String[]> e : TOPIC_RULES.entrySet()) {
            int hit = 0;
            for (String kw : e.getValue()) {
                if (topics.contains(kw.toLowerCase())) hit++;
            }
            if (hit > bestHit) {
                bestHit = hit;
                best = e.getKey();
            }
        }
        if (bestHit >= 2) return best;

        // 兜底：按抓取分组映射
        if (groups.contains("逆向")) return "reverse-eng";
        if (groups.contains("爬虫")) return "crawler";
        if (groups.contains("MCP")) return "mcp-server";
        if (groups.contains("反代")) return "llm-gateway";
        if (groups.contains("破甲")) return "uncensored-model";
        if (groups.contains("提示词")) return "prompt-collection";
        if (groups.contains("Skill")) return "claude-skill";
        if (groups.contains("CLI Agent")) return "ai-ide";
        return null;
    }

    /** 给 UI 用的中文说明，未命中返回"AI 相关工具"。 */
    public static String label(String key) {
        Cat c = CATS.get(key);
        return c == null ? "AI 相关工具" : c.name;
    }

    public static String whatOf(String key) {
        Cat c = CATS.get(key);
        return c == null ? "围绕大模型生态的辅助工具" : c.what;
    }

    /**
     * 反查：一个口语词该落到哪个分类。IntentParser 拆句时用。
     * 只查关键词表，不做全量分类，所以是 O(分类数)。
     */
    public static String classifyByKeyword(String word) {
        if (word == null || word.isEmpty()) return null;
        String w = word.toLowerCase();
        for (Map.Entry<String, String[]> e : NAME_RULES.entrySet()) {
            for (String kw : e.getValue()) {
                if (kw.length() >= 3 && (w.contains(kw) || kw.contains(w))) return e.getKey();
            }
        }
        for (Map.Entry<String, String[]> e : DESC_RULES.entrySet()) {
            for (String kw : e.getValue()) {
                if (kw.length() >= 3 && (w.contains(kw) || kw.contains(w))) return e.getKey();
            }
        }
        return null;
    }

    // ---------- 自动细分 ----------

    /** 子类：分类 key → 更细的中文小类，详情页与列表角标都显示这个。 */
    private static final Map<String, String[]> SUBCATS = new LinkedHashMap<>();

    static {
        SUBCATS.put("mobile-re", new String[]{"APK 拆包", "Frida Hook", "脱壳 / 加固", "静态分析"});
        SUBCATS.put("reverse-eng", new String[]{"反编译器", "调试器", "二进制补丁", "固件分析"});
        SUBCATS.put("crack-tool", new String[]{"注册机", "授权绕过", "试用重置", "补丁生成"});
        SUBCATS.put("ai-pentest", new String[]{"信息收集", "漏扫", "利用框架", "后渗透"});
        SUBCATS.put("crawler", new String[]{"静态抓取", "浏览器自动化", "反爬对抗", "数据清洗"});
        SUBCATS.put("llm-gateway", new String[]{"多模型聚合", "协议转换", "计费与限额", "负载均衡"});
        SUBCATS.put("mcp-server", new String[]{"工具型 Server", "数据源 Server", "客户端", "协议库"});
        SUBCATS.put("claude-skill", new String[]{"技能包", "提示词模板", "工作流脚本", "配置样例"});
        SUBCATS.put("rag", new String[]{"向量库", "文档切分", "检索编排", "知识库前端"});
        SUBCATS.put("image-gen", new String[]{"扩散模型", "工作流节点", "LoRA 训练", "推理加速"});
        SUBCATS.put("audio-tts", new String[]{"语音合成", "音色克隆", "语音转换", "配音工具"});
        SUBCATS.put("asr", new String[]{"流式识别", "离线识别", "字幕生成", "模型微调"});
        SUBCATS.put("workflow", new String[]{"可视化编排", "节点插件", "自托管", "定时触发"});
        SUBCATS.put("ocr", new String[]{"文档解析", "表格识别", "版面分析", "PDF 抽取"});
        SUBCATS.put("vm", new String[]{"系统模拟", "容器运行时", "兼容层", "多开"});
        SUBCATS.put("proxy-vpn", new String[]{"内网穿透", "代理客户端", "隧道协议", "流量分流"});
        SUBCATS.put("quant", new String[]{"回测框架", "行情接口", "策略引擎", "实盘对接"});
        SUBCATS.put("uncensored-model", new String[]{"权重发布", "abliteration", "微调方法", "推理配置"});
        SUBCATS.put("prompt-collection", new String[]{"系统提示词", "提示词库", "注入样本", "评测集"});
        SUBCATS.put("ai-ide", new String[]{"编辑器插件", "终端代理", "补全引擎", "代码检索"});
        SUBCATS.put("finetune", new String[]{"LoRA", "全参微调", "数据构造", "训练加速"});
        SUBCATS.put("gguf-tool", new String[]{"量化转换", "推理加载", "模型合并", "格式转换"});
        SUBCATS.put("deploy-accel", new String[]{"推理引擎", "算子优化", "显存优化", "服务封装"});
        SUBCATS.put("chat-ui", new String[]{"本地前端", "多模型切换", "角色扮演", "插件系统"});
        SUBCATS.put("browser-agent", new String[]{"浏览器驱动", "视觉定位", "任务编排", "录制回放"});
        SUBCATS.put("hardware-firmware", new String[]{"固件提取", "刷机工具", "驱动开发", "嵌入式"});
        SUBCATS.put("llm-security", new String[]{"越狱检测", "注入防御", "红队评测", "合规扫描"});
        SUBCATS.put("agent-framework", new String[]{"多智能体", "工具调用", "任务规划", "记忆模块"});
        SUBCATS.put("llm-runtime", new String[]{"本地推理", "批量服务", "量化加载", "多卡并行"});
        SUBCATS.put("ai-app", new String[]{"对话产品", "办公助手", "垂直场景", "全栈示例"});
    }

    /** 给一个仓库定子类：分类 + 名称/描述里出现的关键特征词。 */
    public static String subcat(String catKey, String fullName, String descr, String topics) {
        if (catKey == null) return "未细分";
        String[] subs = SUBCATS.get(catKey);
        if (subs == null) return label(catKey);

        String hay = ((fullName == null ? "" : fullName) + " "
                + (descr == null ? "" : descr) + " "
                + (topics == null ? "" : topics)).toLowerCase();

        String[][] hint = SUB_HINTS.get(catKey);
        if (hint != null) {
            for (int i = 0; i < hint.length && i < subs.length; i++) {
                for (String h : hint[i]) {
                    if (hay.contains(h)) return subs[i];
                }
            }
        }
        return subs[0];
    }

    /** 子类判定特征词，与 SUBCATS 下标一一对应。 */
    private static final Map<String, String[][]> SUB_HINTS = new LinkedHashMap<>();

    static {
        SUB_HINTS.put("mobile-re", new String[][]{
                {"apk", "jadx", "apktool"}, {"frida", "hook", "xposed"},
                {"unpack", "packer", "脱壳"}, {"static", "analysis"}});
        SUB_HINTS.put("reverse-eng", new String[][]{
                {"decompil", "ghidra", "ida"}, {"debug", "gdb", "x64dbg"},
                {"patch", "binary"}, {"firmware", "uefi"}});
        SUB_HINTS.put("crack-tool", new String[][]{
                {"keygen"}, {"bypass", "license", "activation"},
                {"trial", "reset"}, {"patch"}});
        SUB_HINTS.put("crawler", new String[][]{
                {"scrap", "crawl", "spider"}, {"playwright", "selenium", "puppeteer"},
                {"anti-bot", "stealth", "cloudflare"}, {"pipeline", "clean", "parse"}});
        SUB_HINTS.put("llm-gateway", new String[][]{
                {"aggregat", "multi", "router"}, {"openai", "compatible", "protocol"},
                {"billing", "quota", "rate"}, {"load", "balance"}});
        SUB_HINTS.put("mcp-server", new String[][]{
                {"tool", "browser", "shell"}, {"database", "file", "search"},
                {"client", "host"}, {"protocol", "sdk"}});
        SUB_HINTS.put("rag", new String[][]{
                {"vector", "faiss", "milvus", "qdrant"}, {"chunk", "split", "ingest"},
                {"retriev", "graph", "pipeline"}, {"ui", "chat", "web"}});
        SUB_HINTS.put("image-gen", new String[][]{
                {"diffusion", "sdxl", "flux"}, {"comfy", "node", "workflow"},
                {"lora", "train"}, {"accelerat", "onnx", "tensorrt"}});
        SUB_HINTS.put("audio-tts", new String[][]{
                {"tts", "speech synthesis"}, {"voice clon", "sovits", "clone"},
                {"voice conversion", "vc"}, {"dub", "subtitle", "配音"}});
        SUB_HINTS.put("asr", new String[][]{
                {"stream", "realtime"}, {"offline", "local", "onnx"},
                {"subtitle", "srt"}, {"finetun", "whisper"}});
        SUB_HINTS.put("workflow", new String[][]{
                {"visual", "node", "canvas"}, {"plugin", "node", "integration"},
                {"self-host", "docker"}, {"cron", "trigger", "schedule"}});
        SUB_HINTS.put("ocr", new String[][]{
                {"document", "pdf", "parse"}, {"table", "excel"},
                {"layout", "detect"}, {"extract", "pdf"}});
        SUB_HINTS.put("vm", new String[][]{
                {"emulat", "qemu"}, {"docker", "container"},
                {"compat", "wine"}, {"multi", "clone"}});
        SUB_HINTS.put("proxy-vpn", new String[][]{
                {"tunnel", "frp", "ngrok"}, {"client", "clash", "v2ray"},
                {"tun", "wireguard", "protocol"}, {"route", "rule", "分流"}});
        SUB_HINTS.put("quant", new String[][]{
                {"backtest"}, {"market", "data", "行情"},
                {"strategy", "engine"}, {"trade", "broker"}});
        SUB_HINTS.put("uncensored-model", new String[][]{
                {"weight", "model"}, {"abliterat"},
                {"finetun", "lora"}, {"gguf", "inference"}});
        SUB_HINTS.put("prompt-collection", new String[][]{
                {"system prompt", "system-prompt"}, {"prompt", "collection"},
                {"injection", "jailbreak"}, {"eval", "benchmark"}});
        SUB_HINTS.put("ai-ide", new String[][]{
                {"vscode", "extension", "plugin", "jetbrains"}, {"cli", "terminal", "agent"},
                {"completion", "copilot"}, {"index", "retriev", "context"}});
        SUB_HINTS.put("finetune", new String[][]{
                {"lora", "qlora"}, {"full", "pretrain"},
                {"dataset", "data"}, {"accelerat", "deepspeed"}});
        SUB_HINTS.put("gguf-tool", new String[][]{
                {"quant", "convert"}, {"load", "run", "inference"},
                {"merge"}, {"format", "convert"}});
        SUB_HINTS.put("deploy-accel", new String[][]{
                {"vllm", "sglang", "engine"}, {"kernel", "cuda", "operator"},
                {"memory", "vram", "quant"}, {"server", "api", "serving"}});
        SUB_HINTS.put("chat-ui", new String[][]{
                {"webui", "local", "frontend"}, {"multi", "provider", "switch"},
                {"roleplay", "character"}, {"plugin", "extension"}});
        SUB_HINTS.put("browser-agent", new String[][]{
                {"playwright", "selenium", "driver"}, {"vision", "screenshot", "visual"},
                {"task", "plan", "agent"}, {"record", "replay"}});
        SUB_HINTS.put("hardware-firmware", new String[][]{
                {"extract", "binwalk", "dump"}, {"flash", "bootloader", "刷机"},
                {"driver", "kernel"}, {"embedded", "mcu", "uart"}});
        SUB_HINTS.put("llm-security", new String[][]{
                {"jailbreak", "bypass"}, {"injection", "defense"},
                {"red team", "eval"}, {"scan", "audit", "compliance"}});
        SUB_HINTS.put("agent-framework", new String[][]{
                {"multi-agent", "multi agent"}, {"tool", "function call"},
                {"plan", "reason"}, {"memory", "context"}});
        SUB_HINTS.put("llm-runtime", new String[][]{
                {"local", "llama.cpp", "ollama"}, {"serving", "batch"},
                {"quant", "gguf"}, {"gpu", "tensor"}});
        SUB_HINTS.put("ai-app", new String[][]{
                {"chat", "assistant"}, {"office", "productivity"},
                {"vertical", "industry"}, {"full-stack", "next", "react"}});
    }
}
