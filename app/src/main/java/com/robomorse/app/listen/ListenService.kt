package com.robomorse.app.listen

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.robomorse.app.MainActivity
import com.robomorse.app.R
import com.robomorse.app.RoboMorseApp

/**
 * Keeps Listen along playing while the phone is locked or another app is in front.
 * It shows as a media player (like a music app's), which sits at the top of the lock
 * screen and the notification list, with a Stop button.
 */
class ListenService : Service() {
    private var wake: PowerManager.WakeLock? = null
    private var session: MediaSession? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopListening() {
        (application as RoboMorseApp).container.listen.stop()
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopListening()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("listen") // the quieter channel from 0.1.11 test builds
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Listen along", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        val s = session ?: newSession().also { session = it }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, ListenService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(robot())
            .setContentTitle("Listen along")
            .setContentText("Robo Morse")
            .setContentIntent(open)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stop), "Stop", stop).build())
            .setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken).setShowActionsInCompactView(0))
            .build()
        ServiceCompat.startForeground(
            this, NOTIFICATION, n,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        if (wake == null) {
            wake = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RoboMorse:listen")
                .apply { acquire(MAX_MS) }
        }
        return START_NOT_STICKY
    }

    /** Newer Android builds the lock-screen player from this, including its Stop button. */
    private fun newSession() = MediaSession(this, "RoboMorseListen").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onStop() = stopListening()
            override fun onPause() = stopListening()
            override fun onCustomAction(action: String, extras: Bundle?) {
                if (action == ACTION_STOP) stopListening()
            }
        })
        setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Listen along")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Robo Morse")
                .putBitmap(MediaMetadata.METADATA_KEY_ART, robot())
                .build(),
        )
        setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_STOP)
                .addCustomAction(PlaybackState.CustomAction.Builder(ACTION_STOP, "Stop", R.drawable.ic_stop).build())
                .setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build(),
        )
        isActive = true
    }

    private var robotArt: Bitmap? = null

    /** The app's robot on its navy background, for the player's artwork. */
    private fun robot(): Bitmap = robotArt ?: run {
        val size = 256
        val bmp = createBitmap(size, size)
        val c = Canvas(bmp)
        c.drawColor(0xFF1F3A5F.toInt())
        ContextCompat.getDrawable(this, R.drawable.ic_launcher_foreground)!!.apply {
            setBounds(0, 0, size, size)
            draw(c)
        }
        bmp.also { robotArt = it }
    }

    override fun onDestroy() {
        session?.run {
            isActive = false
            release()
        }
        session = null
        wake?.let { if (it.isHeld) it.release() }
        wake = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "listen_playing"
        private const val NOTIFICATION = 2
        private const val ACTION_STOP = "stop"
        private const val MAX_MS = 3 * 60 * 60 * 1000L
    }
}
