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
import com.smarttableindicator.app.data.local.AppDatabase;
import com.smarttableindicator.app.data.sync.SyncManager;
import com.smarttableindicator.app.repository.TableRepository;
import com.smarttableindicator.app.services.NotificationHelper;
import com.smarttableindicator.app.utils.LocaleManager;

public class SmartTableIndicatorApp extends Application {

    private static final String TAG = "SmartTableApp";
    private static SmartTableIndicatorApp instance;

    // Database and Repository singletons for dual-path architecture
    private AppDatabase appDatabase;
    private TableRepository tableRepository;
    
    // Phase 2: Notification listener for DIRTY status changes
    private SyncManager.StatusChangeListener notificationListener;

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

        // Initialize Room database and TableRepository for dual-path architecture
        initializeDatabase();

        Log.d(TAG, "Application initialization complete");
    }

    /**
     * Initializes the Room database and TableRepository.
     * This sets up the local persistence layer for the dual-path architecture,
     * where both UDP and Firebase updates flow through to a single source of truth.
     */
    private void initializeDatabase() {
        try {
            // Initialize the Room database
            appDatabase = AppDatabase.getInstance(this);
            Log.d(TAG, "Room database initialized");

            // Initialize the TableRepository (which creates the SyncManager)
            tableRepository = TableRepository.getInstance(this);
            Log.d(TAG, "TableRepository initialized with SyncManager");
            
            // Phase 2: Set up notification listener for DIRTY status changes
            setupNotificationListener();
        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize database", e);
        }
    }

    /**
     * Sets up the notification listener to trigger notifications when
     * a table's status changes to DIRTY.
     *
     * Phase 2: This replaces the old notification logic that was tied to Firebase.
     * Notifications are now triggered by SyncManager when status changes are detected.
     */
    private void setupNotificationListener() {
        if (tableRepository == null) {
            Log.e(TAG, "Cannot setup notification listener: TableRepository is null");
            return;
        }
        
        SyncManager syncManager = tableRepository.getSyncManager();
        if (syncManager == null) {
            Log.e(TAG, "Cannot setup notification listener: SyncManager is null");
            return;
        }
        
        // Create and register the notification listener
        notificationListener = new SyncManager.StatusChangeListener() {
            @Override
            public void onStatusChanged(String tableId, String oldStatus, String newStatus, String source) {
                Log.d(TAG, String.format("Status change detected: %s from %s to %s (source: %s)",
                        tableId, oldStatus, newStatus, source));
                
                // Trigger notification when status changes to DIRTY
                if ("DIRTY".equals(newStatus)) {
                    triggerDirtyNotification(tableId);
                } else if ("DIRTY".equals(oldStatus) && !"DIRTY".equals(newStatus)) {
                    // Cancel notification when status changes from DIRTY to something else
                    cancelDirtyNotification(tableId);
                }
            }
        };
        
        syncManager.addStatusChangeListener(notificationListener);
        Log.d(TAG, "Notification listener registered with SyncManager");
    }

    /**
     * Triggers a notification for a table that has become DIRTY.
     *
     * @param tableId The table identifier (e.g., "table1")
     */
    private void triggerDirtyNotification(String tableId) {
        try {
            int tableNumber = parseTableNumber(tableId);
            if (tableNumber == -1) {
                Log.e(TAG, "Cannot trigger notification: Invalid tableId " + tableId);
                return;
            }
            
            String title = getString(R.string.notification_table_dirty_title);
            String body = getString(R.string.notification_table_dirty_body, tableNumber);
            
            NotificationHelper.sendTableNotification(this, title, body, tableId, tableNumber);
            Log.i(TAG, "DIRTY notification triggered for " + tableId);
        } catch (Exception e) {
            Log.e(TAG, "Error triggering notification for " + tableId, e);
        }
    }

    /**
     * Cancels a notification for a table that is no longer DIRTY.
     *
     * @param tableId The table identifier (e.g., "table1")
     */
    private void cancelDirtyNotification(String tableId) {
        try {
            int tableNumber = parseTableNumber(tableId);
            if (tableNumber == -1) {
                Log.e(TAG, "Cannot cancel notification: Invalid tableId " + tableId);
                return;
            }
            
            NotificationManager notificationManager =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager != null) {
                notificationManager.cancel(tableNumber);
                Log.d(TAG, "Notification cancelled for " + tableId);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error cancelling notification for " + tableId, e);
        }
    }

    /**
     * Parses the table number from a table ID string.
     *
     * @param tableId The table ID (e.g., "table1")
     * @return The table number, or -1 if parsing fails
     */
    private int parseTableNumber(String tableId) {
        if (tableId == null || !tableId.startsWith("table")) {
            return -1;
        }
        try {
            return Integer.parseInt(tableId.substring(5));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Gets the AppDatabase instance.
     *
     * @return The singleton AppDatabase instance
     */
    public AppDatabase getAppDatabase() {
        if (appDatabase == null) {
            appDatabase = AppDatabase.getInstance(this);
        }
        return appDatabase;
    }

    /**
     * Gets the TableRepository instance.
     * This is the primary way for other components to access table data.
     *
     * @return The singleton TableRepository instance
     */
    public TableRepository getTableRepository() {
        if (tableRepository == null) {
            tableRepository = TableRepository.getInstance(this);
        }
        return tableRepository;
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

        // Phase 2: Remove notification listener before shutdown
        if (tableRepository != null && notificationListener != null) {
            SyncManager syncManager = tableRepository.getSyncManager();
            if (syncManager != null) {
                syncManager.removeStatusChangeListener(notificationListener);
            }
            notificationListener = null;
        }

        // Clean up database resources
        if (tableRepository != null) {
            tableRepository.shutdown();
        }
        AppDatabase.destroyInstance();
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
