package com.smarttableindicator.app.activities;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.database.DatabaseReference;
import com.smarttableindicator.app.R;
import com.smarttableindicator.app.adapters.ActivityLogAdapter;
import com.smarttableindicator.app.config.Constants;
import com.smarttableindicator.app.models.ActivityLog;
import com.smarttableindicator.app.services.network.UdpBridgeService;
import com.smarttableindicator.app.utils.network.NetworkManager;
import com.smarttableindicator.app.data.managers.FirebaseTableManager;
import java.util.ArrayList;
import java.util.List;

public class StatisticsActivity extends AppCompatActivity {

    private static final String TAG = "StatisticsActivity";
    private static final String PREFS_NAME = "stats_prefs";
    private static final String KEY_TOTAL_LATENCY = "total_latency";
    private static final String KEY_LATENCY_COUNT = "latency_count";
    private static final String KEY_MAX_LATENCY = "max_latency";

    // UI Components
    private TextView textPerformanceStatus, textCurrentLatency, textAvgLatency, textMaxLatency, textLastUpdate;
    private TextView textWifiStatus, textUdpStatus, textFirebaseStatus, textNoActivity;
    private RecyclerView recyclerViewActivity;
    private MaterialButton buttonResetStats;

    // Managers
    private NetworkManager networkManager;
    private FirebaseTableManager firebaseTableManager;
    private ActivityLogAdapter activityLogAdapter;
    private List<ActivityLog> activityLogs = new ArrayList<>();

    // Stats tracking
    private SharedPreferences statsPrefs;
    private double currentLatency = 0;
    private double totalLatency = 0;
    private int latencyCount = 0;
    private double maxLatency = 0;
    private long lastUpdateTime = System.currentTimeMillis();

