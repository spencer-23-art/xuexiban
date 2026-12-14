package top.alphaazure.tutor;

import android.app.*;
import android.content.Intent;
import android.os.*;

public final class VoiceService extends Service {
    private PowerManager.WakeLock lock;
    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("voice", "白板语音", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(5, new Notification.Builder(this, "voice")
            .setSmallIcon(android.R.drawable.stat_sys_phone_call)
            .setContentTitle("辅导白板 · 正在语音通话")
            .setContentText("点此返回白板，可将本机麦克风静音").setOngoing(true).setContentIntent(open).build());
        lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tutor:voice");
        lock.acquire();
    }
    @Override public int onStartCommand(Intent i, int flags, int id) { return START_NOT_STICKY; }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() {
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }
}
