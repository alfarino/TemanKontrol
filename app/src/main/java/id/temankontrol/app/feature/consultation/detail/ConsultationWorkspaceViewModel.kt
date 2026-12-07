package id.temankontrol.app.feature.consultation.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.temankontrol.app.core.common.AppError
import id.temankontrol.app.core.common.AppResult
import id.temankontrol.app.domain.model.*
import id.temankontrol.app.domain.repository.*
import id.temankontrol.app.domain.validation.Validation
import id.temankontrol.app.feature.question.QuestionEditorController
import id.temankontrol.app.feature.question.QuestionEditorState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject

data class WorkspaceFormState(
    val title: String = "",
    val reason: String = "",
    val facilityName: String = "",
    val providerName: String = "",
    val appointmentDate: LocalDate = LocalDate.now().plusDays(1),
    val appointmentTime: LocalTime = LocalTime.of(9, 0),
    val titleError: String? = null,
    val reasonError: String? = null,
    val facilityError: String? = null,
    val providerError: String? = null,
    val isPastDate: Boolean = false,
    val isDirty: Boolean = false,
    val isSubmitting: Boolean = false,
    val sourceConsultationId: String? = null,
    val sourceConsultationTitle: String? = null
)

data class ConsultationWorkspaceUiState(
    val isCreationFlow: Boolean = true,
    val activeConsultationId: String? = null,
    val consultation: Consultation? = null,
    val form: WorkspaceFormState = WorkspaceFormState(),
    val questions: List<Question> = emptyList(),
    val questionEditor: QuestionEditorState = QuestionEditorState(),
    val note: ConsultationNote? = null,
    val followUps: List<FollowUpAction> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val otherScheduledConsultations: List<ConsultationSummary> = emptyList(),
    val reminderSummaryText: String = "Pengingat aktif",
    val childCounts: ChildCounts = ChildCounts(0, false, 0),
    val isLoading: Boolean = true,
    val isNotFound: Boolean = false
) {
    val isNewConsultation: Boolean get() = isCreationFlow

    val attachmentsByQuestion: Map<String, List<Attachment>>
        get() = attachments.filter { it.target == AttachmentTarget.QUESTION && it.questionId != null }
            .groupBy { it.questionId!! }

    val additionalNoteAttachments: List<Attachment>
        get() = attachments.filter { it.target == AttachmentTarget.ADDITIONAL_NOTE }

    /** Questions still needing discussion (neither answered nor deferred to follow-up). */
    val unansweredQuestions: List<Question>
        get() = questions.filter { !it.isDiscussed }

    val deferredQuestionsCount: Int
        get() = questions.count { it.isDeferredToFollowUp() }

    val answeredQuestionsCount: Int
        get() = questions.count { it.isDiscussed && !it.isDeferredToFollowUp() }

    /** Questions eligible to carry over to a future visit (unanswered or deferred). */
    val carryOverEligibleQuestions: List<Question>
        get() = questions.filter { !it.isDiscussed || it.isDeferredToFollowUp() }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ConsultationWorkspaceViewModel @Inject constructor(
    private val consultationRepository: ConsultationRepository,
    private val questionRepository: QuestionRepository,
    private val noteRepository: NoteRepository,
    private val followUpRepository: FollowUpRepository,
    private val attachmentRepository: AttachmentRepository,
    private val preferencesRepository: PreferencesRepository,
    suggestionCatalog: SuggestionCatalog,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val initialId: String? = savedStateHandle.get<String>("id")?.takeIf { it.isNotBlank() }
    val isCreationFlow: Boolean = initialId == null

    private val sourceConsultationId: String? = savedStateHandle.get<String>("sourceConsultationId")?.takeIf { it.isNotBlank() }
    private val prefillTitle: String? = savedStateHandle["prefillTitle"]
    private val prefillReason: String? = savedStateHandle["prefillReason"]
    private val prefillFacility: String? = savedStateHandle["prefillFacility"]
    private val prefillProvider: String? = savedStateHandle["prefillProvider"]
    private val prefillDueDateIso: String? = savedStateHandle["prefillDueDateIso"]
    private val prefillTimeIso: String? = savedStateHandle["prefillTimeIso"]

    private val _activeId = MutableStateFlow(initialId)
    private val _form = MutableStateFlow(WorkspaceFormState(sourceConsultationId = sourceConsultationId))
    private val _draftQuestions = MutableStateFlow<List<Question>>(emptyList())
    private var formHydratedForId: String? = null

    val questionEditor = QuestionEditorController(
        questionRepository = questionRepository,
        suggestionCatalog = suggestionCatalog,
        scope = viewModelScope,
        consultationIdProvider = { _activeId.value?.let(::ConsultationId) },
        onSaveOverride = if (isCreationFlow) { editing, input ->
            saveDraftQuestion(editing, input)
        } else null
    )

    private data class ObservedRecords(
        val consultation: Consultation?,
        val questions: List<Question>,
        val note: ConsultationNote?,
        val followUps: List<FollowUpAction>,
        val attachments: List<Attachment>,
        val otherScheduled: List<ConsultationSummary>,
        val loaded: Boolean
    )

    private val observedRecords: Flow<ObservedRecords> = _activeId.flatMapLatest { idStr ->
        if (idStr == null) {
            flowOf(
                ObservedRecords(
                    consultation = null,
                    questions = emptyList(),
                    note = null,
                    followUps = emptyList(),
                    attachments = emptyList(),
                    otherScheduled = emptyList(),
                    loaded = true
                )
            )
        } else {
            val cid = ConsultationId(idStr)
            combine(
                consultationRepository.observe(cid),
                questionRepository.observeByConsultation(cid),
                noteRepository.observe(cid),
                followUpRepository.observeByConsultation(cid),
                attachmentRepository.observeByConsultation(cid),
                consultationRepository.observeHistory(StatusFilter.SCHEDULED)
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val consultation = values[0] as Consultation?
                @Suppress("UNCHECKED_CAST")
                val questions = values[1] as List<Question>
                @Suppress("UNCHECKED_CAST")
                val note = values[2] as ConsultationNote?
                @Suppress("UNCHECKED_CAST")
                val followUps = values[3] as List<FollowUpAction>
                @Suppress("UNCHECKED_CAST")
                val attachments = values[4] as List<Attachment>
                @Suppress("UNCHECKED_CAST")
                val scheduled = values[5] as List<ConsultationSummary>

                if (consultation != null && formHydratedForId != idStr) {
                    formHydratedForId = idStr
                    val zoned = consultation.appointmentAt.atZone(ZoneId.systemDefault())
                    val date = zoned.toLocalDate()
                    _form.value = WorkspaceFormState(
                        title = consultation.title,
                        reason = consultation.reason,
                        facilityName = consultation.facilityName.orEmpty(),
                        providerName = consultation.providerName.orEmpty(),
                        appointmentDate = date,
                        appointmentTime = zoned.toLocalTime(),
                        isPastDate = date.isBefore(LocalDate.now()),
                        isDirty = false,
                        sourceConsultationId = _form.value.sourceConsultationId,
                        sourceConsultationTitle = _form.value.sourceConsultationTitle
                    )
                }

                ObservedRecords(
                    consultation = consultation,
                    questions = questions,
                    note = note,
                    followUps = followUps,
                    attachments = attachments,
                    otherScheduled = scheduled.filter { it.id != cid },
                    loaded = true
                )
            }
        }
    }

    val uiState: StateFlow<ConsultationWorkspaceUiState> = combine(
        _activeId,
        observedRecords,
        _form,
        _draftQuestions,
        questionEditor.state,
        preferencesRepository.reminderSettings
    ) { values ->
        val activeId = values[0] as String?
        val records = values[1] as ObservedRecords
        val form = values[2] as WorkspaceFormState
        @Suppress("UNCHECKED_CAST")
        val draftQuestions = values[3] as List<Question>
        val editorState = values[4] as QuestionEditorState
        val reminderSettings = values[5] as ReminderSettings

        val effectiveQuestions = if (isCreationFlow) draftQuestions else records.questions
        val isNotFound = !isCreationFlow && activeId != null && records.loaded && records.consultation == null

        ConsultationWorkspaceUiState(
            isCreationFlow = isCreationFlow,
            activeConsultationId = activeId,
            consultation = records.consultation,
            form = form,
            questions = effectiveQuestions,
            questionEditor = editorState,
            note = records.note,
            followUps = records.followUps,
            attachments = records.attachments,
            otherScheduledConsultations = records.otherScheduled,
            reminderSummaryText = formatReminderSummary(reminderSettings),
            childCounts = ChildCounts(
                questionCount = effectiveQuestions.size,
                hasNote = records.note != null && records.note.isNotEmpty(),
                actionCount = records.followUps.size
            ),
            isLoading = !records.loaded,
            isNotFound = isNotFound
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ConsultationWorkspaceUiState(
            isCreationFlow = isCreationFlow,
            activeConsultationId = initialId,
            isLoading = !isCreationFlow
        )
    )

    init {
        if (isCreationFlow) {
            hydratePrefillForNewConsultation()
        }
    }

    private fun hydratePrefillForNewConsultation() {
        val parsedDate = prefillDueDateIso
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val parsedTime = prefillTimeIso
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

        val hasDirectPrefill = listOf(
            prefillTitle, prefillReason, prefillFacility, prefillProvider, prefillDueDateIso, prefillTimeIso
        ).any { !it.isNullOrBlank() }

        if (hasDirectPrefill) {
            val targetDate = parsedDate ?: LocalDate.now().plusDays(1)
            _form.value = _form.value.copy(
                title = prefillTitle?.trim()?.take(Validation.MAX_CONSULTATION_TITLE_LENGTH).orEmpty(),
                reason = prefillReason?.trim()?.take(Validation.MAX_CONSULTATION_REASON_LENGTH).orEmpty(),
                facilityName = prefillFacility?.trim()?.take(Validation.MAX_OPTIONAL_FIELD_LENGTH).orEmpty(),
                providerName = prefillProvider?.trim()?.take(Validation.MAX_OPTIONAL_FIELD_LENGTH).orEmpty(),
                appointmentDate = targetDate,
                appointmentTime = parsedTime ?: LocalTime.of(9, 0),
                isPastDate = targetDate.isBefore(LocalDate.now()),
                isDirty = false
            )
        }

        if (sourceConsultationId != null) {
            viewModelScope.launch {
                val srcId = ConsultationId(sourceConsultationId)
                val source = consultationRepository.observe(srcId).firstOrNull() ?: return@launch
                val sourceFollowUps = followUpRepository.observeByConsultation(srcId).firstOrNull().orEmpty()
                val sourceQuestions = questionRepository.observeByConsultation(srcId).firstOrNull().orEmpty()
                val openFollowUpTexts = sourceFollowUps.filter { !it.isCompleted }.map { it.text }
                val sourceZoned = source.appointmentAt.atZone(ZoneId.systemDefault())

                val cur = _form.value
                val computedTitle = cur.title.ifBlank {
                    buildFollowUpConsultationTitle(source.title, prefillTitle)
                }
                val computedReason = if (!prefillReason.isNullOrBlank()) {
                    prefillReason.trim().take(Validation.MAX_CONSULTATION_REASON_LENGTH)
                } else {
                    buildFollowUpConsultationDescription(source.title, openFollowUpTexts)
                }
                val computedFacility = cur.facilityName.ifBlank { source.facilityName.orEmpty() }
                val computedProvider = cur.providerName.ifBlank { source.providerName.orEmpty() }
                val computedDate = parsedDate ?: LocalDate.now().plusDays(1)
                val computedTime = parsedTime ?: sourceZoned.toLocalTime()

                _form.value = cur.copy(
                    title = computedTitle,
                    reason = computedReason,
                    facilityName = computedFacility,
                    providerName = computedProvider,
                    appointmentDate = computedDate,
                    appointmentTime = computedTime,
                    isPastDate = computedDate.isBefore(LocalDate.now()),
                    sourceConsultationId = sourceConsultationId,
                    sourceConsultationTitle = source.title,
                    isDirty = false
                )

                // Pre-load unanswered & deferred questions into Step 2 draft list cleanly
                val now = Instant.now()
                val seen = mutableSetOf<String>()
                val preloadedDrafts = sourceQuestions
                    .filter { !it.isDiscussed || it.isDeferredToFollowUp() }
                    .filter { seen.add(Validation.normalizeQuestionForDuplicateCheck(it.text)) }
                    .map { q ->
                        Question(
                            id = "draft-${UUID.randomUUID().toString().take(8)}",
                            consultationId = ConsultationId("draft"),
                            text = q.text,
                            isPriority = q.isPriority,
                            isDiscussed = false,
                            createdAt = now,
                            updatedAt = now,
                            answer = null
                        )
                    }
                    .sortedWith(compareByDescending<Question> { it.isPriority }.thenBy { it.createdAt })

                if (preloadedDrafts.isNotEmpty() && _draftQuestions.value.isEmpty()) {
                    _draftQuestions.value = preloadedDrafts
                }
            }
        }
    }

    private fun saveDraftQuestion(editing: Question?, input: QuestionInput): AppResult<Unit> {
        val textRes = Validation.validateQuestionText(input.text)
        if (textRes is AppResult.Failure) return textRes
        val cleanText = (textRes as AppResult.Success).data

        val ansRes = Validation.validateAnswerText(input.answer)
        if (ansRes is AppResult.Failure) return ansRes
        val cleanAnswer = (ansRes as AppResult.Success).data

        val norm = Validation.normalizeQuestionForDuplicateCheck(cleanText)

        val current = _draftQuestions.value
        val duplicate = current.any { q ->
            q.id != editing?.id && Validation.normalizeQuestionForDuplicateCheck(q.text) == norm
        }
        if (duplicate) {
            return AppResult.Failure(AppError.Duplicate)
        }

        val now = Instant.now()
        val updatedList = if (editing == null) {
            current + Question(
                id = "draft-${UUID.randomUUID().toString().take(8)}",
                consultationId = ConsultationId("draft"),
                text = cleanText,
                isPriority = input.isPriority,
                isDiscussed = false,
                createdAt = now,
                updatedAt = now,
                answer = cleanAnswer
            )
        } else {
            current.map { q ->
                if (q.id == editing.id) {
                    q.copy(
                        text = cleanText,
                        isPriority = input.isPriority,
                        answer = cleanAnswer,
                        updatedAt = now
                    )
                } else q
            }
        }.sortedWith(compareByDescending<Question> { it.isPriority }.thenBy { it.createdAt })

        _draftQuestions.value = updatedList
        _form.value = _form.value.copy(isDirty = true)
        return AppResult.Success(Unit)
    }

    fun onTitleChange(value: String) {
        _form.value = _form.value.copy(title = value, titleError = null, isDirty = true)
    }

    fun onReasonChange(value: String) {
        _form.value = _form.value.copy(reason = value, reasonError = null, isDirty = true)
    }

    fun onFacilityChange(value: String) {
        _form.value = _form.value.copy(facilityName = value, facilityError = null, isDirty = true)
    }

    fun onProviderChange(value: String) {
        _form.value = _form.value.copy(providerName = value, providerError = null, isDirty = true)
    }

    fun onDateChange(date: LocalDate) {
        _form.value = _form.value.copy(
            appointmentDate = date,
            isPastDate = date.isBefore(LocalDate.now()),
            isDirty = true
        )
    }

    fun onTimeChange(time: LocalTime) {
        _form.value = _form.value.copy(appointmentTime = time, isDirty = true)
    }

    private fun buildValidatedInput(): ConsultationInput? {
        val form = _form.value
        val instant = form.appointmentDate
            .atTime(form.appointmentTime)
            .atZone(ZoneId.systemDefault())
            .toInstant()

        val input = ConsultationInput(
            title = form.title,
            appointmentAt = instant,
            reason = form.reason,
            facilityName = form.facilityName.ifBlank { null },
            providerName = form.providerName.ifBlank { null }
        )

        val validation = Validation.validateConsultationInput(input)
        if (validation is AppResult.Failure) {
            when (val err = validation.error) {
                is AppError.Validation -> {
                    when (err.field) {
                        "title" -> _form.value = form.copy(titleError = err.message)
                        "reason" -> _form.value = form.copy(reasonError = err.message)
                        "facilityName" -> _form.value = form.copy(facilityError = err.message)
                        "providerName" -> _form.value = form.copy(providerError = err.message)
                    }
                }
                else -> Unit
            }
            return null
        }
        return (validation as AppResult.Success).data
    }

    /** Validates Step 1 form without writing to the database (used in Creation Flow). */
    fun validateStepOne(): Boolean = buildValidatedInput() != null

    /** Commits a brand-new consultation + all draft questions atomically, then calls [onSaved]. */
    fun commitNewConsultation(onSaved: (String) -> Unit, onError: (String) -> Unit = {}) {
        val form = _form.value
        if (form.isSubmitting) return
        val input = buildValidatedInput() ?: run {
            onError("Lengkapi data kunjungan di Tahap 1 terlebih dahulu.")
            return
        }

        _form.value = form.copy(isSubmitting = true)
        val pendingQuestions = _draftQuestions.value

        viewModelScope.launch {
            when (val result = consultationRepository.create(input)) {
                is AppResult.Success -> {
                    val newId = result.data
                    pendingQuestions.forEach { q ->
                        questionRepository.create(
                            newId,
                            QuestionInput(text = q.text, isPriority = q.isPriority, answer = q.answer)
                        )
                    }
                    _form.value = _form.value.copy(isSubmitting = false, isDirty = false)
                    onSaved(newId.value)
                }
                is AppResult.Failure -> {
                    _form.value = _form.value.copy(isSubmitting = false)
                    onError("Gagal menyimpan kunjungan.")
                }
            }
        }
    }

    /** Updates an existing saved consultation's Step 1 metadata. */
    fun saveStepOne(onSaved: (String) -> Unit, onError: (String) -> Unit = {}) {
        if (isCreationFlow) {
            if (validateStepOne()) onSaved("")
            return
        }
        val form = _form.value
        if (form.isSubmitting) return
        val existingId = _activeId.value ?: return
        val input = buildValidatedInput() ?: return

        _form.value = form.copy(isSubmitting = true)
        viewModelScope.launch {
            when (consultationRepository.update(ConsultationId(existingId), input)) {
                is AppResult.Success -> {
                    _form.value = _form.value.copy(isSubmitting = false, isDirty = false)
                    onSaved(existingId)
                }
                is AppResult.Failure -> {
                    _form.value = _form.value.copy(isSubmitting = false)
                    onError("Gagal memperbarui kunjungan.")
                }
            }
        }
    }

    fun setStatus(status: ConsultationStatus) {
        val id = _activeId.value ?: return
        viewModelScope.launch {
            consultationRepository.setStatus(ConsultationId(id), status)
        }
    }

    fun toggleQuestionDiscussed(questionId: String, discussed: Boolean) {
        if (isCreationFlow) return
        viewModelScope.launch {
            questionRepository.setDiscussed(questionId, discussed)
        }
    }

    fun saveInlineAnswer(questionId: String, answer: String?) {
        if (isCreationFlow) return
        viewModelScope.launch {
            val cleaned = answer?.trim()?.ifBlank { null }
            questionRepository.updateAnswer(questionId, cleaned)
            if (cleaned != null) {
                questionRepository.setDiscussed(questionId, true)
            }
        }
    }

    fun deleteQuestion(questionId: String) {
        if (isCreationFlow) {
            _draftQuestions.value = _draftQuestions.value.filterNot { it.id == questionId }
            _form.value = _form.value.copy(isDirty = true)
            return
        }
        viewModelScope.launch {
            questionRepository.delete(questionId)
        }
    }

    fun deferQuestionToFollowUp(
        questionId: String,
        reason: String?,
        onResult: (UndoDeferToken?) -> Unit = {}
    ) {
        val cidStr = _activeId.value ?: return
        val cid = ConsultationId(cidStr)
        viewModelScope.launch {
            val qResult = questionRepository.get(questionId)
            val question = (qResult as? AppResult.Success)?.data ?: run {
                onResult(null)
                return@launch
            }
            val followUpText = buildDeferredFollowUpText(question.text, reason)
            val createResult = followUpRepository.create(cid, FollowUpInput(text = followUpText, dueDate = null))
            val followUpId = (createResult as? AppResult.Success)?.data ?: run {
                onResult(null)
                return@launch
            }
            val deferredAnswer = buildDeferredAnswer(reason)
            questionRepository.updateAnswer(question.id, deferredAnswer)
            questionRepository.setDiscussed(question.id, true)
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
        }
    }

    fun deferAllUnansweredToFollowUp(
        reason: String? = null,
        onDone: (Int) -> Unit = {}
    ) {
        val cidStr = _activeId.value ?: return
        val cid = ConsultationId(cidStr)
        val targets = uiState.value.unansweredQuestions
        if (targets.isEmpty()) {
            onDone(0)
            return
        }
        viewModelScope.launch {
            var count = 0
            for (q in targets) {
                val followUpText = buildDeferredFollowUpText(q.text, reason)
                if (followUpRepository.create(cid, FollowUpInput(text = followUpText)) is AppResult.Success) {
                    questionRepository.updateAnswer(q.id, buildDeferredAnswer(reason))
                    questionRepository.setDiscussed(q.id, true)
                    count++
                }
            }
            onDone(count)
        }
    }

    fun toggleFollowUpCompleted(actionId: String, completed: Boolean) {
        viewModelScope.launch {
            followUpRepository.setCompleted(actionId, completed)
        }
    }

    fun copyQuestionsToConsultation(
        targetConsultationId: String,
        questionIds: Set<String>,
        onResult: (String) -> Unit
    ) {
        val cidStr = _activeId.value ?: return
        viewModelScope.launch {
            when (val res = questionRepository.copyUnansweredQuestions(
                fromConsultationId = ConsultationId(cidStr),
                toConsultationId = ConsultationId(targetConsultationId),
                questionIds = questionIds
            )) {
                is AppResult.Success -> {
                    val data = res.data
                    val msg = if (data.skippedDuplicateCount > 0) {
                        "${data.copiedCount} dibawa, ${data.skippedDuplicateCount} sudah ada."
                    } else {
                        "${data.copiedCount} pertanyaan dibawa."
                    }
                    onResult(msg)
                }
                is AppResult.Failure -> onResult("Gagal membawa pertanyaan.")
            }
        }
    }

    fun deleteAttachment(attachment: Attachment) {
        viewModelScope.launch {
            attachmentRepository.delete(attachment.id)
        }
    }

    fun addPhotoAttachment(
        questionId: String?,
        target: AttachmentTarget,
        caption: String?,
        uriString: String?
    ) {
        val cidStr = _activeId.value ?: return
        viewModelScope.launch {
            val fileObj = uriString?.let { android.net.Uri.parse(it).path }?.let { File(it) }
            val fileName = fileObj?.name ?: "foto_${UUID.randomUUID().toString().take(6)}.jpg"
            val sizeBytes = fileObj?.takeIf { it.exists() }?.length() ?: 320_000L
            attachmentRepository.addAttachment(
                consultationId = ConsultationId(cidStr),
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

    fun addVoiceAttachment(
        questionId: String?,
        target: AttachmentTarget,
        durationMs: Long,
        caption: String?,
        uriString: String?
    ) {
        val cidStr = _activeId.value ?: return
        viewModelScope.launch {
            val fileObj = uriString?.let { android.net.Uri.parse(it).path }?.let { File(it) }
            val fileName = fileObj?.name ?: "vn_${UUID.randomUUID().toString().take(6)}.m4a"
            val sizeBytes = fileObj?.takeIf { it.exists() }?.length() ?: (durationMs / 1000L).coerceAtLeast(1L) * 4_000L
            attachmentRepository.addAttachment(
                consultationId = ConsultationId(cidStr),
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

    fun updateAttachmentCaption(attachmentId: String, caption: String?) {
        viewModelScope.launch {
            attachmentRepository.updateCaption(attachmentId, caption)
        }
    }

    fun deleteConsultation(onDeleted: () -> Unit) {
        val cidStr = _activeId.value ?: return
        viewModelScope.launch {
            consultationRepository.delete(ConsultationId(cidStr))
            onDeleted()
        }
    }

    private fun formatReminderSummary(settings: ReminderSettings): String {
        val parts = buildList {
            if (settings.visitReminderEnabled) add("H-1")
            settings.customLeadMinutes?.takeIf { it > 0 }?.let { mins ->
                if (mins >= 60 && mins % 60 == 0) add("${mins / 60} jam") else add("$mins menit")
            }
            if (settings.visitThirtyMinBeforeEnabled) add("30 menit")
            if (settings.visitAtTimeEnabled) add("Jam kontrol")
        }
        return if (parts.isEmpty()) {
            "Pengingat nonaktif"
        } else {
            "Pengingat aktif · ${parts.joinToString(", ")}"
        }
    }
}
