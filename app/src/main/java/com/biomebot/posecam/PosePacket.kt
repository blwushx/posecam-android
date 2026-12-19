package com.biomebot.posecam

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Same 544-byte layout the mod reads (TrackPacket.java): "PTRK", seq, timestamp ms, 33 x (x, y, z, visibility). */
object PosePacket {
    const val MAGIC = 0x5054524B
    const val LANDMARKS = 33
    const val SIZE = 4 + 4 + 8 + LANDMARKS * 16

    fun encode(seq: Int, timeMs: Long, lm: FloatArray): ByteArray {
        require(lm.size == LANDMARKS * 4)
        val b = ByteBuffer.allocate(SIZE).order(ByteOrder.BIG_ENDIAN)
        b.putInt(MAGIC).putInt(seq).putLong(timeMs)
        for (f in lm) b.putFloat(f)
        return b.array()
    }
}
