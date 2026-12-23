package com.mawaqit.salah;

import android.app.*;
import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.net.Uri;
import android.os.*;
import java.io.File;

/** يشغّل الأذان في الخلفية مع إشعار فيه زر إيقاف. */
public class AdhanService extends Service {
    private MediaPlayer player;

    static File custom(Context c, String slot) { return new File(c.getFilesDir(), "fajr".equals(slot) ? "custom_adhan_fajr" : "custom_adhan"); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i == null || "stop".equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, AdhanService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, Alarms.builder(this, "adhan", "الأذان", 4, true)
            .setContentTitle(i.getStringExtra("title"))
            .addAction(android.R.drawable.ic_media_pause, "إيقاف", stop)
            .setDeleteIntent(stop).build());
        play(i.getStringExtra("sound"));
        return START_NOT_STICKY;
    }

    private void play(String sound) {
        release();
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            source(sound);
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer m) { stopSelf(); }
            });
            player.prepare();
            player.start();
        } catch (Exception e) {
            android.util.Log.e("mawaqit", "adhan", e);
            stopForeground(true);
            Alarms.show(this, "تعذّر تشغيل صوت الأذان");
            stopSelf();
        }
    }

    /* الأولوية: ملف المستخدم، ثم الملف المضمّن في التطبيق، ثم نغمة الإشعار */
    private void source(String slot) throws java.io.IOException {
        File own = custom(this, slot);
        if (own.exists()) { player.setDataSource(own.getPath()); return; }
        String asset = "fajr".equals(slot) ? "adhan_fajr.mp3" : "adhan_main.mp3";
        try {
            AssetFileDescriptor f = getAssets().openFd(asset);
            player.setDataSource(f.getFileDescriptor(), f.getStartOffset(), f.getLength());
            f.close();
        } catch (java.io.FileNotFoundException e) {
            Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            player.setDataSource(this, u);
        }
    }

    private void release() { if (player != null) { player.release(); player = null; } }

    @Override public void onDestroy() { release(); super.onDestroy(); }
}
