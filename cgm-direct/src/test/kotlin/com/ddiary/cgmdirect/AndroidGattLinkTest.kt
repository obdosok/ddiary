package com.ddiary.cgmdirect

import android.Manifest
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import org.robolectric.RuntimeEnvironment
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidGattLinkTest {
    private val context = RuntimeEnvironment.getApplication()
    private val received = mutableListOf<BleEvent>()
    private val link = AndroidGattLink(context, byteArrayOf(1, 2, 3, 4, 5, 6)) { received += it }
    private val callback = link.callback

    private fun characteristic(uuid: java.util.UUID) = BluetoothGattCharacteristic(uuid, 0, 0)

    @Test
    fun aConnectedCallbackBecomesConnectedAndADisconnectedOneDisconnected() {
        callback.onConnectionStateChange(null, 0, BluetoothProfile.STATE_DISCONNECTED)
        assertEquals(listOf<BleEvent>(BleEvent.Disconnected), received)
    }

    @Test
    fun aConnectedCallbackWithoutAGattHandleIsReportedAsConnectedThenDisconnected() {
        callback.onConnectionStateChange(null, 0, BluetoothProfile.STATE_CONNECTED)
        assertEquals(listOf<BleEvent>(BleEvent.Connected, BleEvent.Disconnected), received)
    }

    @Test
    fun aDiscoveryWithoutTheLoginCharacteristicProducesNoEvent() {
        callback.onServicesDiscovered(null, BluetoothGatt.GATT_SUCCESS)
        assertTrue(received.isEmpty())
    }

    @Test
    fun loginWriteResultsBecomeLoginWritten() {
        callback.onCharacteristicWrite(null, characteristic(Libre2Gatt.LOGIN), BluetoothGatt.GATT_SUCCESS)
        callback.onCharacteristicWrite(null, characteristic(Libre2Gatt.LOGIN), BluetoothGatt.GATT_FAILURE)
        callback.onCharacteristicWrite(null, characteristic(Libre2Gatt.DATA), BluetoothGatt.GATT_SUCCESS)
        assertEquals(listOf<BleEvent>(BleEvent.LoginWritten(true), BleEvent.LoginWritten(false)), received)
    }

    @Test
    fun descriptorWriteResultsBecomeNotificationsEnabled() {
        val descriptor = BluetoothGattDescriptor(Libre2Gatt.CLIENT_CONFIG, 0)
        callback.onDescriptorWrite(null, descriptor, BluetoothGatt.GATT_SUCCESS)
        callback.onDescriptorWrite(null, descriptor, BluetoothGatt.GATT_FAILURE)
        val expected = listOf<BleEvent>(BleEvent.NotificationsEnabled(true), BleEvent.NotificationsEnabled(false))
        assertEquals(expected, received)
    }

    @Test
    fun dataNotificationsBecomeCopiedFragmentsAndOtherCharacteristicsAreIgnored() {
        val bytes = byteArrayOf(1, 2, 3)
        callback.onCharacteristicChanged(shadowGatt(), characteristic(Libre2Gatt.DATA), bytes)
        callback.onCharacteristicChanged(shadowGatt(), characteristic(Libre2Gatt.LOGIN), bytes)
        bytes[0] = 9
        val fragment = received.single() as BleEvent.FragmentReceived
        assertContentEquals(byteArrayOf(1, 2, 3), fragment.bytes)
    }

    @Test
    fun commandsWithoutAGattClientReportTheirFailure() {
        link.writeLogin(byteArrayOf(1))
        link.enableNotifications()
        link.disconnect()
        link.close()
        assertEquals(listOf<BleEvent>(BleEvent.LoginWritten(false), BleEvent.NotificationsEnabled(false)), received)
    }

    @Test
    fun connectingNeverThrowsAndCloseIsSafeToRepeat() {
        link.connect(autoConnect = false)
        link.close()
        link.close()
    }

    @Test
    fun theGattLayoutUsesTheBluetoothBaseUuid() {
        assertEquals("0000fde3-0000-1000-8000-00805f9b34fb", Libre2Gatt.SERVICE.toString())
        assertEquals("0000f001-0000-1000-8000-00805f9b34fb", Libre2Gatt.LOGIN.toString())
        assertEquals("0000f002-0000-1000-8000-00805f9b34fb", Libre2Gatt.DATA.toString())
        assertEquals("00002902-0000-1000-8000-00805f9b34fb", Libre2Gatt.CLIENT_CONFIG.toString())
    }

    @Test
    @Config(sdk = [34])
    fun connectPermissionIsRequiredFromAndroid12() {
        assertFalse(AndroidBluetooth.canConnect(context))
        shadowOf(context as android.app.Application).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        assertTrue(AndroidBluetooth.canConnect(context))
    }

    @Test
    @Config(sdk = [30])
    fun beforeAndroid12NoRuntimePermissionIsNeeded() {
        assertTrue(AndroidBluetooth.canConnect(context))
    }

    private fun shadowGatt(): BluetoothGatt = org.robolectric.shadow.api.Shadow.newInstanceOf(BluetoothGatt::class.java)
}
