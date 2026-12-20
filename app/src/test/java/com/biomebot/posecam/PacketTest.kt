package com.biomebot.posecam

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer

class PacketTest {
    @Test fun layoutMatchesTheMod() {
        val lm = FloatArray(33 * 4) { it * 0.5f }
        val b = PosePacket.encode(7, 1234L, lm)
        assertEquals(544, b.size)
        val bb = ByteBuffer.wrap(b)   // big-endian, as TrackPacket.decode reads it
        assertEquals(0x5054524B, bb.int); assertEquals(7, bb.int); assertEquals(1234L, bb.long)
        for (f in lm) assertEquals(f, bb.float, 0f)
    }

    @Test fun gyroTail() {
        val b = PosePacket.encode(7, 1234L, FloatArray(33 * 4), 0.5f, -0.25f)
        assertEquals(552, b.size)
        val bb = ByteBuffer.wrap(b, 544, 8)
        assertEquals(0.5f, bb.float, 0f); assertEquals(-0.25f, bb.float, 0f)
    }

    @Test fun hipTail() {
        val b = PosePacket.encode(7, 1234L, FloatArray(33 * 4), hip = floatArrayOf(0.5f, 0.6f, 0.2f))
        assertEquals(564, b.size)
        val bb = ByteBuffer.wrap(b, 544, 20)
        assert(bb.float.isNaN()); assert(bb.float.isNaN())
        assertEquals(0.5f, bb.float, 0f); assertEquals(0.6f, bb.float, 0f); assertEquals(0.2f, bb.float, 0f)
    }

    @Test fun mirrorSwapsSidesAndFlipsX() {
        val raw = FloatArray(33 * 4)
        raw[11 * 4] = 0.2f; raw[11 * 4 + 3] = 1f   // left shoulder
        val out = Tuning(0f, 1f, 0f, true, BooleanArray(3)).apply(raw)
        assertEquals(-0.2f, out[12 * 4], 0f)        // now the right shoulder, mirrored
        assertEquals(1f, out[12 * 4 + 3], 0f)
    }

    @Test fun deadzoneHoldsSmallJitter() {
        val t = Tuning(0f, 1f, 0.01f, false, BooleanArray(3))
        val a = FloatArray(33 * 4); t.apply(a)
        a[0] = 0.005f
        assertEquals(0f, t.apply(a)[0], 0f)
        a[0] = 0.05f
        assertEquals(0.05f, t.apply(a)[0], 1e-6f)
    }

    @Test fun versionCodes() {
        assertEquals(1_002_003, Updater.code("v1.2.3"))
        assertEquals(10_000, Updater.code("0.10.0"))
    }
}
