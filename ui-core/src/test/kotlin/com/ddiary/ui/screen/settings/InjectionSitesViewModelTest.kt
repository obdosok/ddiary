package com.ddiary.ui.screen.settings

import com.ddiary.domain.insulin.InjectionSite
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class InjectionSitesViewModelTest {
    @Test
    fun loadsBuiltInsThenVisibleCustomSitesAndTheStoredDefault() = runSitesTest {
        val harness = InjectionSitesHarness(
            sites = FakeInjectionSiteRepository(
                listOf(customSite("site-1", "Zone A"), customSite("site-2", "Hidden", isHidden = true)),
            ),
        )
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(
            listOf(InjectionSite.ABDOMEN, InjectionSite.THIGH, InjectionSite.ARM, InjectionSite("site-1")),
            state.sites.map { it.site },
        )
        assertEquals("Zone A", state.sites.last().name)
        assertNull(state.defaultSite)
    }

    @Test
    fun selectingADefaultSavesItAndUpdatesTheObservedValue() = runSitesTest {
        val harness = InjectionSitesHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.onDefaultRowClick()
        assertTrue(viewModel.state.value.defaultPickerVisible)
        viewModel.onDefaultSelected(InjectionSite("site-1"))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.defaultPickerVisible)
        assertEquals(InjectionSite("site-1"), viewModel.state.value.defaultSite)
        assertEquals(listOf<InjectionSite?>(InjectionSite("site-1")), harness.settings.savedSites)
        assertFalse(viewModel.state.value.saveError)
    }

    @Test
    fun clearingTheDefaultSavesNull() = runSitesTest {
        val harness = InjectionSitesHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onDefaultSelected(InjectionSite.ABDOMEN)
        advanceUntilIdle()

        viewModel.onDefaultSelected(null)
        advanceUntilIdle()

        assertNull(viewModel.state.value.defaultSite)
        assertEquals(listOf(InjectionSite.ABDOMEN, null), harness.settings.savedSites)
    }

    @Test
    fun rejectedDefaultKeepsThePreviousValueAndShowsTheError() = runSitesTest {
        val harness = InjectionSitesHarness(
            sites = FakeInjectionSiteRepository(
                listOf(customSite("site-1", "Zone A"), customSite("site-2", "Hidden", isHidden = true)),
            ),
        )
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onDefaultSelected(InjectionSite.ABDOMEN)
        advanceUntilIdle()

        viewModel.onDefaultSelected(InjectionSite("site-2"))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(InjectionSite.ABDOMEN, state.defaultSite)
        assertTrue(state.saveError)
        assertEquals(listOf<InjectionSite?>(InjectionSite.ABDOMEN), harness.settings.savedSites)
    }

    @Test
    fun aStorageFailureShowsTheErrorAndKeepsThePreviousDefault() = runSitesTest {
        val harness = InjectionSitesHarness()
        harness.settings.failure = IllegalStateException("disk full")
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.onDefaultSelected(InjectionSite.ARM)
        advanceUntilIdle()

        assertNull(viewModel.state.value.defaultSite)
        assertTrue(viewModel.state.value.saveError)
    }

    @Test
    fun dismissingThePickerKeepsTheDefault() = runSitesTest {
        val harness = InjectionSitesHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onDefaultRowClick()
        viewModel.onDefaultPickerDismissed()

        assertFalse(viewModel.state.value.defaultPickerVisible)
        assertNull(viewModel.state.value.defaultSite)
        assertTrue(harness.settings.savedSites.isEmpty())
    }

    private fun runSitesTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
