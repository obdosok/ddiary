package com.ddiary.platform.background

internal object JobSelection {
    /** [ForegroundType.SPECIAL_USE] is the base type and needs no permission. */
    fun allowedTypes(
        jobs: List<BackgroundJob>,
        isAllowed: (ForegroundType) -> Boolean,
    ): Set<ForegroundType> =
        (jobs.flatMap { it.foregroundTypes } + ForegroundType.SPECIAL_USE)
            .filter { it == ForegroundType.SPECIAL_USE || isAllowed(it) }
            .toSet()

    fun activeJobs(setup: BackgroundSetup): List<BackgroundJob> {
        val allowed = allowedTypes(setup.jobs, setup.isTypeAllowed)
        return setup.jobs.filter { allowed.containsAll(it.foregroundTypes) }
    }

    fun serviceTypeMask(types: Set<ForegroundType>): Int =
        types.fold(0) { mask, type -> mask or type.serviceTypeFlag }
}
