package com.smarttableindicator.app.data.managers;

import android.content.Context;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.smarttableindicator.app.config.Constants;
import com.smarttableindicator.app.core.AppError;
import com.smarttableindicator.app.core.ErrorMapper;
import com.smarttableindicator.app.data.sync.SyncManager;
import com.smarttableindicator.app.models.FirebaseTableData;
import com.smarttableindicator.app.ui.UiErrorDisplayer;

/**
 * FirebaseTableManager listens for Firebase Realtime Database updates and forwards
 * them to the SyncManager for processing.
 *
 * Phase 2 Change: No longer updates UI directly via callback.
 * Instead, calls syncManager.onFirebaseUpdate() which writes to the local Room database.
 * The UI now observes the Room database directly through TableRepository.
 *
 * The SyncManager handles deduplication with UDP updates, ensuring no duplicates
 * are written to the database even when the same update arrives from both paths.
 */
public class FirebaseTableManager {
    
    private static final String TAG = "FirebaseTableManager";
    
    private final Context context;
    
    // Phase 2: SyncManager for handling updates
    private SyncManager syncManager;
    
    private DatabaseReference tablesDatabaseReference;
    private ChildEventListener tablesChildEventListener;
    private boolean isNetworkAvailable = false;

    /**
     * Callback interface for error and loading state notifications.
     * Note: Table update callbacks are no longer used in Phase 2.
     * UI now observes Room database directly.
     */
    public interface TableUpdateCallback {
        void onTableDataChanged();
        void onTableChanged(Object table, int position);
        void onTableRemoved(int position);
        void onError(String message);
        void onLoadingStateChanged(boolean isLoading);
    }
    
    private TableUpdateCallback callback;
    
    /**
     * Creates a FirebaseTableManager instance.
     *
     * @param context Application context
     * @param syncManager SyncManager for handling updates
     */
    public FirebaseTableManager(Context context, SyncManager syncManager) {
        this.context = context;
        this.syncManager = syncManager;
    }
    
    /**
     * Sets the SyncManager instance.
     * Allows for late initialization if needed.
     *
     * @param syncManager The SyncManager to use
     */
    public void setSyncManager(SyncManager syncManager) {
        this.syncManager = syncManager;
    }
    
    /**
     * Sets the callback for error and loading state notifications.
     * Note: In Phase 2, table update callbacks are not used.
     *
     * @param callback The callback implementation
     */
    public void setCallback(TableUpdateCallback callback) {
        this.callback = callback;
    }
    
    /**
     * Sets the network availability status.
     *
     * @param isNetworkAvailable true if network is available
     */
    public void setNetworkAvailable(boolean isNetworkAvailable) {
        this.isNetworkAvailable = isNetworkAvailable;
    }

