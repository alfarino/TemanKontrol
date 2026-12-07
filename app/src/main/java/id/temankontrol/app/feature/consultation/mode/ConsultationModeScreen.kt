package id.temankontrol.app.feature.consultation.mode

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.temankontrol.app.R
import id.temankontrol.app.core.designsystem.component.*
import id.temankontrol.app.domain.model.*
import id.temankontrol.app.feature.consultation.detail.DeferQuestionDialog
import id.temankontrol.app.feature.consultation.detail.UnansweredQuestionsGuardDialog
import id.temankontrol.app.feature.question.QuestionFormBottomSheet
import id.temankontrol.app.feature.question.SuggestionCatalogSheet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsultationModeScreen(
    onNavigateBack: () -> Unit,
    onCreateFollowUpConsultation: (sourceConsultationId: String, actionText: String?, dueDateIso: String?) -> Unit = { _, _, _ -> },
    viewModel: ConsultationModeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showUnansweredDialog by remember { mutableStateOf(false) }
    var questionToDefer by remember { mutableStateOf<Question?>(null) }

    // Keep screen on during Mode Konsultasi (F-15)
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val attemptSelectStep: (Int) -> Unit = { target ->
        if (target == 2 && uiState.currentStep == 1 && uiState.unansweredQuestions.isNotEmpty()) {
            showUnansweredDialog = true
        } else {
            viewModel.setStep(target)
        }
    }

    if (showUnansweredDialog) {
        UnansweredQuestionsGuardDialog(
            unansweredCount = uiState.unansweredQuestions.size,
            onReview = {
                showUnansweredDialog = false
                viewModel.jumpToFirstUnanswered()
            },
            onDeferAllToFollowUp = {
                showUnansweredDialog = false
                viewModel.deferAllUnansweredToFollowUp { deferred ->
                    viewModel.setStep(2)
                    if (deferred > 0) {
                        scope.launch {
                            snackbarHostState.showBriefSnackbar("$deferred pertanyaan disimpan ke tindak lanjut.")
                        }
                    }
                }
            },
            onContinueAnyway = {
                showUnansweredDialog = false
                viewModel.setStep(2)
            }
        )
    }

    questionToDefer?.let { targetQ ->
        DeferQuestionDialog(
            questionText = targetQ.text,
            onConfirm = { reason ->
                questionToDefer = null
                viewModel.deferQuestionToFollowUp(targetQ.id, reason) { token ->
                    if (token != null) {
                        scope.launch {
                            val res = snackbarHostState.showBriefSnackbar(
                                message = "Disimpan ke tindak lanjut.",
                                actionLabel = "Urungkan"
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                viewModel.undoDeferQuestion(token)
                            }
                        }
                    }
                }
            },
            onDismiss = { questionToDefer = null }
        )
    }

    val editor = uiState.questionEditor
    if (editor.showAddDialog) {
        val editingAtts = editor.editingQuestion?.let { uiState.attachmentsByQuestion[it.id].orEmpty() }.orEmpty()
        QuestionFormBottomSheet(
            consultationId = viewModel.consultationIdString,
            text = editor.inputText,
            isPriority = editor.inputIsPriority,
            answer = editor.inputAnswer,
            isEditing = editor.editingQuestion != null,
            errorMessage = editor.inputError,
            showClosedHint = editor.showClosedQuestionHint,
            editingAttachments = editingAtts,
            onTextChange = viewModel.questionEditor::setInputText,
            onApplyStarter = viewModel.questionEditor::applyStarterChip,
            onDismissClosedHint = viewModel.questionEditor::dismissClosedQuestionHint,
            onPriorityChange = viewModel.questionEditor::setInputPriority,
            onAnswerChange = viewModel.questionEditor::setInputAnswer,
            onOpenSuggestions = viewModel.questionEditor::openSuggestionSheet,
            onAddPhoto = { cap, uri ->
                editor.editingQuestion?.let { q ->
                    viewModel.addPhoto(q.id, AttachmentTarget.QUESTION, cap, uri)
                }
            },
            onAddVoiceNote = { dur, cap, uri ->
                editor.editingQuestion?.let { q ->
                    viewModel.addVoiceNote(q.id, AttachmentTarget.QUESTION, dur, cap, uri)
                }
            },
            onDeleteAttachment = viewModel::deleteAttachment,
            onUpdateAttachmentCaption = viewModel::updateAttachmentCaption,
            onSave = { viewModel.questionEditor.saveQuestion() },
            onDismiss = viewModel.questionEditor::closeDialog
        )
    }

    if (editor.showSuggestionSheet) {
        SuggestionCatalogSheet(
            selectedCategory = editor.selectedCategory,
            suggestions = editor.suggestions,
            onSelectCategory = viewModel.questionEditor::selectCategory,
            onSelectSuggestion = viewModel.questionEditor::applySuggestion,
            onDismiss = viewModel.questionEditor::closeSuggestionSheet
        )
    }

    AppScaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.consultation_mode_title),
                onNavigateBack = {
                    uiState.currentQuestion?.let { viewModel.saveCurrentAnswer(it.id) }
                    if (uiState.isNoteDirty) viewModel.saveInlineNote()
                    onNavigateBack()
                }
            )
        },
        snackbarHostState = snackbarHostState
    ) { padding ->
        if (uiState.isLoading) {
            LoadingView(modifier = Modifier.padding(padding))
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
            ) {
                val tabs = listOf("1 · Persiapan", "2 · Pertanyaan", "3 · Hasil")
                PrimaryTabRow(
                    selectedTabIndex = uiState.currentStep,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    tabs.forEachIndexed { idx, label ->
                        Tab(
                            selected = uiState.currentStep == idx,
                            onClick = { attemptSelectStep(idx) },
                            text = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (uiState.currentStep == idx) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                when (uiState.currentStep) {
                    0 -> FocusStepOneOverview(
                        consultation = uiState.consultation,
                        questionCount = uiState.questions.size,
                        onStartQuestions = { viewModel.setStep(1) },
                        modifier = Modifier.weight(1f)
                    )

                    1 -> FocusStepTwoQuestions(
                        uiState = uiState,
                        consultationId = viewModel.consultationIdString,
                        onAddQuestion = viewModel.questionEditor::openAddDialog,
                        onToggleDiscussed = viewModel::toggleDiscussed,
                        onDeferQuestion = { questionToDefer = it },
                        onAnswerChange = viewModel::onAnswerDraftChange,
                        onSaveAnswer = viewModel::saveCurrentAnswer,
                        onAddPhoto = { qId, cap, uri ->
                            viewModel.addPhoto(qId, AttachmentTarget.QUESTION, cap, uri)
                        },
                        onAddVoice = { qId, dur, cap, uri ->
                            viewModel.addVoiceNote(qId, AttachmentTarget.QUESTION, dur, cap, uri)
                        },
                        onDeleteAttachment = viewModel::deleteAttachment,
                        onUpdateCaption = viewModel::updateAttachmentCaption,
                        onPrevious = viewModel::previousQuestion,
                        onNext = { viewModel.nextQuestion { showUnansweredDialog = true } },
                        modifier = Modifier.weight(1f)
                    )

                    else -> FocusStepThreeResults(
                        uiState = uiState,
                        consultationId = viewModel.consultationIdString,
                        onSummaryChange = viewModel::onNoteSummaryChange,
                        onInstructionChange = viewModel::onNoteInstructionChange,
                        onAdditionalChange = viewModel::onNoteAdditionalChange,
                        onSaveNote = viewModel::saveInlineNote,
                        onAddNotePhoto = { cap, uri ->
                            viewModel.addPhoto(null, AttachmentTarget.ADDITIONAL_NOTE, cap, uri)
                        },
                        onAddNoteVoice = { dur, cap, uri ->
                            viewModel.addVoiceNote(null, AttachmentTarget.ADDITIONAL_NOTE, dur, cap, uri)
                        },
                        onDeleteAttachment = viewModel::deleteAttachment,
                        onUpdateCaption = viewModel::updateAttachmentCaption,
                        onAddFollowUp = viewModel::addFollowUp,
                        onToggleFollowUp = viewModel::toggleFollowUp,
                        onDeleteFollowUp = viewModel::deleteFollowUp,
                        onCreateFollowUpConsultation = { action ->
                            onCreateFollowUpConsultation(
                                viewModel.consultationIdString,
                                action?.text,
                                action?.dueDate?.toString()
                            )
                        },
                        onFinishConsultation = { viewModel.finishConsultation(onDone = onNavigateBack) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusStepOneOverview(
    consultation: Consultation?,
    questionCount: Int,
    onStartQuestions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (consultation != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = DateUtils.formatRelativeDateTime(consultation.appointmentAt),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = consultation.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (consultation.reason.isNotBlank()) {
                        Text(
                            text = consultation.reason,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (!consultation.facilityName.isNullOrBlank() || !consultation.providerName.isNullOrBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                        if (!consultation.facilityName.isNullOrBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(consultation.facilityName, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (!consultation.providerName.isNullOrBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(consultation.providerName, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                    Text(
                        text = "$questionCount pertanyaan disiapkan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Button(
            onClick = onStartQuestions,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("Mulai Bertanya", fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun FocusStepTwoQuestions(
    uiState: ConsultationModeUiState,
    consultationId: String,
    onAddQuestion: () -> Unit,
    onToggleDiscussed: (String, Boolean) -> Unit,
    onDeferQuestion: (Question) -> Unit,
    onAnswerChange: (String, String) -> Unit,
    onSaveAnswer: (String) -> Unit,
    onAddPhoto: (String, String?, String?) -> Unit,
    onAddVoice: (String, Long, String?, String?) -> Unit,
    onDeleteAttachment: (Attachment) -> Unit,
    onUpdateCaption: (String, String?) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val question = uiState.currentQuestion
    var justSaved by remember(question?.id) { mutableStateOf(false) }

    LaunchedEffect(justSaved) {
        if (justSaved) {
            delay(1_200L)
            justSaved = false
        }
    }

    if (question == null) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Text(
                text = "Belum ada pertanyaan.",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(onClick = onAddQuestion, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tambah Pertanyaan")
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onNext) {
                Text("Lanjut ke Hasil")
            }
        }
        return
    }

    val isDeferred = question.isDeferredToFollowUp()
    val isAnswered = question.isDiscussed && !isDeferred
    val qAttachments = uiState.attachmentsByQuestion[question.id].orEmpty()
    val isLast = uiState.currentIndex >= uiState.questions.lastIndex

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Pertanyaan ${uiState.currentIndex + 1} / ${uiState.questions.size}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(
                onClick = onAddQuestion,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Pertanyaan")
            }
        }

        LinearProgressIndicator(
            progress = { (uiState.currentIndex + 1).toFloat() / uiState.questions.size.coerceAtLeast(1) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
        )

        // Large readable question card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (question.isPriority || isDeferred) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (question.isPriority) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "Prioritas",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (isDeferred) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = "Ditindaklanjuti",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
                Text(
                    text = question.text,
                    style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 30.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Primary actions: Terjawab & Simpan ke Tindak Lanjut
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isAnswered) {
                Button(
                    onClick = { onToggleDiscussed(question.id, false) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Terjawab", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            } else {
                OutlinedButton(
                    onClick = { onToggleDiscussed(question.id, true) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Terjawab", fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }

            FilledTonalButton(
                onClick = { onDeferQuestion(question) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1.1f)
                    .height(48.dp)
            ) {
                Icon(Icons.Default.EventRepeat, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Ke Tindak Lanjut", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Answer field + inline ✓ Tersimpan button (no snackbar!)
        OutlinedTextField(
            value = uiState.draftAnswer,
            onValueChange = { onAnswerChange(question.id, it) },
            label = { Text("Catatan Jawaban") },
            minLines = 2,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth()
        ) {
            FilledTonalButton(
                onClick = {
                    onSaveAnswer(question.id)
                    justSaved = true
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                if (justSaved) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tersimpan", fontWeight = FontWeight.SemiBold)
                } else {
                    Text("Simpan Jawaban", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        AttachmentSection(
            attachments = qAttachments,
            consultationId = consultationId,
            title = "Foto & Rekaman",
            emptyHint = "Tambahkan foto atau rekaman suara.",
            onAddPhoto = { cap, uri -> onAddPhoto(question.id, cap, uri) },
            onAddVoiceNote = { dur, cap, uri -> onAddVoice(question.id, dur, cap, uri) },
            onDeleteAttachment = onDeleteAttachment,
            onUpdateCaption = onUpdateCaption
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onPrevious,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Sebelumnya", maxLines = 1)
            }
            Button(
                onClick = onNext,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1.2f)
                    .height(48.dp)
            ) {
                Text(if (isLast) "Ke Hasil" else "Berikutnya", fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun FocusStepThreeResults(
    uiState: ConsultationModeUiState,
    consultationId: String,
    onSummaryChange: (String) -> Unit,
    onInstructionChange: (String) -> Unit,
    onAdditionalChange: (String) -> Unit,
    onSaveNote: (() -> Unit) -> Unit,
    onAddNotePhoto: (String?, String?) -> Unit,
    onAddNoteVoice: (Long, String?, String?) -> Unit,
    onDeleteAttachment: (Attachment) -> Unit,
    onUpdateCaption: (String, String?) -> Unit,
    onAddFollowUp: (String, (Boolean) -> Unit) -> Unit,
    onToggleFollowUp: (String, Boolean) -> Unit,
    onDeleteFollowUp: (String) -> Unit,
    onCreateFollowUpConsultation: (FollowUpAction?) -> Unit,
    onFinishConsultation: () -> Unit,
    modifier: Modifier = Modifier
) {
    var noteSaved by remember { mutableStateOf(false) }
    var followUpInput by remember { mutableStateOf("") }

    LaunchedEffect(noteSaved) {
        if (noteSaved) {
            delay(1_200L)
            noteSaved = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Inline Notes
        SectionCard(title = "Catatan Hasil") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = uiState.noteSummary,
                    onValueChange = onSummaryChange,
                    label = { Text("Ringkasan") },
                    minLines = 2,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = uiState.noteInstruction,
                    onValueChange = onInstructionChange,
                    label = { Text("Arahan dokter") },
                    minLines = 2,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = uiState.noteAdditional,
                    onValueChange = onAdditionalChange,
                    label = { Text("Catatan tambahan") },
                    minLines = 2,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (uiState.isNoteDirty || noteSaved) {
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = { onSaveNote { noteSaved = true } },
                            enabled = !noteSaved,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (noteSaved) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tersimpan")
                            } else {
                                Text("Simpan Catatan")
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))

                AttachmentSection(
                    attachments = uiState.additionalNoteAttachments,
                    consultationId = consultationId,
                    title = "Lampiran Tambahan",
                    emptyHint = "Foto dokumen atau rekaman suara.",
                    onAddPhoto = onAddNotePhoto,
                    onAddVoiceNote = onAddNoteVoice,
                    onDeleteAttachment = onDeleteAttachment,
                    onUpdateCaption = onUpdateCaption
                )
            }
        }

        // Inline Follow-Ups
        SectionCard(title = "Tindak Lanjut (${uiState.followUps.size})") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = followUpInput,
                        onValueChange = { followUpInput = it },
                        placeholder = { Text("Tulis rencana tindak lanjut…") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            onAddFollowUp(followUpInput) { ok ->
                                if (ok) followUpInput = ""
                            }
                        },
                        enabled = followUpInput.isNotBlank(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Tambah")
                    }
                }

                uiState.followUps.forEach { action ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ChecklistItem(
                            title = action.text,
                            checked = action.isCompleted,
                            onCheckedChange = { onToggleFollowUp(action.id, it) },
                            dueDate = action.dueDate,
                            trailingContent = {
                                IconButton(
                                    onClick = { onDeleteFollowUp(action.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Hapus", modifier = Modifier.size(18.dp))
                                }
                            }
                        )
                        if (!action.isCompleted) {
                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                TextButton(
                                    onClick = { onCreateFollowUpConsultation(action) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Buat Kunjungan Baru", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { onCreateFollowUpConsultation(null) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buat Kunjungan Lanjutan")
                }
            }
        }

        Button(
            onClick = onFinishConsultation,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Selesai Konsultasi", fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
