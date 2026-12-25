package com.vin.fpsmeter

import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

object ShizukuHelper {
    fun isReady(): Boolean = try {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun runShell(cmd: String): String {
        return try {
            val method = Shizuku::class.java.getMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            )
            val process = method.invoke(
                null,
                arrayOf("sh", "-c", cmd),
                null,
                null,
            ) as java.lang.Process
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val error = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
            process.waitFor()
            if (output.isNotBlank()) output else error
        } catch (_: Throwable) {
            ""
        }
    }

    fun readFps(): Float {
        val output = runShell("dumpsys SurfaceFlinger --timestats -dump")
        val pattern = Regex("""(?i)averageFPS[^0-9]*([0-9]+(?:\.[0-9]+)?)""")
        return pattern.find(output)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
    }

    fun readMaxTempC(): Float {
        val zones = runShell(
            "for f in /sys/class/thermal/thermal_zone*/temp; do cat \"\$f\" 2>/dev/null; done"
        )
        var maxTemp = 0f
        for (value in Regex("""-?\d+(?:\.\d+)?""").findAll(zones)) {
            val raw = value.value.toFloatOrNull() ?: continue
            val celsius = if (kotlin.math.abs(raw) >= 1000f) raw / 1000f else raw
            if (celsius in 15f..110f && celsius > maxTemp) maxTemp = celsius
        }
        if (maxTemp == 0f) {
            val fallbackFiles = listOf(
                "/sys/class/thermal/thermal_zone0/temp",
                "/sys/class/hwmon/hwmon0/temp1_input",
            )
            for (path in fallbackFiles) {
                val raw = runShell("cat '$path' 2>/dev/null").trim().toFloatOrNull() ?: continue
                val celsius = if (kotlin.math.abs(raw) >= 1000f) raw / 1000f else raw
                if (celsius in 15f..110f && celsius > maxTemp) maxTemp = celsius
            }
        }
        return maxTemp
    }

    fun readCpuPct(): Float {
        val output = runShell("top -bn1 -m 1")
        var user = 0f
        var sys = 0f
        Regex("""(?i)([0-9]+(?:\.[0-9]+)?)%\s*user""").find(output)?.groupValues?.get(1)?.toFloatOrNull()
            ?.let { user = it }
        Regex("""(?i)([0-9]+(?:\.[0-9]+)?)%\s*sys""").find(output)?.groupValues?.get(1)?.toFloatOrNull()
            ?.let { sys = it }
        return (user + sys).coerceIn(0f, 100f)
    }

    fun readGpuPct(): Float {
        val busy = runShell("cat /sys/class/kgsl/kgsl-3d0/gpubusy 2>/dev/null").trim()
        val busyParts = busy.split(Regex("""\s+"""))
        if (busyParts.size >= 2) {
            val used = busyParts[0].toFloatOrNull()
            val total = busyParts[1].toFloatOrNull()
            if (used != null && total != null && total > 0f) {
                return (used * 100f / total).coerceIn(0f, 100f)
            }
        }

        val gpufreq = runShell("cat /proc/gpufreq/gpufreq_var_dump 2>/dev/null")
        Regex("""(?i)(?:loading|load)[^0-9]*([0-9]+(?:\.[0-9]+)?)[^0-9]*%?""")
            .find(gpufreq)?.groupValues?.get(1)?.toFloatOrNull()?.let { return it.coerceIn(0f, 100f) }

        val ged = runShell("cat /sys/module/ged/parameters/gpu_loading 2>/dev/null").trim()
        val gedValue = Regex("""[0-9]+(?:\.[0-9]+)?""").find(ged)?.value?.toFloatOrNull()
        return gedValue?.coerceIn(0f, 100f) ?: 0f
    }

    fun snapshot(): StatSample = StatSample(
        timestampMs = System.currentTimeMillis(),
        fps = readFps(),
        tempC = readMaxTempC(),
        cpuPct = readCpuPct(),
        gpuPct = readGpuPct(),
    )
}
