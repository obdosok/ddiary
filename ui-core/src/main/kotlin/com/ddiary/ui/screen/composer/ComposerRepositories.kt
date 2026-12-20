package com.ddiary.ui.screen.composer

import com.ddiary.diary.ActivityRepository
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.InjectionSiteRepository
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.InsulinRepository

/** Process repositories the composer slice builds its use cases around (ADR 0007). */
data class ComposerRepositories(
    val glucose: GlucoseRepository,
    val insulin: InsulinRepository,
    val insulinCatalog: InsulinCatalogRepository,
    val injectionSites: InjectionSiteRepository,
    val activity: ActivityRepository,
)
