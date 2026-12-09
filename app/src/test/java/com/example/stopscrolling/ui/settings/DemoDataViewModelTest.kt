package com.example.stopscrolling.ui.settings

import com.example.stopscrolling.demo.DemoSeedResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** PC-06: the states of the demo data section. */
@OptIn(ExperimentalCoroutinesApi::class)
class DemoDataViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val success = DemoSeedResult(
        daysSaved = 34,
        groupsCreated = 2,
        groupsAlreadyThere = 0,
        hasAnyGroup = true
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_isIdle() {
        val viewModel = DemoDataViewModel { success }

        assertEquals(DemoDataUiState(), viewModel.uiState.value)
    }

    @Test
    fun loadDemoData_showsLoading_thenTheResult() = runTest(testDispatcher) {
        val viewModel = DemoDataViewModel { success }

        viewModel.loadDemoData()

        // The loading starts at once, before the coroutine runs
        assertTrue(viewModel.uiState.value.isSeeding)

        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSeeding)
        assertEquals(success, viewModel.uiState.value.result)
        assertFalse(viewModel.uiState.value.hasError)
    }

    @Test
    fun aSecondTapWhileLoading_loadsOnlyOnce() = runTest(testDispatcher) {
        var calls = 0
        val viewModel = DemoDataViewModel {
            calls++
            success
        }

        viewModel.loadDemoData()
        viewModel.loadDemoData()
        advanceUntilIdle()

        assertEquals(1, calls)
    }

    @Test
    fun whenTheLoadingFails_theErrorIsShown_withoutCrashing() = runTest(testDispatcher) {
        val viewModel = DemoDataViewModel { throw IllegalStateException("Database is closed") }

        viewModel.loadDemoData()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isSeeding)
        assertTrue(state.hasError)
        assertNull(state.result)
    }

    @Test
    fun tryingAgainAfterAnError_clearsTheError() = runTest(testDispatcher) {
        var fail = true
        val viewModel = DemoDataViewModel {
            if (fail) throw IllegalStateException("Database is closed")
            success
        }

        viewModel.loadDemoData()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hasError)

        fail = false
        viewModel.loadDemoData()

        // The old error disappears as soon as the new try starts
        assertFalse(viewModel.uiState.value.hasError)

        advanceUntilIdle()
        assertEquals(success, viewModel.uiState.value.result)
        assertFalse(viewModel.uiState.value.hasError)
    }

    @Test
    fun loadingAgainAfterASuccess_showsTheNewResult() = runTest(testDispatcher) {
        val second = success.copy(groupsCreated = 0, groupsAlreadyThere = 2)
        val results = ArrayDeque(listOf(success, second))
        val viewModel = DemoDataViewModel { results.removeFirst() }

        viewModel.loadDemoData()
        advanceUntilIdle()
        viewModel.loadDemoData()
        advanceUntilIdle()

        assertEquals(second, viewModel.uiState.value.result)
    }
}
