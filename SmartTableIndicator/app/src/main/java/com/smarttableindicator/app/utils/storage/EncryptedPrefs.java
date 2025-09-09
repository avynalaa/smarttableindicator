package com.smarttableindicator.app.utils.storage;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.io.IOException;
import java.security.GeneralSecurityException;

public class EncryptedPrefs {

    private static final String PREFS_FILE_NAME = "secure_prefs";
    private static SharedPreferences instance;

    public static final String KEY_FIREBASE_UID = "firebase_uid";
    public static final String KEY_NOTIFICATIONS_ENABLED = "notifications_enabled";
    public static final String KEY_THEME = "theme_key";


    private EncryptedPrefs() {
    }

    private static synchronized SharedPreferences getInstance(Context context) {
        if (instance == null) {
            try {
                MasterKey masterKey = new MasterKey.Builder(context.getApplicationContext())
                        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                        .build();

                instance = EncryptedSharedPreferences.create(
                        context.getApplicationContext(),
                        PREFS_FILE_NAME,
                        masterKey,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                );
            } catch (GeneralSecurityException | IOException e) {
                Log.e("EncryptedPrefs", "Failed to create encrypted preferences", e);
            }
        }
        return instance;
    }

    public static void putString(Context context, String key, String value) {
        SharedPreferences prefs = getInstance(context);
        if (prefs != null) {
            prefs.edit().putString(key, value).apply();
        }
    }

    public static String getString(Context context, String key, String defValue) {
        SharedPreferences prefs = getInstance(context);
        if (prefs != null) {
            return prefs.getString(key, defValue);
        }
        return defValue;
    }

    public static void putInt(Context context, String key, int value) {
        SharedPreferences prefs = getInstance(context);
        if (prefs != null) {
            prefs.edit().putInt(key, value).apply();
        }
    }

    public static int getInt(Context context, String key, int defValue) {
        SharedPreferences prefs = getInstance(context);
        if (prefs != null) {
            return prefs.getInt(key, defValue);
        }
        return defValue;
    }

    public static void putBoolean(Context context, String key, boolean value) {
        SharedPreferences prefs = getInstance(context);
        if (prefs != null) {
            prefs.edit().putBoolean(key, value).apply();
        }
    }

    public static boolean getBoolean(Context context, String key, boolean defValue) {
        SharedPreferences prefs = getInstance(context);
        if (prefs != null) {
            return prefs.getBoolean(key, defValue);
        }
        return defValue;
    }

    public static void remove(Context context, String key) {
        SharedPreferences prefs = getInstance(context);
        if (prefs != null) {
            prefs.edit().remove(key).apply();
        }
    }

    public static void clear(Context context) {
        SharedPreferences prefs = getInstance(context);
        if (prefs != null) {
            prefs.edit().clear().apply();
        }
    }
}
