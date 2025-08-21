package com.darknoon.peloverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Parcel
import java.util.Timer
import kotlin.concurrent.timerTask

class MetricsLoggerService : Service() {

    companion object {
        private const val TAG = "PELOVERLAY"
        private const val CHANNEL_ID = "peloverlay_logger"
        private const val NOTIF_ID = 1001
    }

    private var pelotonBinder: IBinder? = null
    private var hasActiveBind = false
    private var timer: Timer? = null

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: android.content.ComponentName?, service: IBinder?) {
            Log.i(TAG, "onServiceConnected: $name")
            pelotonBinder = service
            hasActiveBind = true
            startLogging()
        }

        override fun onServiceDisconnected(name: android.content.ComponentName?) {
            Log.w(TAG, "onServiceDisconnected: $name")
            pelotonBinder = null
            hasActiveBind = false
            stopLogging()
        }

        override fun onBindingDied(name: android.content.ComponentName?) {
            Log.w(TAG, "onBindingDied: $name")
            pelotonBinder = null
            hasActiveBind = false
            bindToPeloton()
        }

        override fun onNullBinding(name: android.content.ComponentName?) {
            Log.w(TAG, "onNullBinding: $name (Affernet returned no binder)")
            hasActiveBind = false
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification())
        bindToPeloton()
    }

    private fun bindToPeloton() {
        try {
            if (hasActiveBind) return
            // Bind by action to get the correct IBikeInterface binder from onBind()
            val intent = Intent("com.onepeloton.affernetservice.IBikeInterface").apply {
                `package` = "com.onepeloton.affernetservice"
            }
            intent.addCategory("com.peloton.sensor.category.BIKE")
            val ok = bindService(intent, conn, Context.BIND_AUTO_CREATE)
            Log.i(TAG, "bindService(IBikeInterface) returned: $ok")
        } catch (t: Throwable) {
            Log.e(TAG, "Bind error", t)
        }
    }

    private fun startLogging() {
        stopLogging()
        timer = Timer()
        timer?.scheduleAtFixedRate(timerTask {
            val ts = System.currentTimeMillis()
            val alive = pelotonBinder?.isBinderAlive == true
            val platform = readPelotonPlatform() ?: "unknown"
            Log.i(TAG, "[$ts] platform=$platform alive=$alive")
            // Only query metrics if platform looks detected (not unknown)
            val (rpm, power, res) = if (platform.equals("unknown", true) || platform.isBlank()) {
                Triple(null, null, null)
            } else {
                Triple(queryLong(1), queryLong(2), queryInt(5))
            }
            Log.i(TAG, "[$ts] platform=$platform alive=$alive rpm=$rpm power=$power resistance=$res")
            updateNotificationText("platform=$platform  alive=$alive  rpm=$rpm  power=$power  res=$res")
        }, 0, 1000)
    }

    private fun queryLong(code: Int): Long? {
        val b = pelotonBinder ?: return null
        return try {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken("com.onepeloton.affernetservice.IBikeInterface")
                val ok = b.transact(code, data, reply, 0)
                if (!ok) return null
                reply.readException()
                reply.readLong()
            } finally {
                reply.recycle()
                data.recycle()
            }
        } catch (_: Throwable) { null }
    }

    private fun queryInt(code: Int): Int? {
        val b = pelotonBinder ?: return null
        return try {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken("com.onepeloton.affernetservice.IBikeInterface")
                val ok = b.transact(code, data, reply, 0)
                if (!ok) return null
                reply.readException()
                reply.readInt()
            } finally {
                reply.recycle()
                data.recycle()
            }
        } catch (_: Throwable) { null }
    }

    private fun stopLogging() {
        timer?.cancel()
        timer = null
    }

    private fun readPelotonPlatform(): String? {
        return try {
            Settings.Global.getString(contentResolver, "peloton_platform")
        } catch (_: Throwable) { null }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(CHANNEL_ID, "PelOverlay Logger", NotificationManager.IMPORTANCE_MIN)
            mgr.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }
        return builder.setContentTitle("PelOverlay metrics logger")
            .setContentText("Starting…")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .build()
    }

    private fun updateNotificationText(text: String) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            Notification.Builder(this)
        }
        val notif = builder
            .setContentTitle("PelOverlay metrics logger")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .build()
        mgr.notify(NOTIF_ID, notif)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun safeUnbind() {
        if (hasActiveBind) {
            try {
                unbindService(conn)
            } catch (_: IllegalArgumentException) {
                // ignore if already unbound
            } finally {
                hasActiveBind = false
                pelotonBinder = null
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        stopLogging()
        safeUnbind()
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopLogging()
        safeUnbind()
    }
}


