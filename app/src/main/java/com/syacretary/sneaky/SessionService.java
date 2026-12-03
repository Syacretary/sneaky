package com.syacretary.sneaky;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** User-started foreground service. It never uploads or inspects browsing data. */
public final class SessionService extends Service {
    public static final String ACTION_STOP = "com.syacretary.sneaky.ACTION_STOP_SESSION";
    private static final String CHANNEL_ID = "private_session";
    private static volatile boolean running;
    private PowerManager.WakeLock wakeLock;

    public static boolean isRunning() {
        return running;
    }

    @Override public void onCreate() {
        super.onCreate();
        running = true;
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Private session",
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Keeps the current web session eligible to run in the background.");
        getSystemService(NotificationManager.class).createNotificationChannel(channel);

        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent stopIntent = new Intent(this, SessionService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(this, 1, stopIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notification = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_sneaky)
                .setColor(0xff000000)
                .setContentTitle("Sesi privat aktif")
                .setContentText("Ketuk untuk kembali ke browser.")
                .addAction(new Notification.Action.Builder(null, "Hentikan", stopPending).build())
                .setContentIntent(pending).setOngoing(true).build();
        startForeground(7, notification);

        PowerManager manager = getSystemService(PowerManager.class);
        wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "com.syacretary.sneaky:PrivateSession");
        wakeLock.setReferenceCounted(false);
        wakeLock.acquire();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }
    @Override public void onDestroy() {
        running = false;
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
