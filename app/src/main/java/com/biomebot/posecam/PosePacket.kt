package com.biomebot.posecam

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Same layout the mod reads (TrackPacket.java): "PTRK", seq, timestamp ms, 33 x (x, y, z, visibility),
 *  then optionally phone yaw + pitch in radians (552 bytes) for the camera gyro offset,
 *  then optionally hip centre x, y in the image (0..1) + shoulder width in the image (564 bytes) for moving around. */
object PosePacket {
    const val MAGIC = 0x5054524B
    const val LANDMARKS = 33
    const val SIZE = 4 + 4 + 8 + LANDMARKS * 16

    fun encode(seq: Int, timeMs: Long, lm: FloatArray, yaw: Float = Float.NaN, pitch: Float = Float.NaN, hip: FloatArray? = null): ByteArray {
        require(lm.size == LANDMARKS * 4)
        val gyro = (yaw.isFinite() && pitch.isFinite()) || hip != null
        val b = ByteBuffer.allocate(if (hip != null) SIZE + 20 else if (gyro) SIZE + 8 else SIZE).order(ByteOrder.BIG_ENDIAN)
        b.putInt(MAGIC).putInt(seq).putLong(timeMs)
        for (f in lm) b.putFloat(f)
        if (gyro) b.putFloat(yaw).putFloat(pitch)   // NaN = no gyro; the mod reads it as "none"
        if (hip != null) b.putFloat(hip[0]).putFloat(hip[1]).putFloat(hip[2])
        return b.array()
    }
}
