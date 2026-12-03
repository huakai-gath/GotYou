package com.princess.ghfetch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 导入 / 导出的纯数据层，不碰 Activity。
 *
 * 导出固定只带三个字段：仓库名、简介、网址。
 * HTML 是单文件离线看板，里面额外嵌了一段 JSON，导入时优先读它；
 * 读不到再退回「扫页面里的 GitHub 链接」的宽松模式。
 */
public final class Backup {

    public static final class Row {
        public final String fullName;
        public final String descr;
        public final String url;

        public Row(String fullName, String descr, String url) {
            this.fullName = fullName == null ? "" : fullName;
            this.descr = descr == null ? "" : descr;
            this.url = url == null ? "" : url;
        }

        public String link() {
            return url == null || url.trim().isEmpty()
                    ? "https://github.com/" + fullName : url;
        }

        public String desc() {
            String d = descr.trim();
            return d.isEmpty() ? "（无简介）" : d;
        }
    }

    private static final Pattern DATA = Pattern.compile(
            "<script\\b[^>]*\\bid\\s*=\\s*[\"']gotyou-data[\"'][^>]*>(.*?)</script\\s*>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ANCHOR = Pattern.compile(
            "<a\\b[^>]*?href\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</a\\s*>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern PARA = Pattern.compile(
            "<p\\b[^>]*>(.*?)</p\\s*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TAG = Pattern.compile("<[^>]+>", Pattern.DOTALL);
    private static final Pattern TITLE_ATTR =
            Pattern.compile("\\btitle\\s*=\\s*[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUM_ENTITY =
            Pattern.compile("&#(?:x([0-9a-fA-F]+)|([0-9]+));");
    private static final int MAX_ROWS = 10000;
    private static final int MAX_DESCR = 2000;

    private Backup() {
    }

    // ---------- 导入 ----------

    public static List<Row> parseHtml(String html) {
        List<Row> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (html == null || html.trim().isEmpty()) return out;

        Matcher data = DATA.matcher(html);
        if (data.find()) {
            try {
                JSONArray arr = new JSONArray(data.group(1));
                for (int i = 0; i < arr.length() && out.size() < MAX_ROWS; i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    add(out, seen,
                            o.optString("full_name", o.optString("fullName", "")),
                            o.optString("descr",
                                    o.optString("description",
                                            o.optString("intro", o.optString("desc", "")))),
                            o.optString("url",
                                    o.optString("html_url", o.optString("link", ""))));
                }
            } catch (Exception ignored) {
                // 内嵌数据坏了，继续走宽松解析
            }
        }

        if (out.isEmpty()) {
            Matcher a = ANCHOR.matcher(html);
            while (a.find() && out.size() < MAX_ROWS) {
                String href = decodeEntities(a.group(1)).trim();
                String repo = GitHubLink.repoOf(href);
                if (repo == null) continue;

                String text = stripTags(a.group(2));
                String title = titleAttr(a.group(0));
                String descr = "";
                if (!looksLikeName(text, repo)) descr = text;
                else if (!title.isEmpty()) descr = title;
                if (descr.isEmpty()) descr = nearbyParagraph(html, a.end());
                add(out, seen, repo, descr, href);
            }
        }
        return out;
    }

    private static void add(List<Row> out, Set<String> seen,
                            String fullName, String descr, String url) {
        String full = GitHubLink.normalizeRepo(fullName);
        if (full == null) full = GitHubLink.repoOf(url);
        if (full == null) return;
        if (!seen.add(full.toLowerCase(Locale.US))) return;
        String d = descr == null ? "" : descr.trim();
        if (d.length() > MAX_DESCR) d = d.substring(0, MAX_DESCR);
        out.add(new Row(full, d, "https://github.com/" + full));
    }

    private static boolean looksLikeName(String text, String repo) {
        if (text == null) return true;
        String t = text.trim();
        return t.isEmpty() || t.equalsIgnoreCase(repo)
                || t.equalsIgnoreCase("GitHub")
                || t.toLowerCase(Locale.US).contains("github.com");
    }

    private static String nearbyParagraph(String html, int from) {
        int end = Math.min(html.length(), from + 600);
        if (from < 0 || from >= end) return "";
        Matcher m = PARA.matcher(html.substring(from, end));
        return m.find() ? stripTags(m.group(1)) : "";
    }

    private static String titleAttr(String tag) {
        Matcher m = TITLE_ATTR.matcher(tag);
        return m.find() ? decodeEntities(m.group(1)).trim() : "";
    }

    private static String stripTags(String s) {
        if (s == null) return "";
        String t = TAG.matcher(s).replaceAll(" ");
        t = decodeEntities(t);
        return t.replaceAll("\\s+", " ").trim();
    }

    private static String decodeEntities(String s) {
        if (s == null) return "";
        Matcher m = NUM_ENTITY.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            try {
                int cp = m.group(1) != null
                        ? Integer.parseInt(m.group(1), 16)
                        : Integer.parseInt(m.group(2));
                m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(cp))));
            } catch (Exception e) {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
            }
        }
        m.appendTail(sb);
        return sb.toString()
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&#x27;", "'");
    }

    // ---------- 导出：HTML 看板 ----------

    public static String html(List<Row> rows, String date) {
        StringBuilder b = new StringBuilder(16384);
        b.append("<!doctype html>\n<html lang=\"zh-CN\">\n<head>\n<meta charset=\"utf-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("<title>GotYou 仓库看板</title>\n<style>\n")
                .append(CSS).append("\n</style>\n</head>\n<body>\n")
                .append("<header><h1>GotYou 仓库看板</h1><p class=\"meta\">")
                .append(esc(date)).append(" · 共 <b id=\"count\">").append(rows.size())
                .append("</b> 个仓库</p>")
                .append("<input id=\"q\" type=\"search\" placeholder=\"搜索名字、简介或网址\">")
                .append("</header>\n<main id=\"grid\">\n");

        if (rows.isEmpty()) {
            b.append("<p class=\"empty\">没有可导出的数据</p>\n");
        }
        for (Row r : rows) {
            String link = esc(r.link());
            String search = (r.fullName + " " + r.descr + " " + r.link()).toLowerCase(Locale.US);
            b.append("<article class=\"card\" data-search=\"").append(esc(search)).append("\">\n")
                    .append("<h2><a href=\"").append(link)
                    .append("\" target=\"_blank\" rel=\"noopener\">")
                    .append(esc(r.fullName)).append("</a></h2>\n")
                    .append("<p>").append(esc(r.desc())).append("</p>\n")
                    .append("<a class=\"url\" href=\"").append(link)
                    .append("\" target=\"_blank\" rel=\"noopener\">")
                    .append(esc(r.link())).append("</a>\n")
                    .append("</article>\n");
        }
        b.append("</main>\n")
                .append("<script type=\"application/json\" id=\"gotyou-data\">")
                .append(jsonArray(rows)).append("</script>\n")
                .append("<script>\n").append(JS).append("\n</script>\n")
                .append("</body>\n</html>\n");
        return b.toString();
    }

    private static String jsonArray(List<Row> rows) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) b.append(',');
            Row r = rows.get(i);
            b.append("{\"full_name\":\"").append(json(r.fullName))
                    .append("\",\"descr\":\"").append(json(r.descr))
                    .append("\",\"url\":\"").append(json(r.link())).append("\"}");
        }
        return b.append(']').toString();
    }

    private static String joinLines(String... lines) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) b.append('\n');
            b.append(lines[i]);
        }
        return b.toString();
    }

    private static final String CSS = joinLines(
            ":root{--bg:#f6f8fa;--card:#fff;--text:#1f2328;--dim:#656d76;--line:#d0d7de;--accent:#0969da}",
            "@media(prefers-color-scheme:dark){:root{--bg:#0d1117;--card:#161b22;--text:#e6edf3;--dim:#8b949e;--line:#30363d;--accent:#58a6ff}}",
            "*{box-sizing:border-box}",
            "body{margin:0;background:var(--bg);color:var(--text);font:15px/1.6 -apple-system,BlinkMacSystemFont,\"Segoe UI\",\"Microsoft YaHei\",sans-serif}",
            "header{max-width:1100px;margin:0 auto;padding:40px 20px 16px}",
            "h1{margin:0 0 6px;font-size:26px;letter-spacing:-.02em}",
            ".meta{margin:0;color:var(--dim);font-size:13px}",
            "#q{width:100%;margin-top:18px;padding:11px 14px;border:1px solid var(--line);border-radius:10px;background:var(--card);color:var(--text);font-size:14px;outline:none}",
            "#q:focus{border-color:var(--accent)}",
            "main{max-width:1100px;margin:0 auto;padding:8px 20px 48px;display:grid;grid-template-columns:repeat(auto-fill,minmax(260px,1fr));gap:14px}",
            ".card{background:var(--card);border:1px solid var(--line);border-radius:12px;padding:16px 16px 14px;min-width:0}",
            ".card h2{margin:0 0 8px;font-size:15px;line-height:1.4;word-break:break-word}",
            ".card h2 a{color:var(--text);text-decoration:none}",
            ".card h2 a:hover{color:var(--accent)}",
            ".card p{margin:0 0 10px;color:var(--dim);font-size:13px;line-height:1.55;word-break:break-word}",
            ".card .url{color:var(--accent);font-size:12px;text-decoration:none;word-break:break-all}",
            ".card .url:hover{text-decoration:underline}",
            ".empty{grid-column:1/-1;text-align:center;color:var(--dim);padding:40px 0}",
            "@media(max-width:520px){header{padding:28px 16px 12px}main{padding:8px 16px 40px;grid-template-columns:1fr}h1{font-size:22px}}");

    private static final String JS = joinLines(
            "(function(){",
            "  var q=document.getElementById('q');",
            "  var cards=[].slice.call(document.querySelectorAll('.card'));",
            "  var count=document.getElementById('count');",
            "  q.addEventListener('input',function(){",
            "    var s=q.value.trim().toLowerCase(),n=0;",
            "    cards.forEach(function(c){",
            "      var hit=!s||c.getAttribute('data-search').indexOf(s)>=0;",
            "      c.style.display=hit?'':'none';",
            "      if(hit)n++;",
            "    });",
            "    count.textContent=n;",
            "  });",
            "})();");

    // ---------- 导出：TXT ----------

    public static String txt(List<Row> rows, String date) {
        StringBuilder b = new StringBuilder(8192);
        b.append("GotYou 仓库导出 · ").append(date == null ? "" : date)
                .append(" · 共 ").append(rows.size()).append(" 个仓库\r\n\r\n");
        int i = 1;
        for (Row r : rows) {
            b.append(i++).append(". ").append(r.fullName).append("\r\n")
                    .append("简介：").append(r.desc().replace('\n', ' ').replace('\r', ' ')).append("\r\n")
                    .append("网址：").append(r.link()).append("\r\n\r\n");
        }
        return b.toString();
    }

    // ---------- 导出：Word .docx ----------

    private static final String CONTENT_TYPES =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
                    + "</Types>";

    private static final String ROOT_RELS =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
                    + "</Relationships>";

    public static void docx(OutputStream out, List<Row> rows, String subtitle) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out);
        entry(zip, "[Content_Types].xml", CONTENT_TYPES);
        entry(zip, "_rels/.rels", ROOT_RELS);
        entry(zip, "word/document.xml", documentXml(rows, subtitle));
        zip.finish();
        zip.flush();
    }

    private static void entry(ZipOutputStream zip, String name, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String documentXml(List<Row> rows, String subtitle) {
        StringBuilder b = new StringBuilder(16384);
        b.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">")
                .append("<w:body>")
                .append(para("GotYou 仓库导出", true, 32, "1F2328", 80))
                .append(para(subtitle == null ? "" : subtitle, false, 22, "656D76", 320));
        for (Row r : rows) {
            b.append(para(r.fullName, true, 26, "1F2328", 60))
                    .append(para(r.desc(), false, 21, "444444", 60))
                    .append(para(r.link(), false, 20, "0969DA", 240));
        }
        b.append("<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>")
                .append("<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"")
                .append(" w:header=\"720\" w:footer=\"720\" w:gutter=\"0\"/></w:sectPr>")
                .append("</w:body></w:document>");
        return b.toString();
    }

    private static String para(String text, boolean bold, int halfPt, String color, int after) {
        String t = text == null ? "" : text.replace('\r', ' ').replace('\n', ' ');
        StringBuilder b = new StringBuilder();
        b.append("<w:p><w:pPr><w:spacing w:after=\"").append(after).append("\"/></w:pPr>")
                .append("<w:r><w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\"")
                .append(" w:eastAsia=\"Microsoft YaHei\"/>");
        if (bold) b.append("<w:b/>");
        if (color != null) b.append("<w:color w:val=\"").append(color).append("\"/>");
        b.append("<w:sz w:val=\"").append(halfPt).append("\"/><w:szCs w:val=\"")
                .append(halfPt).append("\"/>");
        b.append("</w:rPr><w:t xml:space=\"preserve\">").append(xml(t))
                .append("</w:t></w:r></w:p>");
        return b.toString();
    }

    // ---------- 转义 ----------

    private static String esc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                case '\'': b.append("&#39;"); break;
                default: b.append(c);
            }
        }
        return b.toString();
    }

    private static String xml(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                case '\'': b.append("&apos;"); break;
                default:
                    if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') break;
                    b.append(c);
            }
        }
        return b.toString();
    }

    /** 写进 script 标签的 JSON：把小于号、大于号、& 转成 Unicode 转义，避免提前闭合标签。 */
    private static String json(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': b.append("\\\\"); break;
                case '"': b.append("\\\""); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                case '<': b.append("\\u003c"); break;
                case '>': b.append("\\u003e"); break;
                case '&': b.append("\\u0026"); break;
                default:
                    if (c < 0x20) b.append(String.format(Locale.US, "\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.toString();
    }
}
