package com.reminduntildone.service;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import com.reminduntildone.alarm.AlarmScheduler;
import com.reminduntildone.alarm.NotificationHelper;
import com.reminduntildone.data.SettingsStore;

public class KeepAliveService extends Service {
    public static final String ACTION_REFRESH = "com.reminduntildone.service.REFRESH_GUARD";

    public static void sync(Context context) {
        Context app = context.getApplicationContext();
        boolean enabled = SettingsStore.load(app).keepAliveNotificationEnabled;
        if (!enabled || !NotificationHelper.hasNotificationPermission(app)) {
            app.stopService(new Intent(app, KeepAliveService.class));
            return;
        }
        Intent intent = new Intent(app, KeepAliveService.class);
        intent.setAction(ACTION_REFRESH);
        try {
            app.startForegroundService(intent);
        } catch (Exception ignored) {
            // Android 12+ may restrict background FGS start in rare states; alarms still remain scheduled
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!SettingsStore.load(this).keepAliveNotificationEnabled) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }

        Notification notif = NotificationHelper.buildKeepAliveNotification(this);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                    NotificationHelper.KEEP_ALIVE_NOTIF_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            );
        } else {
            startForeground(NotificationHelper.KEEP_ALIVE_NOTIF_ID, notif);
        }
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        AlarmScheduler.rescheduleAll(this, false);
        if (SettingsStore.load(this).keepAliveNotificationEnabled) {
            sync(this);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
