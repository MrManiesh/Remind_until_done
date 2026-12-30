package com.reminduntildone.logic;

import com.reminduntildone.model.AppSettings;
import com.reminduntildone.model.ReminderItem;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public final class RetryPolicy {
    private RetryPolicy() {}

    public static int resolveRetryIntervalMinutes(ReminderItem item, AppSettings settings) {
        if (item.retryIntervalMinutes == ReminderItem.RETRY_USE_DEFAULT) {
            return Math.max(0, settings.defaultRetryMinutes);
        }
        return Math.max(0, item.retryIntervalMinutes);
    }

    public static boolean isInQuietHours(long epochMillis, AppSettings settings, ZoneId zone) {
        if (!settings.quietHoursEnabled) return false;
        ZonedDateTime zdt = Instant.ofEpochMilli(epochMillis).atZone(zone);
        int minuteOfDay = zdt.getHour() * 60 + zdt.getMinute();
        int start = settings.quietStartMinutes;
        int end = settings.quietEndMinutes;
        if (start == end) return false;
        if (start < end) {
            return minuteOfDay >= start && minuteOfDay < end;
        } else {
            // Overnight wraparound, e.g., 23:00 (1380) to 07:00 (420)
            return minuteOfDay >= start || minuteOfDay < end;
        }
    }

    public static long computeQuietHoursEnd(long epochMillis, AppSettings settings, ZoneId zone) {
        ZonedDateTime zdt = Instant.ofEpochMilli(epochMillis).atZone(zone);
        int minuteOfDay = zdt.getHour() * 60 + zdt.getMinute();
        int start = settings.quietStartMinutes;
        int end = settings.quietEndMinutes;
        LocalDate endDate = zdt.toLocalDate();
        if (start > end && minuteOfDay >= start) {
            endDate = endDate.plusDays(1);
        }
        LocalTime endTime = LocalTime.of(end / 60, end % 60);
        return ZonedDateTime.of(endDate, endTime, zone).toInstant().toEpochMilli();
    }

    /**
     * Computes the next retry timestamp in epoch millis, or 0 if no further retry
     * should be scheduled (Off, max retry count reached, or quiet hours cutoff).
     */
    public static long computeNextRetryTime(
            ReminderItem item,
            AppSettings settings,
            long nowMillis,
            ZoneId zone
    ) {
        if (item.isInbox || item.isCompleted) return 0L;
        int intervalMinutes = resolveRetryIntervalMinutes(item, settings);
        if (intervalMinutes <= 0) return 0L;

        if (settings.maxRetryCount > 0 && item.retryCount >= settings.maxRetryCount) {
            return 0L;
        }

        long candidate = nowMillis + intervalMinutes * 60_000L;
        if (isInQuietHours(candidate, settings, zone)) {
            if (!settings.resumeAfterQuietHours) {
                return 0L;
            }
            candidate = computeQuietHoursEnd(candidate, settings, zone);
            if (candidate <= nowMillis) {
                return 0L;
            }
        }
        return candidate;
    }

    public static String formatMinutesOfDay(int minutesOfDay) {
        int clamped = ((minutesOfDay % 1440) + 1440) % 1440;
        return RecurrenceEngine.formatTime(clamped / 60, clamped % 60);
    }

    public static String formatIntervalLabel(int intervalMinutes) {
        if (intervalMinutes == ReminderItem.RETRY_USE_DEFAULT) return "App Default";
        if (intervalMinutes <= 0) return "Off";
        if (intervalMinutes < 60) return intervalMinutes + " min";
        int hrs = intervalMinutes / 60;
        return hrs == 1 ? "1 hr" : hrs + " hrs";
    }
}
