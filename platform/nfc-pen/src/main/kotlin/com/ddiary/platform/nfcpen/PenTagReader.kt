package com.ddiary.platform.nfcpen

import android.nfc.Tag
import android.nfc.tech.IsoDep
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.Logger
import com.ddiary.platform.nfcpen.transport.IsoDepLink
import com.ddiary.platform.nfcpen.transport.ThreadPause

/**
 * Tap reader for NFC smart pens (ADR 0010 Decision 2): [read] is blocking and must run off the main thread.
 */
class PenTagReader(
    clock: Clock,
    offsets: LocalOffsetResolver,
    logger: Logger,
    ids: IdGenerator,
) {
    private val reader = PenLinkReader(clock, offsets, logger, ids, ThreadPause)

    fun canRead(tag: Tag): Boolean = tag.techList.contains(IsoDep::class.java.name)

    fun read(tag: Tag): PenReadResult = reader.read { IsoDep.get(tag)?.let(::IsoDepLink) }
}
