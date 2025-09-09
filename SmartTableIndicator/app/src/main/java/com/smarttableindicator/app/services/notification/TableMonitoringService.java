package com.smarttableindicator.app.services.notification;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.smarttableindicator.app.R;
import com.smarttableindicator.app.models.FirebaseTableData;
import com.smarttableindicator.app.services.NotificationHelper;

public class TableMonitoringService extends Service {
    private static final String TAG = "TableMonitoringService";
    private static final int FOREGROUND_ID = 999;
    private static final String CHANNEL_ID = "table_monitoring";

    private DatabaseReference tablesRef;
    private ChildEventListener tableListener;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startForeground(FOREGROUND_ID, createForegroundNotification());
        setupFirebaseListener();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Table Monitoring Service",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Keeps table monitoring active in background");
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }

    private Notification createForegroundNotification() {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.foreground_notification_title))
            .setContentText(getString(R.string.foreground_notification_text))
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build();
    }

    private void setupFirebaseListener() {
        Log.d(TAG, "Setting up Firebase listener in service");

        tablesRef = FirebaseDatabase.getInstance().getReference("tables");
        tableListener = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, String prev) {
                // Don't notify on initial load
            }

            @Override
            public void onChildChanged(@NonNull DataSnapshot snapshot, String prev) {
                String tableId = snapshot.getKey();
                FirebaseTableData tableData = snapshot.getValue(FirebaseTableData.class);

                // Notification already handled by FirebaseTableManager in Indonesian.
                if (tableData != null && "DIRTY".equals(tableData.status)) {
                    Log.d(TAG, "Table " + tableId + " is DIRTY - notification handled elsewhere (FirebaseTableManager)");
                }
            }

            @Override
            public void onChildRemoved(@NonNull DataSnapshot snapshot) {}

            @Override
            public void onChildMoved(@NonNull DataSnapshot snapshot, String prev) {}

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Firebase listener cancelled: " + error.getMessage());
            }
        };

        tablesRef.addChildEventListener(tableListener);
        Log.d(TAG, "Firebase listener attached successfully");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY; // Restart if killed
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (tablesRef != null && tableListener != null) {
            tablesRef.removeEventListener(tableListener);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}