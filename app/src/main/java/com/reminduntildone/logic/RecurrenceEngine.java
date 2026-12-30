package com.reminduntildone.logic;

import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.ReminderItem.RepeatType;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class RecurrenceEngine {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault());
    private static final DateTimeFormatter DATE_TIME_FMT =
            DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a", Locale.getDefault());

    private RecurrenceEngine() {}

    public static int dayOfWeekToBit(DayOfWeek dow) {
        return 1 << (dow.getValue() - 1);
    }

    public static boolean isDaySelected(int daysMask, DayOfWeek dow) {
        if (daysMask == 0) return true;
        return (daysMask & dayOfWeekToBit(dow)) != 0;
    }

    public static long computeInitialTrigger(
            LocalDate startDate,
            int hour,
            int minute,
            RepeatType repeatType,
            int daysMask,
            long nowMillis,
            boolean advancePastToFuture,
            ZoneId zone
    ) {
        LocalDate date = startDate != null ? startDate : LocalDate.now(zone);
        ZonedDateTime candidate = ZonedDateTime.of(date, LocalTime.of(hour, minute), zone);

        if (repeatType == RepeatType.NONE) {
            if (advancePastToFuture && candidate.toInstant().toEpochMilli() <= nowMillis) {
                candidate = candidate.plusDays(1);
            }
            return candidate.toInstant().toEpochMilli();
        }

        if (advancePastToFuture) {
            while (candidate.toInstant().toEpochMilli() <= nowMillis) {
                candidate = candidate.plusDays(1);
            }
        }

        if (repeatType == RepeatType.CUSTOM_DAYS && daysMask != 0) {
            for (int i = 0; i < 8; i++) {
                if (isDaySelected(daysMask, candidate.getDayOfWeek())
                        && (!advancePastToFuture || candidate.toInstant().toEpochMilli() > nowMillis)) {
                    break;
                }
                candidate = candidate.plusDays(1);
            }
        }

        return candidate.toInstant().toEpochMilli();
    }

    public static long computeNextAfterOccurrence(ReminderItem item, long nowMillis, ZoneId zone) {
        if (item.repeatType == RepeatType.NONE) {
            return 0L;
        }
        if (item.repeatType == RepeatType.INTERVAL_AFTER_COMPLETION) {
            int days = Math.max(1, item.repeatIntervalDays);
            LocalDate baseDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();
            ZonedDateTime target = ZonedDateTime.of(
                    baseDate.plusDays(days),
                    LocalTime.of(item.hourOfDay, item.minute),
                    zone
            );
            return target.toInstant().toEpochMilli();
        }
        long baseMillis = Math.max(nowMillis, item.nextTriggerAt);
        LocalDate startDate = item.nextTriggerAt > 0
                ? Instant.ofEpochMilli(item.nextTriggerAt).atZone(zone).toLocalDate()
                : Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();

        if (item.repeatType == RepeatType.MONTHLY) {
            int targetDay = startDate.getDayOfMonth();
            YearMonth ym = YearMonth.from(startDate);
            for (int i = 1; i <= 24; i++) {
                YearMonth nextYm = ym.plusMonths(i);
                int clampedDay = Math.min(targetDay, nextYm.lengthOfMonth());
                ZonedDateTime cand = ZonedDateTime.of(
                        nextYm.atDay(clampedDay),
                        LocalTime.of(item.hourOfDay, item.minute),
                        zone
                );
                long candMillis = cand.toInstant().toEpochMilli();
                if (candMillis > baseMillis) {
                    return candMillis;
                }
            }
        }

        ZonedDateTime candidate = ZonedDateTime.of(
                startDate,
                LocalTime.of(item.hourOfDay, item.minute),
                zone
        );

        int mask = item.repeatType == RepeatType.CUSTOM_DAYS ? item.repeatDaysMask : ReminderItem.ALL_DAYS;
        if (mask == 0) mask = ReminderItem.ALL_DAYS;

        for (int i = 0; i < 366; i++) {
            candidate = candidate.plusDays(1);
            long candidateMillis = candidate.toInstant().toEpochMilli();
            if (candidateMillis > baseMillis && isDaySelected(mask, candidate.getDayOfWeek())) {
                return candidateMillis;
            }
        }
        return ZonedDateTime.ofInstant(Instant.ofEpochMilli(baseMillis), zone)
                .plusDays(1)
                .withHour(item.hourOfDay)
                .withMinute(item.minute)
                .withSecond(0)
                .withNano(0)
                .toInstant()
                .toEpochMilli();
    }

    public static long computeTomorrowTrigger(int hour, int minute, long nowMillis, ZoneId zone) {
        LocalDate tomorrow = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().plusDays(1);
        return ZonedDateTime.of(tomorrow, LocalTime.of(hour, minute), zone).toInstant().toEpochMilli();
    }

    public static boolean isEarlyCompletion(ReminderItem item, long nowMillis) {
        return !item.isInbox
                && !item.isCompleted
                && !item.isActiveNotification
                && item.nextTriggerAt > nowMillis;
    }

    public static String formatTime(int hour, int minute) {
        return LocalTime.of(hour, minute).format(TIME_FMT);
    }

    public static String formatTrigger(long epochMillis, long nowMillis, ZoneId zone) {
        if (epochMillis <= 0) return "";
        ZonedDateTime zdt = Instant.ofEpochMilli(epochMillis).atZone(zone);
        LocalDate target = zdt.toLocalDate();
        LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();
        if (target.equals(today)) {
            return "Today · " + zdt.toLocalTime().format(TIME_FMT);
        } else if (target.equals(today.plusDays(1))) {
            return "Tomorrow · " + zdt.toLocalTime().format(TIME_FMT);
        } else if (target.equals(today.minusDays(1))) {
            return "Yesterday · " + zdt.toLocalTime().format(TIME_FMT);
        }
        return zdt.format(DATE_TIME_FMT);
    }

    public static long computeMorningDigestNext(int digestMinutes, long nowMillis, ZoneId zone) {
        int clamped = ((digestMinutes % 1440) + 1440) % 1440;
        LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();
        LocalTime time = LocalTime.of(clamped / 60, clamped % 60);
        ZonedDateTime candidate = ZonedDateTime.of(today, time, zone);
        if (candidate.toInstant().toEpochMilli() <= nowMillis) {
            candidate = candidate.plusDays(1);
        }
        return candidate.toInstant().toEpochMilli();
    }

    public static String formatRepeatLabel(ReminderItem item) {
        if (item.repeatType == RepeatType.DAILY) {
            return "Daily";
        }
        if (item.repeatType == RepeatType.MONTHLY) {
            return "Monthly";
        }
        if (item.repeatType == RepeatType.INTERVAL_AFTER_COMPLETION) {
            int d = Math.max(1, item.repeatIntervalDays);
            return d == 1 ? "1 day after done" : d + " days after done";
        }
        if (item.repeatType == RepeatType.CUSTOM_DAYS) {
            int mask = item.repeatDaysMask;
            if (mask == 0 || mask == ReminderItem.ALL_DAYS) return "Daily";
            if (mask == (ReminderItem.MON | ReminderItem.TUE | ReminderItem.WED | ReminderItem.THU | ReminderItem.FRI)) {
                return "Weekdays";
            }
            if (mask == (ReminderItem.SAT | ReminderItem.SUN)) {
                return "Weekends";
            }
            String[] names = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 7; i++) {
                if ((mask & (1 << i)) != 0) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(names[i]);
                }
            }
            return sb.toString();
        }
        return "One-time";
    }
}
