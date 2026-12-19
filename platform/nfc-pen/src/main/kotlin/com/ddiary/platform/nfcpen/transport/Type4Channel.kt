package com.ddiary.platform.nfcpen.transport

import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.notAPen
import com.ddiary.platform.nfcpen.wire.CapabilityContainer
import com.ddiary.platform.nfcpen.wire.NdefFileCommands
import com.ddiary.platform.nfcpen.wire.Type4Commands
import com.ddiary.platform.nfcpen.wire.Type4Response

/**
 * Type 4 tag access over a [PenLink]: selection, capability container, then NDEF file reads and writes chunked by
 * MLe and MLc (spec 0005 5.1 "Type 4 commands", "Capability container", "NDEF file").
 */
internal class Type4Channel(private val link: PenLink, private val pause: Pause) {
    private var mle = 0
    private var mlc = 0

    fun open() {
        if (execute(Type4Commands.selectNdefApplication()) == null) notAPen()
        if (execute(Type4Commands.selectCapabilityContainer()) == null) notAPen()
        val container = execute(Type4Commands.readBinary(0, CC_SIZE)) ?: malformed()
        val parsed = CapabilityContainer.parse(container) as? CapabilityContainer.Parsed ?: notAPen()
        mle = parsed.mle
        mlc = parsed.mlc
        if (execute(Type4Commands.selectNdefFile()) == null) malformed()
    }

    /** Returns the NDEF message in the file, or null when `NLEN` is 0 (the pen has not answered yet). */
    fun readMessage(): ByteArray? {
        val nlen = NdefFileCommands.parseNlen(readNlen()) ?: malformed()
        if (nlen == 0) return null
        if (nlen > MAX_NLEN) malformed()
        val commands = NdefFileCommands.readMessage(nlen, mle)
        val message = ByteArray(nlen)
        var filled = 0
        for (command in commands) {
            val expected = command.last().toInt() and BYTE_MASK
            val body = execute(command) ?: malformed()
            if (body.size != expected) malformed()
            body.copyInto(message, filled)
            filled += body.size
        }
        return message
    }

    fun writeMessage(message: ByteArray) {
        for (command in NdefFileCommands.writeMessage(message, mlc)) execute(command) ?: malformed()
    }

    private fun readNlen(): ByteArray {
        repeat(NLEN_ATTEMPTS) { attempt ->
            val body = execute(NdefFileCommands.readNlenCommand())
            if (body != null) return body
            if (attempt < NLEN_ATTEMPTS - 1) pause.pause(NLEN_RETRY_PAUSE_MS)
        }
        malformed()
    }

    private fun execute(command: ByteArray): ByteArray? =
        when (val response = Type4Response.parse(link.transceive(command))) {
            is Type4Response.Success -> response.body
            is Type4Response.Failure, Type4Response.Truncated -> null
        }

    private companion object {
        private const val CC_SIZE = 15
        private const val NLEN_ATTEMPTS = 3
        private const val NLEN_RETRY_PAUSE_MS = 50L
        private const val BYTE_MASK = 0xFF
        private const val MAX_NLEN = 0xFFFF - NdefFileCommands.NLEN_SIZE + 1
    }
}
