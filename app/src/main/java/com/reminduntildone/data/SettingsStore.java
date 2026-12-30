package com.reminduntildone.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.reminduntildone.model.AppSettings;

public final class SettingsStore {
    private static final String PREFS_NAME = "remind_until_done_prefs";
    private static final String KEY_RETRY_MINUTES = "default_retry_minutes";
    private static final String KEY_SNOOZE_MINUTES = "default_snooze_minutes";
    private static final String KEY_QUIET_ENABLED = "quiet_hours_enabled";
    private static final String KEY_QUIET_START = "quiet_start_minutes";
    private static final String KEY_QUIET_END = "quiet_end_minutes";
    private static final String KEY_RESUME_AFTER_QUIET = "resume_after_quiet";
    private static final String KEY_MAX_RETRY = "max_retry_count";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_LANG_MODE = "language_mode";
    private static final String KEY_KEEP_ALIVE = "keep_alive_notification";
    private static final String KEY_DIGEST_ENABLED = "morning_digest_enabled";
    private static final String KEY_DIGEST_MINUTES = "morning_digest_minutes";
    private static final String KEY_AUTOBACKUP_ENABLED = "auto_backup_enabled";
    private static final String KEY_AUTOBACKUP_URI = "auto_backup_tree_uri";
    private static final String KEY_AUTOBACKUP_LAST = "auto_backup_last_at";

    private SettingsStore() {}

    public static int getThemeMode(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getInt(KEY_THEME_MODE, AppSettings.THEME_SYSTEM);
    }

    public static int getLanguageMode(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getInt(KEY_LANG_MODE, AppSettings.LANG_SYSTEM);
    }

    public static AppSettings load(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        AppSettings s = new AppSettings();
        s.defaultRetryMinutes = prefs.getInt(KEY_RETRY_MINUTES, 30);
        s.defaultSnoozeMinutes = prefs.getInt(KEY_SNOOZE_MINUTES, 15);
        s.quietHoursEnabled = prefs.getBoolean(KEY_QUIET_ENABLED, true);
        s.quietStartMinutes = prefs.getInt(KEY_QUIET_START, 23 * 60);
        s.quietEndMinutes = prefs.getInt(KEY_QUIET_END, 7 * 60);
        s.resumeAfterQuietHours = prefs.getBoolean(KEY_RESUME_AFTER_QUIET, false);
        s.maxRetryCount = prefs.getInt(KEY_MAX_RETRY, 6);
        s.themeMode = prefs.getInt(KEY_THEME_MODE, AppSettings.THEME_SYSTEM);
        s.languageMode = prefs.getInt(KEY_LANG_MODE, AppSettings.LANG_SYSTEM);
        s.keepAliveNotificationEnabled = prefs.getBoolean(KEY_KEEP_ALIVE, true);
        s.morningDigestEnabled = prefs.getBoolean(KEY_DIGEST_ENABLED, true);
        s.morningDigestMinutes = prefs.getInt(KEY_DIGEST_MINUTES, 8 * 60);
        s.autoBackupEnabled = prefs.getBoolean(KEY_AUTOBACKUP_ENABLED, false);
        s.autoBackupTreeUri = prefs.getString(KEY_AUTOBACKUP_URI, "");
        s.lastAutoBackupAt = prefs.getLong(KEY_AUTOBACKUP_LAST, 0L);
        return s;
    }

    public static void save(Context context, AppSettings s) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putInt(KEY_RETRY_MINUTES, s.defaultRetryMinutes)
                .putInt(KEY_SNOOZE_MINUTES, s.defaultSnoozeMinutes)
                .putBoolean(KEY_QUIET_ENABLED, s.quietHoursEnabled)
                .putInt(KEY_QUIET_START, s.quietStartMinutes)
                .putInt(KEY_QUIET_END, s.quietEndMinutes)
                .putBoolean(KEY_RESUME_AFTER_QUIET, s.resumeAfterQuietHours)
                .putInt(KEY_MAX_RETRY, s.maxRetryCount)
                .putInt(KEY_THEME_MODE, s.themeMode)
                .putInt(KEY_LANG_MODE, s.languageMode)
                .putBoolean(KEY_KEEP_ALIVE, s.keepAliveNotificationEnabled)
                .putBoolean(KEY_DIGEST_ENABLED, s.morningDigestEnabled)
                .putInt(KEY_DIGEST_MINUTES, s.morningDigestMinutes)
                .putBoolean(KEY_AUTOBACKUP_ENABLED, s.autoBackupEnabled)
                .putString(KEY_AUTOBACKUP_URI, s.autoBackupTreeUri != null ? s.autoBackupTreeUri : "")
                .putLong(KEY_AUTOBACKUP_LAST, s.lastAutoBackupAt)
                .apply();
    }
}
