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
import com.smarttableindicator.app.R;
import com.smarttableindicator.app.config.Constants;
import com.smarttableindicator.app.core.AppError;
import com.smarttableindicator.app.core.ErrorMapper;
import com.smarttableindicator.app.models.FirebaseTableData;
import com.smarttableindicator.app.models.TableModel;
import com.smarttableindicator.app.services.NotificationHelper;
import com.smarttableindicator.app.ui.UiErrorDisplayer;

import java.util.Comparator;
import java.util.List;
import com.smarttableindicator.app.utils.TableStatusConverter;
import com.smarttableindicator.app.utils.TableIdParser;
import com.smarttableindicator.app.utils.LatencyLogger;

public class FirebaseTableManager {
    
    private static final String TAG = "FirebaseTableManager";
    
    private final Context context;
    private final List<TableModel> tableList;
    private final TableStatusConverter statusConverter;
    private final TableIdParser tableIdParser;
    private final LatencyLogger latencyLogger;
    
    private DatabaseReference tablesDatabaseReference;
    private ChildEventListener tablesChildEventListener;
    private boolean isNetworkAvailable = false;

    public interface TableUpdateCallback {
        void onTableDataChanged();
        void onTableChanged(TableModel table, int position);
        void onTableRemoved(int position);
        void onError(String message);
        void onLoadingStateChanged(boolean isLoading);
    }
    
    private TableUpdateCallback callback;
    
    public FirebaseTableManager(Context context, List<TableModel> tableList) {
        this.context = context;
        this.tableList = tableList;
        this.statusConverter = new TableStatusConverter();
        this.tableIdParser = new TableIdParser();
        this.latencyLogger = new LatencyLogger();
    }
    
    public void setCallback(TableUpdateCallback callback) {
        this.callback = callback;
    }
    
