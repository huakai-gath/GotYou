package com.princess.ghfetch;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 多令牌池：每个 GitHub 账号给 30 次/分的搜索额度，把自己手上已有的几个账号
 * 令牌都塞进来轮换，等效额度就是 30 × N。全程不花钱、不需要额外认证。
 */
public class TokenPool {
    private static final String KEY = "token_pool";
    private static final String KEY_PICK = "token_pick";

    private final Prefs prefs;
    private final Context ctx;
    private final List<Entry> list = new ArrayList<>();

    public static class Entry {
        public String token;
        /** 本轮已用次数，用于把请求摊到最空的那个令牌上 */
        public int used;
        /** 上次遇到 403/429 的时间戳，冷却到 reset 前不再用 */
        public long coolUntil;

        public Entry(String t) {
            token = t;
        }
    }

    public TokenPool(Context c, Prefs p) {
        ctx = c.getApplicationContext();
        prefs = p;
        load();
        // 老用户只有单令牌，迁移进池子
        if (list.isEmpty() && prefs.hasToken()) {
            list.add(new Entry(prefs.token()));
            save();
        }
    }

    private void load() {
        list.clear();
        String raw = prefs.rawGet(KEY, "");
        if (raw == null || raw.isEmpty()) return;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String t = arr.optString(i, "").trim();
                if (!t.isEmpty()) list.add(new Entry(t));
            }
        } catch (Exception ignored) {
        }
    }

    private void save() {
        JSONArray arr = new JSONArray();
        for (Entry e : list) arr.put(e.token);
        prefs.rawPut(KEY, arr.toString());
    }

    public int size() {
        return list.size();
    }

    public List<String> tokens() {
        List<String> out = new ArrayList<>();
        for (Entry e : list) out.add(e.token);
        return out;
    }

    /** 解析令牌备注，只显示前 8 位和后 4 位。 */
    public static String mask(String t) {
        if (t == null || t.isEmpty()) return "";
        if (t.length() <= 14) return t.substring(0, Math.min(4, t.length())) + "…";
        return t.substring(0, 8) + "…" + t.substring(t.length() - 4);
    }

    public void add(String token) {
        String t = token == null ? "" : token.trim();
        if (t.isEmpty()) return;
        for (Entry e : list) {
            if (e.token.equals(t)) return;
        }
        list.add(new Entry(t));
        save();
        // 第一个令牌同步给单令牌接口，兼容老逻辑
        if (list.size() == 1) prefs.setToken(t);
    }

    public void remove(int index) {
        if (index < 0 || index >= list.size()) return;
        list.remove(index);
        save();
        if (!list.isEmpty()) prefs.setToken(list.get(0).token);
        else prefs.setToken("");
    }

    public void clear() {
        list.clear();
        save();
        prefs.setToken("");
    }

    public boolean isEmpty() {
        return list.isEmpty();
    }

    /**
     * 取下一个可用令牌：优先挑本轮用得最少、且不在冷却期的。
     * 全部冷却时返回最早解冻的那个，让调用方去等。
     */
    public synchronized String next() {
        long now = System.currentTimeMillis();
        Entry best = null;
        for (Entry e : list) {
            if (e.coolUntil > now) continue;
            if (best == null || e.used < best.used) best = e;
        }
        if (best == null && !list.isEmpty()) {
            best = list.get(0);
            for (Entry e : list) {
                if (e.coolUntil < best.coolUntil) best = e;
            }
        }
        if (best == null) return "";
        best.used++;
        return best.token;
    }

    /** 某个令牌被限流了，按 reset 时间挂冷却。 */
    public synchronized void coolDown(String token, long untilMillis) {
        for (Entry e : list) {
            if (e.token.equals(token)) {
                e.coolUntil = Math.max(e.coolUntil, untilMillis);
                // 冷却阈值过半时清零计数重新分摊
                e.used = 0;
            }
        }
    }

    /** 一分钟滑窗结束后把计数摊平，让负载重新均分。 */
    public synchronized void rebalance() {
        for (Entry e : list) e.used = Math.max(0, e.used - 1);
    }

    /** 所有令牌的最早解冻时刻，没人冷却返回 0。 */
    public synchronized long earliestReady() {
        long now = System.currentTimeMillis();
        long min = Long.MAX_VALUE;
        for (Entry e : list) {
            if (e.coolUntil > now) min = Math.min(min, e.coolUntil);
        }
        return min == Long.MAX_VALUE ? 0 : min;
    }

    /** 导出一份脱敏摘要，设置页展示用。 */
    public JSONArray summarize() {
        JSONArray arr = new JSONArray();
        for (int i = 0; i < list.size(); i++) {
            Entry e = list.get(i);
            JSONObject o = new JSONObject();
            try {
                o.put("index", i);
                o.put("mask", mask(e.token));
                o.put("used", e.used);
                o.put("cool", Math.max(0, e.coolUntil - System.currentTimeMillis()) / 1000);
            } catch (Exception ignored) {
            }
            arr.put(o);
        }
        return arr;
    }
}
