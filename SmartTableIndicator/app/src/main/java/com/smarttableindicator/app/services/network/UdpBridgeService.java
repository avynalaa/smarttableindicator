package com.smarttableindicator.app.services.network;

import android.os.IBinder;
import android.os.Binder;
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

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.smarttableindicator.app.R;
import com.smarttableindicator.app.config.Constants;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.util.HashMap;
import java.util.Map;

import android.os.PowerManager;

public class UdpBridgeService extends Service {

    public class LocalBinder extends Binder {
        public UdpBridgeService getService() {
            return UdpBridgeService.this;
        }
    }

    private final LocalBinder binder = new LocalBinder();

    public boolean isRunning() {
        return isRunning;
    }
    private static final String TAG = "UdpBridgeService";
    private static final int UDP_PORT = 12345;
    private static final int NOTIFICATION_ID = 888;
    private static final String CHANNEL_ID = "udp_bridge_channel";

    private PowerManager.WakeLock wakeLock;
    private DatagramSocket socket;
    private Thread listenerThread;
    private boolean isRunning = false;

    @Override
    public void onCreate() {
        super.onCreate();

        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "UdpBridge::WakeLock");
        wakeLock.acquire();

        createNotificationChannel();
        startForeground(NOTIFICATION_ID, createNotification());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!isRunning) {
            isRunning = true;
            startUdpListener();
        }
        return START_STICKY;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "UDP Bridge Service",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Bridges ESP32 to Firebase");
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }

    private Notification createNotification() {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("UDP Bridge Active")
            .setContentText("Forwarding table status to Firebase")
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build();
    }

private void startUdpListener() {
    listenerThread = new Thread(() -> {
        try {
            socket = new DatagramSocket(UDP_PORT);
            Log.d(TAG, "UDP listener started on port " + UDP_PORT);

            byte[] buffer = new byte[6];  // Now receiving 6 bytes

            while (isRunning) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                long receiveTime = System.currentTimeMillis();

                // Parse packet
                char tableNum = (char) buffer[0];
                char statusChar = (char) buffer[1];
            
                Log.d(TAG, "Received tableNum: '" + tableNum + "' (ASCII " + (int)tableNum + ")");
            
                long esp32TimestampSeconds = ((buffer[2] & 0xFFL) << 24) |
                                             ((buffer[3] & 0xFFL) << 16) |
                                             ((buffer[4] & 0xFFL) << 8)  |
                                             (buffer[5] & 0xFFL);
                long esp32Timestamp = esp32TimestampSeconds * 1000;

                String tableId = "table" + tableNum;
                Log.d(TAG, "Constructed tableId: " + tableId);
                String status;
                switch(statusChar) {
                    case 'C': status = "CLEAN"; break;
                    case 'O': status = "OCCUPIED"; break;
                    case 'D': status = "DIRTY"; break;
                    default:
                        Log.w(TAG, "Unknown status: " + statusChar);
                        continue;
                }
            
                Log.d(TAG, "Updating Firebase for tableId: " + tableId + " with status: " + status);
            
                // Update Firebase and measure app processing time
                updateFirebase(tableId, status, new OnCompleteListener<Void>() {
                    @Override
                    public void onComplete(@NonNull Task<Void> task) {
                        long firebaseEndTime = System.currentTimeMillis();

                        // Calculate latencies
                        long appProcessingLatency = firebaseEndTime - receiveTime;

                        Map<String, Object> latencyData = new HashMap<>();
                        latencyData.put("appLatency", appProcessingLatency);
                        latencyData.put("timestamp", ServerValue.TIMESTAMP);

                        Log.d(TAG, "=== LATENCY REPORT ===");
                        Log.d(TAG, "App Processing (UDP->Firebase): " + appProcessingLatency + "ms");
                        // Store in Firebase for analysis
                        latencyData = new HashMap<>();
                        latencyData.put("appLatency", appProcessingLatency);
                        latencyData.put("timestamp", ServerValue.TIMESTAMP);

                        FirebaseDatabase.getInstance()
                            .getReference("tables/" + tableId + "/latencyMetrics")
                            .setValue(latencyData);
                    }
                });
            }
        } catch (Exception e) {
            Log.e(TAG, "UDP listener error", e);
        }
    });
    listenerThread.start();
}

    private void updateFirebase(String tableId, String status, OnCompleteListener<Void> listener) {
        try {
            FirebaseDatabase.getInstance().getReference("tables").child(tableId).child("status")
                .setValue(status)
                .addOnCompleteListener(listener);
            Log.d(TAG, "Firebase update initiated for " + tableId + " with status " + status);
        } catch (Exception e) {
            Log.e(TAG, "Firebase error", e);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }

        isRunning = false;
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
        if (listenerThread != null) {
            listenerThread.interrupt();
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
}

