package com.ddiary.platform.watch

import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket

private const val BACKLOG = 8

/**
 * Listening sockets on `127.0.0.1` and `::1` only, never a wildcard or LAN address (threat model).
 * IPv6 is optional: a phone without `::1` still serves IPv4.
 */
internal class LoopbackBinding private constructor(
    val sockets: List<ServerSocket>,
    /** Why `::1` is not served, or null when it is. */
    val ipv6Error: IOException?,
) : Closeable {
    val port: Int get() = sockets.first().localPort

    override fun close() = sockets.forEach { it.close() }

    companion object {
        /** Throws [IOException] when `127.0.0.1:port` cannot be bound, e.g. when another app holds it. */
        fun bind(port: Int): LoopbackBinding {
            val v4 = ServerSocket()
            try {
                v4.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), BACKLOG)
            } catch (e: IOException) {
                v4.close()
                throw e
            }
            val v6 = ServerSocket()
            val v6Address = InetAddress.getByName("::1")
            return try {
                v6.bind(InetSocketAddress(v6Address, v4.localPort), BACKLOG)
                LoopbackBinding(listOf(v4, v6), null)
            } catch (e: IOException) {
                v6.close()
                LoopbackBinding(listOf(v4), e)
            }
        }
    }
}
