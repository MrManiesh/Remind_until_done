package com.reminduntildone.alarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

import com.reminduntildone.R;
import com.reminduntildone.data.ReminderRepository;
import com.reminduntildone.data.SettingsStore;
import com.reminduntildone.logic.RecurrenceEngine;
import com.reminduntildone.logic.RetryPolicy;
import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.Attachment;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.Tag;
import com.reminduntildone.ui.MainActivity;
import com.reminduntildone.ui.QuickAddActivity;

import java.time.ZoneId;
import java.util.List;

public final class NotificationHelper {
    public static final String CHANNEL_PRIMARY = "reminders_primary";
    public static final String CHANNEL_RETRY = "reminders_retry";
    public static final String CHANNEL_URGENT_ALARM = "reminders_urgent_alarm";
    public static final String CHANNEL_DIGEST = "reminders_digest";
    public static final String CHANNEL_KEEP_ALIVE = "reminders_keep_alive";
    public static final int KEEP_ALIVE_NOTIF_ID = 1001;
    public static final int DIGEST_NOTIF_ID = 1002;

    private NotificationHelper() {}

    public static void ensureChannels(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        NotificationChannel primary = new NotificationChannel(
                CHANNEL_PRIMARY,
                "Reminders",
                NotificationManager.IMPORTANCE_HIGH
        );
        primary.setDescription("Scheduled reminder alerts");
        primary.enableVibration(true);
        primary.enableLights(true);
        primary.setLightColor(Color.parseColor("#FF5A36"));
        nm.createNotificationChannel(primary);

        NotificationChannel retry = new NotificationChannel(
                CHANNEL_RETRY,
                "Persistent Follow-ups",
                NotificationManager.IMPORTANCE_HIGH
        );
        retry.setDescription("Automatic follow-up reminders until marked Done");
        retry.enableVibration(true);
        retry.enableLights(true);
        retry.setLightColor(Color.parseColor("#D97706"));
        nm.createNotificationChannel(retry);

        NotificationChannel keepAlive = new NotificationChannel(
                CHANNEL_KEEP_ALIVE,
                "Background Guard (Keep Alive)",
                NotificationManager.IMPORTANCE_LOW
        );
        keepAlive.setDescription("Silent permanent notification to keep offline reminders active");
        keepAlive.enableVibration(false);
        keepAlive.setSound(null, null);
        keepAlive.setShowBadge(false);
        nm.createNotificationChannel(keepAlive);

        NotificationChannel urgent = new NotificationChannel(
                CHANNEL_URGENT_ALARM,
                "Urgent Escalated Alarms",
                NotificationManager.IMPORTANCE_HIGH
        );
        urgent.setDescription("Loud alarm-style alerts for critical missed reminders");
        urgent.enableVibration(true);
        urgent.setVibrationPattern(new long[]{0, 500, 250, 500, 250, 500});
        urgent.setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
        );
        nm.createNotificationChannel(urgent);

