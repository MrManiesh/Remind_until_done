package com.reminduntildone.ui;

import android.content.Context;
import android.content.res.Configuration;

import com.reminduntildone.data.SettingsStore;
import com.reminduntildone.model.AppSettings;

import java.util.Locale;

public final class LocaleHelper {
    private LocaleHelper() {}

    public static Context wrap(Context base) {
        if (base == null) return null;
        int mode = SettingsStore.getLanguageMode(base);
        if (mode == AppSettings.LANG_SYSTEM) {
            return base;
        }
        String tag = (mode == AppSettings.LANG_HINDI) ? "hi" : "en";
        Locale locale = new Locale(tag);
        Locale.setDefault(locale);

        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        return base.createConfigurationContext(config);
    }

    public static Locale activeLocale(Context context) {
        int mode = SettingsStore.getLanguageMode(context);
        if (mode == AppSettings.LANG_HINDI) return new Locale("hi");
        if (mode == AppSettings.LANG_ENGLISH) return Locale.ENGLISH;
        return Locale.getDefault();
    }
}
