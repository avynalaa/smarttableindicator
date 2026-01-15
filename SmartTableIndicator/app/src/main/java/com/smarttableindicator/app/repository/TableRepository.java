package com.smarttableindicator.app.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.smarttableindicator.app.data.local.AppDatabase;
import com.smarttableindicator.app.data.local.TableDao;
import com.smarttableindicator.app.data.local.TableEntity;
import com.smarttableindicator.app.data.sync.SyncManager;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import kotlinx.coroutines.flow.Flow;

/**
 * Repository for table data management.
 *
 * This is the single source of truth for all table status data in the app.
 * It abstracts the data layer (Room database) from the UI layer and provides
 * both reactive (Flow) and callback-based observation mechanisms.
 *
 * The repository works with SyncManager to handle updates from both:
 * - UDP Path: Fast local updates from ESP32 devices
 * - Firebase Path: Reliable cloud synchronization
 *
 * Phase 2: Added callback-based observation for Java Activities/Fragments
 * that cannot easily consume Kotlin Flows.
 */
public class TableRepository {

    private static final String TAG = "TableRepository";

    /**
     * Polling interval for callback-based observation (in milliseconds)
     */
    private static final long POLL_INTERVAL_MS = 500;

    /**
     * DAO for database operations
     */
    private final TableDao tableDao;

    /**
     * SyncManager for handling updates from both UDP and Firebase paths
     */
    private final SyncManager syncManager;

    /**
     * Executor for background database operations
     */
    private final ExecutorService executor;

    /**
     * Scheduler for polling-based observation
     */
    private ScheduledExecutorService pollingScheduler;

    /**
     * Handler for delivering callbacks on the main thread
     */
    private final Handler mainHandler;

    /**
     * List of registered table observers
     */
    private final List<TableObserver> observers;

    /**
     * Flag indicating if polling is active
     */
    private final AtomicBoolean isPollingActive;

    /**
     * Last known table data hash for change detection
     */
    private int lastDataHash;

    /**
     * Singleton instance of the repository
     */
    private static volatile TableRepository INSTANCE;

    /**
     * Interface for observing table changes.
     * Callbacks are delivered on the main thread.
     */
    public interface TableObserver {
        /**
         * Called when the list of tables changes.
         *
         * @param tables The updated list of TableEntity objects
         */
        void onTablesChanged(List<TableEntity> tables);
    }

    /**
     * Creates a new TableRepository instance.
     * Uses the application context to obtain the database instance.
     *
     * @param context Application context
     */
    public TableRepository(Context context) {
        AppDatabase db = AppDatabase.getInstance(context);
        this.tableDao = db.tableDao();
        this.syncManager = new SyncManager(tableDao);
        this.executor = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.observers = new CopyOnWriteArrayList<>();
        this.isPollingActive = new AtomicBoolean(false);
        this.lastDataHash = 0;
    }

    /**
     * Private constructor for singleton with injected dependencies.
     * Used internally by getInstance().
     *
     * @param tableDao The DAO for database operations
     * @param syncManager The SyncManager for handling updates
     */
    private TableRepository(TableDao tableDao, SyncManager syncManager) {
        this.tableDao = tableDao;
        this.syncManager = syncManager;
        this.executor = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.observers = new CopyOnWriteArrayList<>();
        this.isPollingActive = new AtomicBoolean(false);
        this.lastDataHash = 0;
    }

