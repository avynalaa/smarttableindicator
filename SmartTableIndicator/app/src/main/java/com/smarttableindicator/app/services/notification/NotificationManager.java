package com.smarttableindicator.app.services.notification;

import android.app.NotificationChannel;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.smarttableindicator.app.R;
import com.smarttableindicator.app.activities.MainActivity;
import com.smarttableindicator.app.config.Constants;

public class NotificationManager {

    private static final String TAG = "NotificationManager";

    private static final String TABLE_CHANNEL_NAME = "Table Status Updates";
    private static final String TABLE_CHANNEL_DESCRIPTION = "Notifications for important table status changes";
    private static final String FCM_CHANNEL_NAME = "Table Status Notifications";
    private static final String FCM_CHANNEL_DESCRIPTION = "Notifications for table status changes";

    private final Context context;
    private final android.app.NotificationManager systemNotificationManager;

    public NotificationManager(Context context) {
        this.context = context.getApplicationContext();
        this.systemNotificationManager = (android.app.NotificationManager) 
            this.context.getSystemService(Context.NOTIFICATION_SERVICE);
        
        if (systemNotificationManager == null) {
            Log.e(TAG, "NotificationManager is null. Notifications will not work.");
        } else {
            createNotificationChannels();
        }
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && systemNotificationManager != null) {
            
            NotificationChannel tableChannel = new NotificationChannel(
                Constants.TABLE_STATUS_CHANNEL_ID,
                TABLE_CHANNEL_NAME,
                android.app.NotificationManager.IMPORTANCE_HIGH
            );
            tableChannel.setDescription(TABLE_CHANNEL_DESCRIPTION);
            systemNotificationManager.createNotificationChannel(tableChannel);

            NotificationChannel fcmChannel = new NotificationChannel(
                Constants.FCM_CHANNEL_ID,
                FCM_CHANNEL_NAME,
                android.app.NotificationManager.IMPORTANCE_HIGH
            );
            fcmChannel.setDescription(FCM_CHANNEL_DESCRIPTION);
            systemNotificationManager.createNotificationChannel(fcmChannel);
            
            Log.d(TAG, "Notification channels created");
        }
    }

    public void sendTableNotification(String title, String body, String tableId, int notificationId) {
        Log.d(TAG, "Preparing to send table notification for tableId: " + tableId + " with title: " + title);

        if (systemNotificationManager == null) {
            Log.e(TAG, "NotificationManager is null. Cannot send notification.");
            return;
        }

        Intent intent = createMainActivityIntent(tableId);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = createNotificationBuilder(
            Constants.TABLE_STATUS_CHANNEL_ID,
            title,
            body,
            pendingIntent
        );
        
        builder.setPriority(NotificationCompat.PRIORITY_HIGH)
               .setCategory(NotificationCompat.CATEGORY_ALARM);

        systemNotificationManager.notify(notificationId, builder.build());
        Log.i(TAG, "Table notification sent for tableId: " + tableId + " (Notification ID: " + notificationId + ")");
    }

    public void sendFCMNotification(String title, String body) {
        Log.d(TAG, "Preparing to send FCM notification with title: " + title);

        if (systemNotificationManager == null) {
            Log.e(TAG, "NotificationManager is null. Cannot send notification.");
            return;
        }

        Intent intent = createMainActivityIntent(null);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT
        );

        NotificationCompat.Builder builder = createNotificationBuilder(
            Constants.FCM_CHANNEL_ID,
            title,
            body,
            pendingIntent
        );

        systemNotificationManager.notify(0, builder.build());
        Log.i(TAG, "FCM notification sent");
    }

    public void cancelNotification(int notificationId) {
        if (systemNotificationManager != null) {
            systemNotificationManager.cancel(notificationId);
            Log.d(TAG, "Cancelled notification with ID: " + notificationId);
        } else {
            Log.e(TAG, "Cannot cancel notification - NotificationManager is null");
        }
    }

    public void cancelAllNotifications() {
        if (systemNotificationManager != null) {
            systemNotificationManager.cancelAll();
            Log.d(TAG, "Cancelled all notifications");
        } else {
            Log.e(TAG, "Cannot cancel notifications - NotificationManager is null");
        }
    }

    private NotificationCompat.Builder createNotificationBuilder(String channelId, String title, String body, PendingIntent pendingIntent) {
        Uri defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);

        return new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification_icon)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setSound(defaultSoundUri)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT);
    }

    private Intent createMainActivityIntent(String tableId) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        
        if (tableId != null) {
            intent.putExtra("highlightTableId", tableId);
        }
        
        return intent;
    }

    public static void sendTableNotification(Context context, String title, String body, String tableId, int notificationId) {
        NotificationManager manager = new NotificationManager(context);
        manager.sendTableNotification(title, body, tableId, notificationId);
    }

    public static void sendFCMNotification(Context context, String title, String body) {
        NotificationManager manager = new NotificationManager(context);
        manager.sendFCMNotification(title, body);
    }
}