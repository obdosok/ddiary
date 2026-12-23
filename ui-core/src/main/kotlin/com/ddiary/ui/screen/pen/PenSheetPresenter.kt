package com.ddiary.ui.screen.pen

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.PenImportResult
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.PenScan
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlinx.coroutines.flow.first

private val PEN_FAILED = LogEventCode("ui.nfc_pen_failed")
private const val SERIAL_TAIL_LENGTH = 4
private const val ALREADY_ROWS_WINDOW_MS = 24L * 60L * 60L * 1_000L

/** Builds the sheet states from storage reads and logs the redacted failures of the pen flow. */
internal class PenSheetPresenter(private val dependencies: PenSheetDependencies) {
    suspend fun newPen(scan: PenScan): PenSheetUiState.NewPen {
        val visible = dependencies.observeCatalog().first().filter { !it.isHidden }
        return PenSheetUiState.NewPen(
            model = scan.model,
            serialTail = scan.serial.takeLast(SERIAL_TAIL_LENGTH),
            doseCount = scan.readings.size,
            bolusInsulins = visible.filter { it.category == InsulinCategory.BOLUS },
            basalInsulins = visible.filter { it.category == InsulinCategory.BASAL },
            selectedInsulinId = dependencies.resolveDefaultInsulin(InsulinCategory.BOLUS),
        )
    }

    suspend fun result(scan: PenScan, result: PenImportResult.Imported): PenSheetUiState.Result {
        val formatter = dependencies.formatter
        val insulinId = dependencies.penRegistry.find(scan.serial)?.insulinId
        val insulin = dependencies.observeCatalog().first().firstOrNull { it.id == insulinId }
        val defaultSite = dependencies.observeDefaultSite().first()
        val site = defaultSite?.let { wanted ->
            dependencies.observeSites(includeHidden = true).first().firstOrNull { it.site == wanted }
        }
        return PenSheetUiState.Result(
            insulinName = insulin?.name ?: scan.model,
            // Set once: a row that moved after a switch would put another dose under the next tap.
            doses = result.newRecords.sortedWith(
                compareBy<InsulinRecord> { it.isAirShot }.thenByDescending { it.eventTime.utcEpochMs },
            ).map {
                PenDoseRow(
                    recordId = it.id,
                    timeText = formatter.formatTime(it.eventTime),
                    doseText = formatter.formatDose(it.dose),
                    isAirShot = it.isAirShot,
                )
            },
            alreadyInDiary = result.alreadyInDiary.size,
            alreadyRows = result.alreadyInDiary
                .filter { it.eventTime.utcEpochMs >= dependencies.clock.nowUtcEpochMs() - ALREADY_ROWS_WINDOW_MS }
                .map {
                    PenAlreadyRow(
                        timeText = formatter.formatTime(it.eventTime),
                        doseText = formatter.formatDose(it.units),
                        source = it.source,
                    )
                },
            site = site,
        )
    }

    fun logFailure(failure: Throwable, traceId: TraceId) {
        logManualGlucoseFailure(
            logger = dependencies.logger,
            utcEpochMs = dependencies.clock.nowUtcEpochMs(),
            eventCode = PEN_FAILED,
            traceId = traceId,
            failure = failure,
        )
    }
}
