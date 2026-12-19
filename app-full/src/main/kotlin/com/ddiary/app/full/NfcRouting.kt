package com.ddiary.app.full

import com.ddiary.common.Clock

/**
 * The shell's tag router: the Libre reader comes first and takes `NfcV` tags, the pen reader takes
 * `IsoDep` tags (ADR 0011 Section 6; ADR 0010 Decision 3).
 */
internal fun <T> fullNfcRouter(libre: NfcTagReader<T>, pen: NfcTagReader<T>, clock: Clock): NfcTagRouter<T> =
    NfcTagRouter(listOf(libre, pen), clock)
