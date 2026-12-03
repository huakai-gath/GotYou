package com.princess.ghfetch;

import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * GitHub 数据客户端。
 *
 * 额度策略（全部免费，核心是把不同通道拆开用）：
 * 1. 令牌池轮换：每个账号 30 次/分，池里 N 个令牌等效 30N 次/分；
 * 2. 搜索只走 Search API，按 X-RateLimit-Reset 挂冷却自动换令牌；
 * 3. 读 README 走 raw.githubusercontent.com，这条通道实测不耗 API 额度，
 *    二档精筛读几百个 README 也不吃搜索额度；
 * 4. 命中自定义 MCP / 反代端点时优先走它，把请求转给第三方中转。
 */
public class Fetcher {
    private static final String TAG = "Fetcher";
    private static final String API = "https://api.github.com";
    private static final SimpleDateFormat DAY = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);

    static {
        DAY.setTimeZone(TimeZone.getDefault());
    }

    public interface Progress {
        void onProgress(int index, int total, int collected, String msg);
        void onDone(int collected, int total, String error);
    }

    /** 二档精筛的进度回调。 */
    public interface DeepProgress {
        void onDeep(int index, int total, String fullName, int matched);
        void onDeepDone(int checked, int kept, String error);
    }

    public static class Query {
        public final String group;
        public final String keyword;
        public final String shard;

        public Query(String g, String k, String s) {
            group = g;
            keyword = k;
            shard = s;
        }

        public String q() {
            return keyword + " stars:" + shard;
        }
    }

    private final DbHelper db;
    private final Prefs prefs;
    private final TokenPool pool;
    private final List<Long> window = new ArrayList<>();
    private volatile boolean cancelled = false;

    public Fetcher(DbHelper db, Prefs prefs) {
        this.db = db;
        this.prefs = prefs;
        this.pool = new TokenPool(prefs.ctx(), prefs);
    }

    public void cancel() {
        cancelled = true;
    }

    /** 基础地址：配了 MCP 端点时仍走同一个 base，便于把代理也套在 MCP 之后。 */
    private String base() {
        if (prefs.mcpEnabled()) {
            String ep = prefs.mcpEndpoint();
            if (ep != null && !ep.isEmpty() && ep.contains("api.github.com")) {
                return ep.replaceAll("/+$", "");
            }
        }
        return API;
    }

    // ---------- 联网直搜 ----------

    /** 现场搜一个仓库。 */
    public List<JSONObject> searchNow(String text, int perPage) throws Exception {
        return searchQuery(text, perPage);
    }

    /** 按任意 query 串搜，多关键词用 OR 拼。没令牌也能搜，匿名 10 次/分。 */
    public List<JSONObject> searchQuery(String q, int perPage) throws Exception {
        // 配了 MCP 端点且开用，就整条走 MCP 通道，不占 REST 搜索额度
        if (prefs.mcpEnabled() && !prefs.mcpEndpoint().isEmpty()) {
            McpClient mcp = new McpClient(prefs.mcpEndpoint(), pool.next());
            JSONArray items = mcp.search(q, perPage);
            List<JSONObject> out = new ArrayList<>();
            for (int i = 0; i < items.length(); i++) out.add(items.getJSONObject(i));
            return out;
        }
        String url = base() + "/search/repositories?q=" + URLEncoder.encode(q, "UTF-8")
                + "&sort=stars&order=desc&per_page=" + perPage;
        String body = httpGet(url);
        JSONObject o = new JSONObject(body);
        JSONArray items = o.optJSONArray("items");
        List<JSONObject> out = new ArrayList<>();
        if (items != null) {
            for (int i = 0; i < items.length(); i++) out.add(items.getJSONObject(i));
        }
        return out;
    }

    /**
     * 按 owner/repo 拉单个仓库详情，供「解析链接」用。
     *
     * 这里只试一次，不做批量抓取那套长时间限流等待：
     * 失败就让界面退回「基础详情页」，别把按钮卡住几分钟。
     */
    public JSONObject fetchRepo(String fullName) throws Exception {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(base() + "/repos/" + fullName).openConnection();
        String token = pool.next();
        try {
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            conn.setRequestProperty("User-Agent", "GotYou/1.5");
            if (!token.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + token);
            int code = conn.getResponseCode();
            if (code != 200) {
                if (code == 403 || code == 429) {
                    long reset = conn.getHeaderFieldLong("X-RateLimit-Reset", 0L);
                    pool.coolDown(token, reset > 0
                            ? reset * 1000L + 2000
                            : System.currentTimeMillis() + 60000);
                }
                throw new Exception("HTTP " + code);
            }
            JSONObject o = new JSONObject(readAll(conn.getInputStream()));
            if (o.optString("full_name").isEmpty()) throw new Exception("返回里没有仓库名");
            saveSingle(o, "链接解析");
            return o;
        } finally {
            conn.disconnect();
        }
    }

    /** 验证 MCP 端点：列一次工具，能列出来就说明接通了。 */
    public int probeMcp(String endpoint, String token) throws Exception {
        return new McpClient(endpoint, token).tools().length();
    }

    /**
     * 读单个仓库的 README。
     *
     * 优先走 raw.githubusercontent.com：这条通道不消耗 API 额度，实测连发不计数。
     * API 的 /repos/{owner}/{repo}/readme 每读一次就扣一次 core 额度（匿名只有
     * 60 次/小时），所以只当 raw 拿不到（分支名不是 main/master）时的退路。
     */
    public String readme(String fullName) throws Exception {
        String raw = readmeRaw(fullName);
        if (raw != null && !raw.trim().isEmpty()) return raw;
        return readmeApi(fullName);
    }

    /** raw 直链试探：依次试 main / master 和几个常见 README 名。 */
    private String readmeRaw(String fullName) {
        String[] branches = {"HEAD", "main", "master"};
        String[] names = {"README.md", "readme.md", "README.MD", "README.rst", "README"};
        for (String br : branches) {
            for (String name : names) {
                if (cancelled) return null;
                String url = "https://raw.githubusercontent.com/" + fullName + "/" + br + "/" + name;
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                    conn.setConnectTimeout(12000);
                    conn.setReadTimeout(15000);
                    conn.setRequestProperty("User-Agent", "GotYou/1.5");
                    int code = conn.getResponseCode();
                    if (code == 200) {
                        String body = readAll(conn.getInputStream());
                        conn.disconnect();
                        return body.length() > 40000 ? body.substring(0, 40000) : body;
                    }
                    conn.disconnect();
                } catch (Exception ignored) {
                    // 这个分支 / 文件名组合不存在，换下一个
                }
            }
        }
        return null;
    }

    /** API 退路：raw 拿不到时才用，会扣 core 额度。 */
    private String readmeApi(String fullName) throws Exception {
        String url = base() + "/repos/" + fullName + "/readme";
        int tries = 2;
        Exception last = null;
        for (int i = 0; i < tries; i++) {
            try {
                URL u = new URL(url);
                HttpURLConnection conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(20000);
                conn.setRequestProperty("Accept", "application/vnd.github.raw");
                conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
                conn.setRequestProperty("User-Agent", "GotYou/1.5");
                String token = pool.next();
                if (!token.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + token);

                int code = conn.getResponseCode();
                if (code == 200) {
                    String body = readAll(conn.getInputStream());
                    conn.disconnect();
                    return body.length() > 40000 ? body.substring(0, 40000) : body;
                }
                if (code == 404) {
                    conn.disconnect();
                    return "";
                }
                if (code == 403 || code == 429) {
                    long reset = conn.getHeaderFieldLong("X-RateLimit-Reset", 0L);
                    long until = reset > 0 ? reset * 1000L : System.currentTimeMillis() + 60000;
                    pool.coolDown(token, until);
                    conn.disconnect();
                    last = new Exception("限流 " + code);
                    continue;
                }
                conn.disconnect();
                return "";
            } catch (Exception e) {
                last = e;
            }
        }
        if (last != null) throw last;
        return "";
    }

    public void saveSingle(JSONObject it, String group) throws Exception {
        SQLiteDatabase w = db.getWritableDatabase();
        upsert(w, it, group);
    }

    /** 查额度：返回每个令牌的剩余量，设置页展示用。 */
    public JSONObject rateLimit() throws Exception {
        JSONObject result = new JSONObject();
        JSONArray arr = new JSONArray();
        long sumRemain = 0;
        if (pool.isEmpty()) {
            JSONObject o = new JSONObject(httpGetWith(API + "/rate_limit", "", false));
            JSONObject res = o.optJSONObject("resources");
            int remain = res != null
                    ? res.getJSONObject("search").optInt("remaining")
                    : o.optInt("remaining");
            JSONObject one = new JSONObject();
            one.put("mask", "匿名");
            one.put("remaining", remain);
            one.put("limit", 10);
            arr.put(one);
            result.put("tokens", arr);
            result.put("total", remain);
            result.put("count", 0);
            return result;
        }
        for (String token : pool.tokens()) {
            try {
                String body = httpGetWith(API + "/rate_limit", token, false);
                JSONObject o = new JSONObject(body);
                JSONObject res = o.optJSONObject("resources");
                int remain = res != null
                        ? res.getJSONObject("search").optInt("remaining")
                        : o.optInt("remaining");
                int limit = res != null
                        ? res.getJSONObject("search").optInt("limit")
                        : 30;
                JSONObject one = new JSONObject();
                one.put("mask", TokenPool.mask(token));
                one.put("remaining", remain);
                one.put("limit", limit);
                arr.put(one);
                sumRemain += remain;
            } catch (Exception e) {
                JSONObject one = new JSONObject();
                one.put("mask", TokenPool.mask(token));
                one.put("error", e.getMessage());
                arr.put(one);
            }
        }
        result.put("tokens", arr);
        result.put("total", sumRemain);
        result.put("count", pool.size());
        return result;
    }

    // ---------- 批量抓取 ----------

    public void run(List<Query> queries, int budget, Progress cb) {
        run(queries, budget, cb, null);
    }

    /**
     * @param budget 本次基础请求预算。令牌池越大，实际预算按池大小放大。
     * @param deep   不为 null 时，抓完自动跑一轮二档精筛
     */
    public void run(List<Query> queries, int budget, Progress cb, DeepProgress deep) {
        String today = DAY.format(new Date());
        int used = 0, collected = 0, total = queries.size();
        int effective = budget * Math.max(1, Math.min(pool.size(), 8));
        SQLiteDatabase w = db.getWritableDatabase();

        for (int i = 0; i < queries.size(); i++) {
            if (cancelled || used >= effective) {
                db.setMeta("cursor", String.valueOf(i));
                cb.onDone(collected, total, cancelled ? "已取消" : null);
                return;
            }
            Query q = queries.get(i);
            try {
                String url = base() + "/search/repositories?q="
                        + URLEncoder.encode(q.q(), "UTF-8")
                        + "&sort=stars&order=desc&per_page=100";
                throttle();
                String body = httpGet(url);
                used++;
                JSONObject o = new JSONObject(body);
                JSONArray items = o.optJSONArray("items");
                int cnt = 0;
                if (items != null) {
                    for (int k = 0; k < items.length(); k++) {
                        JSONObject it = items.getJSONObject(k);
                        upsert(w, it, q.group);
                        cnt++;
                    }
                }
                collected += cnt;
                db.setMeta("cursor", String.valueOf(i + 1));
                cb.onProgress(i + 1, total, collected,
                        q.group + " | " + q.q() + "  ·  池 " + pool.size());
            } catch (java.io.UnsupportedEncodingException ue) {
                Log.w(TAG, "编码失败", ue);
                used++;
            } catch (Exception e) {
                Log.w(TAG, "查询失败 " + q.q(), e);
                used++;
                if (cancelled) break;
            }
        }
        db.setMeta("cursor", "0");
        cb.onDone(collected, total, null);

        if (deep != null && !cancelled) {
            deepFilter(null, prefs.deepBudget(), deep);
        }
    }

    /**
     * 二档精筛：读 README 再定相关性。
     * 只处理还没精筛过的行，且总请求数受 deepBudget 限制。
     */
    public void deepFilter(IntentParser.Intent intent, int budget, DeepProgress cb) {
        IntentParser.Intent it = intent != null ? intent
                : IntentParser.parse(prefs.lastIntent());
        List<String[]> todo = new ArrayList<>();
        try (android.database.Cursor c = db.db().rawQuery(
                "SELECT full_name,descr,topics FROM repo WHERE IFNULL(deep,0)=0 " +
                        "AND IFNULL(hidden,0)=0 ORDER BY score DESC LIMIT ?",
                new String[]{String.valueOf(budget)})) {
            while (c.moveToNext()) {
                todo.add(new String[]{c.getString(0), c.getString(1), c.getString(2)});
            }
        }

        int kept = 0, checked = 0;
        for (int i = 0; i < todo.size(); i++) {
            if (cancelled) break;
            String full = todo.get(i)[0];
            try {
                String md = readme(full);
                checked++;
                String plain = Md.plain(md, 8000);
                int sc = IntentParser.quickScore(plain, todo.get(i)[2], it);
                String avail = Availability.judge(full, todo.get(i)[1] + " " + plain,
                        todo.get(i)[2], "");

                ContentValues v = new ContentValues();
                v.put("deep", 1);
                v.put("deep_score", sc);
                v.put("avail", avail);
                v.put("note", Md.plain(md, 160));
                db.getWritableDatabase().update("repo", v, "full_name=?", new String[]{full});
                if (sc >= 0) kept++;

                cb.onDeep(i + 1, todo.size(), full, sc);
            } catch (Exception e) {
                Log.w(TAG, "精筛失败 " + full, e);
            }
        }
        cb.onDeepDone(checked, kept, null);
    }

    /** 给全库补可用性判定，纯本地，零额度。 */    public int refreshAvailability() {
        int n = 0;
        SQLiteDatabase w = db.getWritableDatabase();
        try (android.database.Cursor c = w.rawQuery(
                "SELECT full_name,descr,topics,lang FROM repo", null)) {
            while (c.moveToNext()) {
                String a = Availability.judge(c.getString(0), c.getString(1),
                        c.getString(2), c.getString(3));
                w.execSQL("UPDATE repo SET avail=? WHERE full_name=?",
                        new Object[]{a, c.getString(0)});
                n++;
            }
        }
        return n;
    }

    /** 滑动窗口限流：有令牌 28×N 次/60 秒，无令牌按匿名压到 9 次/60 秒。 */
    private void throttle() throws InterruptedException {
        int cap = pool.isEmpty() ? 9 : 28 * Math.max(1, Math.min(pool.size(), 8));
        long now = System.currentTimeMillis();
        window.add(now);
        while (window.size() > cap) {
            long oldest = window.get(0);
            long wait = 60000 - (now - oldest);
            if (wait <= 0) {
                window.remove(0);
                break;
            }
            Thread.sleep(Math.min(wait + 200, 5000));
            now = System.currentTimeMillis();
            if (window.size() > cap && now - window.get(0) > 60000) window.remove(0);
        }
    }

    private String httpGet(String url) throws Exception {
        // 没令牌就走匿名请求，按 IP 算 10 次/分
        if (pool.isEmpty()) {
            return httpGetWith(url, "", false);
        }
        String token = pool.next();
        try {
            return httpGetWith(url, token, true);
        } finally {
            pool.rebalance();
        }
    }

    private String httpGetWith(String url, String token, boolean usePool) throws Exception {
        int tries = 4;
        Exception last = null;
        for (int i = 0; i < tries; i++) {
            if (cancelled) throw new Exception("已取消");
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
                conn.setRequestProperty("User-Agent", "GotYou/1.5");
                if (token != null && !token.isEmpty()) {
                    conn.setRequestProperty("Authorization", "Bearer " + token);
                }
                int code = conn.getResponseCode();
                if (code == 200) {
                    return readAll(conn.getInputStream());
                }
                if (code == 304) {
                    return "{}";
                }
                if (code == 403 || code == 429) {
                    long reset = conn.getHeaderFieldLong("X-RateLimit-Reset", 0L);
                    long until = reset > 0
                            ? Math.max(reset * 1000L + 2000, System.currentTimeMillis() + 5000)
                            : System.currentTimeMillis() + 60000;
                    if (usePool) {
                        // 换下一个令牌重试，别在这一个上死等
                        pool.coolDown(token, until);
                        token = pool.next();
                        last = new Exception("限流 " + code);
                        if (pool.earliestReady() > System.currentTimeMillis()) {
                            long wait = Math.min(pool.earliestReady()
                                    - System.currentTimeMillis() + 500, 120000);
                            Thread.sleep(Math.max(wait, 1000));
                        }
                        continue;
                    }
                    long wait = Math.max(5, until - System.currentTimeMillis());
                    Thread.sleep(Math.min(wait, 120000));
                    last = new Exception("限流 " + code);
                    continue;
                }
                if (code == 422) {
                    throw new Exception("查询非法 422");
                }
                if (code >= 500) {
                    Thread.sleep(5000L * (i + 1));
                    last = new Exception("服务端 " + code);
                    continue;
                }
                String err = readAll(conn.getErrorStream());
                throw new Exception("HTTP " + code + " " + err);
            } catch (Exception e) {
                last = e;
                if (e.getMessage() != null && e.getMessage().startsWith("查询非法")) throw e;
                if (e.getMessage() != null && e.getMessage().startsWith("已取消")) throw e;
                Thread.sleep(3000L * (i + 1));
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        throw last == null ? new Exception("网络失败") : last;
    }

    private String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }

    private void upsert(SQLiteDatabase w, JSONObject it, String group) throws Exception {
        String full = it.optString("full_name");
        if (full.isEmpty()) return;
        String topics = "";
        JSONArray ta = it.optJSONArray("topics");
        if (ta != null) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ta.length(); i++) {
                if (i > 0) sb.append(',');
                sb.append(ta.getString(i));
            }
            topics = sb.toString();
        }

        ContentValues v = new ContentValues();
        v.put("full_name", full);
        v.put("url", it.optString("html_url"));
        v.put("descr", it.optString("description"));
        v.put("lang", it.optString("language"));
        v.put("topics", topics);
        v.put("stars", it.optInt("stargazers_count"));
        v.put("forks", it.optInt("forks_count"));
        v.put("issues", it.optInt("open_issues_count"));
        v.put("created_at", cut(it.optString("created_at")));
        v.put("pushed_at", cut(it.optString("pushed_at")));
        v.put("archived", it.optBoolean("archived") ? 1 : 0);
        String today = DAY.format(new Date());
        v.put("first_seen", today);
        v.put("last_seen", today);
        v.put("avail", Availability.judge(full, it.optString("description"),
                topics, it.optString("language")));

        String oldGroups = null;
        try (android.database.Cursor c = w.rawQuery(
                "SELECT groups,avail,fav,hidden FROM repo WHERE full_name=?", new String[]{full})) {
            if (c.moveToFirst()) {
                oldGroups = c.getString(0);
                // 已有的判定与交互状态不回退
                if (c.getString(1) != null && !c.getString(1).isEmpty()) {
                    v.put("avail", c.getString(1));
                }
                v.put("fav", c.getInt(2));
                v.put("hidden", c.getInt(3));
            }
        }
        String merged = group == null ? "" : group;
        if (oldGroups != null && !oldGroups.isEmpty()) {
            boolean has = false;
            for (String g : oldGroups.split(",")) {
                if (g.trim().equals(merged)) {
                    has = true;
                    break;
                }
            }
            if (!has) merged = oldGroups + "," + merged;
            else merged = oldGroups;
        }
        v.put("groups", merged);

        int stars = it.optInt("stargazers_count");
        int forks = it.optInt("forks_count");
        boolean archived = it.optBoolean("archived");
        String pushed = cut(it.optString("pushed_at"));

        java.util.Map<String, Integer> snaps = Ranker.emptySnaps();
        try (android.database.Cursor c = w.rawQuery(
                "SELECT day,stars FROM snapshot WHERE full_name=?", new String[]{full})) {
            while (c.moveToNext()) snaps.put(c.getString(0), c.getInt(1));
        }
        snaps.put(today, stars);
        v.put("score", Ranker.score(stars, forks, archived, pushed, snaps));

        w.insertWithOnConflict("repo", null, v, SQLiteDatabase.CONFLICT_REPLACE);

        ContentValues sv = new ContentValues();
        sv.put("full_name", full);
        sv.put("day", today);
        sv.put("stars", stars);
        w.insertWithOnConflict("snapshot", null, sv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private String cut(String s) {
        return s == null ? "" : (s.length() >= 10 ? s.substring(0, 10) : s);
    }

    /** 按 config 展开查询：关键词 × star 分片。 */
    public static List<Query> buildQueries(String configJson) throws Exception {
        List<Query> out = new ArrayList<>();
        JSONObject cfg = new JSONObject(configJson);
        JSONArray groups = cfg.getJSONArray("groups");
        JSONArray shards = cfg.optJSONArray("star_shards");
        List<String> shardList = new ArrayList<>();
        if (shards != null) {
            for (int i = 0; i < shards.length(); i++) shardList.add(shards.getString(i));
        }
        if (shardList.isEmpty()) {
            shardList.add("100..800");
            shardList.add("800..3000");
            shardList.add("3000..10000");
            shardList.add(">10000");
        }
        for (int g = 0; g < groups.length(); g++) {
            JSONObject grp = groups.getJSONObject(g);
            String name = grp.optString("name");
            JSONArray kws = grp.optJSONArray("keywords");
            if (kws == null) continue;
            for (int k = 0; k < kws.length(); k++) {
                String kw = kws.getString(k);
                for (String s : shardList) out.add(new Query(name, kw, s));
            }
        }
        return out;
    }

    /** 由一句意图生成查询：每个关键词配一个宽分片，别把额度烧在分片上。 */
    public static List<Query> buildQueries(IntentParser.Intent intent, String group) {
        List<Query> out = new ArrayList<>();
        if (intent == null) return out;
        for (String kw : intent.keywords) {
            if (kw == null || kw.trim().isEmpty()) continue;
            out.add(new Query(group, kw.trim(), ">50"));
        }
        return out;
    }

    /** 拼成 GitHub 的 OR 查询串，一次请求拿多关键词结果。 */
    public static String orQuery(List<String> keywords, int limit) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (String k : keywords) {
            if (k == null || k.trim().isEmpty()) continue;
            if (n > 0) sb.append(" OR ");
            sb.append(k.trim());
            if (++n >= limit) break;
        }
        return sb.toString();
    }
}
