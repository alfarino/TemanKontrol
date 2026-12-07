package id.temankontrol.app.feature.settings

import id.temankontrol.app.data.mock.InMemoryDataStore
import id.temankontrol.app.data.mock.InMemoryPreferencesRepository
import id.temankontrol.app.data.mock.MockScenarioManager
import id.temankontrol.app.domain.model.AppFontScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var preferencesRepo: InMemoryPreferencesRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val dataStore = InMemoryDataStore(MockScenarioManager())
        preferencesRepo = InMemoryPreferencesRepository(dataStore)
        viewModel = SettingsViewModel(preferencesRepo)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun setAppFontScale_updatesRepositoryAndUiState() = runTest {
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(AppFontScale.NORMAL, viewModel.uiState.value.appFontScale)
        assertEquals(1.0f, viewModel.uiState.value.appFontScale.scaleFactor, 0.001f)

        viewModel.setAppFontScale(AppFontScale.LARGE)
        advanceUntilIdle()
        assertEquals(AppFontScale.LARGE, viewModel.uiState.value.appFontScale)
        assertEquals(AppFontScale.LARGE, preferencesRepo.appFontScale.first())
        assertEquals(1.15f, viewModel.uiState.value.appFontScale.scaleFactor, 0.001f)

        viewModel.setAppFontScale(AppFontScale.EXTRA_LARGE)
        advanceUntilIdle()
        assertEquals(AppFontScale.EXTRA_LARGE, viewModel.uiState.value.appFontScale)
        assertEquals(1.30f, viewModel.uiState.value.appFontScale.scaleFactor, 0.001f)

        collector.cancel()
    }

    @Test
    fun appFontScale_fromNameOrDefault_fallsBackToNormalOnUnknown() {
        assertEquals(AppFontScale.NORMAL, AppFontScale.fromNameOrDefault(null))
        assertEquals(AppFontScale.NORMAL, AppFontScale.fromNameOrDefault("UNKNOWN"))
        assertEquals(AppFontScale.LARGE, AppFontScale.fromNameOrDefault("LARGE"))
        assertEquals(AppFontScale.EXTRA_LARGE, AppFontScale.fromNameOrDefault("EXTRA_LARGE"))
    }
}
