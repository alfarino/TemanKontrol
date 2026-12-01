package id.temankontrol.app.feature.consultation.mode

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.temankontrol.app.core.common.AppResult
import id.temankontrol.app.domain.model.*
import id.temankontrol.app.domain.repository.*
import id.temankontrol.app.feature.question.QuestionEditorController
import id.temankontrol.app.feature.question.QuestionEditorState
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

data class ConsultationModeUiState(
    val consultation: Consultation? = null,
    val questions: List<Question> = emptyList(),
    val questionEditor: QuestionEditorState = QuestionEditorState(),
    val attachmentsByQuestion: Map<String, List<Attachment>> = emptyMap(),
    val additionalNoteAttachments: List<Attachment> = emptyList(),
    val followUps: List<FollowUpAction> = emptyList(),
    val currentStep: Int = 0,
    val currentIndex: Int = 0,
    val isLoading: Boolean = true,
    val draftAnswer: String = "",
    val noteSummary: String = "",
    val noteInstruction: String = "",
    val noteAdditional: String = "",
    val isNoteDirty: Boolean = false
) {
    val currentQuestion: Question? get() = questions.getOrNull(currentIndex)
    val discussedCount: Int get() = questions.count { it.isDiscussed }
    val unansweredQuestions: List<Question> get() = questions.filter { !it.isDiscussed }
}

