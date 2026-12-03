package com.princess.ghfetch;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import java.io.InputStream;
import java.util.List;

/** 前台服务跑抓取，带通知进度；结束写 meta 并广播。 */
public class FetchService extends Service {
    public static final String ACTION_START = "com.princess.ghfetch.FETCH_START";
    public static final String ACTION_DONE = "com.princess.ghfetch.FETCH_DONE";
    public static final String EXTRA_BUDGET = "budget";
    public static final String EXTRA_MANUAL = "manual";

    private static final String CH_ID = "fetch";
    private static final int NOTI_ID = 1001;

    private Fetcher fetcher;
    private volatile boolean running = false;

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        if (running) return START_NOT_STICKY;

        int budget = intent.getIntExtra(EXTRA_BUDGET, 200);
        boolean manual = intent.getBooleanExtra(EXTRA_MANUAL, true);

        startForeground(NOTI_ID, buildNoti("准备抓取…", 0, 0));

        DbHelper db = new DbHelper(this);
        Prefs prefs = new Prefs(this);

        running = true;
        fetcher = new Fetcher(db, prefs);

        final int fBudget = budget;
        new Thread(() -> {
            try {
                List<Fetcher.Query> queries = Fetcher.buildQueries(loadConfig());                // 追加自定义分类
                for (DbHelper.CustomGroup cg : db.loadCustomGroups()) {
                    if (!cg.enabled) continue;
                    for (String kw : cg.keywords.split("[,\\n]")) {
                        String k = kw.trim();
                        if (k.isEmpty()) continue;
                        for (String shard : new String[]{"100..800", "800..3000",
                                "3000..10000", ">10000"}) {
                            queries.add(new Fetcher.Query(cg.name, k, shard));
                        }
                    }
                }

                fetcher.run(queries, fBudget, new Fetcher.Progress() {
                    @Override
                    public void onProgress(int idx, int total, int collected, String msg) {
                        updateNoti("抓取中 " + idx + "/" + total + " · 已收录 " + collected, idx, total);
                    }

                    @Override
                    public void onDone(int collected, int total, String error) {
                        try {
                            Ranker.recalcAll(db);
                        } catch (Exception ignored) {
                        }
                        prefs.setLastFetchAt(System.currentTimeMillis());
                        finish(collected, error);
                    }
                }, prefs.filterTier() == 1 ? new Fetcher.DeepProgress() {
                    @Override
                    public void onDeep(int i, int total, String fullName, int matched) {
                        updateNoti("精筛 " + i + "/" + total + " · " + fullName, i, total);
                    }

                    @Override
                    public void onDeepDone(int checked, int kept, String error) {
                        updateNoti("精筛完成，读了 " + checked + " 个 README", 0, 0);
                    }
                } : null);
            } catch (Exception e) {
                finish(0, e.getMessage());
            }
        }, "fetch-worker").start();

        return START_NOT_STICKY;
    }

    private String loadConfig() throws Exception {
        try (InputStream in = getAssets().open("config.json")) {
            byte[] buf = new byte[(int) in.available()];
            int n = in.read(buf);
            return new String(buf, 0, Math.max(n, 0), "UTF-8");
        }
    }

    private void finish(int collected, String error) {
        // 抓完先把全库可用性重判一遍，纯本地，让列表的国内可用标记立刻生效
        try {
            new Fetcher(new DbHelper(this), new Prefs(this)).refreshAvailability();
        } catch (Exception ignored) {
        }

        running = false;
        String text = error == null
                ? ("抓取完成，新增收录 " + collected)
                : ("抓取结束：" + error);
        // 完成通知
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            Notification n = new Notification.Builder(this, CH_ID)
                    .setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setContentTitle("GotYou")
                    .setContentText(text)
                    .setAutoCancel(true)
                    .build();
            nm.notify(NOTI_ID + 1, n);
        }

        Intent done = new Intent(ACTION_DONE);
        done.setPackage(getPackageName());
        done.putExtra("collected", collected);
        done.putExtra("error", error);
        sendBroadcast(done);

        stopForeground(true);
        stopSelf();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel ch = new NotificationChannel(CH_ID,
                        "抓取进度", NotificationManager.IMPORTANCE_LOW);
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
        }
    }

    private Notification buildNoti(String text, int idx, int total) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH_ID)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("GotYou")
                .setContentText(text)
                .setContentIntent(pi)
                .setOngoing(true);
        if (total > 0) {
            b.setProgress(total, idx, false);
        } else {
            b.setProgress(0, 0, true);
        }
        return b.build();
    }

    private void updateNoti(String text, int idx, int total) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTI_ID, buildNoti(text, idx, total));
    }

    public static void start(Context c, int budget, boolean manual) {
        Intent i = new Intent(c, FetchService.class);
        i.setAction(ACTION_START);
        i.putExtra(EXTRA_BUDGET, budget);
        i.putExtra(EXTRA_MANUAL, manual);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    @Override
    public void onDestroy() {
        if (fetcher != null) fetcher.cancel();
        super.onDestroy();
    }
}
