package com.reminduntildone.model;

import java.util.UUID;

public class ReminderItem {
    public enum RepeatType {
        NONE(0),
        DAILY(1),
        CUSTOM_DAYS(2),
        MONTHLY(3),
        INTERVAL_AFTER_COMPLETION(4);

        public final int code;

        RepeatType(int code) {
            this.code = code;
        }

        public static RepeatType fromCode(int code) {
            for (RepeatType value : values()) {
                if (value.code == code) return value;
            }
            return NONE;
        }
    }

    // Weekday bitmask constants (ISO order: Monday = bit 0 ... Sunday = bit 6)
    public static final int MON = 1;
    public static final int TUE = 1 << 1;
    public static final int WED = 1 << 2;
    public static final int THU = 1 << 3;
    public static final int FRI = 1 << 4;
    public static final int SAT = 1 << 5;
    public static final int SUN = 1 << 6;
    public static final int ALL_DAYS = MON | TUE | WED | THU | FRI | SAT | SUN;

    // retryIntervalMinutes special values: -1 = Use app default, 0 = Off, >0 = interval in minutes
    public static final int RETRY_USE_DEFAULT = -1;
    public static final int RETRY_OFF = 0;

    public long id;
    public String uuid = UUID.randomUUID().toString();
    public boolean isInbox = true;
    public String title = "";
    public String notes = "";
    public long tagId = 0L;
    public long createdAt;
    public long updatedAt;
    public boolean isCompleted = false;
    public long completedAt = 0L;

    // Schedule fields (used when !isInbox)
    public long nextTriggerAt = 0L;
    public int hourOfDay = 9;
    public int minute = 0;
    public RepeatType repeatType = RepeatType.NONE;
    public int repeatDaysMask = 0;
    public int repeatIntervalDays = 14;

    // Smart retry / nagging fields
    public int retryIntervalMinutes = RETRY_USE_DEFAULT;
    public boolean isSticky = false;
    public boolean escalateToAlarm = false;
    public boolean remindOnUnlock = false;
    public int retryCount = 0;
    public long nextRetryAt = 0L;
    public boolean isActiveNotification = false;
    public long snoozedUntil = 0L;

    public ReminderItem copy() {
        ReminderItem c = new ReminderItem();
        c.id = id;
        c.uuid = uuid;
        c.isInbox = isInbox;
        c.title = title;
        c.notes = notes;
        c.tagId = tagId;
        c.createdAt = createdAt;
        c.updatedAt = updatedAt;
        c.isCompleted = isCompleted;
        c.completedAt = completedAt;
        c.nextTriggerAt = nextTriggerAt;
        c.hourOfDay = hourOfDay;
        c.minute = minute;
        c.repeatType = repeatType;
        c.repeatDaysMask = repeatDaysMask;
        c.repeatIntervalDays = repeatIntervalDays;
        c.retryIntervalMinutes = retryIntervalMinutes;
        c.isSticky = isSticky;
        c.escalateToAlarm = escalateToAlarm;
        c.remindOnUnlock = remindOnUnlock;
        c.retryCount = retryCount;
        c.nextRetryAt = nextRetryAt;
        c.isActiveNotification = isActiveNotification;
        c.snoozedUntil = snoozedUntil;
        return c;
    }
}
