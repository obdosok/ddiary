package com.ddiary.cgmdirect

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import java.util.UUID

private const val BASE_UUID_SUFFIX = "-0000-1000-8000-00805f9b34fb"

/** The Libre 2 GATT layout (spec 0008 item 13); the elided UUID suffix is the Bluetooth base UUID. */
internal object Libre2Gatt {
    val SERVICE: UUID = uuid16("fde3")
    val LOGIN: UUID = uuid16("f001")
    val DATA: UUID = uuid16("f002")
    val CLIENT_CONFIG: UUID = uuid16("2902")

    private fun uuid16(short: String): UUID = UUID.fromString("0000$short$BASE_UUID_SUFFIX")
}

/**
 * [GattLink] over `BluetoothGatt`: it translates callbacks into [BleEvent]s and runs one command per
 * call, nothing else. After the connect callback it asks for service discovery (the machine has no
 * command for it). A failed or refused radio call is reported as the matching failure event.
 */
class AndroidGattLink(
    private val context: Context,
    private val mac: ByteArray,
    private val events: (BleEvent) -> Unit,
) : GattLink {
    private var gatt: BluetoothGatt? = null

    @Volatile private var armed: ByteArray? = null

    @Volatile private var loginSent = false
    internal val callback: BluetoothGattCallback = Callback()

    override fun connect(autoConnect: Boolean) {
        close()
        loginSent = false
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        val opened = try {
            adapter?.getRemoteDevice(mac.joinToString(":") { "%02X".format(it) })
                ?.connectGatt(context, autoConnect, callback, BluetoothDevice.TRANSPORT_LE)
        } catch (expected: SecurityException) {
            null
        }
        gatt = opened
        if (opened == null) events(BleEvent.Disconnected)
    }

    override fun armLogin(buffer: ByteArray?) {
        armed = buffer
    }

    override fun writeLogin(buffer: ByteArray) {
        if (loginSent) return
        val characteristic = gatt?.getService(Libre2Gatt.SERVICE)?.getCharacteristic(Libre2Gatt.LOGIN)
        if (characteristic == null || !write(characteristic, buffer)) events(BleEvent.LoginWritten(false))
    }

    override fun enableNotifications() {
        val current = gatt
        val data = current?.getService(Libre2Gatt.SERVICE)?.getCharacteristic(Libre2Gatt.DATA)
        val descriptor = data?.getDescriptor(Libre2Gatt.CLIENT_CONFIG)
        val started = current != null && descriptor != null &&
            guarded { current.setCharacteristicNotification(data, true) } &&
            writeDescriptor(current, descriptor)
        if (!started) events(BleEvent.NotificationsEnabled(false))
    }

    override fun disconnect() {
        val current = gatt ?: return
        if (!guarded { current.disconnect(); true }) events(BleEvent.Disconnected)
    }

    override fun close() {
        val current = gatt ?: return
        gatt = null
        guarded { current.close(); true }
    }

    private fun write(characteristic: BluetoothGattCharacteristic, value: ByteArray): Boolean {
        val current = gatt ?: return false
        return guarded {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                current.writeCharacteristic(characteristic, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                    BluetoothGatt.GATT_SUCCESS
            } else {
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                characteristic.value = value
                current.writeCharacteristic(characteristic)
            }
        }
    }

    private fun writeDescriptor(current: BluetoothGatt, descriptor: BluetoothGattDescriptor): Boolean = guarded {
        val enable = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            current.writeDescriptor(descriptor, enable) == BluetoothGatt.GATT_SUCCESS
        } else {
            descriptor.value = enable
            current.writeDescriptor(descriptor)
        }
    }

    /** A revoked `BLUETOOTH_CONNECT` throws; it counts as a failed radio call. */
    private fun guarded(block: () -> Boolean): Boolean = try {
        block()
    } catch (expected: SecurityException) {
        false
    }

    private inner class Callback : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    events(BleEvent.Connected)
                    if (gatt == null || !guarded { gatt.discoverServices() }) events(BleEvent.Disconnected)
                }
                BluetoothProfile.STATE_DISCONNECTED -> events(BleEvent.Disconnected)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
            val found = gatt?.getService(Libre2Gatt.SERVICE)?.getCharacteristic(Libre2Gatt.LOGIN) != null
            if (status != BluetoothGatt.GATT_SUCCESS || !found) return
            // The sensor drops an unauthenticated link fast, so the armed login goes out here, first (D236).
            val login = armed
            val characteristic = gatt?.getService(Libre2Gatt.SERVICE)?.getCharacteristic(Libre2Gatt.LOGIN)
            loginSent = login != null && characteristic != null && write(characteristic, login)
            events(BleEvent.ServicesDiscovered)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?,
            status: Int,
        ) {
            if (characteristic?.uuid == Libre2Gatt.LOGIN) {
                events(BleEvent.LoginWritten(status == BluetoothGatt.GATT_SUCCESS))
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt?, descriptor: BluetoothGattDescriptor?, status: Int) {
            if (descriptor?.uuid == Libre2Gatt.CLIENT_CONFIG) {
                events(BleEvent.NotificationsEnabled(status == BluetoothGatt.GATT_SUCCESS))
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (characteristic.uuid == Libre2Gatt.DATA) events(BleEvent.FragmentReceived(value.copyOf()))
        }

        @Deprecated("Called on Android 12 and older")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && characteristic?.uuid == Libre2Gatt.DATA) {
                events(BleEvent.FragmentReceived(characteristic.value.copyOf()))
            }
        }
    }
}
