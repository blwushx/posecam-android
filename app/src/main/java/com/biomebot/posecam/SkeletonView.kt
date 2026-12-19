package com.biomebot.posecam

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/** Draws the 2D (image) landmarks over the preview. Points are normalized 0..1 in the upright image. */
class SkeletonView(ctx: Context, attrs: AttributeSet?) : View(ctx, attrs) {
    private val bone = Paint().apply { color = Color.rgb(80, 220, 255); strokeWidth = 8f; isAntiAlias = true }
    private val joint = Paint().apply { color = Color.WHITE; isAntiAlias = true }
    private val weak = Paint().apply { color = Color.argb(110, 255, 80, 80); strokeWidth = 6f; isAntiAlias = true }
    private var pts: FloatArray? = null       // x, y, visibility per landmark
    private var imgW = 1; private var imgH = 1
    private var mirror = false

    fun show(points: FloatArray?, w: Int, h: Int, mirrored: Boolean) {
        pts = points; imgW = w; imgH = h; mirror = mirrored
        postInvalidate()
    }

    override fun onDraw(c: Canvas) {
        val p = pts ?: return
        // PreviewView default scale type is FILL_CENTER: scale the image to cover the view, centred
        val s = maxOf(width / imgW.toFloat(), height / imgH.toFloat())
        val ox = (width - imgW * s) / 2; val oy = (height - imgH * s) / 2
        fun x(i: Int) = (if (mirror) 1 - p[i * 3] else p[i * 3]) * imgW * s + ox
        fun y(i: Int) = p[i * 3 + 1] * imgH * s + oy
        for ((a, b) in EDGES) c.drawLine(x(a), y(a), x(b), y(b), if (minOf(p[a * 3 + 2], p[b * 3 + 2]) < 0.5f) weak else bone)
        for (i in 0 until 33) if (p[i * 3 + 2] >= 0.5f) c.drawCircle(x(i), y(i), 9f, joint)
    }

    companion object {
        val EDGES = listOf(11 to 12, 11 to 13, 13 to 15, 12 to 14, 14 to 16, 11 to 23, 12 to 24, 23 to 24,
            23 to 25, 25 to 27, 24 to 26, 26 to 28, 27 to 31, 28 to 32, 0 to 7, 0 to 8, 9 to 10)
    }
}