    public void setNetworkAvailable(boolean isNetworkAvailable) {
        this.isNetworkAvailable = isNetworkAvailable;
    }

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
                        handleTableAdded(dataSnapshot);
                    }

                    @Override
                    public void onChildChanged(@NonNull DataSnapshot dataSnapshot, @Nullable String previousChildName) {
                        String tableId = dataSnapshot.getKey();
                        // Filter out corrupted entries
                        if (tableId == null || !tableId.matches("table[0-9]+")) {
                            Log.w(TAG, "Ignoring invalid table ID: " + tableId);
                            return;
                        }
                        handleTableChanged(dataSnapshot);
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

    private void handleTableAdded(DataSnapshot dataSnapshot) {
        long updateStartTime = System.currentTimeMillis();
        String tableId = dataSnapshot.getKey();
        FirebaseTableData firebaseTable = dataSnapshot.getValue(FirebaseTableData.class);
        
        if (tableId != null && firebaseTable != null && firebaseTable.getStatus() != null) {
            Log.i(TAG, "onChildAdded: tableId=" + tableId + ", status=" + firebaseTable.getStatus());
            int tableNumber = tableIdParser.parseTableNumber(tableId);
            if (tableNumber != -1) {
                TableModel.Status newStatus = statusConverter.convert(firebaseTable.getStatus());
                
                boolean exists = false;
                TableModel.Status oldStatus = null;
                for (TableModel tm : tableList) {
                    if (tm.getTableNumber() == tableNumber) {
                        oldStatus = tm.getStatus();
                        tm.setStatus(newStatus);
                        exists = true;
                        break;
                    }
                }
                
                if (!exists) {
                    tableList.add(new TableModel(tableNumber, newStatus));
                }
                
                tableList.sort(Comparator.comparingInt(TableModel::getTableNumber));

                if (callback != null) {
                    callback.onTableDataChanged();
                    callback.onLoadingStateChanged(false);
                }

                if (newStatus == TableModel.Status.DIRTY) {
                    sendTableNotification(tableNumber, tableId);
                }
                
                latencyLogger.logTableUpdateLatency(updateStartTime, tableNumber, oldStatus, newStatus);
            } else {
                Log.e(TAG, "onChildAdded: Error parsing table number from ID: " + tableId);
                if (callback != null) {
                    callback.onError("Terjadi kesalahan data: Format nomor meja tidak valid.");
                }
            }
        } else {
            Log.w(TAG, "onChildAdded: Received null data for tableId: " + tableId);
            if (callback != null) {
                callback.onError("Data meja tidak lengkap atau tidak valid.");
            }
        }
    }

    private void handleTableChanged(DataSnapshot dataSnapshot) {
        long updateStartTime = System.currentTimeMillis();
        String tableId = dataSnapshot.getKey();
        FirebaseTableData firebaseTable = dataSnapshot.getValue(FirebaseTableData.class);
        
        if (tableId != null && firebaseTable != null && firebaseTable.getStatus() != null) {
            Log.i(TAG, "onChildChanged: tableId=" + tableId + ", newStatus=" + firebaseTable.getStatus());
            int tableNumber = tableIdParser.parseTableNumber(tableId);
            if (tableNumber != -1) {
                TableModel.Status newStatus = statusConverter.convert(firebaseTable.getStatus());
                
                boolean found = false;
                TableModel.Status oldStatus = null;
                int updatedIndex = -1;
                
                for (int i = 0; i < tableList.size(); i++) {
                    if (tableList.get(i).getTableNumber() == tableNumber) {
                        oldStatus = tableList.get(i).getStatus();
                        tableList.get(i).setStatus(newStatus);
                        updatedIndex = i;
                        found = true;
                        break;
                    }
                }

                handleTableNotifications(tableNumber, tableId, newStatus);
                
                if (!found) {
                    Log.w(TAG, "onChildChanged: Table " + tableNumber + " not found in list, adding it.");
                    tableList.add(new TableModel(tableNumber, newStatus));
                    tableList.sort(Comparator.comparingInt(TableModel::getTableNumber));
                }

                if (callback != null) {
                    if (found) {
                        callback.onTableChanged(tableList.get(updatedIndex), updatedIndex);
                    } else {
                        callback.onTableDataChanged();
                    }
                }
                
                latencyLogger.logTableUpdateLatency(updateStartTime, tableNumber, oldStatus, newStatus);

                // Calculate and log end-to-end latency
                long esp32Timestamp = firebaseTable.getLastUpdated();
                if (esp32Timestamp > 0) {
                    long endToEndLatency = System.currentTimeMillis() - esp32Timestamp;
                    Log.i(TAG, "End-to-end latency for table " + tableNumber + ": " + endToEndLatency + " ms");
                }
            } else {
                Log.e(TAG, "onChildChanged: Error parsing table number from ID: " + tableId);
                if (callback != null) {
                    callback.onError("Terjadi kesalahan data: Format nomor meja tidak valid.");
                }
            }
        } else {
            Log.w(TAG, "onChildChanged: Received null data for tableId: " + tableId);
            if (callback != null) {
                callback.onError("Data meja tidak lengkap atau tidak valid.");
            }
        }
    }

    private void handleTableRemoved(DataSnapshot dataSnapshot) {
        String tableId = dataSnapshot.getKey();
        if (tableId != null) {
            Log.i(TAG, "onChildRemoved: tableId=" + tableId);
            int tableNumber = tableIdParser.parseTableNumber(tableId);
            if (tableNumber != -1) {
                for (int i = 0; i < tableList.size(); i++) {
                    if (tableList.get(i).getTableNumber() == tableNumber) {
                        tableList.remove(i);
                        if (callback != null) {
                            callback.onTableRemoved(i);
                        }
                        break;
                    }
                }
            } else {
                Log.e(TAG, "onChildRemoved: Error parsing table number from ID: " + tableId);
                if (callback != null) {
                    callback.onError("Terjadi kesalahan data: Format nomor meja tidak valid.");
                }
            }
        }
    }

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

    private void handleTableNotifications(int tableNumber, String tableId, TableModel.Status newStatus) {
        if (newStatus == TableModel.Status.DIRTY) {
            sendTableNotification(tableNumber, tableId);
        } else {
            
            android.app.NotificationManager notificationManager = 
                (android.app.NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager != null) {
                notificationManager.cancel(tableNumber);
                Log.d(TAG, "Attempted to cancel notification for tableId: " + tableId + " (Notification ID: " + tableNumber + ")");
            } else {
                Log.e(TAG, "Could not get NotificationManager to cancel notification for tableId: " + tableId);
            }
        }
    }

    private void sendTableNotification(int tableNumber, String tableId) {
        String title = context.getString(R.string.notification_table_dirty_title);
        String body = context.getString(R.string.notification_table_dirty_body, tableNumber);
        NotificationHelper.sendTableNotification(context, title, body, tableId, tableNumber);
    }


    private void scheduleRetry() {
        Log.d(TAG, "Attempting to reconnect Firebase listener in 3000ms");
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            Log.d(TAG, "Retrying Firebase connection");
            setupFirebaseTableListener();
        }, 3000);
    }

    public void cleanup() {
        Log.d(TAG, "cleanup: Cleaning up Firebase resources.");
        
        if (tablesDatabaseReference != null && tablesChildEventListener != null) {
            tablesDatabaseReference.removeEventListener(tablesChildEventListener);
            tablesChildEventListener = null;
            Log.i(TAG, "cleanup: Firebase ChildEventListener removed.");
        }
    }
}
