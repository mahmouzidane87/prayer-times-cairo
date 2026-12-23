package com.mawaqit.salah;

import android.content.*;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        AlarmReceiver.unsilence(c);
        if (Intent.ACTION_TIME_CHANGED.equals(i.getAction())) Alarms.store(c).edit().remove("fired").apply();
        Alarms.scheduleNext(c);
    }
}
