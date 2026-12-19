package com.ddiary.cgmdirect

/** Runs the radio commands of the machine on [this]; returns false for a command that is not a radio one. */
internal fun GattLink.run(command: BleCommand): Boolean {
    when (command) {
        BleCommand.EnableNotifications -> enableNotifications()
        BleCommand.ConnectDirect -> connect(autoConnect = false)
        BleCommand.ConnectAutoConnect -> connect(autoConnect = true)
        BleCommand.Disconnect -> disconnect()
        BleCommand.Close -> close()
        else -> return false
    }
    return true
}
