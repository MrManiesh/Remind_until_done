package com.reminduntildone.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.reminduntildone.RemindApp;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.data.SettingsStore;
import com.reminduntildone.logic.ReminderStateMachine;
import com.reminduntildone.logic.RetryPolicy;
import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.Tag;

import java.time.ZoneId;

public class ReminderActionReceiver extends BroadcastReceiver {
    public static final String ACTION_MARK_DONE = "com.reminduntildone.action.MARK_DONE";
    public static final String ACTION_SNOOZE = "com.reminduntildone.action.SNOOZE";
    public static final String ACTION_TOMORROW = "com.reminduntildone.action.TOMORROW";
    public static final String ACTION_NOTIFICATION_DISMISSED = "com.reminduntildone.action.DISMISSED";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        long itemId = intent.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID, -1L);
        if (itemId <= 0) return;

        ReminderRepository repo = ReminderRepository.getInstance(context);
        ReminderItem item = repo.getItem(itemId);
        if (item == null) {
            AlarmScheduler.cancelAllAlarmsForItem(context, itemId);
            NotificationHelper.cancelNotification(context, itemId);
            return;
        }

        AppSettings settings = SettingsStore.load(context);
        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        String action = intent.getAction();

        if (ACTION_MARK_DONE.equals(action)) {
            ReminderStateMachine.TransitionResult res = ReminderStateMachine.markDone(item, now, zone);
            repo.saveItem(res.item);
            Tag tag = item.tagId > 0 ? repo.getTagMap().get(item.tagId) : null;
            repo.addCompletionRecord(item, tag, now, res.wasEarlyCompletion);

            NotificationHelper.cancelNotification(context, itemId);
            AlarmScheduler.scheduleItemAlarms(context, res.item);
        } else if (ACTION_SNOOZE.equals(action)) {
            ReminderStateMachine.TransitionResult res =
                    ReminderStateMachine.snooze(item, settings.defaultSnoozeMinutes, now);
            repo.saveItem(res.item);
            NotificationHelper.cancelNotification(context, itemId);
            AlarmScheduler.scheduleItemAlarms(context, res.item);
        } else if (ACTION_TOMORROW.equals(action)) {
            ReminderStateMachine.TransitionResult res = ReminderStateMachine.moveToTomorrow(item, now, zone);
            repo.saveItem(res.item);
            NotificationHelper.cancelNotification(context, itemId);
            AlarmScheduler.scheduleItemAlarms(context, res.item);
        } else if (ACTION_NOTIFICATION_DISMISSED.equals(action)) {
            if (!item.isCompleted && item.isActiveNotification) {
                if (item.nextRetryAt <= now) {
                    long nextRetry = RetryPolicy.computeNextRetryTime(item, settings, now, zone);
                    if (nextRetry > 0) {
                        item.nextRetryAt = nextRetry;
                        repo.saveItem(item);
                        AlarmScheduler.scheduleRetryOnly(context, itemId, nextRetry);
                    }
                }
                if (item.isSticky) {
                    NotificationHelper.showReminderNotification(context, item, item.retryCount > 0);
                }
            }
        }

        com.reminduntildone.service.KeepAliveService.sync(context);

        Intent uiRefresh = new Intent(RemindApp.ACTION_DATA_CHANGED);
        uiRefresh.setPackage(context.getPackageName());
        context.sendBroadcast(uiRefresh);
    }
}
