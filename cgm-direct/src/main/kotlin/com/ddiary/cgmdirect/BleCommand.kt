package com.ddiary.cgmdirect

/** Outputs of [BleSessionMachine]; the machine never touches the radio itself. */
sealed interface BleCommand {
    data class WriteLogin(val connectionIndex: Int) : BleCommand

    data object EnableNotifications : BleCommand

    data object ConnectDirect : BleCommand

    data object ConnectAutoConnect : BleCommand

    /** Asks the sensor to disconnect; [BleTimer.ForceClose] follows if no callback comes. */
    data object Disconnect : BleCommand

    /** Releases the GATT client. */
    data object Close : BleCommand

    data class ScheduleTimer(val timer: BleTimer, val delayMs: Long) : BleCommand

    data class CancelTimer(val timer: BleTimer) : BleCommand

    data object RequestUnlockRefresh : BleCommand

    data object AcquireWakeLock : BleCommand

    data object ReleaseWakeLock : BleCommand

    /** A new full packet, forwarded to OOP2 for decryption. */
    class DeliverPacket(val packet: ByteArray) : BleCommand

    /** The connection index to store; advanced after the first packet of a session. */
    data class PersistConnectionIndex(val connectionIndex: Int) : BleCommand

    data class PublishStatus(val status: LinkStatus, val lastPacketTimeUtcMs: Long?) : BleCommand
}
