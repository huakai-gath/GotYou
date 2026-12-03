package com.princess.ghfetch;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** 评分：0.35*log10(stars) + 0.45*log10(7日日均新增+1) + 0.20*新鲜度，再乘惩罚。 */
public class Ranker {
    private static final SimpleDateFormat FMT = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);

    static {
        FMT.setTimeZone(TimeZone.getDefault());
    }

    public static synchronized int daysAgo(String dateStr) {
        if (dateStr == null || dateStr.length() < 10) return 9999;
        try {
            Date d = FMT.parse(dateStr.substring(0, 10));
            Calendar a = Calendar.getInstance();
            Calendar b = Calendar.getInstance();
            b.setTime(d);
            a.set(Calendar.HOUR_OF_DAY, 0);
            a.set(Calendar.MINUTE, 0);
            a.set(Calendar.SECOND, 0);
            a.set(Calendar.MILLISECOND, 0);
            b.set(Calendar.HOUR_OF_DAY, 0);
            b.set(Calendar.MINUTE, 0);
            b.set(Calendar.SECOND, 0);
            b.set(Calendar.MILLISECOND, 0);
            long diff = a.getTimeInMillis() - b.getTimeInMillis();
            return (int) (diff / 86400000L);
        } catch (Exception e) {
            return 9999;
        }
    }

    public static synchronized String today() {
        return FMT.format(new Date());
    }

    /**
     * @param snapshots 该仓库的历史快照：日期 -> star 数
     */
    public static double score(int stars, int forks, boolean archived, String pushedAt,
                               Map<String, Integer> snapshots) {
        int todayD = 0;
        Double d7 = null;
        if (snapshots != null && !snapshots.isEmpty()) {
            Integer cur = snapshots.get(today());
            if (cur == null) cur = stars;
            Integer old = snapshots.get(dayBefore(7));
            if (old != null) d7 = (Math.max(cur - old, 0)) / 7.0;
        }

        double growth = d7 == null ? 0.0 : Math.log10(Math.max(d7, 0.0) + 1.0);
        double fresh = Math.exp(-daysAgo(pushedAt) / 60.0);
        double base = 0.35 * Math.log10(Math.max(stars, 1))
                + 0.45 * growth
                + 0.20 * fresh;

        double penalty = 1.0;
        if (archived) penalty *= 0.5;
        if (stars > 5000 && forks < stars * 0.02) penalty *= 0.7;
        if (daysAgo(pushedAt) > 365) penalty *= 0.6;
        return base * penalty;
    }

    private static String dayBefore(int n) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -n);
        return FMT.format(c.getTime());
    }

    public static Map<String, Integer> emptySnaps() {
        return new HashMap<>();
    }

    /** 抓取结束后全库重算一遍评分。 */
    public static void recalcAll(DbHelper db) {
        android.database.sqlite.SQLiteDatabase w = db.getWritableDatabase();
        List<Object[]> rows = new ArrayList<>();
        try (android.database.Cursor c = w.rawQuery(
                "SELECT full_name,stars,forks,archived,pushed_at FROM repo", null)) {
            while (c.moveToNext()) {
                rows.add(new Object[]{c.getString(0), c.getInt(1), c.getInt(2),
                        c.getInt(3) == 1, c.getString(4)});
            }
        }
        String today = today();
        for (Object[] r : rows) {
            String full = (String) r[0];
            Map<String, Integer> snaps = emptySnaps();
            try (android.database.Cursor c = w.rawQuery(
                    "SELECT day,stars FROM snapshot WHERE full_name=?", new String[]{full})) {
                while (c.moveToNext()) snaps.put(c.getString(0), c.getInt(1));
            }
            snaps.put(today, (Integer) r[1]);
            double s = score((Integer) r[1], (Integer) r[2], (Boolean) r[3],
                    (String) r[4], snaps);
            android.content.ContentValues v = new android.content.ContentValues();
            v.put("score", s);
            w.update("repo", v, "full_name=?", new String[]{full});
        }
    }
}
