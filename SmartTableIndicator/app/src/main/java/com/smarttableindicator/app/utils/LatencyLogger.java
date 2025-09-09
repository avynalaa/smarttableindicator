package com.smarttableindicator.app.utils;

import android.util.Log;
import com.smarttableindicator.app.models.TableModel;

/**
 * Utility class for logging latency metrics and performance tracking.
 * Centralizes the logic for measuring and logging UI update latencies.
 */
public class LatencyLogger {
    private static final String TAG = "LatencyLogger";

    /**
     * Logs the latency for a table update operation.
     * 
     * @param startTime The timestamp when the operation started (in milliseconds)
     * @param tableNumber The table number being updated
     * @param oldStatus The previous status of the table (null if new)
     * @param newStatus The new status of the table
     */
    public void logTableUpdateLatency(long startTime, int tableNumber, TableModel.Status oldStatus, TableModel.Status newStatus) {
        long renderTime = System.currentTimeMillis();
        long latency = renderTime - startTime;
        
        String statusTransition = (oldStatus == null ? "[NEW]" : oldStatus.toString()) + " → " + newStatus.toString();
        
        Log.d(TAG, String.format("UILatency: %d ms | Table %d %s | Processed", 
                latency, tableNumber, statusTransition));
        
        // Log performance warnings for slow operations
        if (latency > 100) {
            Log.w(TAG, String.format("Slow table update detected: %d ms for Table %d", latency, tableNumber));
        }
    }

    /**
     * Logs the latency for a general operation with a custom operation name.
     * 
     * @param startTime The timestamp when the operation started (in milliseconds)
     * @param operationName The name of the operation being measured
     */
    public void logOperationLatency(long startTime, String operationName) {
        long endTime = System.currentTimeMillis();
        long latency = endTime - startTime;
        
        Log.d(TAG, String.format("Operation '%s' completed in %d ms", operationName, latency));
        
        // Log performance warnings for slow operations
        if (latency > 200) {
            Log.w(TAG, String.format("Slow operation detected: '%s' took %d ms", operationName, latency));
        }
    }

    /**
     * Gets the current timestamp for starting latency measurements.
     * 
     * @return Current timestamp in milliseconds
     */
    public long startTimer() {
        return System.currentTimeMillis();
    }
}
