package com.reminduntildone.alarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.data.SettingsStore;
import com.reminduntildone.logic.RecurrenceEngine;
import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.ReminderItem;

import java.time.ZoneId;
import java.util.List;

public final class AlarmScheduler {
    public static final String ACTION_PRIMARY_ALARM = "com.reminduntildone.action.PRIMARY_ALARM";
    public static final String ACTION_RETRY_ALARM = "com.reminduntildone.action.RETRY_ALARM";
    public static final String ACTION_SNOOZE_ALARM = "com.reminduntildone.action.SNOOZE_ALARM";
    public static final String ACTION_MORNING_DIGEST = "com.reminduntildone.action.MORNING_DIGEST";
    public static final String EXTRA_ITEM_ID = "item_id";
    private static final int REQ_MORNING_DIGEST = 900001;

    private AlarmScheduler() {}

    public static boolean canScheduleExact(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return false;
        if (Build.VERSION.SDK_INT >= 31) {
            return am.canScheduleExactAlarms();
        }
        return true;
    }

    public static void scheduleItemAlarms(Context context, ReminderItem item) {
        cancelAllAlarmsForItem(context, item.id);
        if (item.isInbox || item.isCompleted) {
            return;
        }
        long now = System.currentTimeMillis();

        if (item.nextTriggerAt > 0) {
            long trigger = Math.max(item.nextTriggerAt, now + 1000L);
            if (item.nextTriggerAt > now || (!item.isActiveNotification && item.snoozedUntil <= 0)) {
                setAlarm(context, item.id, ACTION_PRIMARY_ALARM, trigger, requestCodePrimary(item.id));
            }
        }

        if (item.snoozedUntil > 0) {
            long snoozeAt = Math.max(item.snoozedUntil, now + 1000L);
            setAlarm(context, item.id, ACTION_SNOOZE_ALARM, snoozeAt, requestCodeSnooze(item.id));
        }

        if (item.isActiveNotification && item.nextRetryAt > 0) {
            long retryAt = Math.max(item.nextRetryAt, now + 1000L);
            setAlarm(context, item.id, ACTION_RETRY_ALARM, retryAt, requestCodeRetry(item.id));
        }
    }

    public static void schedulePrimaryOnly(Context context, long itemId, long triggerAt) {
        if (triggerAt <= 0) return;
        long when = Math.max(triggerAt, System.currentTimeMillis() + 500L);
        setAlarm(context, itemId, ACTION_PRIMARY_ALARM, when, requestCodePrimary(itemId));
    }

    public static void scheduleRetryOnly(Context context, long itemId, long retryAt) {
        if (retryAt <= 0) return;
        long when = Math.max(retryAt, System.currentTimeMillis() + 500L);
        setAlarm(context, itemId, ACTION_RETRY_ALARM, when, requestCodeRetry(itemId));
    }

    public static void scheduleSnoozeOnly(Context context, long itemId, long snoozeAt) {
        if (snoozeAt <= 0) return;
        long when = Math.max(snoozeAt, System.currentTimeMillis() + 500L);
        setAlarm(context, itemId, ACTION_SNOOZE_ALARM, when, requestCodeSnooze(itemId));
    }

    public static void cancelAllAlarmsForItem(Context context, long itemId) {
        cancelAlarm(context, itemId, ACTION_PRIMARY_ALARM, requestCodePrimary(itemId));
        cancelAlarm(context, itemId, ACTION_RETRY_ALARM, requestCodeRetry(itemId));
        cancelAlarm(context, itemId, ACTION_SNOOZE_ALARM, requestCodeSnooze(itemId));
    }

    public static void cancelRetryAndSnooze(Context context, long itemId) {
        cancelAlarm(context, itemId, ACTION_RETRY_ALARM, requestCodeRetry(itemId));
        cancelAlarm(context, itemId, ACTION_SNOOZE_ALARM, requestCodeSnooze(itemId));
    }

    public static void rescheduleAll(Context context, boolean repostActiveNotifications) {
        ReminderRepository repo = ReminderRepository.getInstance(context);
        List<ReminderItem> items = repo.getAllScheduledForReschedule();
        for (ReminderItem item : items) {
            scheduleItemAlarms(context, item);
            if (repostActiveNotifications && item.isActiveNotification) {
                NotificationHelper.showReminderNotification(context, item, item.retryCount > 0);
            }
        }
        scheduleMorningDigest(context);
    }

    public static void scheduleMorningDigest(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.setAction(ACTION_MORNING_DIGEST);
        PendingIntent pi = PendingIntent.getBroadcast(
                context,
                REQ_MORNING_DIGEST,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        AppSettings settings = SettingsStore.load(context);
        if (!settings.morningDigestEnabled) {
            am.cancel(pi);
            pi.cancel();
            return;
        }
        long nextAt = RecurrenceEngine.computeMorningDigestNext(
                settings.morningDigestMinutes, System.currentTimeMillis(), ZoneId.systemDefault());
        if (canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextAt, pi);
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextAt, pi);
        }
    }

    private static void setAlarm(Context context, long itemId, String action, long triggerAt, int reqCode) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = buildPendingIntent(context, itemId, action, reqCode);
        if (canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
        }
    }

    private static void cancelAlarm(Context context, long itemId, String action, int reqCode) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = buildPendingIntent(context, itemId, action, reqCode);
        am.cancel(pi);
        pi.cancel();
    }

    private static PendingIntent buildPendingIntent(Context context, long itemId, String action, int reqCode) {
        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.setAction(action);
        intent.putExtra(EXTRA_ITEM_ID, itemId);
        return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private static int requestCodePrimary(long itemId) {
        return (int) ((itemId * 3) + 1);
    }

    private static int requestCodeRetry(long itemId) {
        return (int) ((itemId * 3) + 2);
    }

    private static int requestCodeSnooze(long itemId) {
        return (int) ((itemId * 3) + 3);
    }
}
