package id.temankontrol.app.feature.followup

import id.temankontrol.app.core.common.AppResult
import id.temankontrol.app.data.mock.InMemoryDataStore
import id.temankontrol.app.data.mock.InMemoryFollowUpRepository
import id.temankontrol.app.data.mock.MockScenarioManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AllFollowUpsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var scenarioManager: MockScenarioManager
    private lateinit var dataStore: InMemoryDataStore
    private lateinit var followUpRepo: InMemoryFollowUpRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        scenarioManager = MockScenarioManager()
        dataStore = InMemoryDataStore(scenarioManager)
        followUpRepo = InMemoryFollowUpRepository(dataStore, scenarioManager)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun groupsFollowUpsByConsultation_andTogglesCompletion() = runTest(testDispatcher) {
        val viewModel = AllFollowUpsViewModel(followUpRepo)
        val initial = viewModel.uiState.filter { !it.isLoading }.first()

        assertFalse(initial.isLoading)
        assertTrue(initial.totalCount > 0)
        assertTrue(initial.openCount > 0)
        assertTrue(initial.groups.isNotEmpty())
        assertTrue(initial.groups.all { g -> g.items.all { !it.action.isCompleted } })

        val targetId = initial.groups.first().items.first().action.id
        viewModel.toggleCompleted(targetId, true)
        testDispatcher.scheduler.advanceUntilIdle()

        val updated = followUpRepo.get(targetId)
        assertTrue((updated as AppResult.Success).data.isCompleted)

        viewModel.setShowCompleted(true)
        val withCompleted = viewModel.uiState
            .filter { !it.isLoading && it.showCompleted }
            .first()
        assertTrue(withCompleted.groups.flatMap { it.items }.any { it.action.id == targetId && it.action.isCompleted })
    }
}
