package com.smarttableindicator.app;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.util.Log;

import androidx.appcompat.app.AppCompatDelegate;

import com.google.firebase.FirebaseApp;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.installations.FirebaseInstallations;
import com.google.firebase.messaging.FirebaseMessaging;

import com.smarttableindicator.app.config.Constants;
import com.smarttableindicator.app.utils.LocaleManager;

public class SmartTableIndicatorApp extends Application {

    private static final String TAG = "SmartTableApp";
    private static SmartTableIndicatorApp instance;

    public static SmartTableIndicatorApp getInstance() {
        return instance;
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleManager.setLocale(base));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;

        Log.d(TAG, "Application starting...");

        // Initialize Firebase first
        initializeFirebase();

        // Setup app theme (Light/Dark/System)
        setupAppTheme();

        // Setup notification channels for Android O+
        createNotificationChannels();

        // Initialize FCM for push notifications
        setupFirebaseMessaging();

        // Enable Firebase offline persistence
        enableOfflinePersistence();

        Log.d(TAG, "Application initialization complete");
    }

    private void initializeFirebase() {
        try {
            FirebaseApp.initializeApp(this);
            Log.d(TAG, "Firebase initialized successfully");
        } catch (Exception e) {
            Log.e(TAG, "Firebase initialization failed", e);
        }
    }

    private void setupAppTheme() {
        try {
            SharedPreferences prefs = getSharedPreferences(Constants.THEME_PREF_NAME, MODE_PRIVATE);
            int currentNightMode = prefs.getInt(Constants.KEY_THEME,
                    AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);

            AppCompatDelegate.setDefaultNightMode(currentNightMode);

            String themeMode;
            switch (currentNightMode) {
                case AppCompatDelegate.MODE_NIGHT_NO:
                    themeMode = "Light";
                    break;
                case AppCompatDelegate.MODE_NIGHT_YES:
                    themeMode = "Dark";
                    break;
                default:
                    themeMode = "System Default";
            }

            Log.d(TAG, "Theme initialized: " + themeMode);
        } catch (Exception e) {
            Log.e(TAG, "Error setting up theme, using system default", e);
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        }
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager notificationManager =
                    getSystemService(NotificationManager.class);

            // Channel for table status updates
            NotificationChannel tableStatusChannel = new NotificationChannel(
                    Constants.TABLE_STATUS_CHANNEL_ID,
                    "Table Status Updates",
                    NotificationManager.IMPORTANCE_HIGH
            );
            tableStatusChannel.setDescription("Notifications for table status changes");
            tableStatusChannel.enableLights(true);
            tableStatusChannel.enableVibration(true);

            // Channel for FCM messages
            NotificationChannel fcmChannel = new NotificationChannel(
                    Constants.FCM_CHANNEL_ID,
                    "Table Alerts",
                    NotificationManager.IMPORTANCE_HIGH
            );
            fcmChannel.setDescription("Urgent table service notifications");
            fcmChannel.enableLights(true);
            fcmChannel.enableVibration(true);

            if (notificationManager != null) {
                notificationManager.createNotificationChannel(tableStatusChannel);
                notificationManager.createNotificationChannel(fcmChannel);
                Log.d(TAG, "Notification channels created");
            }
        }
    }

    private void setupFirebaseMessaging() {
        // Get FCM token for this device
        FirebaseMessaging.getInstance().getToken()
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        Log.w(TAG, "Fetching FCM registration token failed", task.getException());
                        return;
                    }

                    // Get new FCM registration token
                    String token = task.getResult();
                    Log.d(TAG, "FCM Token: " + token);

                    // Save token to SharedPreferences
                    SharedPreferences prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE);
                    prefs.edit().putString("fcm_token", token).apply();
                });

        // Get Firebase Installation ID
        FirebaseInstallations.getInstance().getId()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful() && task.getResult() != null) {
                        String fid = task.getResult();
                        Log.i(TAG, "Firebase Installation ID: " + fid);

                        SharedPreferences prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE);
                        prefs.edit().putString("firebase_installation_id", fid).apply();
                    } else {
                        Log.e(TAG, "Unable to get Installation ID", task.getException());
                    }
                });

        // Subscribe to topics for broadcast notifications
        FirebaseMessaging.getInstance().subscribeToTopic("all_staff")
                .addOnCompleteListener(task -> {
                    String msg = task.isSuccessful() ? "Subscribed to all_staff topic" :
                            "Failed to subscribe to topic";
                    Log.d(TAG, msg);
                });
    }

    private void enableOfflinePersistence() {
        try {
            FirebaseDatabase.getInstance().setPersistenceEnabled(true);
            // Keep data fresh
            FirebaseDatabase.getInstance().getReference().keepSynced(true);
            Log.d(TAG, "Firebase offline persistence enabled");
        } catch (Exception e) {
            // May fail if already enabled in another part of app
            Log.w(TAG, "Firebase persistence already enabled or failed", e);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        // Reapply locale on configuration change
        LocaleManager.setLocale(this);

        // Log theme changes
        int currentNightMode = newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        switch (currentNightMode) {
            case Configuration.UI_MODE_NIGHT_NO:
                Log.d(TAG, "Configuration changed: Light mode");
                break;
            case Configuration.UI_MODE_NIGHT_YES:
                Log.d(TAG, "Configuration changed: Dark mode");
                break;
        }
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        Log.d(TAG, "Application terminating");
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        Log.w(TAG, "System low on memory");
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Log.w(TAG, "Trimming memory, level: " + level);
    }
}