        NotificationChannel digest = new NotificationChannel(
                CHANNEL_DIGEST,
                "Morning Digest",
                NotificationManager.IMPORTANCE_DEFAULT
        );
        digest.setDescription("Daily summary of reminders due today and Inbox notes");
        nm.createNotificationChannel(digest);
    }

    public static void showMorningDigestNotification(Context context) {
        ensureChannels(context);
        if (!hasNotificationPermission(context)) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        ReminderRepository repo = ReminderRepository.getInstance(context);
        List<ReminderItem> active = repo.getActiveReminders(null, 0L);
        List<ReminderItem> inbox = repo.getInboxItems(null, 0L);

        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        java.time.LocalDate today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        int dueToday = 0;
        int nagging = 0;
        StringBuilder preview = new StringBuilder();
        for (ReminderItem item : active) {
            if (item.isActiveNotification) nagging++;
            if (item.nextTriggerAt > 0) {
                java.time.LocalDate d = java.time.Instant.ofEpochMilli(item.nextTriggerAt).atZone(zone).toLocalDate();
                if (!d.isAfter(today)) {
                    dueToday++;
                    if (preview.length() > 0) preview.append(", ");
                    if (preview.length() < 90) preview.append(item.title);
                }
            }
        }
        if (dueToday == 0 && inbox.isEmpty()) return;

        String title = "Morning Digest · " + dueToday + (dueToday == 1 ? " reminder due" : " reminders due");
        StringBuilder body = new StringBuilder();
        if (nagging > 0) body.append(nagging).append(" nagging now · ");
        body.append(inbox.size()).append(" in Inbox");
        if (preview.length() > 0) {
            body.append("\nToday: ").append(preview);
        }

        Intent openMain = new Intent(context, MainActivity.class);
        openMain.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                context, 505, openMain, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notif = new Notification.Builder(context, CHANNEL_DIGEST)
                .setSmallIcon(R.drawable.ic_notif_bell)
                .setColor(0xFFFF5A36)
                .setContentTitle(title)
                .setContentText(body.toString())
                .setStyle(new Notification.BigTextStyle().bigText(body.toString()))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        nm.notify(DIGEST_NOTIF_ID, notif);
    }

    public static Notification buildKeepAliveNotification(Context context) {
        ensureChannels(context);
        ReminderRepository repo = ReminderRepository.getInstance(context);
        List<ReminderItem> active = repo.getActiveReminders(null, 0L);

        long now = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        ReminderItem nextItem = null;
        int naggingCount = 0;
        for (ReminderItem item : active) {
            if (item.isActiveNotification) naggingCount++;
            if (nextItem == null && item.nextTriggerAt > 0) {
                nextItem = item;
            }
        }

        String title = active.isEmpty()
                ? "Until Done · Guard Active"
                : "Until Done · " + active.size() + (active.size() == 1 ? " active reminder" : " active reminders");

        String body;
        if (naggingCount > 0) {
            body = naggingCount + (naggingCount == 1 ? " reminder waiting to be marked Done" : " reminders waiting to be marked Done");
        } else if (nextItem != null) {
            body = "Next: " + nextItem.title + " (" + RecurrenceEngine.formatTrigger(nextItem.nextTriggerAt, now, zone) + ")";
        } else {
            body = "Offline guard active · Tap Quick Add to capture anytime";
        }

        Intent openMain = new Intent(context, MainActivity.class);
        openMain.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPi = PendingIntent.getActivity(
                context,
                501,
                openMain,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent quickAdd = new Intent(context, QuickAddActivity.class);
        quickAdd.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent quickAddPi = PendingIntent.getActivity(
                context,
                502,
                quickAdd,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new Notification.Builder(context, CHANNEL_KEEP_ALIVE)
                .setSmallIcon(R.drawable.ic_notif_bell)
                .setColor(0xFFFF5A36)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(contentPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder(
                        R.drawable.ic_tile_add, "Quick Add", quickAddPi).build())
                .build();
    }

    public static boolean hasNotificationPermission(Context context) {
        if (Build.VERSION.SDK_INT >= 33) {
            return context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    public static int notificationId(long itemId) {
        return 10000 + (int) (itemId & 0xFFFFF);
    }

    public static void cancelNotification(Context context, long itemId) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(notificationId(itemId));
        }
    }

    public static void showReminderNotification(Context context, ReminderItem item, boolean isRetry) {
        ensureChannels(context);
        if (!hasNotificationPermission(context)) return;

        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        ReminderRepository repo = ReminderRepository.getInstance(context);
        AppSettings settings = SettingsStore.load(context);
        List<Attachment> attachments = repo.getAttachmentsForItem(item.id);
        Tag tag = item.tagId > 0 ? repo.getTagMap().get(item.tagId) : null;

        boolean useAlarmEscalation = item.escalateToAlarm && isRetry && item.retryCount >= 2;
        String channelId = useAlarmEscalation
                ? CHANNEL_URGENT_ALARM
                : (isRetry ? CHANNEL_RETRY : CHANNEL_PRIMARY);

        StringBuilder meta = new StringBuilder();
        if (isRetry && item.retryCount > 0) {
            meta.append("Follow-up #").append(item.retryCount);
        } else {
            meta.append(RecurrenceEngine.formatTime(item.hourOfDay, item.minute));
        }
        if (tag != null) {
            meta.append(" · ").append(tag.name);
        }
        if (!attachments.isEmpty()) {
            meta.append(" · ").append(attachments.size())
                    .append(attachments.size() == 1 ? " attachment" : " attachments");
        }
        int retryMins = RetryPolicy.resolveRetryIntervalMinutes(item, settings);
        if (retryMins > 0 && item.nextRetryAt > 0) {
            meta.append(" · Next retry ")
                    .append(RecurrenceEngine.formatTrigger(item.nextRetryAt, System.currentTimeMillis(), ZoneId.systemDefault()));
        }

        String contentText = (item.notes != null && !item.notes.trim().isEmpty())
                ? item.notes.trim()
                : meta.toString();

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        openIntent.putExtra(MainActivity.EXTRA_OPEN_ITEM_ID, item.id);
        PendingIntent contentPi = PendingIntent.getActivity(
                context,
                (int) (item.id * 10 + 1),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        PendingIntent donePi = actionPendingIntent(context, item.id, ReminderActionReceiver.ACTION_MARK_DONE, 2);
        PendingIntent snoozePi = actionPendingIntent(context, item.id, ReminderActionReceiver.ACTION_SNOOZE, 3);
        PendingIntent tomorrowPi = actionPendingIntent(context, item.id, ReminderActionReceiver.ACTION_TOMORROW, 4);
        PendingIntent deletePi = actionPendingIntent(context, item.id, ReminderActionReceiver.ACTION_NOTIFICATION_DISMISSED, 5);

        Notification.Builder builder = new Notification.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notif_bell)
                .setContentTitle(useAlarmEscalation ? "URGENT: " + item.title : item.title)
                .setContentText(contentText)
                .setSubText(meta.toString())
                .setColor(tag != null ? tag.colorHex : 0xFFFF5A36)
                .setContentIntent(contentPi)
                .setDeleteIntent(deletePi)
                .setOngoing(item.isSticky)
                .setAutoCancel(false)
                .setCategory(useAlarmEscalation ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder(
                        R.drawable.ic_check, "Mark Done", donePi).build())
                .addAction(new Notification.Action.Builder(
                        R.drawable.ic_snooze, "Snooze", snoozePi).build())
                .addAction(new Notification.Action.Builder(
                        R.drawable.ic_tomorrow, "Tomorrow", tomorrowPi).build());

        if (useAlarmEscalation) {
            Intent alertIntent = new Intent(context, com.reminduntildone.ui.AlarmAlertActivity.class);
            alertIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            alertIntent.putExtra(AlarmScheduler.EXTRA_ITEM_ID, item.id);
            PendingIntent fullPi = PendingIntent.getActivity(
                    context,
                    (int) (item.id * 10 + 9),
                    alertIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            builder.setFullScreenIntent(fullPi, true);
        }

        Notification.BigTextStyle bigStyle = new Notification.BigTextStyle()
                .setBigContentTitle(item.title)
                .bigText(buildBigText(item, meta.toString(), attachments));
        builder.setStyle(bigStyle);

        nm.notify(notificationId(item.id), builder.build());
    }

    private static String buildBigText(ReminderItem item, String meta, List<Attachment> attachments) {
        StringBuilder sb = new StringBuilder();
        if (item.notes != null && !item.notes.trim().isEmpty()) {
            sb.append(item.notes.trim()).append("\n");
        }
        if (!attachments.isEmpty()) {
            Attachment first = attachments.get(0);
            sb.append("Attached: ").append(first.displayName);
            if (first.contextNote != null && !first.contextNote.trim().isEmpty()) {
                sb.append(" (").append(first.contextNote.trim()).append(")");
            }
            if (attachments.size() > 1) {
                sb.append(" +").append(attachments.size() - 1).append(" more");
            }
            sb.append("\n");
        }
        if (item.isSticky) {
            sb.append("Sticky: stays pinned until marked Done\n");
        }
        sb.append(meta);
        return sb.toString().trim();
    }

    private static PendingIntent actionPendingIntent(Context context, long itemId, String action, int slot) {
        Intent intent = new Intent(context, ReminderActionReceiver.class);
        intent.setAction(action);
        intent.putExtra(AlarmScheduler.EXTRA_ITEM_ID, itemId);
        return PendingIntent.getBroadcast(
                context,
                (int) (itemId * 10 + slot),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
