package com.reminduntildone.logic;

import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.ReminderItem.RepeatType;

import java.time.ZoneId;

public final class ReminderStateMachine {
    public static final class TransitionResult {
        public final ReminderItem item;
        public final boolean wasEarlyCompletion;
        public final boolean completedPermanently;
        public final boolean rescheduledNextOccurrence;
        public final long nextPrimaryAlarmAt;
        public final long nextRetryAlarmAt;

        public TransitionResult(
                ReminderItem item,
                boolean wasEarlyCompletion,
                boolean completedPermanently,
                boolean rescheduledNextOccurrence,
                long nextPrimaryAlarmAt,
                long nextRetryAlarmAt
        ) {
            this.item = item;
            this.wasEarlyCompletion = wasEarlyCompletion;
            this.completedPermanently = completedPermanently;
            this.rescheduledNextOccurrence = rescheduledNextOccurrence;
            this.nextPrimaryAlarmAt = nextPrimaryAlarmAt;
            this.nextRetryAlarmAt = nextRetryAlarmAt;
        }
    }

    private ReminderStateMachine() {}

    public static TransitionResult onPrimaryAlarmFired(
            ReminderItem current,
            AppSettings settings,
            long nowMillis,
            ZoneId zone
    ) {
        ReminderItem updated = current.copy();
        updated.isActiveNotification = true;
        updated.retryCount = 0;
        updated.snoozedUntil = 0L;
        updated.updatedAt = nowMillis;

        long nextPrimary = 0L;
        if (updated.repeatType != RepeatType.NONE
                && updated.repeatType != RepeatType.INTERVAL_AFTER_COMPLETION) {
            nextPrimary = RecurrenceEngine.computeNextAfterOccurrence(updated, nowMillis, zone);
            updated.nextTriggerAt = nextPrimary;
        }

        long nextRetry = RetryPolicy.computeNextRetryTime(updated, settings, nowMillis, zone);
        updated.nextRetryAt = nextRetry;

        return new TransitionResult(
                updated,
                false,
                false,
                nextPrimary > 0,
                nextPrimary,
                nextRetry
        );
    }

    public static TransitionResult onRetryAlarmFired(
            ReminderItem current,
            AppSettings settings,
            long nowMillis,
            ZoneId zone
    ) {
        ReminderItem updated = current.copy();
        if (updated.isCompleted || updated.isInbox || !updated.isActiveNotification) {
            updated.nextRetryAt = 0L;
            return new TransitionResult(updated, false, false, false, 0L, 0L);
        }

        updated.retryCount = updated.retryCount + 1;
        updated.snoozedUntil = 0L;
        updated.updatedAt = nowMillis;

        long nextRetry = RetryPolicy.computeNextRetryTime(updated, settings, nowMillis, zone);
        updated.nextRetryAt = nextRetry;

        return new TransitionResult(
                updated,
                false,
                false,
                false,
                updated.nextTriggerAt,
                nextRetry
        );
    }

    public static TransitionResult onSnoozeAlarmFired(
            ReminderItem current,
            AppSettings settings,
            long nowMillis,
            ZoneId zone
    ) {
        ReminderItem updated = current.copy();
        updated.isActiveNotification = true;
        updated.snoozedUntil = 0L;
        updated.retryCount = 0;
        updated.updatedAt = nowMillis;

        long nextRetry = RetryPolicy.computeNextRetryTime(updated, settings, nowMillis, zone);
        updated.nextRetryAt = nextRetry;

        return new TransitionResult(
                updated,
                false,
                false,
                false,
                updated.nextTriggerAt,
                nextRetry
        );
    }

    public static TransitionResult markDone(
            ReminderItem current,
            long nowMillis,
            ZoneId zone
    ) {
        ReminderItem updated = current.copy();
        boolean early = RecurrenceEngine.isEarlyCompletion(current, nowMillis);
        updated.isActiveNotification = false;
        updated.retryCount = 0;
        updated.nextRetryAt = 0L;
        updated.snoozedUntil = 0L;
        updated.updatedAt = nowMillis;

        if (updated.isInbox || updated.repeatType == RepeatType.NONE) {
            updated.isCompleted = true;
            updated.completedAt = nowMillis;
            return new TransitionResult(updated, early, true, false, 0L, 0L);
        }

        // Repeating reminder:
        // If current.isActiveNotification was true, onPrimaryAlarmFired ALREADY advanced
        // nextTriggerAt to the future occurrence (> nowMillis) for fixed schedules.
        // For INTERVAL_AFTER_COMPLETION, always recompute from nowMillis.
        long nextTrigger = updated.nextTriggerAt;
        if (updated.repeatType == RepeatType.INTERVAL_AFTER_COMPLETION
                || !current.isActiveNotification
                || nextTrigger <= nowMillis) {
            nextTrigger = RecurrenceEngine.computeNextAfterOccurrence(updated, nowMillis, zone);
            updated.nextTriggerAt = nextTrigger;
        }

        return new TransitionResult(updated, early, false, nextTrigger > 0, nextTrigger, 0L);
    }

    public static TransitionResult snooze(
            ReminderItem current,
            int snoozeMinutes,
            long nowMillis
    ) {
        ReminderItem updated = current.copy();
        int minutes = Math.max(1, snoozeMinutes);
        long snoozeUntil = nowMillis + minutes * 60_000L;
        updated.isActiveNotification = false;
        updated.nextRetryAt = 0L;
        updated.retryCount = 0;
        updated.snoozedUntil = snoozeUntil;
        updated.updatedAt = nowMillis;

        return new TransitionResult(updated, false, false, false, updated.nextTriggerAt, 0L);
    }

    public static TransitionResult deferUntil(
            ReminderItem current,
            long targetMillis,
            long nowMillis,
            ZoneId zone
    ) {
        ReminderItem updated = current.copy();
        updated.isInbox = false;
        updated.isCompleted = false;
        updated.isActiveNotification = false;
        updated.retryCount = 0;
        updated.nextRetryAt = 0L;
        updated.updatedAt = nowMillis;

        if (updated.repeatType != RepeatType.NONE
                && updated.repeatType != RepeatType.INTERVAL_AFTER_COMPLETION
                && updated.nextTriggerAt > nowMillis
                && targetMillis < updated.nextTriggerAt) {
            updated.snoozedUntil = targetMillis;
            return new TransitionResult(updated, false, false, false, updated.nextTriggerAt, 0L);
        }

        updated.snoozedUntil = 0L;
        updated.nextTriggerAt = targetMillis;
        if (updated.repeatType == RepeatType.NONE) {
            java.time.ZonedDateTime zdt = java.time.Instant.ofEpochMilli(targetMillis).atZone(zone);
            updated.hourOfDay = zdt.getHour();
            updated.minute = zdt.getMinute();
        }
        return new TransitionResult(updated, false, false, true, targetMillis, 0L);
    }

    public static TransitionResult moveToTomorrow(
            ReminderItem current,
            long nowMillis,
            ZoneId zone
    ) {
        ReminderItem updated = current.copy();
        updated.isInbox = false;
        updated.isCompleted = false;
        updated.isActiveNotification = false;
        updated.retryCount = 0;
        updated.nextRetryAt = 0L;
        updated.snoozedUntil = 0L;
        updated.updatedAt = nowMillis;

        long tomorrowAtTime = RecurrenceEngine.computeTomorrowTrigger(
                updated.hourOfDay,
                updated.minute,
                nowMillis,
                zone
        );
        updated.nextTriggerAt = tomorrowAtTime;

        return new TransitionResult(updated, false, false, true, tomorrowAtTime, 0L);
    }
}