@HiltViewModel
class ConsultationModeViewModel @Inject constructor(
    private val consultationRepository: ConsultationRepository,
    private val questionRepository: QuestionRepository,
    private val noteRepository: NoteRepository,
    private val followUpRepository: FollowUpRepository,
    private val attachmentRepository: AttachmentRepository,
    suggestionCatalog: SuggestionCatalog,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val consultationIdString: String = checkNotNull(savedStateHandle["consultationId"])
    private val consultationId = ConsultationId(consultationIdString)

    private val _step = MutableStateFlow(0)
    private val _index = MutableStateFlow(0)
    private val _draftAnswers = MutableStateFlow<Map<String, String>>(emptyMap())

    private data class NoteDraft(
        val summary: String = "",
        val instruction: String = "",
        val additional: String = "",
        val isDirty: Boolean = false
    )

    private val _noteDraft = MutableStateFlow(NoteDraft())
    private var noteHydrated = false

    val questionEditor = QuestionEditorController(
        questionRepository = questionRepository,
        suggestionCatalog = suggestionCatalog,
        scope = viewModelScope,
        consultationIdProvider = { consultationId }
    )

    private data class ModeRecords(
        val consultation: Consultation?,
        val questions: List<Question>,
        val attachments: List<Attachment>,
        val note: ConsultationNote?,
        val followUps: List<FollowUpAction>
    )

    private val recordsFlow: Flow<ModeRecords> = combine(
        consultationRepository.observe(consultationId),
        questionRepository.observeByConsultation(consultationId),
        attachmentRepository.observeByConsultation(consultationId),
        noteRepository.observe(consultationId),
        followUpRepository.observeByConsultation(consultationId)
    ) { consultation, questions, attachments, note, followUps ->
        if (!noteHydrated && note != null) {
            noteHydrated = true
            _noteDraft.value = NoteDraft(
                summary = note.summary.orEmpty(),
                instruction = note.providerInstruction.orEmpty(),
                additional = note.additionalNotes.orEmpty(),
                isDirty = false
            )
        }
        ModeRecords(consultation, questions, attachments, note, followUps)
    }

    val uiState: StateFlow<ConsultationModeUiState> = combine(
        recordsFlow,
        _step,
        _index,
        _draftAnswers,
        _noteDraft,
        questionEditor.state
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val records = values[0] as ModeRecords
        val step = values[1] as Int
        val index = values[2] as Int
        @Suppress("UNCHECKED_CAST")
        val drafts = values[3] as Map<String, String>
        val noteDraft = values[4] as NoteDraft
        val editor = values[5] as QuestionEditorState

        val orderedQuestions = records.questions.sortedWith(
            compareByDescending<Question> { it.isPriority }.thenBy { it.createdAt }
        )
        val safeIndex = if (orderedQuestions.isEmpty()) 0 else index.coerceIn(0, orderedQuestions.lastIndex)
        val currentQ = orderedQuestions.getOrNull(safeIndex)
        val byQuestion = records.attachments
            .filter { it.target == AttachmentTarget.QUESTION && it.questionId != null }
            .groupBy { it.questionId!! }
        val extraNoteAtts = records.attachments.filter { it.target == AttachmentTarget.ADDITIONAL_NOTE }

        ConsultationModeUiState(
            consultation = records.consultation,
            questions = orderedQuestions,
            questionEditor = editor,
            attachmentsByQuestion = byQuestion,
            additionalNoteAttachments = extraNoteAtts,
            followUps = records.followUps,
            currentStep = step,
            currentIndex = safeIndex,
            isLoading = false,
            draftAnswer = currentQ?.let { drafts[it.id] ?: it.answer.orEmpty() } ?: "",
            noteSummary = noteDraft.summary,
            noteInstruction = noteDraft.instruction,
            noteAdditional = noteDraft.additional,
            isNoteDirty = noteDraft.isDirty
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ConsultationModeUiState(isLoading = true)
    )

    fun setStep(step: Int) {
        uiState.value.currentQuestion?.let { saveCurrentAnswer(it.id) }
        _step.value = step.coerceIn(0, 2)
    }

    fun onAnswerDraftChange(questionId: String, text: String) {
        val next = _draftAnswers.value.toMutableMap()
        next[questionId] = text
        _draftAnswers.value = next
    }

    fun saveCurrentAnswer(questionId: String) {
        val answerText = _draftAnswers.value[questionId] ?: return
        viewModelScope.launch {
            val cleaned = answerText.trim().ifBlank { null }
            questionRepository.updateAnswer(questionId, cleaned)
            if (cleaned != null) {
                questionRepository.setDiscussed(questionId, true)
            }
        }
    }

    fun toggleDiscussed(questionId: String, discussed: Boolean) {
        viewModelScope.launch {
            questionRepository.setDiscussed(questionId, discussed)
        }
    }

    fun nextQuestion(onNeedUnansweredCheck: () -> Unit = {}) {
        val state = uiState.value
        state.currentQuestion?.let { saveCurrentAnswer(it.id) }
        if (state.currentIndex < state.questions.lastIndex) {
            _index.value = state.currentIndex + 1
        } else {
            if (state.unansweredQuestions.isNotEmpty()) {
                onNeedUnansweredCheck()
            } else {
                _step.value = 2
            }
        }
    }

    fun previousQuestion() {
        val state = uiState.value
        state.currentQuestion?.let { saveCurrentAnswer(it.id) }
        if (state.currentIndex > 0) {
            _index.value = state.currentIndex - 1
        } else {
            _step.value = 0
        }
    }

    fun jumpToFirstUnanswered() {
        val idx = uiState.value.questions.indexOfFirst { !it.isDiscussed }
        if (idx >= 0) {
            _index.value = idx
        }
        _step.value = 1
    }

    fun deferQuestionToFollowUp(
        questionId: String,
        reason: String?,
        onResult: (UndoDeferToken?) -> Unit = {}
    ) {
        viewModelScope.launch {
            val qResult = questionRepository.get(questionId)
            val question = (qResult as? AppResult.Success)?.data ?: run {
                onResult(null)
                return@launch
            }
            val followUpText = buildDeferredFollowUpText(question.text, reason)
            val createResult = followUpRepository.create(consultationId, FollowUpInput(text = followUpText))
            val followUpId = (createResult as? AppResult.Success)?.data ?: run {
                onResult(null)
                return@launch
            }
            val deferredAnswer = buildDeferredAnswer(reason)
            questionRepository.updateAnswer(question.id, deferredAnswer)
            questionRepository.setDiscussed(question.id, true)
            val next = _draftAnswers.value.toMutableMap()
            next[question.id] = deferredAnswer
            _draftAnswers.value = next
            onResult(
                UndoDeferToken(
                    questionId = question.id,
                    followUpId = followUpId,
                    previousDiscussed = question.isDiscussed,
                    previousAnswer = question.answer
                )
            )
        }
    }

    fun undoDeferQuestion(token: UndoDeferToken) {
        viewModelScope.launch {
            followUpRepository.delete(token.followUpId)
            questionRepository.updateAnswer(token.questionId, token.previousAnswer)
            questionRepository.setDiscussed(token.questionId, token.previousDiscussed)
            val next = _draftAnswers.value.toMutableMap()
            next[token.questionId] = token.previousAnswer.orEmpty()
            _draftAnswers.value = next
        }
    }

    fun deferAllUnansweredToFollowUp(onDone: (Int) -> Unit = {}) {
        val targets = uiState.value.unansweredQuestions
        if (targets.isEmpty()) {
            onDone(0)
            return
        }
        viewModelScope.launch {
            var count = 0
            for (q in targets) {
                val text = buildDeferredFollowUpText(q.text, null)
                if (followUpRepository.create(consultationId, FollowUpInput(text = text)) is AppResult.Success) {
                    val ans = buildDeferredAnswer(null)
                    questionRepository.updateAnswer(q.id, ans)
                    questionRepository.setDiscussed(q.id, true)
                    count++
                }
            }
            onDone(count)
        }
    }

    fun onNoteSummaryChange(value: String) {
        _noteDraft.value = _noteDraft.value.copy(summary = value, isDirty = true)
    }

    fun onNoteInstructionChange(value: String) {
        _noteDraft.value = _noteDraft.value.copy(instruction = value, isDirty = true)
    }

    fun onNoteAdditionalChange(value: String) {
        _noteDraft.value = _noteDraft.value.copy(additional = value, isDirty = true)
    }

    fun saveInlineNote(onSaved: () -> Unit = {}) {
        val draft = _noteDraft.value
        val input = NoteInput(
            summary = draft.summary.trim().ifBlank { null },
            providerInstruction = draft.instruction.trim().ifBlank { null },
            additionalNotes = draft.additional.trim().ifBlank { null }
        )
        if (input.summary == null && input.providerInstruction == null && input.additionalNotes == null) {
            return
        }
        viewModelScope.launch {
            if (noteRepository.upsert(consultationId, input) is AppResult.Success) {
                noteHydrated = true
                _noteDraft.value = _noteDraft.value.copy(isDirty = false)
                onSaved()
            }
        }
    }

    fun addFollowUp(text: String, onDone: (Boolean) -> Unit = {}) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val ok = followUpRepository.create(consultationId, FollowUpInput(text = clean)) is AppResult.Success
            onDone(ok)
        }
    }

    fun toggleFollowUp(actionId: String, completed: Boolean) {
        viewModelScope.launch {
            followUpRepository.setCompleted(actionId, completed)
        }
    }

    fun deleteFollowUp(actionId: String) {
        viewModelScope.launch {
            followUpRepository.delete(actionId)
        }
    }

    fun addPhoto(questionId: String?, target: AttachmentTarget, caption: String?, uriString: String?) {
        viewModelScope.launch {
            val fileObj = uriString?.let { android.net.Uri.parse(it).path }?.let { File(it) }
            val fileName = fileObj?.name ?: "mode_foto_${UUID.randomUUID().toString().take(6)}.jpg"
            val sizeBytes = fileObj?.takeIf { it.exists() }?.length() ?: 320_000L
            attachmentRepository.addAttachment(
                consultationId = consultationId,
                questionId = questionId,
                target = target,
                kind = AttachmentKind.PHOTO,
                fileName = fileName,
                mimeType = "image/jpeg",
                sizeBytes = sizeBytes,
                caption = caption,
                uriString = uriString
            )
        }
    }

    fun addVoiceNote(questionId: String?, target: AttachmentTarget, durationMs: Long, caption: String?, uriString: String?) {
        viewModelScope.launch {
            val fileObj = uriString?.let { android.net.Uri.parse(it).path }?.let { File(it) }
            val fileName = fileObj?.name ?: "mode_vn_${UUID.randomUUID().toString().take(6)}.m4a"
            val sizeBytes = fileObj?.takeIf { it.exists() }?.length() ?: (durationMs / 1000L).coerceAtLeast(1L) * 4_000L
            attachmentRepository.addAttachment(
                consultationId = consultationId,
                questionId = questionId,
                target = target,
                kind = AttachmentKind.VOICE,
                fileName = fileName,
                mimeType = "audio/mp4",
                sizeBytes = sizeBytes,
                durationMs = durationMs,
                caption = caption,
                uriString = uriString
            )
        }
    }

    fun deleteAttachment(attachment: Attachment) {
        viewModelScope.launch {
            attachmentRepository.delete(attachment.id)
        }
    }

    fun updateAttachmentCaption(attachmentId: String, caption: String?) {
        viewModelScope.launch {
            attachmentRepository.updateCaption(attachmentId, caption)
        }
    }

    fun finishConsultation(onDone: () -> Unit) {
        val draft = _noteDraft.value
        val currentQ = uiState.value.currentQuestion
        viewModelScope.launch {
            currentQ?.let { q ->
                _draftAnswers.value[q.id]?.let { ans ->
                    val cleaned = ans.trim().ifBlank { null }
                    questionRepository.updateAnswer(q.id, cleaned)
                    if (cleaned != null) questionRepository.setDiscussed(q.id, true)
                }
            }
            if (draft.isDirty) {
                val input = NoteInput(
                    summary = draft.summary.trim().ifBlank { null },
                    providerInstruction = draft.instruction.trim().ifBlank { null },
                    additionalNotes = draft.additional.trim().ifBlank { null }
                )
                if (input.summary != null || input.providerInstruction != null || input.additionalNotes != null) {
                    noteRepository.upsert(consultationId, input)
                }
            }
            consultationRepository.setStatus(consultationId, ConsultationStatus.COMPLETED)
            onDone()
        }
    }
}
