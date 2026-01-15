package com.smarttableindicator.app.data.sync;

import android.util.Log;

import com.smarttableindicator.app.data.local.TableDao;
import com.smarttableindicator.app.data.local.TableEntity;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * SyncManager handles updates from both UDP and Firebase paths,
 * performing deduplication and conflict resolution.
 *
 * This is the core component that reconciles updates from both paths:
 * - UDP Path: Fast local updates (~10-50ms latency)
 * - Firebase Path: Reliable cloud sync (~100-500ms latency)
 *
 * Phase 2 Implementation: Full deduplication and conflict resolution.
 *
 * Deduplication Logic:
 * 1. Check if update is duplicate (same tableId + status within DEDUP_WINDOW_MS)
 * 2. If not duplicate, check if newer than existing (timestamp comparison)
 * 3. If newer, update Room database
 * 4. If conflict (same timestamp), use sequenceNumber as tiebreaker
 * 5. Notify listeners if status actually changed
 */
public class SyncManager {

    private static final String TAG = "SyncManager";

    /**
     * Deduplication window in milliseconds.
     * Updates with the same tableId and status within this window
     * are considered duplicates.
     */
    private static final long DEDUP_WINDOW_MS = 2000; // 2 seconds

    /**
     * Source constants for tracking update origin
     */
    public static final String SOURCE_UDP = "UDP";
    public static final String SOURCE_FIREBASE = "FIREBASE";
    public static final String SOURCE_USER = "USER";

    /**
     * DAO for database operations
     */
    private final TableDao tableDao;

    /**
     * Single-threaded executor for sequential update processing
     */
    private final ExecutorService executor;

    /**
     * Scheduled executor for cleanup tasks
     */
    private final ScheduledExecutorService scheduler;

    /**
     * Map tracking recent updates for deduplication.
     * Key: tableId, Value: UpdateRecord with status and timing info
     */
    private final Map<String, UpdateRecord> recentUpdates;

    /**
     * List of listeners to notify when status changes
     */
    private final List<StatusChangeListener> listeners;

    /**
     * Interface for listeners interested in status changes.
     * Used to trigger notifications when a table becomes DIRTY.
     */
    public interface StatusChangeListener {
        /**
         * Called when a table's status changes.
         *
         * @param tableId The table identifier (e.g., "table1")
         * @param oldStatus The previous status (null if new table)
         * @param newStatus The new status
         * @param source The source of the update ("UDP", "FIREBASE", or "USER")
         */
        void onStatusChanged(String tableId, String oldStatus, String newStatus, String source);
    }

    /**
     * Creates a new SyncManager instance.
     *
     * @param tableDao The DAO for database operations
     */
    public SyncManager(TableDao tableDao) {
        this.tableDao = tableDao;
        this.executor = Executors.newSingleThreadExecutor();
        this.scheduler = Executors.newSingleThreadScheduledExecutor();
        this.recentUpdates = new ConcurrentHashMap<>();
        this.listeners = new CopyOnWriteArrayList<>();
    }

