package com.ddiary.ui.screen.pen

import com.ddiary.domain.insulin.PenScan

/**
 * What the app shell tells the pen sheet about one NFC read. [readId] numbers the reads, so a result of an older read
 * is dropped after a second tap (docs/specs/ui/0009-nfc-pen-scan-flow.md section 2). Defined here so `:ui-core` never
 * imports the NFC platform module.
 */
sealed interface PenReadEvent {
    val readId: Long

    data class Started(override val readId: Long) : PenReadEvent

    data class Finished(override val readId: Long, val scan: PenScan) : PenReadEvent

    data class Failed(override val readId: Long, val reason: PenReadFailure) : PenReadEvent
}
