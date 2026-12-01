package id.temankontrol.app.feature.consultation.detail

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
class ConsultationWorkspaceViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var scenarioManager: MockScenarioManager
    private lateinit var dataStore: InMemoryDataStore
    private lateinit var consultationRepo: InMemoryConsultationRepository
    private lateinit var questionRepo: InMemoryQuestionRepository
    private lateinit var noteRepo: InMemoryNoteRepository
    private lateinit var followUpRepo: InMemoryFollowUpRepository
    private lateinit var attachmentRepo: InMemoryAttachmentRepository
    private lateinit var preferencesRepo: InMemoryPreferencesRepository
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
        preferencesRepo = InMemoryPreferencesRepository(dataStore)
        catalog = StaticSuggestionCatalog()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(savedState: SavedStateHandle): ConsultationWorkspaceViewModel =
        ConsultationWorkspaceViewModel(
            consultationRepository = consultationRepo,
            questionRepository = questionRepo,
            noteRepository = noteRepo,
            followUpRepository = followUpRepo,
            attachmentRepository = attachmentRepo,
            preferencesRepository = preferencesRepo,
            suggestionCatalog = catalog,
            savedStateHandle = savedState
        )

    @Test
    fun newConsultation_saveStepOne_createsAndUnlocksStepTwo() = runTest(testDispatcher) {
        val vm = createViewModel(SavedStateHandle())
        val initial = vm.uiState.filter { !it.isLoading }.first()
        assertTrue(initial.isNewConsultation)

        vm.onTitleChange("Kontrol Jantung")
        vm.onReasonChange("Evaluasi tekanan darah")
        var createdId: String? = null
        vm.saveStepOne(onSaved = { createdId = it })
        testDispatcher.scheduler.advanceUntilIdle()

        assertNotNull(createdId)
        val after = vm.uiState.filter { !it.isNewConsultation && it.consultation != null }.first()
        assertEquals("Kontrol Jantung", after.consultation?.title)

        // Inline question editor works directly on Step 2
        vm.questionEditor.openAddDialog()
        vm.questionEditor.applyStarterChip("Bagaimana")
        vm.questionEditor.setInputText("Bagaimana target tekanan darah saya?")
        vm.questionEditor.saveQuestion()
        testDispatcher.scheduler.advanceUntilIdle()

        val withQ = vm.uiState.filter { it.questions.isNotEmpty() }.first()
        assertEquals(1, withQ.questions.size)
        assertEquals(1, withQ.unansweredQuestions.size)
    }

    @Test
    fun deferQuestionToFollowUp_andUndo_updatesFollowUpAndQuestionCleanly() = runTest(testDispatcher) {
        val cId = (consultationRepo.create(
            ConsultationInput("Kontrol Gula", Instant.now().plusSeconds(86_400), "Cek HbA1c")
        ) as AppResult.Success).data
        val qId = (questionRepo.create(cId, QuestionInput("Apakah dosis insulin perlu disesuaikan?")) as AppResult.Success).data

        val vm = createViewModel(SavedStateHandle(mapOf("id" to cId.value)))
        val before = vm.uiState.filter { !it.isLoading && it.questions.size == 1 }.first()
        assertEquals(1, before.unansweredQuestions.size)

        var token: UndoDeferToken? = null
        vm.deferQuestionToFollowUp(qId, "Perlu hasil lab") { token = it }
        testDispatcher.scheduler.advanceUntilIdle()

        assertNotNull(token)
        val afterDefer = vm.uiState.filter { it.deferredQuestionsCount == 1 }.first()
        assertEquals(0, afterDefer.unansweredQuestions.size)
        assertEquals(1, afterDefer.followUps.size)
        assertTrue(afterDefer.followUps.first().text.contains("Perlu hasil lab"))
        assertTrue(afterDefer.questions.first().isDeferredToFollowUp())

        // Undo restores original state
        vm.undoDeferQuestion(token!!)
        testDispatcher.scheduler.advanceUntilIdle()
        val afterUndo = vm.uiState.filter { it.followUps.isEmpty() && it.unansweredQuestions.size == 1 }.first()
        assertEquals(0, afterUndo.deferredQuestionsCount)
    }

    @Test
    fun followUpConsultation_prefillsDescriptionAndCarriesOverUnansweredAndDeferredQuestions() = runTest(testDispatcher) {
        val srcId = (consultationRepo.create(
            ConsultationInput(
                title = "Kontrol Hipertensi",
                appointmentAt = Instant.now().plusSeconds(86_400),
                reason = "Evaluasi awal",
                facilityName = "RS Unand",
                providerName = "dr. Budi"
            )
        ) as AppResult.Success).data
        val qUnanswered = (questionRepo.create(srcId, QuestionInput("Bagaimana efek samping obat?")) as AppResult.Success).data
        val qDeferred = (questionRepo.create(srcId, QuestionInput("Apa hasil cek fungsi ginjal?")) as AppResult.Success).data
        questionRepo.updateAnswer(qDeferred, buildDeferredAnswer("Perlu hasil lab"))
        questionRepo.setDiscussed(qDeferred, true)
        followUpRepo.create(srcId, FollowUpInput("Bawa hasil lab darah"))

        val vm = createViewModel(SavedStateHandle(mapOf("sourceConsultationId" to srcId.value)))
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.filter { it.form.sourceConsultationTitle == "Kontrol Hipertensi" }.first()
        assertEquals("Kontrol Hipertensi · Lanjutan", state.form.title)
        assertTrue(state.form.reason.startsWith("Rencana Tindak Lanjut dari Kunjungan Kontrol Hipertensi"))
        assertTrue(state.form.reason.contains("Bawa hasil lab darah"))
        assertEquals("RS Unand", state.form.facilityName)
        assertEquals("dr. Budi", state.form.providerName)

        var newId: String? = null
        vm.saveStepOne(onSaved = { newId = it })
        testDispatcher.scheduler.advanceUntilIdle()
        assertNotNull(newId)

        val carried = questionRepo.observeByConsultation(ConsultationId(newId!!)).first()
        assertEquals(2, carried.size)
        assertTrue(carried.any { it.text == "Bagaimana efek samping obat?" })
        assertTrue(carried.any { it.text == "Apa hasil cek fungsi ginjal?" })
        assertNotNull(qUnanswered)
    }
}
