package id.temankontrol.app.feature.question

import id.temankontrol.app.core.common.AppError
import id.temankontrol.app.core.common.AppResult
import id.temankontrol.app.domain.model.ConsultationId
import id.temankontrol.app.domain.model.Question
import id.temankontrol.app.domain.model.QuestionInput
import id.temankontrol.app.domain.model.QuestionSuggestion
import id.temankontrol.app.domain.model.SuggestionCategory
import id.temankontrol.app.domain.repository.QuestionRepository
import id.temankontrol.app.domain.repository.SuggestionCatalog
import id.temankontrol.app.domain.validation.Validation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class QuestionEditorState(
    val editingQuestion: Question? = null,
    val inputText: String = "",
    val inputIsPriority: Boolean = false,
    val inputAnswer: String = "",
    val inputError: String? = null,
    val showClosedQuestionHint: Boolean = false,
    val dismissedClosedHintForText: String? = null,
    val showAddDialog: Boolean = false,
    val showSuggestionSheet: Boolean = false,
    val selectedCategory: SuggestionCategory = SuggestionCategory.SYMPTOM,
    val suggestions: List<QuestionSuggestion> = emptyList()
)

class QuestionEditorController(
    private val questionRepository: QuestionRepository,
    private val suggestionCatalog: SuggestionCatalog,
    private val scope: CoroutineScope,
    private val consultationIdProvider: () -> ConsultationId?,
    private val onSaveOverride: (suspend (editingQuestion: Question?, input: QuestionInput) -> AppResult<Unit>)? = null
) {
    private val _state = MutableStateFlow(
        QuestionEditorState(
            suggestions = suggestionCatalog.byCategory(SuggestionCategory.SYMPTOM)
        )
    )
    val state: StateFlow<QuestionEditorState> = _state.asStateFlow()

    fun setInputText(text: String) {
        val current = _state.value
        val isClosed = Validation.isLikelyClosedQuestion(text)
        val shouldShowHint = isClosed && current.dismissedClosedHintForText != text.trim()
        _state.value = current.copy(
            inputText = text,
            inputError = null,
            showClosedQuestionHint = shouldShowHint
        )
    }

    fun applyStarterChip(prefix: String) {
        val currentText = _state.value.inputText.trimStart()
        val newText = if (currentText.isEmpty()) {
            "$prefix "
        } else {
            val lowered = currentText.replaceFirstChar { it.lowercase() }
            "$prefix $lowered"
        }
        setInputText(newText.take(Validation.MAX_QUESTION_LENGTH))
    }

    fun dismissClosedQuestionHint() {
        val current = _state.value
        _state.value = current.copy(
            showClosedQuestionHint = false,
            dismissedClosedHintForText = current.inputText.trim()
        )
    }

    fun setInputPriority(priority: Boolean) {
        _state.value = _state.value.copy(inputIsPriority = priority, inputError = null)
    }

    fun setInputAnswer(answer: String) {
        _state.value = _state.value.copy(inputAnswer = answer, inputError = null)
    }

    fun openAddDialog() {
        _state.value = _state.value.copy(
            editingQuestion = null,
            inputText = "",
            inputIsPriority = false,
            inputAnswer = "",
            inputError = null,
            showClosedQuestionHint = false,
            dismissedClosedHintForText = null,
            showAddDialog = true
        )
    }

    fun openEditDialog(question: Question) {
        _state.value = _state.value.copy(
            editingQuestion = question,
            inputText = question.text,
            inputIsPriority = question.isPriority,
            inputAnswer = question.answer ?: "",
            inputError = null,
            showClosedQuestionHint = Validation.isLikelyClosedQuestion(question.text),
            dismissedClosedHintForText = null,
            showAddDialog = true
        )
    }

    fun closeDialog() {
        _state.value = _state.value.copy(
            showAddDialog = false,
            editingQuestion = null,
            inputError = null,
            showClosedQuestionHint = false
        )
    }

    fun openSuggestionSheet() {
        _state.value = _state.value.copy(showSuggestionSheet = true)
    }

    fun closeSuggestionSheet() {
        _state.value = _state.value.copy(showSuggestionSheet = false)
    }

    fun selectCategory(category: SuggestionCategory) {
        _state.value = _state.value.copy(
            selectedCategory = category,
            suggestions = suggestionCatalog.byCategory(category)
        )
    }

    fun applySuggestion(suggestionText: String) {
        _state.value = _state.value.copy(
            inputText = suggestionText,
            showSuggestionSheet = false,
            showClosedQuestionHint = false
        )
    }

    fun saveQuestion(onSaved: (() -> Unit)? = null) {
        val current = _state.value
        val input = QuestionInput(
            text = current.inputText,
            isPriority = current.inputIsPriority,
            answer = current.inputAnswer.ifBlank { null }
        )

        scope.launch {
            val result: AppResult<*> = if (onSaveOverride != null) {
                onSaveOverride.invoke(current.editingQuestion, input)
            } else {
                val cid = consultationIdProvider() ?: return@launch
                if (current.editingQuestion == null) {
                    questionRepository.create(cid, input)
                } else {
                    questionRepository.update(current.editingQuestion.id, input)
                }
            }
            when (result) {
                is AppResult.Success -> {
                    closeDialog()
                    onSaved?.invoke()
                }
                is AppResult.Failure -> {
                    val msg = when (val err = result.error) {
                        is AppError.Validation -> err.message
                        is AppError.Duplicate -> "Pertanyaan ini sudah ada di kunjungan ini."
                        else -> "Gagal menyimpan pertanyaan."
                    }
                    _state.value = _state.value.copy(inputError = msg)
                }
            }
        }
    }
}
