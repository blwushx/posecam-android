package com.biomebot.posecam

import kotlin.math.abs

/** The settings-screen adjustments, applied to world landmarks (x, y, z, vis per point) before sending. */
class Tuning(
    private val smoothing: Float,   // 0..0.9: share of the previous value kept (simple exponential smoothing)
    private val depth: Float,       // z multiplier
    private val deadzone: Float,    // metres
    private val mirror: Boolean,
    private val inv: BooleanArray,  // invert x, y, z
) {
    private var prev: FloatArray? = null

    fun apply(raw: FloatArray): FloatArray {
        val out = FloatArray(raw.size)
        for (i in 0 until PosePacket.LANDMARKS) {
            val src = if (mirror) swap(i) else i
            for (a in 0..2) {
                var v = raw[src * 4 + a]
                if (a == 0 && mirror) v = -v
                if (a == 2) v *= depth
                if (inv[a]) v = -v
                out[i * 4 + a] = v
            }
            out[i * 4 + 3] = raw[src * 4 + 3]
        }
        val p = prev
        if (p != null) for (i in out.indices) {
            if (i % 4 == 3) continue
            if (abs(out[i] - p[i]) < deadzone) out[i] = p[i]
            else out[i] = p[i] * smoothing + out[i] * (1 - smoothing)
        }
        prev = out
        return out
    }

    companion object {
        /** MediaPipe left/right landmark pairs */
        fun swap(i: Int): Int = when {
            i == 0 -> 0
            i <= 6 -> if (i <= 3) i + 3 else i - 3
            else -> if (i % 2 == 1) i + 1 else i - 1
        }
    }
}
