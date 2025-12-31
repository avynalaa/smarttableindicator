package com.smarttableindicator.app.activities;

import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.Manifest;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import de.hdodenhof.circleimageview.CircleImageView;

import com.smarttableindicator.app.R;
import com.smarttableindicator.app.adapters.TableAdapter;
import com.smarttableindicator.app.config.Constants;
import com.smarttableindicator.app.models.TableModel;
import com.smarttableindicator.app.services.NotificationHelper;
import com.smarttableindicator.app.utils.network.NetworkManager;
import com.smarttableindicator.app.utils.FirebaseErrorHandler;
import com.smarttableindicator.app.data.managers.FirebaseTableManager;
import android.os.Build;
import com.smarttableindicator.app.services.notification.TableMonitoringService;
import com.smarttableindicator.app.services.network.UdpBridgeService;

import android.provider.Settings;
import android.net.Uri;
import android.os.PowerManager;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(com.smarttableindicator.app.utils.LocaleManager.setLocale(newBase));
    }

    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private TableAdapter tableAdapter;
    private List<TableModel> tableList;

    private static final String TAG = Constants.TAG_MAIN_ACTIVITY;

    private FirebaseTableManager firebaseTableManager;
    private NetworkManager networkManager;
    private boolean isNetworkAvailable = false;
    private Toast currentToast; // To prevent Toast accumulation

    private ActivityResultLauncher<Intent> pickImageLauncher;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Log current language on create
        String currentLang = com.smarttableindicator.app.utils.LocaleManager.getLanguage(this);
        android.util.Log.d("MainActivity", "Current language on create: " + currentLang);

        // Add try-catch to prevent crashes during initialization
        try {
            setContentView(R.layout.activity_main);
            Log.d(TAG, "onCreate: Lifecycle START");
        } catch (Exception e) {
            Log.e(TAG, "Error in onCreate setContentView", e);
            // Fallback: finish activity if layout can't be loaded
            finish();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
                Intent intent = new Intent();
                intent.setAction(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            }
        }

        Toolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) {
            setSupportActionBar(toolbar);
        } else {
            Log.w(TAG, "onCreate: toolbar not found, skipping setSupportActionBar");
        }

        drawerLayout = findViewById(R.id.drawer_layout);
        if (drawerLayout == null) {
            Log.w(TAG, "onCreate: drawerLayout is null");
        }
        navigationView = findViewById(R.id.navigation_view);
        if (navigationView == null) {
            Log.w(TAG, "onCreate: navigationView is null");
        }

        SharedPreferences prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE);
        String staffName = prefs.getString(Constants.KEY_STAFF_NAME, "Guest");
        String currentStaffId = prefs.getString(Constants.KEY_STAFF_ID, null);

        Log.d(TAG, "onCreate: staffName = " + staffName + ", staffId = " + currentStaffId);

        View headerView = (navigationView != null ? navigationView.getHeaderView(0) : null);
        TextView textViewStaffName = null;
        CircleImageView imageViewProfile = null;
        if (headerView != null) {
            textViewStaffName = headerView.findViewById(R.id.textViewStaffName);
            imageViewProfile = headerView.findViewById(R.id.imageViewProfile);
            if (textViewStaffName != null) {
                textViewStaffName.setText(getString(R.string.welcome_message, staffName));
            } else {
                Log.w(TAG, "onCreate: textViewStaffName not found in headerView");
            }
        } else {
            Log.w(TAG, "onCreate: headerView is null, skipping staff name and profile setup");
        }

        if (currentStaffId != null) {
            String profilePicUriString = prefs.getString(Constants.KEY_PROFILE_PIC_URI_PREFIX + currentStaffId, null);
            Log.d(TAG, "onCreate: Loading PFP for staffId " + currentStaffId + ". URI: " + profilePicUriString);
            if (profilePicUriString != null) {
                try {
                    imageViewProfile.setImageURI(Uri.parse(profilePicUriString));
                } catch (Exception e) {
                    Log.e(TAG, "Error setting profile image URI: " + profilePicUriString, e);
                    imageViewProfile.setImageResource(R.drawable.ic_person);
                    prefs.edit().remove(Constants.KEY_PROFILE_PIC_URI_PREFIX + currentStaffId).apply();
                }
            } else {
                imageViewProfile.setImageResource(R.drawable.ic_person);
            }
        } else {
            Log.d(TAG, "onCreate: No staffId, showing default PFP.");
            imageViewProfile.setImageResource(R.drawable.ic_person);
        }

        pickImageLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == AppCompatActivity.RESULT_OK && result.getData() != null) {
                        Intent data = result.getData();
                        if (data.getData() != null) {
                            Uri imageUri = data.getData();
                            Log.d(TAG, "Image URI received: " + imageUri.toString());
                            handleImageSelection(imageUri);
                        } else {
                            Log.w(TAG, "data.getData() is null");
                        }
                    } else {
                        Log.d(TAG, "Image picking cancelled or failed. ResultCode: " + result.getResultCode());
                    }
                });
        if (imageViewProfile != null) {
            imageViewProfile.setOnClickListener(v -> {
                SharedPreferences clickPrefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE);
                String clickStaffId = clickPrefs.getString(Constants.KEY_STAFF_ID, null);
                if (clickStaffId == null) {
                    Toast.makeText(MainActivity.this, getString(R.string.login_to_set_profile), Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                pickImageLauncher.launch(intent);
            });
        } else {
            Log.w(TAG, "onCreate: imageViewProfile is null, cannot set profile image click listener");
        }

        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, drawerLayout, toolbar,
                R.string.navigation_drawer_open, R.string.navigation_drawer_close);
        drawerLayout.addDrawerListener(toggle);
        toggle.syncState();

        navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_dashboard) {
                // Dashboard menu selected
                // No-op: Only the RecyclerView is in the layout now
            } else if (id == R.id.nav_statistics) {
                // Launch Statistics as Activity, just like Help and Settings
                Log.d(TAG, "Statistics item selected. Launching StatisticsActivity.");
                Intent statisticsIntent = new Intent(MainActivity.this, StatisticsActivity.class);
                startActivity(statisticsIntent);
            } else if (id == R.id.nav_help) {
                Log.d(TAG, "Help item selected. Launching HelpActivity.");
                Intent helpIntent = new Intent(MainActivity.this, HelpActivity.class);
                startActivity(helpIntent);
            } else if (id == R.id.nav_settings) {
                Log.d(TAG, "Settings item selected. Launching SettingsActivity.");
                Intent settingsIntent = new Intent(MainActivity.this, SettingsActivity.class);
                startActivity(settingsIntent);
            } else if (id == R.id.nav_logout) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Logout")
                        .setMessage("Are you sure you want to log out?")
                        .setPositiveButton("Yes", (dialog, which) -> {
                            Log.d(TAG, "Logout initiated by user.");
                            SharedPreferences logoutPrefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE);
                            SharedPreferences.Editor editor = logoutPrefs.edit();
                            editor.remove(Constants.KEY_STAFF_ID);
                            editor.remove(Constants.KEY_STAFF_NAME);
                            editor.remove(Constants.KEY_LOGGED_IN_FLAG);
                            editor.apply();
                            Log.d(TAG, "Selective prefs removed for logout.");
                            Intent intent = new Intent(MainActivity.this, LoginActivity.class);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                            Log.d(TAG, "Starting LoginActivity. Finishing MainActivity.");
                            finish();
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
                drawerLayout.closeDrawers();
                return true;
            }
            drawerLayout.closeDrawers();
            return true;
        });

        RecyclerView recyclerViewTables = findViewById(R.id.recyclerViewTables);
        if (recyclerViewTables != null) {
            recyclerViewTables.setLayoutManager(new GridLayoutManager(this, Constants.TABLE_GRID_COLUMNS));
            tableList = new ArrayList<>();
            // Pre-populate with 6 tables to ensure they are always displayed
            for (int i = 1; i <= 6; i++) {
                tableList.add(new TableModel(i, TableModel.Status.CLEAN)); // Default status
            }
            tableAdapter = new TableAdapter(tableList, this);
            recyclerViewTables.setAdapter(tableAdapter);
        } else {
            Log.w(TAG, "onCreate: recyclerViewTables not found, skipping table setup");
        }

        setupNetworkMonitoring();
        setupFirebaseTableListener();

        // Start UDP Bridge Service for ESP32 communication
        Log.d(TAG, "Starting UDP Bridge Service");
        Intent udpServiceIntent = new Intent(this, UdpBridgeService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(udpServiceIntent);
        } else {
            startService(udpServiceIntent);
        }

        Log.d(TAG, "onCreate: Lifecycle END");

        FirebaseMessaging.getInstance().getToken()
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        Log.w("MyFCMToken", "Fetching FCM registration token failed", task.getException());
                        return;
                    }
                    String token = task.getResult();
                    // Start monitoring service for background notifications
                    Intent serviceIntent = new Intent(this, TableMonitoringService.class);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(serviceIntent);
                    } else {
                        startService(serviceIntent);
                    }
                    Log.d(TAG, "Started TableMonitoringService");
                    Log.d("MyFCMToken", "Current FCM Token: " + token);
                });
    }

    private void handleImageSelection(Uri imageUri) {
        try {
            final int takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION;
            getContentResolver().takePersistableUriPermission(imageUri, takeFlags);
            Log.d(TAG, "Successfully took persistable URI permission for: " + imageUri.toString());

            SharedPreferences prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE);
            String staffId = prefs.getString(Constants.KEY_STAFF_ID, null);

            if (staffId != null) {
                String oldUriString = prefs.getString(Constants.KEY_PROFILE_PIC_URI_PREFIX + staffId, null);
                if (oldUriString != null) {
                    try {
                        Uri oldUri = Uri.parse(oldUriString);
                        if ("content".equals(oldUri.getScheme())) {
                            List<UriPermission> persistedPermissions = getContentResolver().getPersistedUriPermissions();
                            for (UriPermission p : persistedPermissions) {
                                if (p.getUri().equals(oldUri) && p.isReadPermission()) {
                                    getContentResolver().releasePersistableUriPermission(oldUri, takeFlags);
                                    Log.d(TAG, "Released permission for old URI: " + oldUriString);
                                    break;
                                }
                            }
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error releasing old URI permission: " + oldUriString, e);
                    }
                }
                prefs.edit().putString(Constants.KEY_PROFILE_PIC_URI_PREFIX + staffId, imageUri.toString()).apply();
                Log.d(TAG, "Saved new profile pic URI for staffId " + staffId + ": " + imageUri.toString());

                View headerView = navigationView.getHeaderView(0);
                CircleImageView imageViewProfileUI = headerView.findViewById(R.id.imageViewProfile);
                imageViewProfileUI.setImageURI(imageUri);
            } else {
                Log.w(TAG, "handleImageSelection: StaffId is null, cannot save profile picture URI.");
                Toast.makeText(this, getString(R.string.profile_save_error), Toast.LENGTH_LONG).show();
            }
        } catch (SecurityException e) {
            Log.e(TAG, "SecurityException in handleImageSelection: " + e.getMessage(), e);
            Toast.makeText(this, getString(R.string.permission_error), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Log.e(TAG, "Error processing image URI in handleImageSelection: " + e.getMessage(), e);
            Toast.makeText(this, getString(R.string.image_error), Toast.LENGTH_LONG).show();
        }
    }

    private void setupNetworkMonitoring() {
        Log.d(TAG, "Setting up network monitoring");

        networkManager = new NetworkManager(this);
        isNetworkAvailable = networkManager.isNetworkAvailable();

        networkManager.startNetworkMonitoring(new NetworkManager.NetworkStateListener() {
            @Override
            public void onNetworkAvailable(String networkType) {
                Log.d(TAG, "Network became available. Type: " + networkType);
                isNetworkAvailable = true;
                // Making sure we're not crashing on a closed activity
                if (!isFinishing() && !isDestroyed()) {
                    runOnUiThread(() -> {
                        // Double check inside UI thread
                        if (!isFinishing() && !isDestroyed()) {
                            showToast(getString(R.string.network_available), Toast.LENGTH_SHORT);
                            if (firebaseTableManager == null) {
                                setupFirebaseTableListener();
                            } else {
                                firebaseTableManager.setNetworkAvailable(true);
                                firebaseTableManager.setupFirebaseTableListener();
                            }
                        }
                    });
                }
            }

            @Override
            public void onNetworkLost() {
                Log.d(TAG, "Network lost");
                isNetworkAvailable = false;
                if (firebaseTableManager != null) {
                    firebaseTableManager.setNetworkAvailable(false);
                }
                if (!isFinishing() && !isDestroyed()) {
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            showToast(getString(R.string.network_lost), Toast.LENGTH_LONG);
                        }
                    });
                }
            }
        });

        Log.d(TAG, "Network monitoring setup complete. Initial status: " + isNetworkAvailable);
    }

    private void setupFirebaseTableListener() {
        Log.d(TAG, "setupFirebaseTableListener: Initializing FirebaseTableManager");

        if (firebaseTableManager == null) {
            firebaseTableManager = new FirebaseTableManager(this, tableList);
            firebaseTableManager.setCallback(new FirebaseTableManager.TableUpdateCallback() {
                @Override
                public void onTableDataChanged() {
                    if (tableAdapter != null) {
                        tableAdapter.notifyDataSetChanged();
                    }
                }


                @Override
                public void onTableChanged(TableModel table, int position) {
                    if (tableAdapter != null && position >= 0 && position < tableList.size()) {
                        tableAdapter.notifyItemChanged(position);
                    }
                }

                @Override
                public void onTableRemoved(int position) {
                    if (tableAdapter != null && position >= 0 && position < tableList.size()) {
                        tableAdapter.notifyItemChanged(position);
                    }
                }

                @Override
                public void onError(String message) {
                    if (!isFinishing() && !isDestroyed()) {
                        showToast(message, Toast.LENGTH_LONG);
                    }
                }

                @Override
                public void onLoadingStateChanged(boolean isLoading) {
                    // Handle loading state if needed
                    Log.d(TAG, "Loading state changed: " + isLoading);
                }
            });
        }

        firebaseTableManager.setNetworkAvailable(isNetworkAvailable);
        firebaseTableManager.setupFirebaseTableListener();
    }

    private void showToast(String message, int duration) {
        // Cancel previous toast to prevent accumulation
        if (currentToast != null) {
            currentToast.cancel();
        }
        if (!isFinishing() && !isDestroyed()) {
            currentToast = Toast.makeText(this, message, duration);
            currentToast.show();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        Log.d(TAG, "onPause: Activity paused, temporarily stopping listeners to save resources");

        // Pause animations to save CPU and battery
        if (tableAdapter != null) {
            tableAdapter.pauseAnimations();
            Log.d(TAG, "onPause: Table animations paused");
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        Log.d(TAG, "onResume: Activity resumed, reattaching listeners");

        // Resume animations when app becomes visible
        if (tableAdapter != null) {
            tableAdapter.resumeAnimations();
            Log.d(TAG, "onResume: Table animations resumed");
        }

        // Update network status for FirebaseTableManager
        if (firebaseTableManager != null) {
            firebaseTableManager.setNetworkAvailable(isNetworkAvailable);
            if (isNetworkAvailable) {
                firebaseTableManager.setupFirebaseTableListener();
            }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopService(new Intent(this, TableMonitoringService.class));
        Log.d(TAG, "onDestroy: Lifecycle event. Cleaning up resources.");

        // Clean up FirebaseTableManager
        if (firebaseTableManager != null) {
            try {
                firebaseTableManager.cleanup();
                Log.i(TAG, "onDestroy: FirebaseTableManager cleaned up.");
            } catch (Exception e) {
                Log.e(TAG, "Error cleaning up FirebaseTableManager", e);
            }
            firebaseTableManager = null;
        }

        // Clean up network monitoring
        if (networkManager != null) {
            try {
                networkManager.stopNetworkMonitoring();
                Log.i(TAG, "onDestroy: Network monitoring stopped.");
            } catch (Exception e) {
                Log.e(TAG, "Error stopping network monitoring", e);
            }
            networkManager = null;
        }

        // Clean up adapter and stop all animations
        if (tableAdapter != null) {
            tableAdapter.cleanup();
            tableAdapter = null;
        }
        if (tableList != null) {
            tableList.clear();
            tableList = null;
        }

        Log.d(TAG, "onDestroy: All resources cleaned up");
    }
    private void updateTableUI(String tableId, String statusStr) {
        if (tableList == null || tableAdapter == null) {
            return;
        }
        try {
            int tableNumber = Integer.parseInt(tableId.replace("table", ""));
            TableModel.Status status = TableModel.Status.valueOf(statusStr.toUpperCase());
            for (int i = 0; i < tableList.size(); i++) {
                if (tableList.get(i).getTableNumber() == tableNumber) {
                    tableList.get(i).setStatus(status);
                    final int position = i;
                    runOnUiThread(() -> tableAdapter.notifyItemChanged(position));
                    break;
                }
            }
        } catch (NumberFormatException e) {
            Log.e(TAG, "Error parsing UDP update", e);
        } catch (IllegalArgumentException e) {
            Log.e(TAG, "Error parsing UDP update", e);
        }
    }
}
