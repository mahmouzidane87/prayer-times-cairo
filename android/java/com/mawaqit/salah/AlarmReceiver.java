package com.mawaqit.salah;

import android.app.NotificationManager;
import android.content.*;
import android.media.AudioManager;
import android.os.Build;
import org.json.*;

public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if ("unsilence".equals(i.getAction())) { unsilence(c); return; }
        long ms = i.getLongExtra("ms", 0);
        Alarms.store(c).edit().putLong("fired", ms).apply();
        if (System.currentTimeMillis() - ms < 10 * 60000L) {
            JSONArray a = Alarms.events(c);
            for (int n = 0; n < a.length(); n++) {
                JSONObject e = a.optJSONObject(n);
                if (e != null && e.optLong("ms") == ms) fire(c, e);
            }
        }
        Alarms.scheduleNext(c);
    }

    private void fire(Context c, JSONObject e) {
        String sound = e.optString("sound"), title = e.optString("title");
        if (sound.length() > 0) play(c, title, sound);
        else if (e.optBoolean("show")) Alarms.show(c, title);
        if (e.optInt("silent") > 0) silence(c, e.optInt("silent"));
    }

    private void play(Context c, String title, String sound) {
        Intent s = new Intent(c, AdhanService.class).putExtra("title", title).putExtra("sound", sound);
        try {
            if (Build.VERSION.SDK_INT >= 26) Context.class.getMethod("startForegroundService", Intent.class).invoke(c, s);
            else c.startService(s);
        } catch (Exception x) { Alarms.show(c, title); }
    }

    private void silence(Context c, int minutes) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (!nm.isNotificationPolicyAccessGranted() || am.getRingerMode() == AudioManager.RINGER_MODE_SILENT) return;
        Alarms.store(c).edit().putInt("ringer", am.getRingerMode()).apply();
        am.setRingerMode(AudioManager.RINGER_MODE_SILENT);
        Alarms.set(c, System.currentTimeMillis() + minutes * 60000L, Alarms.pending(c, 2, "unsilence", 0));
    }

    static void unsilence(Context c) {
        int old = Alarms.store(c).getInt("ringer", -1);
        if (old < 0) return;
        try { ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).setRingerMode(old); } catch (SecurityException e) { return; }
        Alarms.store(c).edit().remove("ringer").apply();
    }
}
