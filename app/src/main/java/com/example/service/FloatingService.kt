package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.AssetInjectorApp
import com.example.MainActivity
import com.example.R
import com.example.data.AssetStateStore
import com.example.data.DateManager
import com.example.data.YearManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FloatingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var floatingView: FloatingWindowView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private lateinit var stateStore: AssetStateStore
    private lateinit var dateManager: DateManager
    private lateinit var yearManager: YearManager

    override fun onCreate() {
        super.onCreate()
        stateStore = AssetStateStore.getInstance(this)
        dateManager = DateManager(this)
        yearManager = YearManager(this)
        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stateStore.setOverlayRunning(false)
            stateStore.setOverlayFeedback("Overlay permission not granted.", isError = true)
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification())
        if (floatingView == null) {
            attachFloatingWindow()
        }
        stateStore.setOverlayRunning(true)
        return START_STICKY
    }

    private fun attachFloatingWindow() {
        val wm = windowManager ?: return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * resources.displayMetrics.density).toInt()
            y = (140 * resources.displayMetrics.density).toInt()
        }

        val view = FloatingWindowView(
            context = this,
            onToggleDate = { enable ->
                serviceScope.launch { dateManager.setDateEnabled(enable) }
            },
            onToggleYear = { enable ->
                serviceScope.launch { yearManager.setYearEnabled(enable) }
            },
            onClose = { stopSelf() },
            onDrag = { dx, dy ->
                params.x += dx.toInt()
                params.y += dy.toInt()
                runCatching { wm.updateViewLayout(floatingView, params) }
            },
            onMinimizeChanged = {
                runCatching { wm.updateViewLayout(floatingView, params) }
            }
        )

        layoutParams = params
        floatingView = view

        runCatching {
            wm.addView(view, params)
        }.onFailure { err ->
            stateStore.setOverlayRunning(false)
            stateStore.setOverlayFeedback(
                err.localizedMessage ?: "Failed to attach floating window.",
                isError = true
            )
            stopSelf()
            return
        }

        serviceScope.launch {
            stateStore.runtimeState.collectLatest { state ->
                floatingView?.render(state)
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FloatingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, AssetInjectorApp.CHANNEL_OVERLAY)
            .setSmallIcon(R.drawable.ic_stat_overlay)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.overlay_action_stop), stopPending)
            .build()
    }

    override fun onDestroy() {
        stateStore.setOverlayRunning(false)
        floatingView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        floatingView = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.action.START_OVERLAY"
        const val ACTION_STOP = "com.example.action.STOP_OVERLAY"
        private const val NOTIFICATION_ID = 4201

        fun start(context: Context) {
            val intent = Intent(context, FloatingService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingService::class.java))
        }
    }
}
