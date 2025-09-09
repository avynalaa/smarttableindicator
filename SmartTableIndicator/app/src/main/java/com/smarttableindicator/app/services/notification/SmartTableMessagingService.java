package com.smarttableindicator.app.services.notification;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import com.smarttableindicator.app.R;
import com.smarttableindicator.app.activities.MainActivity;
import com.smarttableindicator.app.config.Constants;

public class SmartTableMessagingService extends FirebaseMessagingService {

    private static final String TAG = Constants.TAG_FCM_SERVICE;
    private static final String CHANNEL_NAME = "Notifikasi Status Meja";
    private static final String CHANNEL_DESCRIPTION = "Notifikasi untuk perubahan status meja";

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);

        Log.d(TAG, "From: " + remoteMessage.getFrom());

        if (remoteMessage.getData().size() > 0) {
            Log.d(TAG, "Message data payload: " + remoteMessage.getData());
        }

        if (remoteMessage.getNotification() != null) {
            String title = remoteMessage.getNotification().getTitle();
            String body = remoteMessage.getNotification().getBody();

            // Only send push if table status is 'dirty'
            String status = remoteMessage.getData().get("status");
            if (status != null && status.equalsIgnoreCase("dirty")) {

                if ("Table Status Update".equalsIgnoreCase(title)) {
                    title = "Pembaruan Status Meja";
                }
                if ("Table status has changed".equalsIgnoreCase(body)) {
                    body = "Status meja telah berubah";
                }
                if ("New Table Assigned".equalsIgnoreCase(title)) {
                    title = "Meja Baru Telah Ditugaskan";
                }
                if ("You have been assigned a new table".equalsIgnoreCase(body)) {
                    body = "Anda telah ditugaskan ke meja baru";
                }

                Log.d(TAG, "Sending push notification (dirty table): " + body);
                sendNotification(title, body);
            } else {
                Log.d(TAG, "Notification ignored - table is not dirty");
            }
        }
    }

    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        Log.d(TAG, "Refreshed token: " + token);

    }

    private void sendNotification(String messageTitle, String messageBody) {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT);

        Uri defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        NotificationCompat.Builder notificationBuilder =
                new NotificationCompat.Builder(this, Constants.FCM_CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_notification_icon)
                        .setContentTitle(messageTitle)
                        .setContentText(messageBody)
                        .setAutoCancel(true)
                        .setSound(defaultSoundUri)
                        .setContentIntent(pendingIntent)
                        .setPriority(NotificationCompat.PRIORITY_HIGH);

        NotificationManager notificationManager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(Constants.FCM_CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription(CHANNEL_DESCRIPTION);
            notificationManager.createNotificationChannel(channel);
        }

        notificationManager.notify(0, notificationBuilder.build());
    }
}
