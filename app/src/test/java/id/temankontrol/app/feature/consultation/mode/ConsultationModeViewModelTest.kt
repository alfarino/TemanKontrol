package id.temankontrol.app.feature.consultation.mode

import androidx.lifecycle.SavedStateHandle
import id.temankontrol.app.core.common.AppResult
import id.temankontrol.app.data.mock.*
import id.temankontrol.app.data.suggestion.StaticSuggestionCatalog
import id.temankontrol.app.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ConsultationModeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var scenarioManager: MockScenarioManager
    private lateinit var dataStore: InMemoryDataStore
    private lateinit var consultationRepo: InMemoryConsultationRepository
    private lateinit var questionRepo: InMemoryQuestionRepository
    private lateinit var noteRepo: InMemoryNoteRepository
    private lateinit var followUpRepo: InMemoryFollowUpRepository
    private lateinit var attachmentRepo: InMemoryAttachmentRepository
    private lateinit var catalog: StaticSuggestionCatalog

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        scenarioManager = MockScenarioManager()
        dataStore = InMemoryDataStore(scenarioManager)
        consultationRepo = InMemoryConsultationRepository(dataStore, scenarioManager)
        questionRepo = InMemoryQuestionRepository(dataStore, scenarioManager)
        noteRepo = InMemoryNoteRepository(dataStore, scenarioManager)
        followUpRepo = InMemoryFollowUpRepository(dataStore, scenarioManager)
        attachmentRepo = InMemoryAttachmentRepository(dataStore)
        catalog = StaticSuggestionCatalog()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun threeStepMode_defersQuestion_savesInlineNoteAndFollowUp_andMarksCompleted() = runTest(testDispatcher) {
        val cId = (consultationRepo.create(
            ConsultationInput("Kontrol Rutin", Instant.now().plusSeconds(3_600), "Cek tekanan darah")
        ) as AppResult.Success).data
        val qId = (questionRepo.create(cId, QuestionInput("Bagaimana aturan minum obat?")) as AppResult.Success).data

        val vm = ConsultationModeViewModel(
            consultationRepository = consultationRepo,
            questionRepository = questionRepo,
            noteRepository = noteRepo,
            followUpRepository = followUpRepo,
            attachmentRepository = attachmentRepo,
            suggestionCatalog = catalog,
            savedStateHandle = SavedStateHandle(mapOf("consultationId" to cId.value))
        )

        val step0 = vm.uiState.filter { !it.isLoading }.first()
        assertEquals(0, step0.currentStep)
        assertEquals(1, step0.unansweredQuestions.size)

        vm.setStep(1)
        vm.deferQuestionToFollowUp(qId, "Tunggu keputusan dokter")
        testDispatcher.scheduler.advanceUntilIdle()

        val afterDefer = vm.uiState.filter { it.unansweredQuestions.isEmpty() }.first()
        assertEquals(1, afterDefer.followUps.size)

        vm.setStep(2)
        vm.onNoteSummaryChange("Tekanan darah stabil")
        vm.onNoteInstructionChange("Kurangi garam")
        vm.addFollowUp("Kontrol ulang 1 bulan")
        testDispatcher.scheduler.advanceUntilIdle()

        var finishedCalled = false
        vm.finishConsultation { finishedCalled = true }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(finishedCalled)
        val updatedConsultation = consultationRepo.observe(cId).first()
        assertEquals(ConsultationStatus.COMPLETED, updatedConsultation?.status)
        val savedNote = noteRepo.observe(cId).first()
        assertEquals("Tekanan darah stabil", savedNote?.summary)
        val savedFollowUps = followUpRepo.observeByConsultation(cId).first()
        assertEquals(2, savedFollowUps.size)
    }
}
