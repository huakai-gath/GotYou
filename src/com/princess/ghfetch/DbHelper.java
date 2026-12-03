package com.princess.ghfetch;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 无种子库时从 assets 拷一份，之后所有读写都走副本。 */
public class DbHelper extends SQLiteOpenHelper {
    public static final String DB_NAME = "gh.db";
    private static final int VERSION = 2;

    private final Context ctx;

    public DbHelper(Context c) {
        super(c, DB_NAME, null, VERSION);
        this.ctx = c.getApplicationContext();
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(false);
    }

    /** 首次开库前把 assets/seed.db 铺到私有目录。必须在 getWritableDatabase 前调用。 */
    public static void seedIfNeeded(Context c) {
        File f = c.getDatabasePath(DB_NAME);
        if (f.exists() && f.length() > 1024) return;
        File dir = f.getParentFile();
        if (dir != null && !dir.exists()) dir.mkdirs();
        try (InputStream in = c.getAssets().open("seed.db");
             OutputStream out = new FileOutputStream(f)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        } catch (IOException e) {
            throw new RuntimeException("种子数据库导入失败", e);
        }
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS repo(" +
                "full_name TEXT PRIMARY KEY, url TEXT, descr TEXT, lang TEXT, topics TEXT," +
                "stars INTEGER, forks INTEGER, issues INTEGER, created_at TEXT, pushed_at TEXT," +
                "archived INTEGER, first_seen TEXT, last_seen TEXT, groups TEXT, score REAL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS snapshot(" +
                "full_name TEXT, day TEXT, stars INTEGER, PRIMARY KEY(full_name,day))");
        db.execSQL("CREATE TABLE IF NOT EXISTS meta(k TEXT PRIMARY KEY, v TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS custom_group(" +
                "name TEXT PRIMARY KEY, keywords TEXT, enabled INTEGER DEFAULT 1)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_repo_score ON repo(score DESC)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_repo_stars ON repo(stars DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        db.execSQL("CREATE TABLE IF NOT EXISTS custom_group(" +
                "name TEXT PRIMARY KEY, keywords TEXT, enabled INTEGER DEFAULT 1)");
        ensureExtraColumns(db);
    }

    /**
     * 老库里没有这些扩展列，开库时逐列补齐。
     * 单独抽出来是因为种子库直接拷进来的情况不会走 onUpgrade。
     */
    public void ensureExtraColumns(SQLiteDatabase db) {
        String[] cols = {
                "fav INTEGER DEFAULT 0",       // 收藏
                "hidden INTEGER DEFAULT 0",    // 右滑删除后的隐藏标记
                "deep INTEGER DEFAULT 0",      // 是否已读 README 做过二档精筛
                "deep_score REAL DEFAULT 0",   // 二档精筛的匹配分
                "avail TEXT DEFAULT ''",       // 国内可用性：ok / partial / block / unknown
                "note TEXT DEFAULT ''"         // 中文一句话定位（详情页展示）
        };
        for (String col : cols) {
            try {
                db.execSQL("ALTER TABLE repo ADD COLUMN " + col);
            } catch (Exception ignored) {
                // 列已存在
            }
        }
    }

    @Override
    public SQLiteDatabase getWritableDatabase() {
        SQLiteDatabase db = super.getWritableDatabase();
        ensureExtraColumns(db);
        return db;
    }

    @Override
    public SQLiteDatabase getReadableDatabase() {
        SQLiteDatabase db = super.getReadableDatabase();
        ensureExtraColumns(db);
        return db;
    }

    // ---------- 自定义分类 ----------

    public static class CustomGroup {
        public String name;
        public String keywords;
        public boolean enabled = true;

        public CustomGroup(String n, String k, boolean e) {
            name = n; keywords = k; enabled = e;
        }
    }

    public List<CustomGroup> loadCustomGroups() {
        List<CustomGroup> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT name,keywords,enabled FROM custom_group ORDER BY name", null)) {
            while (c.moveToNext()) {
                out.add(new CustomGroup(c.getString(0), c.getString(1), c.getInt(2) == 1));
            }
        }
        return out;
    }