    /**
     * Gets the singleton instance of the repository.
     * Thread-safe using double-checked locking.
     *
     * @param context Application context
     * @return The singleton TableRepository instance
     */
    public static TableRepository getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (TableRepository.class) {
                if (INSTANCE == null) {
                    INSTANCE = new TableRepository(context.getApplicationContext());
                }
            }
        }
        return INSTANCE;
    }

    // ===================== Callback-based Observation (Java-friendly) =====================

    /**
     * Registers an observer to be notified of table changes.
     * Callbacks are delivered on the main thread.
     * Automatically starts polling when the first observer is registered.
     *
     * @param observer The observer to register
     */
    public void addObserver(TableObserver observer) {
        if (observer != null && !observers.contains(observer)) {
            observers.add(observer);
            Log.d(TAG, "Observer added. Total observers: " + observers.size());
            
            // Start polling if this is the first observer
            if (observers.size() == 1) {
                startPolling();
            }
            
            // Immediately deliver current data to new observer
            deliverCurrentDataToObserver(observer);
        }
    }

    /**
     * Unregisters an observer from table change notifications.
     * Automatically stops polling when the last observer is removed.
     *
     * @param observer The observer to unregister
     */
    public void removeObserver(TableObserver observer) {
        if (observer != null) {
            observers.remove(observer);
            Log.d(TAG, "Observer removed. Total observers: " + observers.size());
            
            // Stop polling if no observers remain
            if (observers.isEmpty()) {
                stopPolling();
            }
        }
    }

    /**
     * Delivers the current table data to a specific observer.
     *
     * @param observer The observer to notify
     */
    private void deliverCurrentDataToObserver(TableObserver observer) {
        executor.execute(() -> {
            try {
                List<TableEntity> tables = tableDao.getAllTablesSync();
                mainHandler.post(() -> {
                    try {
                        observer.onTablesChanged(tables);
                    } catch (Exception e) {
                        Log.e(TAG, "Error delivering data to observer", e);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error fetching tables for observer", e);
            }
        });
    }

    /**
     * Starts the polling mechanism for change detection.
     */
    private void startPolling() {
        if (isPollingActive.compareAndSet(false, true)) {
            pollingScheduler = Executors.newSingleThreadScheduledExecutor();
            pollingScheduler.scheduleAtFixedRate(this::pollForChanges,
                    0, POLL_INTERVAL_MS, TimeUnit.MILLISECONDS);
            Log.d(TAG, "Polling started with interval: " + POLL_INTERVAL_MS + "ms");
        }
    }

    /**
     * Stops the polling mechanism.
     */
    private void stopPolling() {
        if (isPollingActive.compareAndSet(true, false)) {
            if (pollingScheduler != null) {
                pollingScheduler.shutdown();
                pollingScheduler = null;
            }
            Log.d(TAG, "Polling stopped");
        }
    }

    /**
     * Polls the database for changes and notifies observers if data changed.
     */
    private void pollForChanges() {
        try {
            List<TableEntity> tables = tableDao.getAllTablesSync();
            int currentHash = computeDataHash(tables);
            
            if (currentHash != lastDataHash) {
                lastDataHash = currentHash;
                notifyObservers(tables);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error polling for changes", e);
        }
    }

    /**
     * Computes a hash of the table data for change detection.
     *
     * @param tables The list of tables
     * @return A hash value representing the current state
     */
    private int computeDataHash(List<TableEntity> tables) {
        if (tables == null || tables.isEmpty()) {
            return 0;
        }
        
        int hash = 17;
        for (TableEntity table : tables) {
            hash = 31 * hash + table.getTableId().hashCode();
            hash = 31 * hash + (table.getStatus() != null ? table.getStatus().hashCode() : 0);
            hash = 31 * hash + (int) (table.getTimestamp() ^ (table.getTimestamp() >>> 32));
        }
        return hash;
    }

    /**
     * Notifies all registered observers of table changes.
     * Callbacks are delivered on the main thread.
     *
     * @param tables The updated list of tables
     */
    private void notifyObservers(List<TableEntity> tables) {
        mainHandler.post(() -> {
            for (TableObserver observer : observers) {
                try {
                    observer.onTablesChanged(tables);
                } catch (Exception e) {
                    Log.e(TAG, "Error notifying observer", e);
                }
            }
        });
    }

    /**
     * Forces an immediate check for changes and notification.
     * Useful when you know data has changed and want immediate UI update.
     */
    public void forceRefresh() {
        executor.execute(() -> {
            try {
                List<TableEntity> tables = tableDao.getAllTablesSync();
                lastDataHash = computeDataHash(tables);
                notifyObservers(tables);
            } catch (Exception e) {
                Log.e(TAG, "Error during force refresh", e);
            }
        });
    }

    // ===================== Reactive Queries (Flow) =====================

    /**
     * Observes all tables for reactive UI updates.
     * Returns a Flow that emits the current list of tables whenever
     * any table's data changes.
     *
     * Usage example in a ViewModel:
     * tableRepository.observeAllTables()
     *     .collect { tables -> updateUI(tables) }
     *
     * @return Flow of all TableEntity objects, ordered by tableId
     */
    public Flow<List<TableEntity>> observeAllTables() {
        return tableDao.observeAllTables();
    }

    /**
     * Observes a specific table for reactive UI updates.
     * Returns a Flow that emits updates whenever that table's data changes.
     *
     * @param tableId The table identifier (e.g., "table1")
     * @return Flow of the TableEntity, or null if not found
     */
    public Flow<TableEntity> observeTable(String tableId) {
        return tableDao.observeTable(tableId);
    }

    // ===================== Synchronous Queries =====================

    /**
     * Gets a table by ID synchronously.
     * Should be called from a background thread.
     *
     * @param tableId The table identifier
     * @return The TableEntity or null if not found
     */
    public TableEntity getTableById(String tableId) {
        return tableDao.getTableById(tableId);
    }

    /**
     * Gets all tables synchronously.
     * Should be called from a background thread.
     *
     * @return List of all TableEntity objects
     */
    public List<TableEntity> getAllTablesSync() {
        return tableDao.getAllTablesSync();
    }

    /**
     * Gets the count of tables in the database.
     *
     * @return Number of tables
     */
    public int getTableCount() {
        return tableDao.getTableCount();
    }

    // ===================== SyncManager Access =====================

    /**
     * Gets the SyncManager for external components to send updates.
     *
     * This is used by:
     * - UdpReceiverService: To forward UDP updates
     * - FirebaseTableManager: To forward Firebase updates
     *
     * @return The SyncManager instance
     */
    public SyncManager getSyncManager() {
        return syncManager;
    }

    // ===================== Database Management =====================

    /**
     * Clears all tables from the database.
     * Useful for testing or app reset functionality.
     */
    public void clearAllTables() {
        tableDao.deleteAll();
    }

    /**
     * Shuts down the repository and its dependencies.
     * Should be called when the app is terminating.
     */
    public void shutdown() {
        stopPolling();
        observers.clear();
        executor.shutdown();
        if (syncManager != null) {
            syncManager.shutdown();
        }
        Log.d(TAG, "TableRepository shutdown");
    }

    /**
     * Destroys the singleton instance.
     * Should only be called during testing or app termination.
     */
    public static void destroyInstance() {
        if (INSTANCE != null) {
            INSTANCE.shutdown();
            INSTANCE = null;
        }
    }
}