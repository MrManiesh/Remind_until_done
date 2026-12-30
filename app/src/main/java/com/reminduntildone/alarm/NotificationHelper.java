package com.reminduntildone.alarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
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

import java.time.ZoneId;
import java.util.List;

public final class NotificationHelper {
    public static final String CHANNEL_PRIMARY = "reminders_primary";
    public static final String CHANNEL_RETRY = "reminders_retry";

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
        primary.setLightColor(Color.parseColor("#4F46E5"));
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

        String channelId = isRetry ? CHANNEL_RETRY : CHANNEL_PRIMARY;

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
                .setContentTitle(item.title)
                .setContentText(contentText)
                .setSubText(meta.toString())
                .setColor(tag != null ? tag.colorHex : 0xFF4F46E5)
                .setContentIntent(contentPi)
                .setDeleteIntent(deletePi)
                .setOngoing(item.isSticky)
                .setAutoCancel(false)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder(
                        R.drawable.ic_check, "Mark Done", donePi).build())
                .addAction(new Notification.Action.Builder(
                        R.drawable.ic_snooze, "Snooze", snoozePi).build())
                .addAction(new Notification.Action.Builder(
                        R.drawable.ic_tomorrow, "Tomorrow", tomorrowPi).build());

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
