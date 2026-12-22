package com.ddiary.platform.nfcpen

import com.ddiary.platform.nfcpen.transport.PenLink
import com.ddiary.platform.nfcpen.wire.PhdRecord
import java.io.IOException

/**
 * One scripted pen turn: [silentReads] NLEN reads answer "nothing yet" first, [sequence] overrides the nibble for
 * good, [wrongReads] message reads carry a wrong nibble before the right one appears.
 */
internal class PenTurn(
    val inner: ByteArray,
    val sequence: Int? = null,
    val silentReads: Int = 0,
    val wrongReads: Int = 0,
)

/**
 * A Type 4 tag emulator whose NDEF file carries a scripted pen: each complete manager record written to the file is
 * answered by the next scripted pen record, as a real pen answers a turn.
 */
internal class FakeTag(
    script: List<PenTurn>,
    private val mle: Int = 255,
    private val mlc: Int = 255,
) : PenLink {
    private val script = ArrayDeque(script)
    private val ndef = ByteArray(FILE_SIZE)
    private var selected = SELECTED_NONE
    private var penSequence = 0
    private var silentReads = 0
    private var wrongReads = 0
    private var currentTurn: PenTurn? = null
    val commands = mutableListOf<ByteArray>()
    val managerInners = mutableListOf<ByteArray>()
    val managerSequences = mutableListOf<Int>()
    val timeouts = mutableListOf<Int>()
    var acknowledgements = 0
    var closed = 0
    var connected = false
    var failConnect = false
    var failClose = false
    var loseAfterCommands: Int? = null
    var staleAfterCommands: Int? = null

    /** Checked before each command; true drops the tag from then on. */
    var loseWhen: (FakeTag.(ByteArray) -> Boolean)? = null
    var staleWhen: (FakeTag.(ByteArray) -> Boolean)? = null
    var nlenFailures = 0
    var selectApplicationStatus = SW_OK

    init {
        loadNextPenRecord()
    }

    override fun connect() {
        if (failConnect) throw IOException("lost")
        connected = true
    }

    override fun setTimeoutMs(millis: Int) {
        timeouts += millis
    }

    override fun close() {
        closed++
        if (failClose) throw IOException("close failed")
    }

    override fun transceive(command: ByteArray): ByteArray {
        if (loseAfterCommands?.let { commands.size >= it } == true) throw IOException("tag lost")
        if (staleAfterCommands?.let { commands.size >= it } == true) throw SecurityException("tag out of date")
        if (loseWhen?.invoke(this, command) == true) throw IOException("tag lost")
        if (staleWhen?.invoke(this, command) == true) throw SecurityException("tag out of date")
        commands += command
        return when (command[1].toInt() and BYTE_MASK) {
            INS_SELECT -> select(command)
            INS_READ -> read(command)
            INS_UPDATE -> update(command)
            else -> status(SW_UNSUPPORTED)
        }
    }

    private fun select(command: ByteArray): ByteArray {
        if ((command[2].toInt() and BYTE_MASK) == P1_BY_AID) return status(selectApplicationStatus)
        selected = if (command.last().toInt() == FILE_CC_LOW) SELECTED_CC else SELECTED_NDEF
        return status(SW_OK)
    }

    private fun read(command: ByteArray): ByteArray {
        val offset = ((command[2].toInt() and BYTE_MASK) shl 8) or (command[3].toInt() and BYTE_MASK)
        val length = command[4].toInt() and BYTE_MASK
        return when {
            selected == SELECTED_CC -> capabilityContainer().copyOfRange(offset, offset + length) + status(SW_OK)
            offset == 0 && length == 2 -> readNlen()
            else -> readBody(offset, length)
        }
    }

    private fun readBody(offset: Int, length: Int): ByteArray {
        val body = ndef.copyOfRange(offset, offset + length) + status(SW_OK)
        if (offset == 2 && wrongReads > 0 && --wrongReads == 0) currentTurn?.let { writePenRecord(it, penSequence) }
        return body
    }

    private fun readNlen(): ByteArray {
        val answer = when {
            nlenFailures > 0 -> status(SW_NOT_FOUND).also { nlenFailures-- }
            silentReads > 0 -> (byteArrayOf(0, 0) + status(SW_OK)).also { silentReads-- }
            else -> ndef.copyOfRange(0, 2) + status(SW_OK)
        }
        return answer
    }

    private fun update(command: ByteArray): ByteArray {
        val offset = ((command[2].toInt() and BYTE_MASK) shl 8) or (command[3].toInt() and BYTE_MASK)
        val length = command[4].toInt() and BYTE_MASK
        check(length <= mlc) { "UPDATE BINARY longer than MLc" }
        command.copyInto(ndef, offset, 5, 5 + length)
        val nlen = ((ndef[0].toInt() and BYTE_MASK) shl 8) or (ndef[1].toInt() and BYTE_MASK)
        if (offset == 0 && nlen != 0) managerMessageComplete(ndef.copyOfRange(2, 2 + nlen))
        return status(SW_OK)
    }

    private fun managerMessageComplete(message: ByteArray) {
        if (message.contentEquals(PhdRecord.acknowledgement())) {
            acknowledgements++
            return
        }
        val record = PhdRecord.parse(message) as PhdRecord.Decoded
        managerInners += record.inner
        managerSequences += record.sequence
        penSequence = (penSequence + 2) % SEQUENCE_MODULUS
        loadNextPenRecord()
    }

    private fun loadNextPenRecord() {
        val turn = script.removeFirstOrNull()
        if (turn == null) {
            ndef[0] = 0
            ndef[1] = 0
            return
        }
        currentTurn = turn
        wrongReads = turn.wrongReads
        silentReads = turn.silentReads
        val wrong = (penSequence + WRONG_NIBBLE_SHIFT) % SEQUENCE_MODULUS
        writePenRecord(turn, if (turn.wrongReads > 0) wrong else turn.sequence ?: penSequence)
    }

    private fun writePenRecord(turn: PenTurn, sequence: Int) = putRawRecord(PhdRecord.encode(sequence, turn.inner))

    private fun capabilityContainer(): ByteArray = byteArrayOf(
        0, CC_LENGTH.toByte(), 0x20, (mle ushr 8).toByte(), mle.toByte(), (mlc ushr 8).toByte(), mlc.toByte(),
        0x04, 0x06, 0xE1.toByte(), 0x04, 0x0F, 0xFF.toByte(), 0, 0,
    )

    private fun status(word: Int): ByteArray = byteArrayOf((word ushr 8).toByte(), word.toByte())

    /** Replaces the NDEF file with a record that is not a PHD record. */
    fun putRawRecord(record: ByteArray) {
        ndef[0] = (record.size ushr 8).toByte()
        ndef[1] = record.size.toByte()
        record.copyInto(ndef, 2)
    }

    companion object {
        private const val FILE_SIZE = 0x10000
        private const val BYTE_MASK = 0xFF
        private const val INS_SELECT = 0xA4
        private const val INS_READ = 0xB0
        private const val INS_UPDATE = 0xD6
        private const val P1_BY_AID = 0x04
        private const val FILE_CC_LOW = 0x03
        private const val CC_LENGTH = 15
        private const val SELECTED_NONE = 0
        private const val SELECTED_CC = 1
        private const val SELECTED_NDEF = 2
        private const val SEQUENCE_MODULUS = 16
        private const val WRONG_NIBBLE_SHIFT = 5
        const val SW_OK = 0x9000
        const val SW_NOT_FOUND = 0x6A82
        private const val SW_UNSUPPORTED = 0x6D00
    }
}
