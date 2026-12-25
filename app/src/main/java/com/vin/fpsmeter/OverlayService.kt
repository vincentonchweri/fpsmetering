package com.vin.fpsmeter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import java.util.concurrent.Executors

class OverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var pill: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var logger: Logger
    private var running = false
    private var dragOffsetX = 0
    private var dragOffsetY = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        logger = Logger(this)
        logger.startNewSession()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        createPill()
        running = true
        executor.execute(updateLoop)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int =
        if (running) START_STICKY else START_NOT_STICKY

    override fun onDestroy() {
        running = false
        executor.shutdownNow()
        pill?.let { windowManager.removeView(it) }
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FPS monitoring",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Low-priority performance monitoring status"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("FPS Meter")
            .setContentText("Performance monitoring")
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .build()
    }

    private fun createPill() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 120
        }
        layoutParams = params

        val textView = TextView(this).apply {
            text = "FPS | Temp°C | CPU% | GPU%"
            textSize = 12f
            setTextColor(Color.WHITE)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            setBackgroundColor(Color.parseColor("#CC202020"))
        }
        pill = textView
        textView.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragOffsetX = event.rawX.toInt() - params.x
                    dragOffsetY = event.rawY.toInt() - params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = event.rawX.toInt() - dragOffsetX
                    params.y = event.rawY.toInt() - dragOffsetY
                    windowManager.updateViewLayout(view, params)
                    true
                }
                else -> false
            }
        }
        windowManager.addView(textView, params)
    }

    private val updateLoop = Runnable {
        while (running) {
            val sample = ShizukuHelper.snapshot()
            logger.append(sample)
            handler.post {
                pill?.text = String.format(
                    java.util.Locale.US,
                    "FPS %.1f | Temp %.1f°C | CPU %.1f%% | GPU %.1f%%",
                    sample.fps,
                    sample.tempC,
                    sample.cpuPct,
                    sample.gpuPct,
                )
            }
            try {
                Thread.sleep(1000)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val CHANNEL_ID = "fps_meter_monitoring"
        private const val NOTIFICATION_ID = 1001
    }
}
