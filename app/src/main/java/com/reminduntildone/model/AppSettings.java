package com.reminduntildone.model;

public class AppSettings {
    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    public int defaultRetryMinutes = 30;
    public int defaultSnoozeMinutes = 15;
    public boolean quietHoursEnabled = true;
    public int quietStartMinutes = 23 * 60; // 11:00 PM
    public int quietEndMinutes = 7 * 60;    // 7:00 AM
    public boolean resumeAfterQuietHours = false; // false = stop retrying for the night
    public int maxRetryCount = 6; // 0 = unlimited
    public int themeMode = THEME_SYSTEM;
    public boolean keepAliveNotificationEnabled = true;
}
