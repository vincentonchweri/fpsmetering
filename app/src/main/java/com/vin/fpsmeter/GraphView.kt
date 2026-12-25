package com.vin.fpsmeter

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs

class GraphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private var values: List<Float> = emptyList()
    private var lineColor: Int = Color.CYAN
    private var unit: String = ""
    private var label: String = ""

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.LTGRAY
        textSize = 28f
        isFakeBoldText = true
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#33FFFFFF")
        strokeWidth = 1.5f
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 24f
        isFakeBoldText = true
    }
    private val labelBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC202020")
        style = Paint.Style.FILL
    }

    fun setData(values: List<Float>, lineColor: Int, unit: String, label: String) {
        this.values = values
        this.lineColor = lineColor
        this.unit = unit
        this.label = label
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.parseColor("#121212"))
        val titleHeight = 42f
        canvas.drawText(label, 16f, 30f, titlePaint)

        val left = 20f
        val right = width - 20f
        val top = titleHeight
        val bottom = height - 20f

        for (i in 0..4) {
            val y = top + (bottom - top) * i / 4f
            canvas.drawLine(left, y, right, y, gridPaint)
        }

        if (values.isEmpty()) {
            labelPaint.color = Color.GRAY
            canvas.drawText("No data", left, (top + bottom) / 2f, labelPaint)
            return
        }

        val max = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val min = 0f
        val range = (max - min).coerceAtLeast(1f)
        val peakIndex = values.indices.maxWithOrNull(
            compareBy { values[it] }
        ) ?: 0

        val points = values.mapIndexed { index, value ->
            val x = if (values.size == 1) left else
                left + (right - left) * index / (values.size - 1).coerceAtLeast(1)
            val y = bottom - (value - min) / range * (bottom - top)
            x to y
        }

        val path = Path()
        if (points.size == 1) {
            path.moveTo(points[0].first, points[0].second)
        } else {
            path.moveTo(points[0].first, points[0].second)
            for (i in 0 until points.size - 1) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.first + p1.first) / 2f
                path.cubicTo(midX, p0.second, midX, p1.second, p1.first, p1.second)
            }
        }

        linePaint.color = lineColor
        canvas.drawPath(path, linePaint)

        val peak = points[peakIndex]
        dotPaint.color = lineColor
        canvas.drawCircle(peak.first, peak.second, 9f, dotPaint)
        dotPaint.color = Color.WHITE
        canvas.drawCircle(peak.first, peak.second, 4f, dotPaint)

        val peakText = "Peak ${values[peakIndex].let {
            if (abs(it) >= 100f) "%.0f".format(it) else "%.1f".format(it)
        }}$unit"
        val textWidth = labelPaint.measureText(peakText)
        val boxLeft = (peak.first - textWidth / 2f - 8f).coerceIn(left, right - textWidth - 16f)
        val boxTop = (peak.second - 42f).coerceAtLeast(top)
        canvas.drawRoundRect(
            boxLeft,
            boxTop,
            boxLeft + textWidth + 16f,
            boxTop + 34f,
            8f,
            8f,
            labelBackgroundPaint,
        )
        canvas.drawText(peakText, boxLeft + 8f, boxTop + 25f, labelPaint)
    }
}
