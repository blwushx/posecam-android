package com.biomebot.posecam

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors

/** Fire-and-forget UDP on its own thread so the camera pipeline never waits on the network. */
class UdpSender(private val host: String, private val port: Int) {
    private val exec = Executors.newSingleThreadExecutor()
    private var socket: DatagramSocket? = null
    private var addr: InetAddress? = null
    private var seq = 0
    @Volatile var sent = 0; private set
    @Volatile var error: String? = null; private set

    fun send(lm: FloatArray, yaw: Float = Float.NaN, pitch: Float = Float.NaN, hip: FloatArray? = null) {
        val data = PosePacket.encode(seq++, System.currentTimeMillis(), lm, yaw, pitch, hip)
        exec.execute {
            try {
                val s = socket ?: DatagramSocket().also { socket = it }
                val a = addr ?: InetAddress.getByName(host).also { addr = it }
                s.send(DatagramPacket(data, data.size, a, port))
                sent++
                error = null
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            }
        }
    }

    fun close() { exec.execute { socket?.close() }; exec.shutdown() }
}
