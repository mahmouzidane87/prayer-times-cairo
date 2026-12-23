package com.mawaqit.salah;

import android.app.*;
import android.content.*;
import android.os.Build;
import org.json.*;

/** يخزن قائمة التنبيهات القادمة (تحسبها الصفحة) ويجدول التالي منها. */
final class Alarms {
    static SharedPreferences store(Context c) { return c.getSharedPreferences("alarms", Context.MODE_PRIVATE); }

    static JSONArray events(Context c) {
        try { return new JSONArray(store(c).getString("events", "[]")); } catch (JSONException e) { return new JSONArray(); }
    }

    static PendingIntent pending(Context c, int code, String action, long ms) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(action).putExtra("ms", ms);
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void set(Context c, long ms, PendingIntent p) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        try { am.setAlarmClock(new AlarmManager.AlarmClockInfo(ms, open), p); }
        catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p); }
    }

    static void scheduleNext(Context c) {
        long after = Math.max(System.currentTimeMillis(), store(c).getLong("fired", 0));
        JSONArray a = events(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject e = a.optJSONObject(i);
            if (e != null && e.optLong("ms") > after) {
                set(c, e.optLong("ms"), pending(c, 1, "event", e.optLong("ms")));
                return;
            }
        }
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pending(c, 1, "event", 0));
    }

    /* قنوات الإشعارات (أندرويد 8+)، بالانعكاس لأننا نبني على SDK أقدم */
    static Notification.Builder builder(Context c, String id, String name, int importance, boolean quiet) {
        Notification.Builder b = new Notification.Builder(c);
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                Class<?> k = Class.forName("android.app.NotificationChannel");
                Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance(id, name, importance);
                if (quiet) k.getMethod("setSound", android.net.Uri.class, android.media.AudioAttributes.class).invoke(ch, null, null);
                NotificationManager.class.getMethod("createNotificationChannel", k).invoke(c.getSystemService(Context.NOTIFICATION_SERVICE), ch);
                Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, id);
            } catch (Exception e) { android.util.Log.e("mawaqit", "channel", e); }
        } else if (!quiet) b.setDefaults(Notification.DEFAULT_ALL);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setAutoCancel(true)
         .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        return b;
    }

    static void show(Context c, String title) {
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE))
            .notify(2, builder(c, "alerts", "تنبيهات الصلاة", 4, false).setContentTitle(title).build());
    }
}
