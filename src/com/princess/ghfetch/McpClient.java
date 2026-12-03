package com.princess.ghfetch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * GitHub MCP over HTTP 客户端。
 *
 * 为什么单独一个通道：GitHub MCP Server 自带 http 模式，跑在
 *   github-mcp-server http --port 8082 --read-only
 * 之后用 POST + JSON-RPC 调它的工具，令牌每次请求自己带（Authorization: Bearer），
 * 服务端不落库。好处是：
 *   1. 客户端只认一个端点，令牌轮换在客户端做，服务端无状态；
 *   2. 可以把它挂在自己机器或内网，出口 IP 与手机不同，等于多一份额度；
 *   3. 同一套工具还能直接接进 Claude Desktop / Cursor 等 MCP 客户端，不用两套代码。
 *
 * 响应是 SSE 格式（event: message / data: {...}），这里只抽 data 行解析。
 */
public class McpClient {

    private final String endpoint;
    private final String token;
    private volatile boolean cancelled = false;

    public McpClient(String endpoint, String token) {
        this.endpoint = endpoint;
        this.token = token == null ? "" : token;
    }

    public void cancel() {
        cancelled = true;
    }

    /** 搜索仓库，返回 GitHub 原始 item 数组。 */
    public JSONArray search(String query, int perPage) throws Exception {
        JSONObject args = new JSONObject();
        args.put("query", query);
        args.put("perPage", perPage);

        JSONObject params = new JSONObject();
        params.put("name", "search_repositories");
        params.put("arguments", args);

        JSONObject rpc = new JSONObject();
        rpc.put("jsonrpc", "2.0");
        rpc.put("id", 1);
        rpc.put("method", "tools/call");
        rpc.put("params", params);

        JSONObject result = call(rpc);
        JSONArray content = result.optJSONArray("content");
        if (content == null) return new JSONArray();

        for (int i = 0; i < content.length(); i++) {
            JSONObject c = content.optJSONObject(i);
            if (c == null) continue;
            String text = c.optString("text");
            if (text.isEmpty()) continue;
            try {
                JSONObject body = new JSONObject(text);
                JSONArray items = body.optJSONArray("items");
                if (items != null) return items;
            } catch (Exception ignored) {
                // 工具返回的是报错文本，不是 JSON
            }
            if (result.optBoolean("isError")) {
                throw new Exception("MCP 工具报错：" + text);
            }
        }
        return new JSONArray();
    }

    /** 读仓库元数据（描述、topics、star），一次调用拿全。 */
    public JSONObject repo(String owner, String name) throws Exception {
        JSONObject args = new JSONObject();
        args.put("owner", owner);
        args.put("repo", name);

        JSONObject params = new JSONObject();
        params.put("name", "get_repository");
        params.put("arguments", args);

        JSONObject rpc = new JSONObject();
        rpc.put("jsonrpc", "2.0");
        rpc.put("id", 2);
        rpc.put("method", "tools/call");
        rpc.put("params", params);

        JSONObject result = call(rpc);
        JSONArray content = result.optJSONArray("content");
        if (content == null) return null;
        for (int i = 0; i < content.length(); i++) {
            JSONObject c = content.optJSONObject(i);
            if (c == null) continue;
            String text = c.optString("text");
            if (text.isEmpty()) continue;
            try {
                return new JSONObject(text);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    /** 列出可用工具，用来验证端点确实是个 MCP server。 */
    public JSONArray tools() throws Exception {
        JSONObject rpc = new JSONObject();
        rpc.put("jsonrpc", "2.0");
        rpc.put("id", 3);
        rpc.put("method", "tools/list");

        JSONObject result = call(rpc);
        JSONArray tools = result.optJSONArray("tools");
        return tools == null ? new JSONArray() : tools;
    }

    /** 发一次 JSON-RPC，返回 result 节点。 */
    private JSONObject call(JSONObject rpc) throws Exception {
        if (endpoint == null || endpoint.isEmpty()) throw new Exception("未配置 MCP 端点");
        if (cancelled) throw new Exception("已取消");

        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(45000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        // MCP Streamable HTTP 要求同时声明这两种 Accept
        conn.setRequestProperty("Accept", "application/json, text/event-stream");
        conn.setRequestProperty("User-Agent", "GotYou/1.5");
        if (!token.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + token);
        }

        try (OutputStream out = conn.getOutputStream()) {
            out.write(rpc.toString().getBytes("UTF-8"));
            out.flush();
        }

        int code = conn.getResponseCode();
        if (code == 401) {
            conn.disconnect();
            throw new Exception("MCP 端点要求有效令牌");
        }
        if (code >= 400) {
            String err = readAll(conn.getErrorStream());
            conn.disconnect();
            throw new Exception("MCP HTTP " + code + " " + err);
        }

        String body = readAll(conn.getInputStream());
        conn.disconnect();
        return parseResult(body);
    }

    /** SSE 或纯 JSON 两种返回都兼容。 */
    private JSONObject parseResult(String body) throws Exception {
        String payload = null;
        for (String line : body.split("\n")) {
            String t = line.trim();
            if (t.startsWith("data:")) {
                payload = t.substring(5).trim();
                break;
            }
        }
        if (payload == null) payload = body.trim();
        if (payload.isEmpty()) throw new Exception("MCP 返回为空");

        JSONObject o = new JSONObject(payload);
        if (o.has("error")) {
            JSONObject e = o.optJSONObject("error");
            throw new Exception("MCP 错误：" + (e == null ? o.optString("error") : e.optString("message")));
        }
        JSONObject result = o.optJSONObject("result");
        if (result == null) throw new Exception("MCP 返回缺少 result");
        return result;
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
}