    public void saveCustomGroup(String name, String keywords) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("keywords", keywords);
        v.put("enabled", 1);
        getWritableDatabase().insertWithOnConflict("custom_group", null, v,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void deleteCustomGroup(String name) {
        getWritableDatabase().delete("custom_group", "name=?", new String[]{name});
    }

    public void setCustomGroupEnabled(String name, boolean on) {
        ContentValues v = new ContentValues();
        v.put("enabled", on ? 1 : 0);
        getWritableDatabase().update("custom_group", v, "name=?", new String[]{name});
    }

    // ---------- 交互状态 ----------

    public void setFav(String fullName, boolean on) {
        ContentValues v = new ContentValues();
        v.put("fav", on ? 1 : 0);
        getWritableDatabase().update("repo", v, "full_name=?", new String[]{fullName});
    }

    public boolean isFav(String fullName) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT fav FROM repo WHERE full_name=?", new String[]{fullName})) {
            return c.moveToFirst() && c.getInt(0) == 1;
        }
    }

    /** 右滑删除：只打隐藏标记，数据留着，随时能恢复。 */
    public void setHidden(String fullName, boolean on) {
        ContentValues v = new ContentValues();
        v.put("hidden", on ? 1 : 0);
        getWritableDatabase().update("repo", v, "full_name=?", new String[]{fullName});
    }

    public void clearHidden() {
        ContentValues v = new ContentValues();
        v.put("hidden", 0);
        getWritableDatabase().update("repo", v, null, null);
    }

    public int hiddenCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM repo WHERE hidden=1", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public int favCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM repo WHERE fav=1", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public void setAvail(String fullName, String avail) {
        ContentValues v = new ContentValues();
        v.put("avail", avail == null ? "" : avail);
        getWritableDatabase().update("repo", v, "full_name=?", new String[]{fullName});
    }

    public void setNote(String fullName, String note) {
        ContentValues v = new ContentValues();
        v.put("note", note == null ? "" : note);
        getWritableDatabase().update("repo", v, "full_name=?", new String[]{fullName});
    }

    // ---------- meta ----------

    public String getMeta(String k, String def) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT v FROM meta WHERE k=?", new String[]{k})) {
            return c.moveToFirst() ? c.getString(0) : def;
        }
    }

    public void setMeta(String k, String v) {
        ContentValues cv = new ContentValues();
        cv.put("k", k);
        cv.put("v", v);
        getWritableDatabase().insertWithOnConflict("meta", null, cv,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    // ---------- 查询 ----------

    public int repoCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM repo", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    /** 现有库里出现过的所有分组名，供筛选条显示。分自定义与内置两类。 */
    public List<String> distinctGroups() {
        List<String> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT DISTINCT groups FROM repo WHERE groups IS NOT NULL AND groups<>''", null)) {
            while (c.moveToNext()) {
                for (String g : c.getString(0).split(",")) {
                    String t = g.trim();
                    if (!t.isEmpty() && !out.contains(t)) out.add(t);
                }
            }
        }
        return out;
    }

    /**
     * 导入 HTML 解析出的条目。
     * 已有的只更新简介和网址，保留星级、收藏、隐藏等本地状态；
     * 新条目只填三个字段，归到「导入」分组，等下次联网抓取再补全。
     */
    public int[] importRows(List<Backup.Row> rows) {
        int added = 0, updated = 0, skipped = 0;
        if (rows == null || rows.isEmpty()) return new int[]{0, 0, 0};
        SQLiteDatabase w = getWritableDatabase();
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date());
        w.beginTransaction();
        try {
            for (Backup.Row r : rows) {
                String full = GitHubLink.normalizeRepo(r.fullName);
                if (full == null) {
                    skipped++;
                    continue;
                }
                String descr = r.descr == null ? "" : r.descr.trim();
                String url = r.url == null || r.url.trim().isEmpty()
                        ? "https://github.com/" + full : r.url.trim();

                String actual = null;
                try (Cursor c = w.rawQuery(
                        "SELECT full_name FROM repo WHERE full_name=? COLLATE NOCASE LIMIT 1",
                        new String[]{full})) {
                    if (c.moveToFirst()) actual = c.getString(0);
                }

                if (actual != null) {
                    ContentValues v = new ContentValues();
                    if (!descr.isEmpty()) v.put("descr", descr);
                    v.put("url", url);
                    w.update("repo", v, "full_name=?", new String[]{actual});
                    updated++;
                } else {
                    ContentValues v = new ContentValues();
                    v.put("full_name", full);
                    v.put("url", url);
                    v.put("descr", descr);
                    v.put("lang", "");
                    v.put("topics", "");
                    v.put("stars", 0);
                    v.put("forks", 0);
                    v.put("issues", 0);
                    v.put("created_at", "");
                    v.put("pushed_at", "");
                    v.put("archived", 0);
                    v.put("first_seen", today);
                    v.put("last_seen", today);
                    v.put("groups", "导入");
                    v.put("score", 0.0);
                    v.put("avail", Availability.judge(full, descr, "", ""));
                    v.put("note", "");
                    w.insertWithOnConflict("repo", null, v, SQLiteDatabase.CONFLICT_REPLACE);
                    added++;
                }
            }
            w.setTransactionSuccessful();
        } finally {
            w.endTransaction();
        }
        return new int[]{added, updated, skipped};
    }

    public SQLiteDatabase db() {
        return getReadableDatabase();
    }
}
