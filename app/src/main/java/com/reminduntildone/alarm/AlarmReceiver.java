package com.reminduntildone.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

import com.reminduntildone.RemindApp;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.data.SettingsStore;
import com.reminduntildone.logic.ReminderStateMachine;
import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.ReminderItem;

import java.time.ZoneId;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (AlarmScheduler.ACTION_MORNING_DIGEST.equals(intent.getAction())) {
            NotificationHelper.showMorningDigestNotification(context);
            com.reminduntildone.backup.AutoBackupManager.runIfDue(context);
            AlarmScheduler.scheduleMorningDigest(context);
            return;
        }
        long itemId = intent.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID, -1L);
        if (itemId <= 0) return;

        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wl = pm != null
                ? pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RemindUntilDone:AlarmWakeLock")
                : null;
        if (wl != null) {
            wl.acquire(10_000L);
        }

        try {
            ReminderRepository repo = ReminderRepository.getInstance(context);
            ReminderItem item = repo.getItem(itemId);
            if (item == null || item.isCompleted || item.isInbox) {
                AlarmScheduler.cancelAllAlarmsForItem(context, itemId);
                NotificationHelper.cancelNotification(context, itemId);
                return;
            }

            AppSettings settings = SettingsStore.load(context);
            long now = System.currentTimeMillis();
            ZoneId zone = ZoneId.systemDefault();
            String action = intent.getAction();
            ReminderStateMachine.TransitionResult res;

            boolean isRetry = false;
            if (AlarmScheduler.ACTION_PRIMARY_ALARM.equals(action)) {
                res = ReminderStateMachine.onPrimaryAlarmFired(item, settings, now, zone);
            } else if (AlarmScheduler.ACTION_RETRY_ALARM.equals(action)) {
                isRetry = true;
                res = ReminderStateMachine.onRetryAlarmFired(item, settings, now, zone);
                if (!res.item.isActiveNotification) {
                    return;
                }
            } else if (AlarmScheduler.ACTION_SNOOZE_ALARM.equals(action)) {
                res = ReminderStateMachine.onSnoozeAlarmFired(item, settings, now, zone);
            } else {
                return;
            }

            repo.saveItem(res.item);

            if (res.nextPrimaryAlarmAt > 0 && AlarmScheduler.ACTION_PRIMARY_ALARM.equals(action)) {
                AlarmScheduler.schedulePrimaryOnly(context, itemId, res.nextPrimaryAlarmAt);
            }
            if (res.nextRetryAlarmAt > 0) {
                AlarmScheduler.scheduleRetryOnly(context, itemId, res.nextRetryAlarmAt);
            }

            NotificationHelper.showReminderNotification(context, res.item, isRetry);
            com.reminduntildone.service.KeepAliveService.sync(context);

            Intent uiRefresh = new Intent(RemindApp.ACTION_DATA_CHANGED);
            uiRefresh.setPackage(context.getPackageName());
            context.sendBroadcast(uiRefresh);
        } finally {
            if (wl != null && wl.isHeld()) {
                wl.release();
            }
        }
    }
}
