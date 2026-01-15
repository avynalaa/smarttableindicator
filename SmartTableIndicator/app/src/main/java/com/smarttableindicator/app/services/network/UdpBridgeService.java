package com.smarttableindicator.app.services.network;

import android.os.IBinder;
import android.os.Binder;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.smarttableindicator.app.R;
import com.smarttableindicator.app.SmartTableIndicatorApp;
import com.smarttableindicator.app.data.sync.SyncManager;
import com.smarttableindicator.app.repository.TableRepository;

import java.net.DatagramPacket;
import java.net.DatagramSocket;

import android.os.PowerManager;

/**
 * UdpBridgeService listens for UDP packets from ESP32 devices and forwards
 * updates to the SyncManager for processing.
 *
 * Phase 2 Change: No longer writes directly to Firebase.
 * Instead, calls syncManager.onUdpUpdate() which writes to the local Room database.
 * The SyncManager handles deduplication with Firebase updates.
 *
 * UDP Packet Format (16 bytes extended, 6 bytes legacy):
 * - Byte 0: Table number (ASCII char: '1', '2', etc.)
 * - Byte 1: Status code ('C' = CLEAN, 'O' = OCCUPIED, 'D' = DIRTY)
 * - Bytes 2-5: Timestamp (uint32, big-endian, seconds since epoch)
 * - Bytes 6-9: Sequence number (uint32, big-endian, optional)
 * - Bytes 10-15: Reserved for future use
 */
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
    
    // SyncManager for handling updates (Phase 2)
    private SyncManager syncManager;

    @Override
    public void onCreate() {
        super.onCreate();

        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "UdpBridge::WakeLock");
        wakeLock.acquire();

        // Get SyncManager from the Application class
        initializeSyncManager();

        createNotificationChannel();
        startForeground(NOTIFICATION_ID, createNotification());
    }

    /**
     * Initializes the SyncManager by getting it from the Application class.
     * This ensures we use the same SyncManager instance across the app.
     */
    private void initializeSyncManager() {
        try {
            SmartTableIndicatorApp app = (SmartTableIndicatorApp) getApplication();
            TableRepository repository = app.getTableRepository();
            if (repository != null) {
                syncManager = repository.getSyncManager();
                Log.d(TAG, "SyncManager initialized successfully");
            } else {
                Log.e(TAG, "TableRepository is null, cannot get SyncManager");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error initializing SyncManager", e);
        }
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
            channel.setDescription("Receives table status updates from ESP32");
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }

    private Notification createNotification() {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("UDP Bridge Active")
            .setContentText("Receiving table status from ESP32")
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build();
    }

    /**
     * Starts the UDP listener thread.
     * Supports both legacy (6 bytes) and extended (16 bytes) packet formats.
     */
    private void startUdpListener() {
        listenerThread = new Thread(() -> {
            try {
                socket = new DatagramSocket(UDP_PORT);
                Log.d(TAG, "UDP listener started on port " + UDP_PORT);

                // Support extended packet format (16 bytes)
                byte[] buffer = new byte[16];

                while (isRunning) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);
                    long receiveTime = System.currentTimeMillis();
                    int length = packet.getLength();

                    processPacket(buffer, length, receiveTime);
                }
            } catch (Exception e) {
                if (isRunning) {
                    Log.e(TAG, "UDP listener error", e);
                    // Attempt to restart the listener after a brief delay
                    try {
                        Thread.sleep(1000);
                        if (isRunning) {
                            startUdpListener();
                        }
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        });
        listenerThread.start();
    }

    /**
     * Processes a received UDP packet.
     * Supports both legacy (6 byte) and extended (16 byte) formats.
     *
     * @param buffer The packet data
     * @param length The actual length of the received packet
     * @param receiveTime Timestamp when the packet was received
     */
    private void processPacket(byte[] buffer, int length, long receiveTime) {
        // Validate minimum packet size
        if (length < 6) {
            Log.w(TAG, "Packet too small: " + length + " bytes, expected at least 6");
            return;
        }

        // Parse table number and status
        char tableNum = (char) buffer[0];
        char statusChar = (char) buffer[1];

        Log.d(TAG, "Received tableNum: '" + tableNum + "' (ASCII " + (int)tableNum + ")");

        // Parse timestamp (4 bytes, big-endian, seconds since epoch)
        long esp32TimestampSeconds = ((buffer[2] & 0xFFL) << 24) |
                                     ((buffer[3] & 0xFFL) << 16) |
                                     ((buffer[4] & 0xFFL) << 8)  |
                                     (buffer[5] & 0xFFL);
        long esp32Timestamp = esp32TimestampSeconds * 1000; // Convert to milliseconds

        // Construct table ID
        String tableId = "table" + tableNum;
        Log.d(TAG, "Constructed tableId: " + tableId);

        // Convert status char to string
        String status = statusCharToString(statusChar);
        if (status == null) {
            Log.w(TAG, "Unknown status char: '" + statusChar + "' (ASCII " + (int)statusChar + ")");
            return;
        }

        // Parse extended fields if available (sequence number)
        int sequenceNumber = 0;
        if (length >= 10) {
            sequenceNumber = ((buffer[6] & 0xFF) << 24) |
                           ((buffer[7] & 0xFF) << 16) |
                           ((buffer[8] & 0xFF) << 8) |
                           (buffer[9] & 0xFF);
            Log.d(TAG, "Extended packet: sequence=" + sequenceNumber);
        }

        // Calculate UDP latency for logging
        long udpLatency = receiveTime - esp32Timestamp;
        Log.d(TAG, String.format("UDP update: %s -> %s (latency: %dms, seq: %d)",
                tableId, status, udpLatency, sequenceNumber));

        // Phase 2: Push to SyncManager instead of Firebase
        if (syncManager != null) {
            syncManager.onUdpUpdate(tableId, status, esp32Timestamp, sequenceNumber);
            Log.d(TAG, "Update forwarded to SyncManager: " + tableId + " -> " + status);
        } else {
            Log.e(TAG, "SyncManager is null, cannot process update for " + tableId);
            // Try to re-initialize SyncManager
            initializeSyncManager();
            if (syncManager != null) {
                syncManager.onUdpUpdate(tableId, status, esp32Timestamp, sequenceNumber);
                Log.d(TAG, "Update forwarded after re-init: " + tableId + " -> " + status);
            }
        }
    }

    /**
     * Converts a status character to its string representation.
     *
     * @param c The status character ('C', 'O', or 'D')
     * @return The status string or null if unknown
     */
    private String statusCharToString(char c) {
        switch (c) {
            case 'C': return "CLEAN";
            case 'O': return "OCCUPIED";
            case 'D': return "DIRTY";
            default: return null;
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
        
        Log.d(TAG, "UdpBridgeService destroyed");
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
}

