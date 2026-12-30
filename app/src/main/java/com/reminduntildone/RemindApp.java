package com.reminduntildone;

import android.app.Application;

import com.reminduntildone.alarm.AlarmScheduler;
import com.reminduntildone.alarm.NotificationHelper;

public class RemindApp extends Application {
    public static final String ACTION_DATA_CHANGED = "com.reminduntildone.DATA_CHANGED";

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationHelper.ensureChannels(this);
        AlarmScheduler.rescheduleAll(this, false);
    }
}
