package com.smarttableindicator.app.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Room Entity representing a table's state in the local database.
 * This serves as the single source of truth for the UI, receiving updates
 * from both UDP (fast local path) and Firebase (reliable cloud path).
 */
@Entity(tableName = "tables")
public class TableEntity {

    /**
     * Unique identifier for the table (e.g., "table1", "table2")
     */
    @PrimaryKey
    @NonNull
    private String tableId;

    /**
     * Current status of the table: "CLEAN", "DIRTY", or "MAINTENANCE"
     */
    private String status;

    /**
     * Unix timestamp in milliseconds when this status was set (from ESP32 or source)
     */
    private long timestamp;

    /**
     * Source of this update: "UDP" or "FIREBASE"
     */
    private String source;

    /**
     * When this update was received locally (for deduplication purposes)
     */
    private long receivedAt;

    /**
     * Sequence number from ESP32 for ordering updates
     */
    private int sequenceNumber;

    // ===================== Constructors =====================

    /**
     * Default constructor required by Room
     */
    public TableEntity() {
        this.tableId = "";
    }

    /**
     * Full constructor for creating a complete TableEntity
     */
    public TableEntity(@NonNull String tableId, String status, long timestamp,
                       String source, long receivedAt, int sequenceNumber) {
        this.tableId = tableId;
        this.status = status;
        this.timestamp = timestamp;
        this.source = source;
        this.receivedAt = receivedAt;
        this.sequenceNumber = sequenceNumber;
    }

    // ===================== Getters =====================

    @NonNull
    public String getTableId() {
        return tableId;
    }

    public String getStatus() {
        return status;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getSource() {
        return source;
    }

    public long getReceivedAt() {
        return receivedAt;
    }

    public int getSequenceNumber() {
        return sequenceNumber;
    }

    // ===================== Setters =====================

    public void setTableId(@NonNull String tableId) {
        this.tableId = tableId;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public void setReceivedAt(long receivedAt) {
        this.receivedAt = receivedAt;
    }

    public void setSequenceNumber(int sequenceNumber) {
        this.sequenceNumber = sequenceNumber;
    }

    // ===================== Utility Methods =====================

    /**
     * Extracts the numeric table number from the tableId (e.g., "table1" -> 1)
     */
    public int getTableNumber() {
        try {
            return Integer.parseInt(tableId.replace("table", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    public String toString() {
        return "TableEntity{" +
                "tableId='" + tableId + '\'' +
                ", status='" + status + '\'' +
                ", timestamp=" + timestamp +
                ", source='" + source + '\'' +
                ", receivedAt=" + receivedAt +
                ", sequenceNumber=" + sequenceNumber +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TableEntity that = (TableEntity) o;
        return tableId.equals(that.tableId);
    }

    @Override
    public int hashCode() {
        return tableId.hashCode();
    }
}