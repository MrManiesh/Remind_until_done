package com.reminduntildone.model;

public class AppSettings {
    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    public static final int LANG_SYSTEM = 0;
    public static final int LANG_ENGLISH = 1;
    public static final int LANG_HINDI = 2;

    public int defaultRetryMinutes = 30;
    public int defaultSnoozeMinutes = 15;
    public boolean quietHoursEnabled = true;
    public int quietStartMinutes = 23 * 60; // 11:00 PM
    public int quietEndMinutes = 7 * 60;    // 7:00 AM
    public boolean resumeAfterQuietHours = false; // false = stop retrying for the night
    public int maxRetryCount = 6; // 0 = unlimited
    public int themeMode = THEME_SYSTEM;
    public int languageMode = LANG_SYSTEM;
    public boolean keepAliveNotificationEnabled = true;

    // Morning Digest
    public boolean morningDigestEnabled = true;
    public int morningDigestMinutes = 8 * 60; // 8:00 AM

    // Automatic Local Folder Backup
    public boolean autoBackupEnabled = false;
    public String autoBackupTreeUri = "";
    public long lastAutoBackupAt = 0L;
}
