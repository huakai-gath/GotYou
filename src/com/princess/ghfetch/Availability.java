package com.princess.ghfetch;

import java.util.Locale;

/**
 * 国内可用性判定：判断一个仓库「像不像国内用户真能用」。
 *
 * 判定只看公开元数据（名称、简介、topics、语言），不发请求，所以零额度消耗。
 * 分四档：
 *   ok      完全自包含、能直连或能本地跑
 *   partial 核心能用，但某项依赖要境外账号 / 境外卡
 *   block   必须境外服务，国内基本用不了（例如只支持 Claude API 的工具）
 *   unknown 信息不够判断
 */
public class Availability {

    public static final String OK = "ok";
    public static final String PARTIAL = "partial";
    public static final String BLOCK = "block";
    public static final String UNKNOWN = "unknown";

    /** 必须境外服务才能用的强信号。 */
    private static final String[] HARD = {
            "claude api", "anthropic api", "openai api", "gpt-4 api", "chatgpt plus",
            "requires openai", "requires anthropic", "gemini api key",
            "stripe subscription", "paid api key only"
    };

    /** 主推境外平台，但可能有替代路线的信号。 */
    private static final String[] SOFT = {
            "claude", "anthropic", "openai", "chatgpt", "gpt-4", "gpt-3", "gemini",
            "dall-e", "midjourney", "openrouter", "hugging face inference",
            "langsmith", "vercel ai", "replicate"
    };

    /** 明显能本地/自托管，权重最高，出现就往上抬一档。 */
    private static final String[] LOCAL = {
            "self-host", "selfhost", "local", "offline", "docker", "ollama",
            "llama.cpp", "gguf", "onnx", "cpu", "own api key", "openai compatible",
            "openai-compatible", "兼容", "本地", "离线", "自建"
    };

    /** 国内生态直接命中就是能用。 */
    private static final String[] CN_ECO = {
            "通义", "qwen", "deepseek", "智谱", "glm", "文心", "ernie", "kimi",
            "moonshot", "baichuan", "internlm", "minimax", "stepfun", "阶跃",
            "modelscope", "魔搭", "one-api", "new-api", "fastgpt", "dify"
    };

    public static String judge(String fullName, String descr, String topics, String lang) {
        String hay = ((fullName == null ? "" : fullName) + " "
                + (descr == null ? "" : descr) + " "
                + (topics == null ? "" : topics)).toLowerCase(Locale.ROOT);

        if (hay.trim().isEmpty()) return UNKNOWN;

        int cn = count(hay, CN_ECO);
        int local = count(hay, LOCAL);
        int hard = count(hay, HARD);
        int soft = count(hay, SOFT);

        if (hard > 0 && cn == 0 && local == 0) return BLOCK;
        if (cn > 0) return OK;
        if (local >= 2) return OK;
        if (local == 1 && soft == 0) return OK;
        if (local == 1 && soft > 0) return PARTIAL;
        if (soft >= 2 && local == 0) return BLOCK;
        if (soft >= 1) return PARTIAL;
        return UNKNOWN;
    }

    private static int count(String hay, String[] words) {
        int n = 0;
        for (String w : words) {
            if (hay.contains(w)) n++;
        }
        return n;
    }

    /** 中文档位名，列表角标用。 */
    public static String label(String avail) {
        if (avail == null) return "未知";
        switch (avail) {
            case OK:
                return "国内可用";
            case PARTIAL:
                return "部分可用";
            case BLOCK:
                return "需境外服务";
            default:
                return "待判定";
        }
    }

    /** 角标颜色：绿 / 橙 / 红 / 灰。 */
    public static int color(String avail) {
        if (avail == null) return 0xFF8B949E;
        switch (avail) {
            case OK:
                return 0xFF3FB950;
            case PARTIAL:
                return 0xFFD29922;
            case BLOCK:
                return 0xFFF85149;
            default:
                return 0xFF8B949E;
        }
    }

    /** 场景过滤：按用户的「只要国内能用的」开关决定这条留不留。 */
    public static boolean pass(String avail, boolean cnOnly) {
        if (!cnOnly) return true;
        return OK.equals(avail) || UNKNOWN.equals(avail);
    }

    /** 一句话解释为什么被过滤，详情页展示。 */
    public static String reason(String avail) {
        switch (avail == null ? "" : avail) {
            case BLOCK:
                return "核心依赖境外服务（如 Claude / OpenAI 官方接口），国内直连基本跑不通";
            case PARTIAL:
                return "主体能做，但有一步需要境外账号或境外卡；可找国内替代接口顶上";
            case OK:
                return "自包含或兼容国内接口，装完就能用";
            default:
                return "元数据不足以判定，实际能不能用得看 README";
        }
    }
}
