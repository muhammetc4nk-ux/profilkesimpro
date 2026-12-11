package com.profilkesim.pro;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

final class ProfilXNotificationSound {
    private ProfilXNotificationSound() {}

    static Uri tone(Context context) {
        return Uri.parse("android.resource://" + context.getPackageName() + "/raw/profilx_notice");
    }

    static String channel(Context context, String previousId, String title, int importance) {
        if (Build.VERSION.SDK_INT < 26) return previousId;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        String id = previousId + "_profilx";
        if (manager.getNotificationChannel(id) != null) return id;

        NotificationChannel previous = manager.getNotificationChannel(previousId);
        if (previous != null && (previous.getImportance() < NotificationManager.IMPORTANCE_DEFAULT
                || !RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION).equals(previous.getSound())
                || (Build.VERSION.SDK_INT >= 30 && previous.hasUserSetSound()))) {
            // Android owns channel preferences. Keep an existing silent channel or user-selected sound.
            return previousId;
        }

        NotificationChannel channel = new NotificationChannel(
                id, title, previous == null ? importance : previous.getImportance());
        channel.setSound(tone(context), new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        if (previous != null) {
            channel.setLockscreenVisibility(previous.getLockscreenVisibility());
            channel.setShowBadge(previous.canShowBadge());
            channel.setVibrationPattern(previous.getVibrationPattern());
            channel.enableVibration(previous.shouldVibrate());
            channel.setLightColor(previous.getLightColor());
            channel.enableLights(previous.shouldShowLights());
        }
        manager.createNotificationChannel(channel);
        return id;
    }
}
