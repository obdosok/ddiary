package com.ddiary.diary

import com.ddiary.domain.insulin.InjectionSite
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveInjectionSitesUseCaseTest {
    private val harness = InjectionSiteTestHarness()

    @Test
    fun listsBuiltInsInOrderThenVisibleCustomSites() = runTest {
        val options = harness.observeSites().first()

        assertEquals(
            listOf(
                InjectionSiteTestHarness.option(InjectionSite.ABDOMEN, isBuiltIn = true),
                InjectionSiteTestHarness.option(InjectionSite.THIGH, isBuiltIn = true),
                InjectionSiteTestHarness.option(InjectionSite.ARM, isBuiltIn = true),
                InjectionSiteTestHarness.option(
                    site = InjectionSite("custom-1"),
                    name = "Abdomen, lipodystrophy zone",
                ),
            ),
            options,
        )
    }

    @Test
    fun hiddenCustomSitesAreOmittedFromPickersButIncludedForLabelsOnRequest() = runTest {
        val visible = harness.observeSites().first()
        val all = harness.observeSites(includeHidden = true).first()

        assertEquals(4, visible.size)
        assertEquals(
            listOf(
                InjectionSiteTestHarness.option(InjectionSite.ABDOMEN, isBuiltIn = true),
                InjectionSiteTestHarness.option(InjectionSite.THIGH, isBuiltIn = true),
                InjectionSiteTestHarness.option(InjectionSite.ARM, isBuiltIn = true),
                InjectionSiteTestHarness.option(
                    site = InjectionSite("custom-1"),
                    name = "Abdomen, lipodystrophy zone",
                ),
                InjectionSiteTestHarness.option(
                    site = InjectionSite("custom-2"),
                    name = "Left arm",
                    isHidden = true,
                ),
            ),
            all,
        )
    }
}
