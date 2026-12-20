package com.ddiary.app.full

import android.content.Context
import android.nfc.Tag
import android.os.Process
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.calibration.CalibrationCoordinator
import com.ddiary.calibration.CalibrationPorts
import com.ddiary.calibration.DirectCgmPipeline
import com.ddiary.calibration.DirectSensorStore
import com.ddiary.cgmdirect.AndroidBluetooth
import com.ddiary.cgmdirect.AndroidGattLink
import com.ddiary.cgmdirect.AndroidOop2Channel
import com.ddiary.cgmdirect.AndroidOop2Signature
import com.ddiary.cgmdirect.CgmLog
import com.ddiary.cgmdirect.DirectCgmEvent
import com.ddiary.cgmdirect.FileOop2PinStore
import com.ddiary.cgmdirect.FileSensorTransportStore
import com.ddiary.cgmdirect.Libre2Reader
import com.ddiary.cgmdirect.Libre2Stream
import com.ddiary.cgmdirect.Oop2Bridge
import com.ddiary.cgmdirect.Oop2Pin
import com.ddiary.cgmdirect.RefusalReason
import com.ddiary.cgmdirect.SensorTransportStore
import com.ddiary.cgmdirect.StreamParts
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.dataf.AndroidLevelFDatabaseFactory
import com.ddiary.dataf.ModelProfileRepository
import com.ddiary.dataf.SqlDelightCalibrationCheckRepository
import com.ddiary.dataf.SqlDelightModelProfileRepository
import com.ddiary.dataf.SqlDelightSensorReadingRepository
import com.ddiary.dataf.SqlDelightSensorSessionRepository
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.GlucoseHistoryReadRepository
import com.ddiary.platform.background.Background
import com.ddiary.platform.background.BackgroundPreferences
import com.ddiary.platform.background.BoundedWakeLock
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.full.calibration.CalibrationViewModel
import com.ddiary.ui.full.cgm.DirectCgmSensorViewModel
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Direct CGM (Libre 2) as the shell sees it: the sensor screen's factory, the stream job and the Libre tag reader. */
internal class CgmDirectWiring(
    val port: LiveDirectCgmSensorPort<Tag>,
    val job: Libre2StreamJob,
    val tagReader: NfcTagReader<Tag>,
    val viewModelFactory: ViewModelProvider.Factory,
    val calibrationViewModelFactory: ViewModelProvider.Factory,
    val profile: ModelProfileRepository,
)

/** What the Direct CGM wiring takes from the rest of the composition root. */
internal class CgmDirectInputs(
    val logging: LoggingComponents,
    val entries: GlucoseEntryService,
    val fingersticks: GlucoseHistoryReadRepository,
    val offsets: LocalOffsetResolver,
)

private class LevelFPipeline(
    val store: DirectSensorStore,
    val pipe: DirectCgmEventPipe,
    val scope: CoroutineScope,
    val calibration: LiveCalibrationPort,
    val modelProfile: ModelProfileRepository,
)

/** Opens `ddiary-f.db` once and runs the calibration coordinator's reconcile loop in a process-long scope. */
private fun levelFPipeline(context: Context, inputs: CgmDirectInputs, log: CgmLog): LevelFPipeline {
    val logging = inputs.logging
    val database = AndroidLevelFDatabaseFactory(context).create()
    val sessions = SqlDelightSensorSessionRepository(database, logging.idGenerator, Dispatchers.IO)
    val readings = SqlDelightSensorReadingRepository(database, logging.clock, Dispatchers.IO)
    val checks = SqlDelightCalibrationCheckRepository(database, logging.clock, Dispatchers.IO)
    val store = DirectSensorStore(sessions, readings)
    val setting = SharedPreferencesCalibrationSetting(context)
    val coordinator = CalibrationCoordinator(
        ports = CalibrationPorts(store, checks, inputs.fingersticks, setting),
        entries = inputs.entries,
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
    )
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    scope.launch { coordinator.run() }
    val pipeline = DirectCgmPipeline(
        store, inputs.entries, coordinator.calibration, logging.clock, logging.idGenerator, logging.logger,
    )
    val calibrationPort = LiveCalibrationPort(
        sessions, checks, readings, setting,
        CalibrationPortEnvironment(logging.clock, inputs.offsets, log, Dispatchers.IO),
    )
    return LevelFPipeline(
        store,
        DirectCgmEventPipe(pipeline, sessions, inputs.offsets, log),
        scope,
        calibrationPort,
        SqlDelightModelProfileRepository(database, logging.clock, Dispatchers.IO),
    )
}