    /**
     * Sets up the Firebase Realtime Database listener.
     * Listens for child added, changed, and removed events on the tables path.
     */
    public void setupFirebaseTableListener() {
        Log.d(TAG, "setupFirebaseTableListener: Initializing Firebase listener for /" + Constants.FIREBASE_TABLES_PATH);

        if (!isNetworkAvailable) {
            Log.w(TAG, "No network available, skipping Firebase setup");
            AppError networkError = new AppError(AppError.ErrorType.NETWORK, "Koneksi jaringan bermasalah", null);
            UiErrorDisplayer.showError(context, networkError);
            if (callback != null) {
                callback.onError("Koneksi jaringan tidak tersedia");
            }
            return;
        }

        if (callback != null) {
            callback.onLoadingStateChanged(true);
        }

        try {
            tablesDatabaseReference = FirebaseDatabase.getInstance().getReference(Constants.FIREBASE_TABLES_PATH);

            if (tablesChildEventListener == null) {
                tablesChildEventListener = new ChildEventListener() {
                    @Override
                    public void onChildAdded(@NonNull DataSnapshot dataSnapshot, @Nullable String previousChildName) {
                        String tableId = dataSnapshot.getKey();
                        // Filter out corrupted entries
                        if (tableId == null || !tableId.matches("table[0-9]+")) {
                            Log.w(TAG, "Ignoring invalid table ID: " + tableId);
                            return;
                        }
                        handleFirebaseData(dataSnapshot, "onChildAdded");
                        
                        // Signal that initial data is loaded
                        if (callback != null) {
                            callback.onLoadingStateChanged(false);
                        }
                    }

                    @Override
                    public void onChildChanged(@NonNull DataSnapshot dataSnapshot, @Nullable String previousChildName) {
                        String tableId = dataSnapshot.getKey();
                        // Filter out corrupted entries
                        if (tableId == null || !tableId.matches("table[0-9]+")) {
                            Log.w(TAG, "Ignoring invalid table ID: " + tableId);
                            return;
                        }
                        handleFirebaseData(dataSnapshot, "onChildChanged");
                    }

                    @Override
                    public void onChildRemoved(@NonNull DataSnapshot dataSnapshot) {
                        String tableId = dataSnapshot.getKey();
                        // Filter out corrupted entries
                        if (tableId == null || !tableId.matches("table[0-9]+")) {
                            Log.w(TAG, "Ignoring invalid table ID: " + tableId);
                            return;
                        }
                        handleTableRemoved(dataSnapshot);
                    }

                    @Override
                    public void onChildMoved(@NonNull DataSnapshot dataSnapshot, @Nullable String previousChildName) {
                        Log.d(TAG, "onChildMoved: " + dataSnapshot.getKey());
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError databaseError) {
                        handleDatabaseError(databaseError);
                    }
                };
                tablesDatabaseReference.addChildEventListener(tablesChildEventListener);
                Log.d(TAG, "setupFirebaseTableListener: ChildEventListener attached to /" + Constants.FIREBASE_TABLES_PATH);
            } else {
                Log.d(TAG, "setupFirebaseTableListener: ChildEventListener already attached.");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error setting up Firebase listener", e);
            AppError error = new AppError(AppError.ErrorType.UNKNOWN, "Terjadi kesalahan tak terduga", e);
            UiErrorDisplayer.showError(context, error);
            
            if (callback != null) {
                callback.onError("Terjadi kesalahan: " + ErrorMapper.mapException(e).getMessage());
            }

            if (isNetworkAvailable) {
                scheduleRetry();
            }
        }
    }

    /**
     * Handles Firebase data updates (both child added and child changed).
     * Delegates to SyncManager for processing.
     *
     * Phase 2: No longer updates UI directly. SyncManager writes to Room database,
     * and UI observes the database for changes.
     *
     * @param dataSnapshot The Firebase data snapshot
     * @param eventType The type of event ("onChildAdded" or "onChildChanged")
     */
    private void handleFirebaseData(DataSnapshot dataSnapshot, String eventType) {
        String tableId = dataSnapshot.getKey();
        FirebaseTableData firebaseTable = dataSnapshot.getValue(FirebaseTableData.class);
        
        if (tableId != null && firebaseTable != null && firebaseTable.getStatus() != null) {
            Log.i(TAG, eventType + ": tableId=" + tableId + ", status=" + firebaseTable.getStatus());
            
            // Get timestamp from Firebase data
            long timestamp = firebaseTable.getLastUpdated();
            if (timestamp <= 0) {
                timestamp = System.currentTimeMillis();
            }
            
            // Calculate and log end-to-end latency
            long endToEndLatency = System.currentTimeMillis() - timestamp;
            Log.i(TAG, "Firebase latency for " + tableId + ": " + endToEndLatency + " ms");
            
            // Phase 2: Delegate to SyncManager instead of updating UI directly
            if (syncManager != null) {
                syncManager.onFirebaseUpdate(tableId, firebaseTable.getStatus(), timestamp);
                Log.d(TAG, "Update forwarded to SyncManager: " + tableId + " -> " + firebaseTable.getStatus());
            } else {
                Log.e(TAG, "SyncManager is null, cannot process Firebase update for " + tableId);
            }
        } else {
            Log.w(TAG, eventType + ": Received null or incomplete data for tableId: " + tableId);
            if (callback != null) {
                callback.onError("Data meja tidak lengkap atau tidak valid.");
            }
        }
    }

    /**
     * Handles table removal from Firebase.
     * Delegates to SyncManager for processing.
     *
     * @param dataSnapshot The Firebase data snapshot
     */
    private void handleTableRemoved(DataSnapshot dataSnapshot) {
        String tableId = dataSnapshot.getKey();
        if (tableId != null) {
            Log.i(TAG, "onChildRemoved: tableId=" + tableId);
            
            // Phase 2: Delegate to SyncManager
            if (syncManager != null) {
                syncManager.handleTableRemoved(tableId);
                Log.d(TAG, "Table removal forwarded to SyncManager: " + tableId);
            } else {
                Log.e(TAG, "SyncManager is null, cannot process table removal for " + tableId);
            }
        }
    }

    /**
     * Handles Firebase database errors.
     *
     * @param databaseError The database error
     */
    private void handleDatabaseError(DatabaseError databaseError) {
        Log.e(TAG, "Firebase ChildEventListener was cancelled.", databaseError.toException());
        AppError error = new AppError(AppError.ErrorType.FIREBASE_DATABASE, "Gagal memuat data dari server", databaseError.toException());
        UiErrorDisplayer.showError(context, error);
        
        if (callback != null) {
            callback.onError("Gagal memuat data. " + ErrorMapper.mapDatabaseError(databaseError).getMessage());
        }

        if (isNetworkAvailable) {
            scheduleRetry();
        } else {
            Log.w(TAG, "Not retrying Firebase connection - Network not available");
        }
    }

    /**
     * Schedules a retry of the Firebase listener setup after a delay.
     */
    private void scheduleRetry() {
        Log.d(TAG, "Attempting to reconnect Firebase listener in 3000ms");
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            Log.d(TAG, "Retrying Firebase connection");
            setupFirebaseTableListener();
        }, 3000);
    }

    /**
     * Cleans up Firebase resources.
     * Should be called when the manager is no longer needed.
     */
    public void cleanup() {
        Log.d(TAG, "cleanup: Cleaning up Firebase resources.");
        
        if (tablesDatabaseReference != null && tablesChildEventListener != null) {
            tablesDatabaseReference.removeEventListener(tablesChildEventListener);
            tablesChildEventListener = null;
            Log.i(TAG, "cleanup: Firebase ChildEventListener removed.");
        }
    }
}
