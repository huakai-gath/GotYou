package com.princess.ghfetch;

import android.content.Context;
import android.content.SharedPreferences;

/** 主题 / 背景 / 令牌 / 间隔 的集中配置。令牌用 AES 加密后存。 */
public class Prefs {
    private static final String NAME = "cfg";

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_DAY = 1;
    public static final int THEME_NIGHT = 2;

    private final SharedPreferences sp;
    private final Context appCtx;

    public Prefs(Context c) {
        appCtx = c.getApplicationContext();
        sp = appCtx.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public Context ctx() {
        return appCtx;
    }

    // 主题：0 跟随系统 / 1 白天 / 2 夜晚
    public int themeMode() {
        return sp.getInt("theme", THEME_SYSTEM);
    }

    public void setThemeMode(int m) {
        sp.edit().putInt("theme", m).apply();
    }

    // 背景模式：0 = 液态渐变，1 = 自定义图片
    public int bgMode() {
        return sp.getInt("bg_mode", 0);
    }

    public void setBgMode(int m) {
        sp.edit().putInt("bg_mode", m).apply();
    }

    // 当前生效的背景图路径；空串表示没选过图
    public String bgImage() {
        return sp.getString("bg_image", "");
    }

    public void setBgImage(String path) {
        sp.edit().putString("bg_image", path == null ? "" : path).apply();
    }

    // 上次用过的图片单独存一份，切回渐变后不丢
    public String bgLastImage() {
        String cur = bgImage();
        if (cur != null && !cur.isEmpty()) return cur;
        return sp.getString("bg_last_image", "");
    }

    public void rememberImage(String path) {
        if (path == null || path.isEmpty()) return;
        sp.edit()
                .putString("bg_image", path)
                .putString("bg_last_image", path)
                .putInt("bg_mode", 1)
                .apply();
    }

    /** 切到渐变，但保留 bg_last_image 供下次切回。 */
    public void useGradient() {
        sp.edit().putInt("bg_mode", 0).apply();
    }

    /** 切回图片，复用上次的路径；没图返回空串。 */
    public String useImage() {
        String last = sp.getString("bg_last_image", "");
        if (last == null || last.isEmpty()) return "";
        sp.edit().putInt("bg_mode", 1).putString("bg_image", last).apply();
        return last;
    }

    // 背景图片不透明度 0-255，默认 110（约 43%）
    public int bgAlpha() {
        return sp.getInt("bg_alpha", 110);
    }

    public void setBgAlpha(int a) {
        sp.edit().putInt("bg_alpha", Math.max(0, Math.min(255, a))).apply();
    }

    // 抓取间隔（小时），0 表示不定时
    public int intervalHours() {
        return sp.getInt("interval", 0);
    }

    public void setIntervalHours(int h) {
        sp.edit().putInt("interval", h).apply();
    }

    // 令牌加密存储
    public String token() {
        String enc = sp.getString("token_enc", "");
        if (enc.isEmpty()) return "";
        try {
            return Crypto.decrypt(enc);
        } catch (Exception e) {
            return "";
        }
    }

    public void setToken(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            sp.edit().remove("token_enc").apply();
            return;
        }
        try {
            sp.edit().putString("token_enc", Crypto.encrypt(raw.trim())).apply();
        } catch (Exception ignored) {
        }
    }

    public boolean hasToken() {
        return !token().isEmpty();
    }

    public long lastFetchAt() {
        return sp.getLong("last_fetch", 0L);
    }

    public void setLastFetchAt(long t) {
        sp.edit().putLong("last_fetch", t).apply();
    }

    // ---------- 令牌池原语（内容由 TokenPool 自行加密后传入） ----------

    public String rawGet(String key, String def) {
        return sp.getString(key, def);
    }

    public void rawPut(String key, String value) {
        sp.edit().putString(key, value).apply();
    }

    // ---------- 用户场景：只抓跟本人相关的 ----------

    /**
     * 场景开关：cn_only=只留国内能直连的，no_foreign_key=过滤必须境外手机号/信用卡的，
     * self_host=优先能自己部署的。默认全开，等同不做过滤。
     */
    public boolean sceneCnOnly() {
        return sp.getBoolean("scene_cn", true);
    }

    public void setSceneCnOnly(boolean on) {
        sp.edit().putBoolean("scene_cn", on).apply();
    }

    public boolean sceneNoForeignKey() {
        return sp.getBoolean("scene_nokey", true);
    }

    public void setSceneNoForeignKey(boolean on) {
        sp.edit().putBoolean("scene_nokey", on).apply();
    }

    public boolean sceneSelfHost() {
        return sp.getBoolean("scene_selfhost", false);
    }

    public void setSceneSelfHost(boolean on) {
        sp.edit().putBoolean("scene_selfhost", on).apply();
    }

    /** 自定义屏蔽词，一行一个；命中描述就直接不出。 */
    public String blockWords() {
        return sp.getString("block_words", "");
    }

    public void setBlockWords(String w) {
        sp.edit().putString("block_words", w == null ? "" : w).apply();
    }

    // ---------- 精筛档位 ----------

    /** 0 = 一档（只看标签和简介，快）；1 = 二档（读完 README 再定，准）。 */
    public int filterTier() {
        return sp.getInt("filter_tier", 0);
    }

    public void setFilterTier(int t) {
        sp.edit().putInt("filter_tier", t).apply();
    }

    /** 二档精筛每次最多读多少个 README，控制额度消耗。 */
    public int deepBudget() {
        return sp.getInt("deep_budget", 40);
    }

    public void setDeepBudget(int b) {
        sp.edit().putInt("deep_budget", Math.max(5, Math.min(200, b))).apply();
    }

    public String lastIntent() {
        return sp.getString("last_intent", "");
    }

    public void setLastIntent(String s) {
        sp.edit().putString("last_intent", s == null ? "" : s).apply();
    }

    // ---------- 外部 MCP 端点 ----------

    /** 自定义 MCP / 代理服务地址，留空表示直连 api.github.com。 */
    public String mcpEndpoint() {
        return sp.getString("mcp_endpoint", "");
    }

    public void setMcpEndpoint(String url) {
        sp.edit().putString("mcp_endpoint", url == null ? "" : url.trim()).apply();
    }

    public boolean mcpEnabled() {
        return sp.getBoolean("mcp_enabled", false);
    }

    public void setMcpEnabled(boolean on) {
        sp.edit().putBoolean("mcp_enabled", on).apply();
    }
}
