package com.ddiary.cgmdirect

/** What [Libre2StreamJob] needs from the app: storage, OOP2, the event sink and the radio. */
class StreamParts(
    val store: SensorTransportStore,
    val bridge: Oop2Bridge,
    val bleFields: Oop2BleFields,
    val sink: DirectCgmSink,
    val hasBluetoothPermission: () -> Boolean,
    val linkFactory: (mac: ByteArray, events: (BleEvent) -> Unit) -> GattLink,
)
