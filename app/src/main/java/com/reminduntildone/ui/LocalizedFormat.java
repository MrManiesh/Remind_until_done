package com.reminduntildone.ui;

import android.content.Context;

import com.reminduntildone.R;
import com.reminduntildone.model.ReminderItem;
import com.reminduntildone.model.ReminderItem.RepeatType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class LocalizedFormat {
    private static final int[] DAY_SHORT_RES = {
            R.string.day_short_0, R.string.day_short_1, R.string.day_short_2,
            R.string.day_short_3, R.string.day_short_4, R.string.day_short_5, R.string.day_short_6
    };

    private LocalizedFormat() {}

    public static String formatTime(Context ctx, int hour, int minute) {
        Locale loc = LocaleHelper.activeLocale(ctx);
        return LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern("h:mm a", loc));
    }

    public static String formatDate(Context ctx, LocalDate date) {
        Locale loc = LocaleHelper.activeLocale(ctx);
        return date.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", loc));
    }

    public static String formatMinutesOfDay(Context ctx, int minutesOfDay) {
        int clamped = ((minutesOfDay % 1440) + 1440) % 1440;
        return formatTime(ctx, clamped / 60, clamped % 60);
    }

    public static String formatTrigger(Context ctx, long epochMillis, long nowMillis, ZoneId zone) {
        if (epochMillis <= 0) return "";
        Locale loc = LocaleHelper.activeLocale(ctx);
        ZonedDateTime zdt = Instant.ofEpochMilli(epochMillis).atZone(zone);
        LocalDate target = zdt.toLocalDate();
        LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();
        String timeStr = zdt.toLocalTime().format(DateTimeFormatter.ofPattern("h:mm a", loc));
        if (target.equals(today)) {
            return ctx.getString(R.string.rel_today, timeStr);
        } else if (target.equals(today.plusDays(1))) {
            return ctx.getString(R.string.rel_tomorrow, timeStr);
        } else if (target.equals(today.minusDays(1))) {
            return ctx.getString(R.string.rel_yesterday, timeStr);
        }
        return zdt.format(DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a", loc));
    }

    public static String formatRepeatLabel(Context ctx, ReminderItem item) {
        if (item.repeatType == RepeatType.DAILY) {
            return ctx.getString(R.string.repeat_daily);
        }
        if (item.repeatType == RepeatType.MONTHLY) {
            return ctx.getString(R.string.repeat_monthly);
        }
        if (item.repeatType == RepeatType.INTERVAL_AFTER_COMPLETION) {
            int d = Math.max(1, item.repeatIntervalDays);
            return d == 1 ? ctx.getString(R.string.rep_after_one) : ctx.getString(R.string.rep_after_many, d);
        }
        if (item.repeatType == RepeatType.CUSTOM_DAYS) {
            int mask = item.repeatDaysMask;
            if (mask == 0 || mask == ReminderItem.ALL_DAYS) return ctx.getString(R.string.repeat_daily);
            if (mask == (ReminderItem.MON | ReminderItem.TUE | ReminderItem.WED | ReminderItem.THU | ReminderItem.FRI)) {
                return ctx.getString(R.string.rep_weekdays);
            }
            if (mask == (ReminderItem.SAT | ReminderItem.SUN)) {
                return ctx.getString(R.string.rep_weekends);
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 7; i++) {
                if ((mask & (1 << i)) != 0) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(ctx.getString(DAY_SHORT_RES[i]));
                }
            }
            return sb.toString();
        }
        return ctx.getString(R.string.repeat_once);
    }

    public static String formatIntervalLabel(Context ctx, int intervalMinutes) {
        if (intervalMinutes == ReminderItem.RETRY_USE_DEFAULT) return ctx.getString(R.string.retry_default);
        if (intervalMinutes <= 0) return ctx.getString(R.string.retry_off);
        if (intervalMinutes < 60) return ctx.getString(R.string.retry_mins, intervalMinutes);
        int hrs = intervalMinutes / 60;
        return hrs == 1 ? ctx.getString(R.string.retry_one_hr) : ctx.getString(R.string.retry_hrs, hrs);
    }
}
