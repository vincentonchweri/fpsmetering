package com.vin.fpsmeter

import android.content.Context
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StatSample(
    val timestampMs: Long,
    val fps: Float,
    val tempC: Float,
    val cpuPct: Float,
    val gpuPct: Float,
)

class Logger(context: Context) {
    private val directory = File(context.getExternalFilesDir(null), "sessions").apply {
        if (!exists()) mkdirs()
    }
    private val lock = Any()
    private var activeFile: File? = null

    fun startNewSession(): File = synchronized(lock) {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        var file = File(directory, "session-$stamp.csv")
        var suffix = 1
        while (file.exists()) {
            file = File(directory, "session-$stamp-$suffix.csv")
            suffix++
        }
        FileWriter(file, false).use { writer ->
            writer.append("timestampMs,fps,tempC,cpuPct,gpuPct\n")
        }
        activeFile = file
        file
    }

    fun append(sample: StatSample) = synchronized(lock) {
        val file = activeFile ?: startNewSession()
        FileWriter(file, true).use { writer ->
            writer.append(
                "${sample.timestampMs},${sample.fps},${sample.tempC},${sample.cpuPct},${sample.gpuPct}\n"
            )
        }
    }

    fun listSessions(): List<File> =
        directory.listFiles { file -> file.isFile && file.name.endsWith(".csv") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun loadSession(file: File): List<StatSample> {
        if (!file.exists()) return emptyList()
        val samples = mutableListOf<StatSample>()
        file.forEachLine { line ->
            if (line.startsWith("timestampMs")) return@forEachLine
            val values = line.split(',')
            if (values.size != 5) return@forEachLine
            val timestamp = values[0].toLongOrNull() ?: return@forEachLine
            val fps = values[1].toFloatOrNull() ?: 0f
            val temp = values[2].toFloatOrNull() ?: 0f
            val cpu = values[3].toFloatOrNull() ?: 0f
            val gpu = values[4].toFloatOrNull() ?: 0f
            samples += StatSample(timestamp, fps, temp, cpu, gpu)
        }
        return samples
    }
}