    /**
     * Adds a listener to be notified of status changes.
     *
     * @param listener The listener to add
     */
    public void addStatusChangeListener(StatusChangeListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
            Log.d(TAG, "StatusChangeListener added. Total listeners: " + listeners.size());
        }
    }

    /**
     * Removes a listener from status change notifications.
     *
     * @param listener The listener to remove
     */
    public void removeStatusChangeListener(StatusChangeListener listener) {
        if (listener != null) {
            listeners.remove(listener);
            Log.d(TAG, "StatusChangeListener removed. Total listeners: " + listeners.size());
        }
    }

    /**
     * Handles an update from the UDP path.
     * Called when a UDP packet is received from an ESP32 device.
     *
     * @param tableId The table identifier (e.g., "table1")
     * @param status The new status ("CLEAN", "OCCUPIED", or "DIRTY")
     * @param timestamp Unix timestamp in milliseconds from ESP32
     * @param sequenceNumber Monotonic sequence number for ordering
     */
    public void onUdpUpdate(String tableId, String status, long timestamp, int sequenceNumber) {
        executor.execute(() -> {
            try {
                processUpdate(tableId, status, timestamp, SOURCE_UDP, sequenceNumber);
            } catch (Exception e) {
                Log.e(TAG, "Error processing UDP update for " + tableId, e);
            }
        });
    }

    /**
     * Handles an update from the Firebase path.
     * Called when a Firebase child event is received.
     *
     * @param tableId The table identifier (e.g., "table1")
     * @param status The new status ("CLEAN", "OCCUPIED", or "DIRTY")
     * @param timestamp Unix timestamp in milliseconds from Firebase
     */
    public void onFirebaseUpdate(String tableId, String status, long timestamp) {
        executor.execute(() -> {
            try {
                // Firebase updates don't have sequence numbers from ESP32
                processUpdate(tableId, status, timestamp, SOURCE_FIREBASE, 0);
            } catch (Exception e) {
                Log.e(TAG, "Error processing Firebase update for " + tableId, e);
            }
        });
    }

    /**
     * Handles an update initiated by the user (e.g., manual status change).
     *
     * @param tableId The table identifier (e.g., "table1")
     * @param status The new status ("CLEAN", "OCCUPIED", or "DIRTY")
     */
    public void onUserUpdate(String tableId, String status) {
        executor.execute(() -> {
            try {
                long timestamp = System.currentTimeMillis();
                processUpdate(tableId, status, timestamp, SOURCE_USER, 0);
            } catch (Exception e) {
                Log.e(TAG, "Error processing user update for " + tableId, e);
            }
        });
    }

    /**
     * Handles table removal from Firebase.
     *
     * @param tableId The table identifier to remove
     */
    public void handleTableRemoved(String tableId) {
        executor.execute(() -> {
            try {
                tableDao.deleteById(tableId);
                recentUpdates.remove(tableId);
                Log.d(TAG, "Table removed: " + tableId);
            } catch (Exception e) {
                Log.e(TAG, "Error removing table " + tableId, e);
            }
        });
    }

    /**
     * Core update processing logic with full deduplication and conflict resolution.
     *
     * Deduplication Logic:
     * 1. Check if update is duplicate (same tableId + status within DEDUP_WINDOW_MS)
     * 2. If not duplicate, check if newer than existing (timestamp comparison)
     * 3. If newer, update Room database
     * 4. If conflict (same timestamp), use sequenceNumber as tiebreaker
     * 5. Notify listeners if status actually changed
     *
     * @param tableId The table identifier
     * @param status The new status
     * @param timestamp The update timestamp
     * @param source The update source (UDP, FIREBASE, or USER)
     * @param sequenceNumber The sequence number (0 for Firebase/User)
     */
    private void processUpdate(String tableId, String status, long timestamp,
                               String source, int sequenceNumber) {
        long now = System.currentTimeMillis();

        Log.d(TAG, String.format("Processing update: table=%s, status=%s, source=%s, " +
                        "timestamp=%d, seq=%d",
                tableId, status, source, timestamp, sequenceNumber));

        // Step 1: Check for duplicate from the other path
        UpdateRecord recentRecord = recentUpdates.get(tableId);
        if (recentRecord != null) {
            boolean isDuplicate = isDuplicate(recentRecord, status, source, now);
            if (isDuplicate) {
                Log.d(TAG, String.format("Duplicate detected for %s: recent %s from %s, " +
                        "incoming %s from %s - skipping",
                        tableId, recentRecord.status, recentRecord.source, status, source));
                return;
            }
        }

        // Step 2: Get existing entity from database
        TableEntity existingEntity = tableDao.getTableById(tableId);
        String oldStatus = existingEntity != null ? existingEntity.getStatus() : null;

        // Step 3: Determine if we should accept this update
        boolean shouldAccept = shouldAcceptUpdate(existingEntity, status, timestamp, sequenceNumber, source);
        
        if (!shouldAccept) {
            Log.d(TAG, String.format("Update rejected for %s: existing is newer or equal", tableId));
            return;
        }

        // Step 4: Create or update the entity
        TableEntity entity;
        if (existingEntity != null) {
            entity = existingEntity;
            entity.setStatus(status);
            entity.setTimestamp(timestamp);
            entity.setSource(source);
            entity.setReceivedAt(now);
            entity.setSequenceNumber(sequenceNumber);
        } else {
            entity = new TableEntity();
            entity.setTableId(tableId);
            entity.setStatus(status);
            entity.setTimestamp(timestamp);
            entity.setSource(source);
            entity.setReceivedAt(now);
            entity.setSequenceNumber(sequenceNumber);
        }

        // Step 5: Write to database
        tableDao.insertOrUpdate(entity);

        Log.d(TAG, String.format("Database updated: %s -> %s (from %s)",
                tableId, status, source));

        // Step 6: Track this update for deduplication
        recentUpdates.put(tableId, new UpdateRecord(status, source, timestamp, now, sequenceNumber));

        // Step 7: Schedule cleanup of the tracking record after the dedup window expires
        scheduleCleanup(tableId);

        // Step 8: Notify listeners if status actually changed
        boolean statusChanged = oldStatus == null || !oldStatus.equals(status);
        if (statusChanged) {
            notifyListeners(tableId, oldStatus, status, source);
        }
    }

    /**
     * Checks if the incoming update is a duplicate of a recent update from the other path.
     * A duplicate is the same status received within the dedup window from a different source.
     *
     * @param recent The recent update record
     * @param incomingStatus The incoming status
     * @param incomingSource The incoming source
     * @param now Current time in milliseconds
     * @return true if this is a duplicate
     */
    private boolean isDuplicate(UpdateRecord recent, String incomingStatus,
                                String incomingSource, long now) {
        // Not a duplicate if from the same source (could be a legitimate update)
        if (recent.source.equals(incomingSource)) {
            return false;
        }

        // Not a duplicate if outside the dedup window
        long age = now - recent.receivedAt;
        if (age >= DEDUP_WINDOW_MS) {
            return false;
        }

        // It's a duplicate if the status is the same
        return recent.status.equals(incomingStatus);
    }

    /**
     * Determines if the incoming update should be accepted based on conflict resolution rules.
     *
     * Conflict Resolution:
     * 1. If no existing entity, accept the update
     * 2. If incoming timestamp is newer, accept the update
     * 3. If incoming timestamp is older, reject the update
     * 4. If timestamps are equal, use sequence number as tiebreaker
     * 5. If sequence numbers are also equal, prefer UDP over Firebase (faster path)
     *
     * @param existing The existing entity (may be null)
     * @param incomingStatus The incoming status
     * @param incomingTimestamp The incoming timestamp
     * @param incomingSequence The incoming sequence number
     * @param incomingSource The incoming source
     * @return true if the update should be accepted
     */
    private boolean shouldAcceptUpdate(TableEntity existing, String incomingStatus,
                                       long incomingTimestamp, int incomingSequence,
                                       String incomingSource) {
        // Always accept if no existing entity
        if (existing == null) {
            return true;
        }

        // Always accept if status is the same (could be heartbeat or confirmation)
        if (existing.getStatus() != null && existing.getStatus().equals(incomingStatus)) {
            return true;
        }

        // Compare timestamps (newer wins)
        long existingTimestamp = existing.getTimestamp();
        if (incomingTimestamp > existingTimestamp) {
            Log.d(TAG, String.format("Accepting update: incoming timestamp %d > existing %d",
                    incomingTimestamp, existingTimestamp));
            return true;
        }
        if (incomingTimestamp < existingTimestamp) {
            Log.d(TAG, String.format("Rejecting update: incoming timestamp %d < existing %d",
                    incomingTimestamp, existingTimestamp));
            return false;
        }

        // Same timestamp - use sequence number as tiebreaker
        int existingSequence = existing.getSequenceNumber();
        if (incomingSequence > existingSequence) {
            Log.d(TAG, String.format("Accepting update: same timestamp, incoming seq %d > existing %d",
                    incomingSequence, existingSequence));
            return true;
        }
        if (incomingSequence < existingSequence) {
            Log.d(TAG, String.format("Rejecting update: same timestamp, incoming seq %d < existing %d",
                    incomingSequence, existingSequence));
            return false;
        }

        // Same timestamp and sequence - prefer UDP (faster path confirmation)
        if (SOURCE_UDP.equals(incomingSource)) {
            Log.d(TAG, "Accepting update: same timestamp and sequence, preferring UDP source");
            return true;
        }

        // Default: reject (existing is at least as good)
        Log.d(TAG, "Rejecting update: same timestamp and sequence, keeping existing");
        return false;
    }

    /**
     * Notifies all registered listeners of a status change.
     *
     * @param tableId The table identifier
     * @param oldStatus The previous status
     * @param newStatus The new status
     * @param source The source of the update
     */
    private void notifyListeners(String tableId, String oldStatus, String newStatus, String source) {
        Log.d(TAG, String.format("Notifying %d listeners: %s changed from %s to %s (source: %s)",
                listeners.size(), tableId, oldStatus, newStatus, source));
        
        for (StatusChangeListener listener : listeners) {
            try {
                listener.onStatusChanged(tableId, oldStatus, newStatus, source);
            } catch (Exception e) {
                Log.e(TAG, "Error notifying listener", e);
            }
        }
    }

    /**
     * Schedules removal of an update record after the dedup window expires.
     * Uses ScheduledExecutorService for proper timing without blocking.
     *
     * @param tableId The table identifier
     */
    private void scheduleCleanup(String tableId) {
        scheduler.schedule(() -> {
            try {
                UpdateRecord record = recentUpdates.get(tableId);
                if (record != null) {
                    long age = System.currentTimeMillis() - record.receivedAt;
                    if (age >= DEDUP_WINDOW_MS) {
                        recentUpdates.remove(tableId);
                        Log.d(TAG, "Cleaned up dedup record for " + tableId);
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Error during cleanup for " + tableId, e);
            }
        }, DEDUP_WINDOW_MS, TimeUnit.MILLISECONDS);
    }

    /**
     * Cleans up old entries from recentUpdates map.
     * Called periodically or on-demand to remove stale entries.
     */
    public void cleanupOldRecords() {
        long now = System.currentTimeMillis();
        int cleaned = 0;
        
        for (Map.Entry<String, UpdateRecord> entry : recentUpdates.entrySet()) {
            if (now - entry.getValue().receivedAt >= DEDUP_WINDOW_MS) {
                recentUpdates.remove(entry.getKey());
                cleaned++;
            }
        }
        
        if (cleaned > 0) {
            Log.d(TAG, "Cleaned up " + cleaned + " old dedup records");
        }
    }

    /**
     * Shuts down the executor services.
     * Should be called when the app is terminating.
     */
    public void shutdown() {
        executor.shutdown();
        scheduler.shutdown();
        listeners.clear();
        recentUpdates.clear();
        Log.d(TAG, "SyncManager shutdown");
    }

    /**
     * Inner class to track recent updates for deduplication.
     * Stores the status, source, and timing information.
     */
    private static class UpdateRecord {
        final String status;
        final String source;
        final long timestamp;
        final long receivedAt;
        final int sequenceNumber;

        UpdateRecord(String status, String source, long timestamp, long receivedAt, int sequenceNumber) {
            this.status = status;
            this.source = source;
            this.timestamp = timestamp;
            this.receivedAt = receivedAt;
            this.sequenceNumber = sequenceNumber;
        }
    }
}