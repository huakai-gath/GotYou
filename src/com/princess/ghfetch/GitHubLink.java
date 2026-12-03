package com.princess.ghfetch;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从 GitHub 链接里取出 owner/repo，不联网。
 *
 * 支持 https://github.com/o/r、带 .git / 尾斜杠 / issue / PR / 子路径的链接，
 * 也支持 git@github.com:o/r.git。链接里夹着别的话也能把仓库挑出来。
 */
public final class GitHubLink {

    private static final Pattern WEB = Pattern.compile(
            "(?<![A-Za-z0-9.-])(?:https?://)?(?:www\\.)?github\\.com/" +
                    "([A-Za-z0-9-]+)/([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SSH = Pattern.compile(
            "(?<![A-Za-z0-9.-])(?:git@|ssh://git@)github\\.com[:/]" +
                    "([A-Za-z0-9-]+)/([A-Za-z0-9._-]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OWNER =
            Pattern.compile("[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?");
    private static final Pattern REPO = Pattern.compile("[A-Za-z0-9._-]{1,100}");

    /** GitHub 自己的功能页，不是用户仓库，宽松解析 HTML 时要排掉。 */
    private static final Set<String> RESERVED = new HashSet<>(Arrays.asList(
            "about", "apps", "blog", "codespaces", "collections", "contact",
            "customer-stories", "dashboard", "discussions", "enterprise", "events",
            "explore", "features", "git-guides", "guides", "issues", "join", "login",
            "marketplace", "mobile", "new", "notifications", "open-source",
            "organizations", "orgs", "partners", "personal", "premium-support",
            "pricing", "pulls", "readme", "releases", "resources", "search",
            "security", "settings", "site", "solutions", "sponsors", "topics",
            "trending", "users"
    ));

    private GitHubLink() {
    }

    /** 从一段文字或链接里取 owner/repo；取不到返回 null。 */
    public static String repoOf(String input) {
        if (input == null) return null;
        String s = input.trim();
        if (s.isEmpty()) return null;
        Matcher m = WEB.matcher(s);
        if (!m.find()) {
            m = SSH.matcher(s);
            if (!m.find()) return null;
        }
        return check(m.group(1), m.group(2));
    }

    /** 把 owner/repo、带 .git 的写法或链接统一成 owner/repo。 */
    public static String normalizeRepo(String input) {
        if (input == null) return null;
        String t = input.trim();
        if (t.isEmpty()) return null;

        String fromUrl = repoOf(t);
        if (fromUrl != null) return fromUrl;

        if (t.startsWith("<") && t.endsWith(">")) t = t.substring(1, t.length() - 1).trim();
        t = t.replace('\\', '/');
        while (t.startsWith("/")) t = t.substring(1);

        int cut = t.length();
        for (char c : new char[]{'?', '#', ' '}) {
            int i = t.indexOf(c);
            if (i >= 0 && i < cut) cut = i;
        }
        t = t.substring(0, cut);
        while (t.endsWith("/")) t = t.substring(0, t.length() - 1);
        if (t.endsWith(".git")) t = t.substring(0, t.length() - 4);

        String[] p = t.split("/");
        if (p.length >= 2) return check(p[0], p[1]);
        return null;
    }

    private static String check(String owner, String repo) {
        if (owner == null || repo == null) return null;
        String r = repo;
        if (r.endsWith(".git")) r = r.substring(0, r.length() - 4);
        if (!OWNER.matcher(owner).matches() || !REPO.matcher(r).matches()) return null;
        if (r.equals(".") || r.equals("..")) return null;
        if (RESERVED.contains(owner.toLowerCase(Locale.US))) return null;
        return owner + "/" + r;
    }
}
