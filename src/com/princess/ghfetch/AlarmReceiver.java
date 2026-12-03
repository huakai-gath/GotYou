package com.princess.ghfetch;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** 定时抓取：AlarmManager 周期唤醒，到点拉起 FetchService。 */
public class AlarmReceiver extends BroadcastReceiver {
    private static final int REQ = 2001;

    @Override
    public void onReceive(Context c, Intent intent) {
        Prefs p = new Prefs(c);
        if (!p.hasToken()) return;
        FetchService.start(c, 120, false);
        // 单次闹钟需要自己续上
        int hours = p.intervalHours();
        if (hours > 0) schedule(c, hours);
    }

    /** 设定或取消定时。hours <= 0 表示取消。 */
    public static void schedule(Context c, int hours) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = pending(c, PendingIntent.FLAG_UPDATE_CURRENT);

        if (hours <= 0) {
            am.cancel(pi);
            return;
        }

        long trigger = System.currentTimeMillis() + hours * 3600_000L;
        if (Build.VERSION.SDK_INT >= 23) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
        } else {
            am.set(AlarmManager.RTC_WAKEUP, trigger, pi);
        }
    }

    private static PendingIntent pending(Context c, int flags) {
        Intent i = new Intent(c, AlarmReceiver.class);
        return PendingIntent.getBroadcast(c, REQ, i,
                flags | PendingIntent.FLAG_IMMUTABLE);
    }
}