/**
 * Wires `:cgm-direct` -> `DirectCgmPipeline` -> `GlucoseEntryService`, the
 * calibration coordinator's reconcile loop, the stream job and the sensor screen's port
 * (ADR 0011 Sections 2 and 6; docs/specs/0010-calibration.md).
 */
internal fun cgmDirectWiring(context: Context, inputs: CgmDirectInputs): CgmDirectWiring {
    val logging = inputs.logging
    val log = CgmLog(logging.logger, logging.clock, logging.idGenerator)
    val levelF = levelFPipeline(context, inputs, log)
    val transport = FileSensorTransportStore(context.noBackupFilesDir)
    val oop2 = Oop2Pin(AndroidOop2Signature(context), FileOop2PinStore(context.noBackupFilesDir), log)
    val bridge = Oop2Bridge(AndroidOop2Channel(context), oop2, log, Process.myPid())
    val stream = Libre2Stream(
        parts = StreamParts(
            store = transport,
            bridge = bridge,
            sink = levelF.pipe.sink(levelF.scope),
            hasBluetoothPermission = { AndroidBluetooth.canConnect(context) },
            linkFactory = { mac, events -> AndroidGattLink(context, mac, events) },
        ),
        clock = logging.clock,
        log = log,
        wakeLock = BoundedStreamWakeLock(BoundedWakeLock(context)),
    )
    val job = Libre2StreamJob(stream) { hasStoredSensor(transport) }
    val reader = Libre2Reader(bridge, transport, logging.clock, log)
    val port = LiveDirectCgmSensorPort(
        parts = CgmPortParts(
            reader = LibreSensorReader(reader),
            oop2 = oop2,
            transport = transport,
            store = levelF.store,
            events = levelF.pipe,
            stream = ServiceStreamHost(context, job, BackgroundPreferences.create(context)),
        ),
        env = CgmPortEnvironment(
            clock = logging.clock,
            offsets = inputs.offsets,
            log = log,
            bluetoothGranted = { AndroidBluetooth.canConnect(context) },
            io = Dispatchers.IO,
        ),
    )
    return CgmDirectWiring(
        port = port,
        job = job,
        tagReader = NfcTagReader({ reader.canRead(it) }, port::onTag),
        viewModelFactory = viewModelFactory {
            initializer { DirectCgmSensorViewModel(port, logging.idGenerator, logging.clock, logging.logger) }
        },
        calibrationViewModelFactory = viewModelFactory {
            initializer {
                CalibrationViewModel(levelF.calibration, logging.idGenerator, logging.clock, logging.logger)
            }
        },
        profile = levelF.modelProfile,
    )
}

private class LibreSensorReader(private val reader: Libre2Reader) : SensorReader<Tag> {
    override fun read(tag: Tag): List<DirectCgmEvent> = reader.read(tag)

    override fun enableStreaming(tag: Tag): RefusalReason? = reader.enableStreaming(tag)
}

/** Takeover and release start and stop the session at once; the service starts only with "Background updates" on. */
private class ServiceStreamHost(
    private val context: Context,
    private val job: Libre2StreamJob,
    private val preferences: BackgroundPreferences,
) : StreamHost {
    override fun resume() {
        job.resume()
        if (preferences.isEnabled) Background.start(context)
    }

    override fun stop() = job.stop()
}

private fun hasStoredSensor(store: SensorTransportStore): Boolean = try {
    store.load() != null
} catch (expected: IOException) {
    false
}
