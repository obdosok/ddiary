package com.ddiary.ui.screen.settings

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.diary.ChangePenInsulinUseCase
import com.ddiary.diary.ForgetPenUseCase
import com.ddiary.diary.ObserveAirShotWindowUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ObservePensUseCase
import com.ddiary.diary.SetAirShotWindowUseCase

/** Collaborators of the NFC pens state holder, built by the composition root (UI spec 0009). */
data class NfcPensDependencies(
    val observePens: ObservePensUseCase,
    val observeInsulinCatalog: ObserveInsulinCatalogUseCase,
    val changePenInsulin: ChangePenInsulinUseCase,
    val forgetPen: ForgetPenUseCase,
    val observeAirShotWindow: ObserveAirShotWindowUseCase,
    val setAirShotWindow: SetAirShotWindowUseCase,
    val nfcSystem: NfcSystem,
    val clock: Clock,
    val idGenerator: IdGenerator,
)
