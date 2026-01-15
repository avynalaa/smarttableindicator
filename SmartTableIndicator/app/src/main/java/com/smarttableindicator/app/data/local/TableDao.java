package com.smarttableindicator.app.data.local;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

import kotlinx.coroutines.flow.Flow;

/**
 * Data Access Object for TableEntity.
 * Provides methods for querying and modifying the tables database.
 * 
 * The observe* methods return Flow for reactive UI updates when data changes.
 * The get* and other methods are synchronous for use in background threads.
 */
@Dao
public interface TableDao {

    /**
     * Observes all tables ordered by tableId.
     * Returns a Flow that emits updates whenever the data changes.
     * Used by the UI layer to reactively display table status.
     */
    @Query("SELECT * FROM tables ORDER BY tableId")
    Flow<List<TableEntity>> observeAllTables();

    /**
     * Observes a specific table by its ID.
     * Returns a Flow that emits updates when that table's data changes.
     */
    @Query("SELECT * FROM tables WHERE tableId = :tableId")
    Flow<TableEntity> observeTable(String tableId);

    /**
     * Gets a table by ID synchronously.
     * Should be called from a background thread.
     */
    @Query("SELECT * FROM tables WHERE tableId = :tableId")
    TableEntity getTableById(String tableId);

    /**
     * Gets all tables synchronously.
     * Should be called from a background thread.
     */
    @Query("SELECT * FROM tables ORDER BY tableId")
    List<TableEntity> getAllTablesSync();

    /**
     * Inserts a new table or replaces an existing one.
     * Uses REPLACE strategy to handle conflicts.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertOrUpdate(TableEntity table);

    /**
     * Updates a table's status only if the incoming update is newer.
     * This is the core conflict resolution query:
     * - Updates if the new timestamp is greater than existing
     * - OR if timestamps are equal but sequence number is higher
     * 
     * Returns the number of rows affected (0 if not updated, 1 if updated).
     * 
     * @param tableId The table identifier
     * @param status The new status value
     * @param timestamp The timestamp of the update
     * @param source The source of the update ("UDP" or "FIREBASE")
     * @param receivedAt When this update was received locally
     * @param sequenceNumber The sequence number for ordering
     * @return Number of rows updated (0 or 1)
     */
    @Query("UPDATE tables SET status = :status, timestamp = :timestamp, source = :source, " +
           "receivedAt = :receivedAt, sequenceNumber = :sequenceNumber " +
           "WHERE tableId = :tableId AND " +
           "(timestamp < :timestamp OR (timestamp = :timestamp AND sequenceNumber < :sequenceNumber))")
    int updateIfNewer(String tableId, String status, long timestamp, 
                      String source, long receivedAt, int sequenceNumber);

    /**
     * Deletes all tables from the database.
     * Useful for testing or resetting the app state.
     */
    @Query("DELETE FROM tables")
    void deleteAll();

    /**
     * Deletes a specific table by ID.
     */
    @Query("DELETE FROM tables WHERE tableId = :tableId")
    void deleteById(String tableId);

    /**
     * Gets the count of tables in the database.
     */
    @Query("SELECT COUNT(*) FROM tables")
    int getTableCount();
}