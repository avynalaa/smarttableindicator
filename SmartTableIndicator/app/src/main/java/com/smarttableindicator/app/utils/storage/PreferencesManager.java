package com.smarttableindicator.app.utils.storage;

import android.content.Context;
import android.util.Log;

import com.smarttableindicator.app.config.Constants;
import com.smarttableindicator.app.utils.storage.EncryptedPrefs;

public class PreferencesManager {
    
    private static final String TAG = "PreferencesManager";
    
    private final Context context;
    
    public PreferencesManager(Context context) {
        this.context = context.getApplicationContext();
    }
    
    public boolean saveLoginSession(String staffId, String staffName) {
        try {
            EncryptedPrefs.putBoolean(context, Constants.KEY_LOGGED_IN_FLAG, true);
            EncryptedPrefs.putString(context, Constants.KEY_STAFF_ID, staffId);
            EncryptedPrefs.putString(context, Constants.KEY_STAFF_NAME, staffName);
            Log.d(TAG, "Login session saved for staff: " + staffId);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error saving login session", e);
            return false;
        }
    }
    
    public void clearLoginSession() {
        try {
            EncryptedPrefs.remove(context, Constants.KEY_STAFF_ID);
            EncryptedPrefs.remove(context, Constants.KEY_STAFF_NAME);
            EncryptedPrefs.remove(context, Constants.KEY_LOGGED_IN_FLAG);
            Log.d(TAG, "Login session cleared");
        } catch (Exception e) {
            Log.e(TAG, "Error clearing login session", e);
        }
    }
    
    public boolean isLoggedIn() {
        return EncryptedPrefs.getBoolean(context, Constants.KEY_LOGGED_IN_FLAG, false);
    }
    
    public String getCurrentStaffId() {
        return EncryptedPrefs.getString(context, Constants.KEY_STAFF_ID, null);
    }
    
    public String getCurrentStaffName() {
        return EncryptedPrefs.getString(context, Constants.KEY_STAFF_NAME, "Guest");
    }
    
    public void saveProfileImageUri(String staffId, String imageUri) {
        try {
            String key = Constants.KEY_PROFILE_PIC_URI_PREFIX + staffId;
            EncryptedPrefs.putString(context, key, imageUri);
            Log.d(TAG, "Profile image URI saved for staff: " + staffId);
        } catch (Exception e) {
            Log.e(TAG, "Error saving profile image URI", e);
        }
    }
    
    public String getProfileImageUri(String staffId) {
        String key = Constants.KEY_PROFILE_PIC_URI_PREFIX + staffId;
        return EncryptedPrefs.getString(context, key, null);
    }
    
    public void removeProfileImageUri(String staffId) {
        try {
            String key = Constants.KEY_PROFILE_PIC_URI_PREFIX + staffId;
            EncryptedPrefs.remove(context, key);
            Log.d(TAG, "Profile image URI removed for staff: " + staffId);
        } catch (Exception e) {
            Log.e(TAG, "Error removing profile image URI", e);
        }
    }
    
    public void saveSetting(String key, String value) {
        try {
            EncryptedPrefs.putString(context, key, value);
            Log.d(TAG, "Setting saved: " + key);
        } catch (Exception e) {
            Log.e(TAG, "Error saving setting: " + key, e);
        }
    }
    
    public String getSetting(String key, String defaultValue) {
        return EncryptedPrefs.getString(context, key, defaultValue);
    }
    
    public void saveBooleanSetting(String key, boolean value) {
        try {
            EncryptedPrefs.putBoolean(context, key, value);
            Log.d(TAG, "Boolean setting saved: " + key + " = " + value);
        } catch (Exception e) {
            Log.e(TAG, "Error saving boolean setting: " + key, e);
        }
    }
    
    public boolean getBooleanSetting(String key, boolean defaultValue) {
        return EncryptedPrefs.getBoolean(context, key, defaultValue);
    }
    
    public void removeSetting(String key) {
        try {
            EncryptedPrefs.remove(context, key);
            Log.d(TAG, "Setting removed: " + key);
        } catch (Exception e) {
            Log.e(TAG, "Error removing setting: " + key, e);
        }
    }
    
    public void clearAllSettings() {
        try {
            Log.w(TAG, "clearAllSettings called but not implemented in EncryptedPrefs");
        } catch (Exception e) {
            Log.e(TAG, "Error clearing all settings", e);
        }
    }
    
    public String getLoginSessionInfo() {
        StringBuilder info = new StringBuilder();
        info.append("Logged In: ").append(isLoggedIn()).append("\n");
        info.append("Staff ID: ").append(getCurrentStaffId()).append("\n");
        info.append("Staff Name: ").append(getCurrentStaffName());
        return info.toString();
    }
}
