package com.vin.fpsmeter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {
    private lateinit var logger: Logger
    private lateinit var shizukuBadge: TextView
    private lateinit var overlayBadge: TextView
    private lateinit var tempSummary: TextView
    private lateinit var avgFpsSummary: TextView
    private lateinit var minFpsSummary: TextView
    private lateinit var peakCpuGpuSummary: TextView
    private lateinit var sessionList: LinearLayout
    private lateinit var fpsGraph: GraphView
    private lateinit var tempGraph: GraphView
    private lateinit var cpuGraph: GraphView
    private lateinit var gpuGraph: GraphView

    private val shizukuPermissionListener =
        Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            refreshStatus()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        logger = Logger(this)
        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        setContentView(buildLayout())
        refreshStatus()
        loadSelectedSession(logger.listSessions().firstOrNull())
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshSessionList()
    }

    private fun buildLayout(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setBackgroundColor(Color.parseColor("#0D0D0D"))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0D0D0D"))
        }

        val title = TextView(this).apply {
            text = "FPS Meter"
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(0, dp(4), 0, dp(12))
            gravity = Gravity.CENTER
        }

        val badges = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        shizukuBadge = statusBadge("Shizuku: checking")
        overlayBadge = statusBadge("Overlay: checking")
        badges.addView(shizukuBadge)
        badges.addView(overlayBadge)

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        buttons.addView(Button(this).apply {
            text = "Request Shizuku Permission"
            setOnClickListener { requestShizukuPermission() }
        })
        buttons.addView(Button(this).apply {
            text = "Grant Overlay Permission"
            setOnClickListener { requestOverlayPermission() }
        })
        buttons.addView(Button(this).apply {
            text = "Start Monitoring"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    ContextCompat.startForegroundService(
                        this@MainActivity,
                        Intent(this@MainActivity, OverlayService::class.java),
                    )
                } else {
                    requestOverlayPermission()
                }
            }
        })
        buttons.addView(Button(this).apply {
            text = "Stop Monitoring"
            setOnClickListener {
                stopService(Intent(this@MainActivity, OverlayService::class.java))
            }
        })

        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(8))
        }
        tempSummary = summaryItem("Max Temp (°C)", "--")
        avgFpsSummary = summaryItem("Avg FPS", "--")
        minFpsSummary = summaryItem("Min FPS", "--")
        peakCpuGpuSummary = summaryItem("Peak CPU/GPU (%)", "--")
        summary.addView(tempSummary)
        summary.addView(avgFpsSummary)
        summary.addView(minFpsSummary)
        summary.addView(peakCpuGpuSummary)

        fpsGraph = GraphView(this).apply { setData(emptyList(), Color.CYAN, "", "FPS") }
        tempGraph = GraphView(this).apply { setData(emptyList(), Color.rgb(255, 150, 70), "°C", "Temperature") }
        cpuGraph = GraphView(this).apply { setData(emptyList(), Color.rgb(130, 200, 90), "%", "CPU %") }
        gpuGraph = GraphView(this).apply { setData(emptyList(), Color.rgb(190, 130, 255), "%", "GPU %") }

        sessionList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val sessionTitle = TextView(this).apply {
            text = "Sessions"
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(0, dp(12), 0, dp(6))
        }

        root.addView(title)
        root.addView(badges)
        root.addView(buttons)
        root.addView(summary)
        root.addView(fpsGraph, chartParams())
        root.addView(tempGraph, chartParams())
        root.addView(cpuGraph, chartParams())
        root.addView(gpuGraph, chartParams())
        root.addView(sessionTitle)
        root.addView(sessionList)
        scroll.addView(root)

        refreshSessionList()
        return scroll
    }

    private fun statusBadge(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor("#303030"))
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setTextSize(12f)
    }

    private fun summaryItem(title: String, value: String): TextView =
        TextView(this).apply {
            text = "$title\n$value"
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(6), dp(4), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

    private fun chartParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        dp(180),
    ).apply { setMargins(0, dp(6), 0, dp(6)) }

    private fun requestShizukuPermission() {
        if (!Shizuku.pingBinder()) return
        if (Build.VERSION.SDK_INT >= 23 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2001)
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(2002)
        }
    }

    private fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        startActivity(intent)
    }

    private fun refreshStatus() {
        val shizukuReady = ShizukuHelper.isReady()
        shizukuBadge.text = if (shizukuReady) "Shizuku: ready" else "Shizuku: unavailable"
        shizukuBadge.setBackgroundColor(
            if (shizukuReady) Color.parseColor("#2E7D32") else Color.parseColor("#8E3B3B")
        )
        val overlayReady = Settings.canDrawOverlays(this)
        overlayBadge.text = if (overlayReady) "Overlay: granted" else "Overlay: denied"
        overlayBadge.setBackgroundColor(
            if (overlayReady) Color.parseColor("#2E7D32") else Color.parseColor("#8E3B3B")
        )
    }

    private fun refreshSessionList() {
        sessionList.removeAllViews()
        val sessions = logger.listSessions()
        if (sessions.isEmpty()) {
            sessionList.addView(TextView(this).apply {
                text = "No recorded sessions"
                setTextColor(Color.LTGRAY)
            })
            return
        }
        for (session in sessions) {
            sessionList.addView(Button(this).apply {
                text = session.name
                setAllCaps(false)
                setOnClickListener { loadSelectedSession(session) }
            })
        }
    }

    private fun loadSelectedSession(file: java.io.File?) {
        val samples = file?.let { logger.loadSession(it) } ?: emptyList()
        if (samples.isEmpty()) {
            tempSummary.text = "Max Temp (°C)\n--"
            avgFpsSummary.text = "Avg FPS\n--"
            minFpsSummary.text = "Min FPS\n--"
            peakCpuGpuSummary.text = "Peak CPU/GPU (%)\n--"
            fpsGraph.setData(emptyList(), Color.CYAN, "", "FPS")
            tempGraph.setData(emptyList(), Color.rgb(255, 150, 70), "°C", "Temperature")
            cpuGraph.setData(emptyList(), Color.rgb(130, 200, 90), "%", "CPU %")
            gpuGraph.setData(emptyList(), Color.rgb(190, 130, 255), "%", "GPU %")
            return
        }

        val fps = samples.map { it.fps }
        val temps = samples.map { it.tempC }
        val cpu = samples.map { it.cpuPct }
        val gpu = samples.map { it.gpuPct }
        tempSummary.text = "Max Temp (°C)\n%.1f".format(temps.maxOrNull() ?: 0f)
        avgFpsSummary.text = "Avg FPS\n%.1f".format(fps.average().toFloat())
        minFpsSummary.text = "Min FPS\n%.1f".format(fps.minOrNull() ?: 0f)
        peakCpuGpuSummary.text = "Peak CPU/GPU (%)\n%.1f / %.1f".format(
            cpu.maxOrNull() ?: 0f,
            gpu.maxOrNull() ?: 0f,
        )
        fpsGraph.setData(fps, Color.CYAN, "", "FPS")
        tempGraph.setData(temps, Color.rgb(255, 150, 70), "°C", "Temperature")
        cpuGraph.setData(cpu, Color.rgb(130, 200, 90), "%", "CPU %")
        gpuGraph.setData(gpu, Color.rgb(190, 130, 255), "%", "GPU %")
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
