package com.smarttableindicator.app.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.util.Log;
import java.util.Locale;

public class LocaleManager {
    private static final String TAG = "LocaleManager";
    private static final String LANGUAGE_KEY = "language_key";
    private static final String PREFS_NAME = "settings_prefs";

    public static Context setLocale(Context context, String language) {
        Log.d(TAG, "Setting locale to: " + language);
        saveLanguage(context, language);
        return updateResources(context, language);
    }

    public static Context setLocale(Context context) {
        String language = getLanguage(context);
        Log.d(TAG, "Loading saved locale: " + language);
        return updateResources(context, language);
    }

    public static String getLanguage(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String lang = prefs.getString(LANGUAGE_KEY, "en");
        Log.d(TAG, "Retrieved language from prefs: " + lang);
        return lang;
    }

    private static void saveLanguage(Context context, String language) {
        Log.d(TAG, "Saving language to prefs: " + language);
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(LANGUAGE_KEY, language).commit(); // Use commit() for sync
    }

    private static Context updateResources(Context context, String language) {
        Locale locale = new Locale(language);
        Locale.setDefault(locale);
        Resources res = context.getResources();
        Configuration config = new Configuration(res.getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context = context.createConfigurationContext(config);
        } else {
            res.updateConfiguration(config, res.getDisplayMetrics());
        }
        return context;
    }
}