    // UDP Service
    private UdpBridgeService udpService;
    private boolean isUdpBound = false;
    private ServiceConnection udpServiceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            UdpBridgeService.LocalBinder binder = (UdpBridgeService.LocalBinder) service;
            udpService = binder.getService();
            isUdpBound = true;
            updateUdpStatus();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            udpService = null;
            isUdpBound = false;
        }
    };

    // Update Handler
    private Handler updateHandler = new Handler();
    private Runnable updateRunnable = new Runnable() {
        @Override
        public void run() {
            updateStatistics();
            updateHandler.postDelayed(this, 2000); // Update every 2 seconds
        }
    };

    // Firebase Listeners
    private ValueEventListener activityListener;
    private ValueEventListener latencyListener;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(com.smarttableindicator.app.utils.LocaleManager.setLocale(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_statistics);

        // Initialize SharedPreferences
        statsPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        loadStats();

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        // Add back button
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(getString(R.string.menu_statistics));
        }

        // Initialize UI
        initializeUI();

        // Initialize Managers
        networkManager = new NetworkManager(this);
        firebaseTableManager = new FirebaseTableManager(this, null);

        // Bind to UDP Service
        Intent udpIntent = new Intent(this, UdpBridgeService.class);
        bindService(udpIntent, udpServiceConnection, BIND_AUTO_CREATE);

        // Setup Firebase Listeners
        setupActivityLogListener();
        setupLatencyListener();

        // Start periodic updates
        updateHandler.post(updateRunnable);
    }

    private void initializeUI() {
        textPerformanceStatus = findViewById(R.id.textPerformanceStatus);
        textCurrentLatency = findViewById(R.id.textCurrentLatency);
        textAvgLatency = findViewById(R.id.textAvgLatency);
        textMaxLatency = findViewById(R.id.textMaxLatency);
        textLastUpdate = findViewById(R.id.textLastUpdate);
        textWifiStatus = findViewById(R.id.textWifiStatus);
        textUdpStatus = findViewById(R.id.textUdpStatus);
        textFirebaseStatus = findViewById(R.id.textFirebaseStatus);
        textNoActivity = findViewById(R.id.textNoActivity);
        recyclerViewActivity = findViewById(R.id.recyclerViewActivity);
        buttonResetStats = findViewById(R.id.buttonResetStats);

        activityLogAdapter = new ActivityLogAdapter(activityLogs);
        recyclerViewActivity.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewActivity.setAdapter(activityLogAdapter);

        // Setup reset button
        if (buttonResetStats != null) {
            buttonResetStats.setOnClickListener(v -> resetStatistics());
        }
    }

    private void setupLatencyListener() {
        // Listen to all tables' latency metrics
        latencyListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                for (DataSnapshot tableSnapshot : snapshot.getChildren()) {
                    DataSnapshot latencySnapshot = tableSnapshot.child("latencyMetrics");
                    if (latencySnapshot.exists()) {
                        Long totalLat = latencySnapshot.child("totalLatency").getValue(Long.class);
                        if (totalLat != null) {
                            currentLatency = totalLat.doubleValue();
                            lastUpdateTime = System.currentTimeMillis();

                            // Update stats
                            totalLatency += currentLatency;
                            latencyCount++;
                            if (currentLatency > maxLatency) {
                                maxLatency = currentLatency;
                            }

                            // Save stats
                            saveStats();

                            // Update UI immediately
                            updateLatencyDisplay();
                        }
                    }
                }
            }

            @Override
            public void onCancelled(DatabaseError error) {
                Log.e(TAG, "Latency listener cancelled", error.toException());
            }
        };

        FirebaseDatabase.getInstance()
            .getReference("tables")
            .addValueEventListener(latencyListener);
    }

    private void setupActivityLogListener() {
        // This stays the same as your original
        activityListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                activityLogs.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    // Create mock activity logs from table changes
                    String tableId = child.getKey();
                    String status = child.child("status").getValue(String.class);
                    if (status != null) {
                        ActivityLog log = new ActivityLog();
                        log.setMessage("Table " + tableId + " changed to " + status);
                        log.setTimestamp(System.currentTimeMillis());
                        activityLogs.add(0, log); // Add to beginning
                        if (activityLogs.size() > 10) {
                            activityLogs.remove(activityLogs.size() - 1);
                        }
                    }
                }
                activityLogAdapter.notifyDataSetChanged();
                updateNoActivityText();
            }

            @Override
            public void onCancelled(DatabaseError error) {
                Log.e(TAG, "Activity log listener cancelled", error.toException());
            }
        };

        FirebaseDatabase.getInstance()
            .getReference("tables")
            .addValueEventListener(activityListener);
    }

    private void updateStatistics() {
        updateLatencyDisplay();
        updateConnectionStatuses();
        updateLastUpdateTime();
    }

    private void updateLatencyDisplay() {
        // Update latency values
        textCurrentLatency.setText(String.format("%.0f", currentLatency));

        double avgLatency = latencyCount > 0 ? totalLatency / latencyCount : 0;
        textAvgLatency.setText(String.format("%.0f", avgLatency));

        textMaxLatency.setText(String.format("%.0f", maxLatency));

        // Update performance status
        String status = getPerformanceStatus(currentLatency);
        int statusTextId = "EXCELLENT".equals(status) ? R.string.excellent :
                          "GOOD".equals(status) ? R.string.good : R.string.poor;
        textPerformanceStatus.setText(getString(statusTextId));

        // Update color based on performance
        int color = "EXCELLENT".equals(status) ? R.color.success_green :
                   "GOOD".equals(status) ? R.color.warning_orange : R.color.error_red;
        textPerformanceStatus.setTextColor(getResources().getColor(color, null));
    }

    private void updateConnectionStatuses() {
        // WiFi Status
        boolean isWifi = networkManager.isWifiConnected();
        textWifiStatus.setText(getString(isWifi ? R.string.connected : R.string.disconnected));
        textWifiStatus.setTextColor(getResources().getColor(
            isWifi ? R.color.success_green : R.color.error_red, null));

        // UDP Status
        if (isUdpBound && udpService != null) {
            boolean isActive = udpService.isRunning();
            textUdpStatus.setText(getString(isActive ? R.string.active : R.string.inactive));
            textUdpStatus.setTextColor(getResources().getColor(
                isActive ? R.color.success_green : R.color.error_red, null));
        } else {
            textUdpStatus.setText(getString(R.string.disconnected));
            textUdpStatus.setTextColor(getResources().getColor(R.color.error_red, null));
        }

        // Firebase Status (always synced if we're getting data)
        boolean isSynced = (System.currentTimeMillis() - lastUpdateTime) < 10000; // Within 10 seconds
        textFirebaseStatus.setText(getString(isSynced ? R.string.synced : R.string.syncing));
        textFirebaseStatus.setTextColor(getResources().getColor(
            isSynced ? R.color.success_green : R.color.warning_orange, null));
    }

    private void updateLastUpdateTime() {
        long timeDiff = System.currentTimeMillis() - lastUpdateTime;
        String timeStr;
        if (timeDiff < 60000) {
            timeStr = (timeDiff / 1000) + " seconds ago";
        } else {
            timeStr = (timeDiff / 60000) + " minutes ago";
        }
        textLastUpdate.setText(getString(R.string.last_updated, timeStr));
    }

    private String getPerformanceStatus(double latency) {
        if (latency < 30) return "EXCELLENT";
        if (latency < 60) return "GOOD";
        return "POOR";
    }

    private void resetStatistics() {
        // 1. Reset all local stats on the phone
        currentLatency = 0;
        totalLatency = 0;
        latencyCount = 0;
        maxLatency = 0;
        lastUpdateTime = System.currentTimeMillis();

        // 2. Clear the saved stats in SharedPreferences
        statsPrefs.edit().clear().apply();

        // 3. IMPORTANT: Tell Firebase to delete the old latency data from the server
        DatabaseReference tablesRef = FirebaseDatabase.getInstance().getReference("tables");
        tablesRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                for (DataSnapshot tableSnapshot : snapshot.getChildren()) {
                    // For each table ("table1", "table2", etc.), remove its latencyMetrics
                    tableSnapshot.getRef().child("latencyMetrics").removeValue();
                }
                Log.d(TAG, "Cleared latencyMetrics on Firebase server.");
            }

            @Override
            public void onCancelled(DatabaseError error) {
                Log.e(TAG, "Failed to clear latencyMetrics on server", error.toException());
            }
        });


        // 4. Update the display immediately
        updateLatencyDisplay();

        Toast.makeText(this, "Statistics reset", Toast.LENGTH_SHORT).show();
        Log.d(TAG, "Statistics reset by user locally and on server.");
    }

    private void saveStats() {
        statsPrefs.edit()
            .putFloat(KEY_TOTAL_LATENCY, (float) totalLatency)
            .putInt(KEY_LATENCY_COUNT, latencyCount)
            .putFloat(KEY_MAX_LATENCY, (float) maxLatency)
            .apply();
    }

    private void loadStats() {
        totalLatency = statsPrefs.getFloat(KEY_TOTAL_LATENCY, 0);
        latencyCount = statsPrefs.getInt(KEY_LATENCY_COUNT, 0);
        maxLatency = statsPrefs.getFloat(KEY_MAX_LATENCY, 0);
    }

    private void updateNoActivityText() {
        if (activityLogs.isEmpty()) {
            recyclerViewActivity.setVisibility(View.GONE);
            textNoActivity.setVisibility(View.VISIBLE);
        } else {
            recyclerViewActivity.setVisibility(View.VISIBLE);
            textNoActivity.setVisibility(View.GONE);
        }
    }

    private void updateUdpStatus() {
        // Called when service connects
        updateConnectionStatuses();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isUdpBound) {
            unbindService(udpServiceConnection);
        }
        if (activityListener != null) {
            FirebaseDatabase.getInstance().getReference("tables").removeEventListener(activityListener);
        }
        if (latencyListener != null) {
            FirebaseDatabase.getInstance().getReference("tables").removeEventListener(latencyListener);
        }
        updateHandler.removeCallbacks(updateRunnable);
        saveStats();
    }

    @Override
    public boolean onSupportNavigateUp() {
        onBackPressed();
        return true;
    }
}
