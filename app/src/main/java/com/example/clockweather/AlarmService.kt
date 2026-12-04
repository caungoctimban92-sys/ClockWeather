package com.example.clockweather

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.*
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Dịch vụ đổ chuông + rung khi báo thức / hẹn giờ kêu. Tự tắt sau 90 giây. */
class AlarmService : Service() {
    companion object {
        const val CH = "alarm_ring"
        const val NID = 4242
        const val ACT_STOP = "com.example.clockweather.ALARM_STOP"
        const val ACT_SNOOZE = "com.example.clockweather.ALARM_SNOOZE"
    }
    private var mp: MediaPlayer? = null
    private var wl: PowerManager.WakeLock? = null
    private val h = Handler(Looper.getMainLooper())
    private var label = "Báo thức"
    private var canSnooze = true

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACT_STOP -> { stopAll(); return START_NOT_STICKY }
            ACT_SNOOZE -> { AlarmStore.snooze(this, label); stopAll(); return START_NOT_STICKY }
        }
        label = intent?.getStringExtra("label") ?: "Báo thức"
        canSnooze = intent?.getBooleanExtra("snooze", true) ?: true
        val vib = intent?.getBooleanExtra("vib", true) ?: true
        try { startForegroundNow() } catch (e: Throwable) { }
        startSound()
        if (vib) startVibrate()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "clockweather:alarm").apply { acquire(95_000L) }
        } catch (e: Exception) { }
        h.removeCallbacksAndMessages(null)
        h.postDelayed({ stopAll() }, 90_000L)
        // mở màn hình báo nếu được phép (máy đang mở khóa)
        try {
            startActivity(Intent(this, AlarmRingActivity::class.java).putExtra("label", label).putExtra("snooze", canSnooze)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION))
        } catch (e: Exception) { }
        return START_NOT_STICKY
    }

    private fun startForegroundNow() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(NotificationChannel(CH, "Báo thức đang kêu", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false) })
        val ring = PendingIntent.getActivity(this, 1, Intent(this, AlarmRingActivity::class.java).putExtra("label", label).putExtra("snooze", canSnooze)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 2, Intent(this, AlarmService::class.java).setAction(ACT_STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val snooze = PendingIntent.getService(this, 3, Intent(this, AlarmService::class.java).setAction(ACT_SNOOZE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(label).setContentText(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true).setContentIntent(ring).setFullScreenIntent(ring, true)
            .addAction(0, "Tắt", stop)
        if (canSnooze) b.addAction(0, "Báo lại ${AlarmStore.snoozeMin(this)} phút", snooze)
        val n = b.build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(NID, n)
    }

    private fun startSound() {
        val uris = mutableListOf<android.net.Uri>()
        try { RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)?.let { uris.add(it) } } catch (e: Throwable) { }
        try { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let { uris.add(it) } } catch (e: Throwable) { }
        try { RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_NOTIFICATION)?.let { uris.add(it) } } catch (e: Throwable) { }
        try { RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE)?.let { uris.add(it) } } catch (e: Throwable) { }
        try { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.let { uris.add(it) } } catch (e: Throwable) { }
        for (uri in uris) {
            try {
                mp?.release()
                mp = MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    setDataSource(this@AlarmService, uri)
                    isLooping = true
                    prepare(); start()
                }
                try { // đảm bảo âm lượng báo thức không bằng 0
                    val am = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                    if (am.getStreamVolume(android.media.AudioManager.STREAM_ALARM) == 0)
                        am.setStreamVolume(android.media.AudioManager.STREAM_ALARM, am.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM) / 2, 0)
                } catch (e: Throwable) { }
                return
            } catch (e: Throwable) { mp = null }
        }
        // dự phòng cuối: tiếng bíp
        try {
            val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_ALARM, 100)
            fun beep() { tg.startTone(android.media.ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 600); h.postDelayed({ beep() }, 1000L) }
            beep()
        } catch (e: Throwable) { }
    }

    @Suppress("DEPRECATION")
    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    @Suppress("DEPRECATION")
    private fun startVibrate() {
        try {
            val v = vibrator() ?: return
            val pat = longArrayOf(0, 700, 500)
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pat, 0)) else v.vibrate(pat, 0)
        } catch (e: Exception) { }
    }

    private fun stopAll() {
        h.removeCallbacksAndMessages(null)
        try { mp?.stop() } catch (e: Exception) { }
        try { mp?.release() } catch (e: Exception) { }
        mp = null
        try { vibrator()?.cancel() } catch (e: Exception) { }
        try { if (wl?.isHeld == true) wl?.release() } catch (e: Exception) { }
        sendBroadcast(Intent(AlarmRingActivity.ACT_CLOSE).setPackage(packageName))
        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() { stopAll(); super.onDestroy() }
}
