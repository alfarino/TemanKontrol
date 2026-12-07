package id.temankontrol.app.feature.consultation.detail

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.temankontrol.app.R
import id.temankontrol.app.core.designsystem.component.*
import id.temankontrol.app.domain.model.*
import id.temankontrol.app.domain.validation.Validation
import id.temankontrol.app.feature.question.QuestionFormBottomSheet
import id.temankontrol.app.feature.question.SuggestionCatalogSheet
import id.temankontrol.app.ui.theme.StatusWarningDark
import id.temankontrol.app.ui.theme.StatusWarningLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ConsultationWorkspaceScreen(
    onNavigateBack: () -> Unit,
    onNewConsultationSaved: () -> Unit,
    onNavigateToNotes: (String) -> Unit,
    onNavigateToFollowUps: (String) -> Unit,
    onNavigateToSummary: (String) -> Unit,
    onCreateFollowUpConsultation: (sourceConsultationId: String, actionText: String?, dueDateIso: String?) -> Unit,
    viewModel: ConsultationWorkspaceViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedStep by remember { mutableIntStateOf(0) }
    var initialStepApplied by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.isCreationFlow, uiState.consultation?.id?.value, uiState.consultation?.status) {
        if (!uiState.isCreationFlow && !initialStepApplied && uiState.consultation != null) {
            initialStepApplied = true
            if (uiState.consultation?.status == ConsultationStatus.COMPLETED) {
                selectedStep = 2
            }
        }
    }

    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var showCarryOverDialog by remember { mutableStateOf(false) }
    var showUnansweredGuardDialog by remember { mutableStateOf(false) }
    var questionToDefer by remember { mutableStateOf<Question?>(null) }
    var questionToDelete by remember { mutableStateOf<Question?>(null) }
    var pendingCommitAfterPermission by remember { mutableStateOf(false) }
    var stepOneSavedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(stepOneSavedFeedback) {
        if (stepOneSavedFeedback) {
            delay(1_200L)
            stepOneSavedFeedback = false
        }
    }

    val performCommitNewConsultation: () -> Unit = {
        viewModel.commitNewConsultation(
            onSaved = { onNewConsultationSaved() },
            onError = { msg ->
                if (selectedStep != 0) selectedStep = 0
                scope.launch { snackbarHostState.showBriefSnackbar(msg) }
            }
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        if (pendingCommitAfterPermission) {
            pendingCommitAfterPermission = false
            performCommitNewConsultation()
        }
    }

    val commitNewConsultationWithPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingCommitAfterPermission = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            performCommitNewConsultation()
        }
    }

    val performSavedStepOneUpdate: (Int?) -> Unit = { targetStep ->
        viewModel.saveStepOne(
            onSaved = {
                if (targetStep != null) {
                    selectedStep = targetStep
                } else {
                    stepOneSavedFeedback = true
                }
            },
            onError = { msg ->
                scope.launch { snackbarHostState.showBriefSnackbar(msg) }
            }
        )
    }

    val attemptNavigateToStep: (Int) -> Unit = { target ->
        when {
            target == selectedStep -> Unit
            uiState.isCreationFlow -> {
                if (target == 1) {
                    if (viewModel.validateStepOne()) {
                        selectedStep = 1
                    }
                } else {
                    selectedStep = 0
                }
            }
            selectedStep == 0 && uiState.form.isDirty -> {
                performSavedStepOneUpdate(target)
            }
            target == 2 && selectedStep == 1 && uiState.unansweredQuestions.isNotEmpty() -> {
                showUnansweredGuardDialog = true
            }
            else -> {
                selectedStep = target
            }
        }
    }

    val handleBack = {
        if (uiState.isCreationFlow && selectedStep == 1) {
            selectedStep = 0
        } else if (uiState.form.isDirty || (uiState.isCreationFlow && uiState.questions.isNotEmpty())) {
            showUnsavedDialog = true
        } else {
            onNavigateBack()
        }
    }

    BackHandler(enabled = true, onBack = handleBack)

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            onConfirmDiscard = {
                showUnsavedDialog = false
                onNavigateBack()
            },
            onDismiss = { showUnsavedDialog = false }
        )
    }

    if (showCancelDialog) {
        ConfirmDialog(
            title = stringResource(R.string.dialog_cancel_consultation_title),
            message = stringResource(R.string.dialog_cancel_consultation_body),
            confirmButtonText = stringResource(R.string.action_mark_cancelled),
            dismissButtonText = stringResource(R.string.action_back),
            isDestructive = false,
            onConfirm = {
                showCancelDialog = false
                viewModel.setStatus(ConsultationStatus.CANCELLED)
            },
            onDismiss = { showCancelDialog = false }
        )
    }

    if (showDeleteDialog) {
        val bodyText = stringResource(
            R.string.dialog_delete_consultation_body,
            uiState.childCounts.questionCount,
            uiState.childCounts.actionCount
        )
        ConfirmDialog(
            title = stringResource(R.string.dialog_delete_consultation_title),
            message = bodyText,
            confirmButtonText = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = {
                showDeleteDialog = false
                viewModel.deleteConsultation(onDeleted = onNavigateBack)
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showUnansweredGuardDialog) {
        val count = uiState.unansweredQuestions.size
        UnansweredQuestionsGuardDialog(
            unansweredCount = count,
            onReview = { showUnansweredGuardDialog = false },
            onDeferAllToFollowUp = {
                showUnansweredGuardDialog = false
                viewModel.deferAllUnansweredToFollowUp { deferred ->
                    selectedStep = 2
                    if (deferred > 0) {
                        scope.launch {
                            snackbarHostState.showBriefSnackbar("$deferred pertanyaan disimpan ke tindak lanjut.")
                        }
                    }
                }
            },
            onContinueAnyway = {
                showUnansweredGuardDialog = false
                selectedStep = 2
            }
        )
    }

    questionToDefer?.let { targetQuestion ->
        DeferQuestionDialog(
            questionText = targetQuestion.text,
            onConfirm = { reason ->
                questionToDefer = null
                viewModel.deferQuestionToFollowUp(targetQuestion.id, reason) { token ->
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

    questionToDelete?.let { targetQ ->
        ConfirmDialog(
            title = "Hapus pertanyaan?",
            message = "Pertanyaan ini akan dihapus permanen.",
            confirmButtonText = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = {
                viewModel.deleteQuestion(targetQ.id)
                questionToDelete = null
            },
            onDismiss = { questionToDelete = null }
        )
    }

    if (showCarryOverDialog && uiState.carryOverEligibleQuestions.isNotEmpty()) {
        val currentId = uiState.activeConsultationId
        CarryOverQuestionsDialog(
            unansweredQuestions = uiState.carryOverEligibleQuestions,
            scheduledTargets = uiState.otherScheduledConsultations,
            onCopyToConsultation = { targetId, selectedIds ->
                showCarryOverDialog = false
                viewModel.copyQuestionsToConsultation(targetId, selectedIds) { msg ->
                    scope.launch { snackbarHostState.showBriefSnackbar(msg) }
                }
            },
            onCreateNewConsultation = {
                showCarryOverDialog = false
                if (currentId != null) {
                    onCreateFollowUpConsultation(currentId, null, null)
                }
            },
            onDismiss = { showCarryOverDialog = false }
        )
    }

    // Inline Question Form Bottom Sheet & 20-Suggestion Catalog (preserved from QuestionScreen)
    val editor = uiState.questionEditor
    val activeCid = uiState.activeConsultationId
    if (editor.showAddDialog && (uiState.isCreationFlow || activeCid != null)) {
        val editingAttachments = editor.editingQuestion?.let {
            uiState.attachmentsByQuestion[it.id].orEmpty()
        }.orEmpty()
        QuestionFormBottomSheet(
            consultationId = activeCid ?: "draft",
            text = editor.inputText,
            isPriority = editor.inputIsPriority,
            answer = editor.inputAnswer,
            isEditing = editor.editingQuestion != null && !uiState.isCreationFlow,
            errorMessage = editor.inputError,
            showClosedHint = editor.showClosedQuestionHint,
            editingAttachments = editingAttachments,
            onTextChange = viewModel.questionEditor::setInputText,
            onApplyStarter = viewModel.questionEditor::applyStarterChip,
            onDismissClosedHint = viewModel.questionEditor::dismissClosedQuestionHint,
            onPriorityChange = viewModel.questionEditor::setInputPriority,
            onAnswerChange = viewModel.questionEditor::setInputAnswer,
            onOpenSuggestions = viewModel.questionEditor::openSuggestionSheet,
            onAddPhoto = { caption, uri ->
                editor.editingQuestion?.let { q ->
                    viewModel.addPhotoAttachment(q.id, AttachmentTarget.QUESTION, caption, uri)
                }
            },
            onAddVoiceNote = { dur, caption, uri ->
                editor.editingQuestion?.let { q ->
                    viewModel.addVoiceAttachment(q.id, AttachmentTarget.QUESTION, dur, caption, uri)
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

    var showMenu by remember { mutableStateOf(false) }

    AppScaffold(
        topBar = {
            AppTopBar(
                title = if (uiState.isCreationFlow) {
                    "Tambah Kunjungan"
                } else {
                    uiState.consultation?.title ?: "Detail Kunjungan"
                },
                onNavigateBack = handleBack,
                actions = {
                    val cid = uiState.activeConsultationId
                    val consultation = uiState.consultation
                    if (!uiState.isCreationFlow && cid != null && consultation != null) {
                        IconButton(onClick = { onNavigateToSummary(cid) }) {
                            Icon(Icons.Default.Share, contentDescription = "Bagikan")
                        }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Menu lainnya")
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Bagikan / Ekspor PDF") },
                                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onNavigateToSummary(cid)
                                    }
                                )
                                if (uiState.carryOverEligibleQuestions.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("Bawa pertanyaan") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            showCarryOverDialog = true
                                        }
                                    )
                                }
                                HorizontalDivider()
                                if (consultation.status != ConsultationStatus.COMPLETED) {
                                    DropdownMenuItem(
                                        text = { Text("Tandai Selesai") },
                                        onClick = {
                                            showMenu = false
                                            viewModel.setStatus(ConsultationStatus.COMPLETED)
                                            if (uiState.carryOverEligibleQuestions.isNotEmpty()) {
                                                showCarryOverDialog = true
                                            }
                                        }
                                    )
                                }
                                if (consultation.status != ConsultationStatus.SCHEDULED) {
                                    DropdownMenuItem(
                                        text = { Text("Tandai Terjadwal") },
                                        onClick = {
                                            showMenu = false
                                            viewModel.setStatus(ConsultationStatus.SCHEDULED)
                                        }
                                    )
                                }
                                if (consultation.status != ConsultationStatus.CANCELLED) {
                                    DropdownMenuItem(
                                        text = { Text("Tandai Dibatalkan") },
                                        onClick = {
                                            showMenu = false
                                            showCancelDialog = true
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Hapus Kunjungan", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMenu = false
                                        showDeleteDialog = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState
    ) { padding ->
        when {
            uiState.isLoading -> {
                LoadingView(modifier = Modifier.padding(padding))
            }
            uiState.isNotFound -> {
                ErrorView(
                    message = stringResource(R.string.error_consultation_not_found),
                    actionText = stringResource(R.string.action_back),
                    onActionClick = onNavigateBack,
                    modifier = Modifier.padding(padding)
                )
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .imePadding()
                ) {
                    // 2 tabs in Creation Flow, 3 tabs in Saved Consultation Flow
                    WorkspaceStepTabRow(
                        selectedStep = selectedStep,
                        isCreationFlow = uiState.isCreationFlow,
                        onSelectStep = attemptNavigateToStep
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (selectedStep) {
                            0 -> WorkspaceStepOnePreparation(
                                uiState = uiState,
                                savedFeedback = stepOneSavedFeedback,
                                onTitleChange = viewModel::onTitleChange,
                                onReasonChange = viewModel::onReasonChange,
                                onFacilityChange = viewModel::onFacilityChange,
                                onProviderChange = viewModel::onProviderChange,
                                onDateChange = viewModel::onDateChange,
                                onTimeChange = viewModel::onTimeChange,
                                onSaveOnly = { performSavedStepOneUpdate(null) },
                                onNextStep = { attemptNavigateToStep(1) }
                            )

                            1 -> WorkspaceStepTwoQuestions(
                                uiState = uiState,
                                consultationId = uiState.activeConsultationId.orEmpty(),
                                onAddQuestion = viewModel.questionEditor::openAddDialog,
                                onEditQuestion = viewModel.questionEditor::openEditDialog,
                                onDeleteQuestion = { questionToDelete = it },
                                onDeferQuestion = { questionToDefer = it },
                                onToggleDiscussed = viewModel::toggleQuestionDiscussed,
                                onSaveAnswer = viewModel::saveInlineAnswer,
                                onAddPhoto = { qId, cap, uri ->
                                    viewModel.addPhotoAttachment(qId, AttachmentTarget.QUESTION, cap, uri)
                                },
                                onAddVoice = { qId, dur, cap, uri ->
                                    viewModel.addVoiceAttachment(qId, AttachmentTarget.QUESTION, dur, cap, uri)
                                },
                                onDeleteAttachment = viewModel::deleteAttachment,
                                onUpdateAttachmentCaption = viewModel::updateAttachmentCaption,
                                onPreviousStep = { selectedStep = 0 },
                                onNextStep = { attemptNavigateToStep(2) },
                                onCommitNewConsultation = commitNewConsultationWithPermission
                            )

                            else -> WorkspaceStepThreeResults(
                                uiState = uiState,
                                consultationId = uiState.activeConsultationId.orEmpty(),
                                onManageNotesClick = {
                                    uiState.activeConsultationId?.let(onNavigateToNotes)
                                },
                                onManageFollowUpsClick = {
                                    uiState.activeConsultationId?.let(onNavigateToFollowUps)
                                },
                                onToggleFollowUp = viewModel::toggleFollowUpCompleted,
                                onCreateFollowUpConsultation = { action ->
                                    uiState.activeConsultationId?.let { srcId ->
                                        onCreateFollowUpConsultation(
                                            srcId,
                                            action?.text,
                                            action?.dueDate?.toString()
                                        )
                                    }
                                },
                                onAddNotePhoto = { cap, uri ->
                                    viewModel.addPhotoAttachment(null, AttachmentTarget.ADDITIONAL_NOTE, cap, uri)
                                },
                                onAddNoteVoice = { dur, cap, uri ->
                                    viewModel.addVoiceAttachment(null, AttachmentTarget.ADDITIONAL_NOTE, dur, cap, uri)
                                },
                                onDeleteAttachment = viewModel::deleteAttachment,
                                onUpdateAttachmentCaption = viewModel::updateAttachmentCaption,
                                onOpenSummary = {
                                    uiState.activeConsultationId?.let(onNavigateToSummary)
                                },
                                onOpenCarryOver = { showCarryOverDialog = true },
                                onMarkCompleted = {
                                    viewModel.setStatus(ConsultationStatus.COMPLETED)
                                    if (uiState.carryOverEligibleQuestions.isNotEmpty()) {
                                        showCarryOverDialog = true
                                    }
                                },
                                onPreviousStep = { selectedStep = 1 }
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkspaceStepTabRow(
    selectedStep: Int,
    isCreationFlow: Boolean,
    onSelectStep: (Int) -> Unit
) {
    val tabs = if (isCreationFlow) {
        listOf("1 · Persiapan", "2 · Saat Kontrol")
    } else {
        listOf("1 · Persiapan", "2 · Saat Kontrol", "3 · Hasil")
    }
    val safeSelected = selectedStep.coerceIn(0, tabs.lastIndex)
    PrimaryTabRow(
        selectedTabIndex = safeSelected,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.primary
    ) {
        tabs.forEachIndexed { index, label ->
            Tab(
                selected = safeSelected == index,
                onClick = { onSelectStep(index) },
                text = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (safeSelected == index) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

@Composable
private fun WorkspaceStepOnePreparation(
    uiState: ConsultationWorkspaceUiState,
    savedFeedback: Boolean,
    onTitleChange: (String) -> Unit,
    onReasonChange: (String) -> Unit,
    onFacilityChange: (String) -> Unit,
    onProviderChange: (String) -> Unit,
    onDateChange: (java.time.LocalDate) -> Unit,
    onTimeChange: (java.time.LocalTime) -> Unit,
    onSaveOnly: () -> Unit,
    onNextStep: () -> Unit
) {
    val form = uiState.form
    val consultation = uiState.consultation

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Optional compact status / source chip row
        val hasStatus = consultation != null
        val hasSource = !form.sourceConsultationTitle.isNullOrBlank()
        if (hasStatus || hasSource) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (consultation != null) {
                    val isPastDue = consultation.status == ConsultationStatus.SCHEDULED &&
                        consultation.appointmentAt.isBefore(java.time.Instant.now())
                    StatusChip(status = consultation.status, isPastDue = isPastDue)
                }
                if (hasSource) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = "Dari: ${form.sourceConsultationTitle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        LabeledTextField(
            value = form.title,
            onValueChange = onTitleChange,
            label = stringResource(R.string.label_title),
            placeholder = stringResource(R.string.hint_title),
            maxLength = Validation.MAX_CONSULTATION_TITLE_LENGTH,
            errorMessage = form.titleError
        )

        LabeledTextField(
            value = form.reason,
            onValueChange = onReasonChange,
            label = "Deskripsi Kunjungan",
            placeholder = stringResource(R.string.hint_reason),
            maxLength = Validation.MAX_CONSULTATION_REASON_LENGTH,
            singleLine = false,
            minLines = 3,
            errorMessage = form.reasonError
        )

        LabeledTextField(
            value = form.facilityName,
            onValueChange = onFacilityChange,
            label = stringResource(R.string.label_facility),
            placeholder = stringResource(R.string.hint_facility),
            maxLength = Validation.MAX_OPTIONAL_FIELD_LENGTH,
            errorMessage = form.facilityError
        )

        LabeledTextField(
            value = form.providerName,
            onValueChange = onProviderChange,
            label = stringResource(R.string.label_provider),
            placeholder = stringResource(R.string.hint_provider),
            maxLength = Validation.MAX_OPTIONAL_FIELD_LENGTH,
            errorMessage = form.providerError
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DatePickerField(
                selectedDate = form.appointmentDate,
                onDateSelected = onDateChange,
                label = stringResource(R.string.label_appointment_date),
                modifier = Modifier.weight(1f)
            )
            TimePickerField(
                selectedTime = form.appointmentTime,
                onTimeSelected = onTimeChange,
                label = stringResource(R.string.label_appointment_time),
                modifier = Modifier.weight(1f)
            )
        }

        if (form.isPastDate) {
            val isDark = isSystemInDarkTheme()
            val bg = if (isDark) StatusWarningDark.copy(alpha = 0.2f) else StatusWarningLight.copy(alpha = 0.14f)
            val fg = if (isDark) StatusWarningDark else StatusWarningLight
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Tanggal sudah lewat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = fg
                )
            }
        }

        // Single-line reminder status
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Alarm,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = uiState.reminderSummaryText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        if (!uiState.isNewConsultation && (form.isDirty || savedFeedback)) {
            FilledTonalButton(
                onClick = onSaveOnly,
                enabled = !form.isSubmitting && !savedFeedback,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                if (savedFeedback) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tersimpan", fontWeight = FontWeight.SemiBold)
                } else {
                    Text("Simpan Perubahan", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Button(
            onClick = onNextStep,
            enabled = !form.isSubmitting,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            if (form.isSubmitting) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.5.dp
                )
            } else {
                Text("Lanjut ke Tahap 2: Saat Kontrol", fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun WorkspaceStepTwoQuestions(
    uiState: ConsultationWorkspaceUiState,
    consultationId: String,
    onAddQuestion: () -> Unit,
    onEditQuestion: (Question) -> Unit,
    onDeleteQuestion: (Question) -> Unit,
    onDeferQuestion: (Question) -> Unit,
    onToggleDiscussed: (String, Boolean) -> Unit,
    onSaveAnswer: (String, String?) -> Unit,
    onAddPhoto: (String, String?, String?) -> Unit,
    onAddVoice: (String, Long, String?, String?) -> Unit,
    onDeleteAttachment: (Attachment) -> Unit,
    onUpdateAttachmentCaption: (String, String?) -> Unit,
    onPreviousStep: () -> Unit,
    onNextStep: () -> Unit,
    onCommitNewConsultation: () -> Unit
) {
    val total = uiState.questions.size
    val answered = uiState.answeredQuestionsCount
    val deferred = uiState.deferredQuestionsCount
    val progressLabel = if (uiState.isCreationFlow) {
        "$total pertanyaan disiapkan"
    } else {
        buildString {
            append("$answered/$total terjawab")
            if (deferred > 0) append(" · $deferred ditindaklanjuti")
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Daftar Pertanyaan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (total > 0) {
                    Text(
                        text = progressLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FilledTonalButton(
                onClick = onAddQuestion,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Tambah", fontWeight = FontWeight.SemiBold)
            }
        }

        if (uiState.questions.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Belum ada pertanyaan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onAddQuestion,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tambah Pertanyaan")
                    }
                }
            }
        } else {
            uiState.questions.forEach { q ->
                if (uiState.isCreationFlow) {
                    DraftQuestionCard(
                        question = q,
                        onEdit = { onEditQuestion(q) },
                        onDelete = { onDeleteQuestion(q) }
                    )
                } else {
                    WorkspaceQuestionCard(
                        question = q,
                        attachments = uiState.attachmentsByQuestion[q.id].orEmpty(),
                        consultationId = consultationId,
                        onToggleDiscussed = { onToggleDiscussed(q.id, it) },
                        onSaveAnswer = { ans -> onSaveAnswer(q.id, ans) },
                        onEdit = { onEditQuestion(q) },
                        onDefer = { onDeferQuestion(q) },
                        onDelete = { onDeleteQuestion(q) },
                        onAddPhoto = { cap, uri -> onAddPhoto(q.id, cap, uri) },
                        onAddVoice = { dur, cap, uri -> onAddVoice(q.id, dur, cap, uri) },
                        onDeleteAttachment = onDeleteAttachment,
                        onUpdateAttachmentCaption = onUpdateAttachmentCaption
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onPreviousStep,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Persiapan")
            }

            if (uiState.isCreationFlow) {
                Button(
                    onClick = onCommitNewConsultation,
                    enabled = !uiState.form.isSubmitting,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                ) {
                    if (uiState.form.isSubmitting) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan Kunjungan", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Button(
                    onClick = onNextStep,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                ) {
                    Text("Tahap 3: Hasil & Aksi", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun DraftQuestionCard(
    question: Question,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (question.isPriority) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = question.text,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "Ubah", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Hapus",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun WorkspaceQuestionCard(
    question: Question,
    attachments: List<Attachment>,
    consultationId: String,
    onToggleDiscussed: (Boolean) -> Unit,
    onSaveAnswer: (String?) -> Unit,
    onEdit: () -> Unit,
    onDefer: () -> Unit,
    onDelete: () -> Unit,
    onAddPhoto: (String?, String?) -> Unit,
    onAddVoice: (Long, String?, String?) -> Unit,
    onDeleteAttachment: (Attachment) -> Unit,
    onUpdateAttachmentCaption: (String, String?) -> Unit
) {
    var answerDraft by remember(question.id, question.answer) { mutableStateOf(question.answer.orEmpty()) }
    var isEditingAnswer by remember(question.id) { mutableStateOf(false) }
    var showAttachments by remember(question.id) { mutableStateOf(attachments.isNotEmpty()) }
    var showMenu by remember { mutableStateOf(false) }
    var justSaved by remember { mutableStateOf(false) }
    val isDeferred = question.isDeferredToFollowUp()

    LaunchedEffect(justSaved) {
        if (justSaved) {
            delay(1_200L)
            justSaved = false
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (question.isPriority && !question.isDiscussed) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = question.isDiscussed,
                    onCheckedChange = onToggleDiscussed,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (question.isPriority || isDeferred) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = question.text,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        textDecoration = if (question.isDiscussed && !isDeferred) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (question.isDiscussed && !isDeferred) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }

                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Opsi pertanyaan",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Ubah pertanyaan") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Simpan ke Tindak Lanjut") },
                            leadingIcon = { Icon(Icons.Default.EventRepeat, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onDefer()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Hapus", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            if (!question.answer.isNullOrBlank() && !isEditingAnswer) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Text(
                            text = "Catatan Jawaban",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = question.answer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (isEditingAnswer) {
                OutlinedTextField(
                    value = answerDraft,
                    onValueChange = { answerDraft = it },
                    label = { Text("Catatan Jawaban") },
                    minLines = 2,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = {
                        answerDraft = question.answer.orEmpty()
                        isEditingAnswer = false
                    }) {
                        Text("Batal")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            onSaveAnswer(answerDraft)
                            isEditingAnswer = false
                            justSaved = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Simpan")
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (justSaved) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Tersimpan",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        TextButton(
                            onClick = { isEditingAnswer = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (question.answer.isNullOrBlank()) "Catat jawaban" else "Ubah jawaban",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    TextButton(
                        onClick = { showAttachments = !showAttachments },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (attachments.isEmpty()) "Foto / VN" else "Lampiran (${attachments.size})",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showAttachments) {
                AttachmentSection(
                    attachments = attachments,
                    consultationId = consultationId,
                    title = "Lampiran",
                    emptyHint = "Tambahkan foto atau rekaman suara.",
                    onAddPhoto = onAddPhoto,
                    onAddVoiceNote = onAddVoice,
                    onDeleteAttachment = onDeleteAttachment,
                    onUpdateCaption = onUpdateAttachmentCaption
                )
            }
        }
    }
}

@Composable
private fun WorkspaceStepThreeResults(
    uiState: ConsultationWorkspaceUiState,
    consultationId: String,
    onManageNotesClick: () -> Unit,
    onManageFollowUpsClick: () -> Unit,
    onToggleFollowUp: (String, Boolean) -> Unit,
    onCreateFollowUpConsultation: (FollowUpAction?) -> Unit,
    onAddNotePhoto: (String?, String?) -> Unit,
    onAddNoteVoice: (Long, String?, String?) -> Unit,
    onDeleteAttachment: (Attachment) -> Unit,
    onUpdateAttachmentCaption: (String, String?) -> Unit,
    onOpenSummary: () -> Unit,
    onOpenCarryOver: () -> Unit,
    onMarkCompleted: () -> Unit,
    onPreviousStep: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Catatan Hasil
        SectionCard(
            title = "Catatan Hasil",
            action = {
                TextButton(onClick = onManageNotesClick) {
                    Text(if (uiState.note != null && uiState.note.isNotEmpty()) "Ubah" else "Tulis")
                }
            }
        ) {
            val note = uiState.note
            if (note == null || !note.isNotEmpty()) {
                Text(
                    text = "Belum ada catatan hasil.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!note.summary.isNullOrBlank()) {
                        WorkspaceNoteBlock(label = "Ringkasan", body = note.summary)
                    }
                    if (!note.providerInstruction.isNullOrBlank()) {
                        WorkspaceNoteBlock(label = "Arahan Dokter", body = note.providerInstruction)
                    }
                    if (!note.additionalNotes.isNullOrBlank()) {
                        WorkspaceNoteBlock(label = "Catatan Tambahan", body = note.additionalNotes)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(10.dp))

            AttachmentSection(
                attachments = uiState.additionalNoteAttachments,
                consultationId = consultationId,
                title = "Lampiran Tambahan",
                emptyHint = "Foto dokumen atau rekaman suara.",
                onAddPhoto = onAddNotePhoto,
                onAddVoiceNote = onAddNoteVoice,
                onDeleteAttachment = onDeleteAttachment,
                onUpdateCaption = onUpdateAttachmentCaption
            )
        }

        // 2. Tindak Lanjut Kunjungan Ini
        SectionCard(
            title = "Tindak Lanjut (${uiState.followUps.count { it.isCompleted }}/${uiState.followUps.size})",
            action = {
                TextButton(onClick = onManageFollowUpsClick) {
                    Text("Kelola")
                }
            }
        ) {
            if (uiState.followUps.isEmpty()) {
                Text(
                    text = "Belum ada tindak lanjut.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    uiState.followUps.forEach { action ->
                        val isPast = Validation.isDueDatePast(action.dueDate)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ChecklistItem(
                                title = action.text,
                                checked = action.isCompleted,
                                onCheckedChange = { checked -> onToggleFollowUp(action.id, checked) },
                                dueDate = action.dueDate,
                                isPastDue = isPast
                            )
                            if (!action.isCompleted) {
                                Row(
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    TextButton(
                                        onClick = { onCreateFollowUpConsultation(action) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Buat Kunjungan Baru", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onManageFollowUpsClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("+ Tindak Lanjut", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = { onCreateFollowUpConsultation(null) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Buat Kunjungan", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // 3. Tindakan Akhir
        SectionCard(title = "Tindakan Akhir") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (uiState.consultation?.status == ConsultationStatus.SCHEDULED) {
                    Button(
                        onClick = onMarkCompleted,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Tandai Kunjungan Selesai", fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = onOpenSummary,
                    colors = if (uiState.consultation?.status == ConsultationStatus.SCHEDULED) {
                        ButtonDefaults.filledTonalButtonColors()
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Bagikan / Ekspor PDF", fontWeight = FontWeight.Bold)
                }

                if (uiState.carryOverEligibleQuestions.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onOpenCarryOver,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Bawa ${uiState.carryOverEligibleQuestions.size} pertanyaan")
                    }
                }

                OutlinedButton(
                    onClick = onPreviousStep,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kembali ke Saat Kontrol")
                }
            }
        }
    }
}

@Composable
private fun WorkspaceNoteBlock(label: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun UnansweredQuestionsGuardDialog(
    unansweredCount: Int,
    onReview: () -> Unit,
    onDeferAllToFollowUp: () -> Unit,
    onContinueAnyway: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onReview,
        title = {
            Text(
                text = "$unansweredCount pertanyaan belum terjawab",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pilih tindakan sebelum masuk ke Hasil & Aksi.",
                    style = MaterialTheme.typography.bodyMedium
                )
                FilledTonalButton(
                    onClick = onDeferAllToFollowUp,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Simpan ke Tindak Lanjut")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onContinueAnyway) {
                Text("Tetap Lanjut")
            }
        },
        dismissButton = {
            TextButton(onClick = onReview) {
                Text("Tinjau")
            }
        }
    )
}

@Composable
fun DeferQuestionDialog(
    questionText: String,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedReason by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Simpan ke Tindak Lanjut", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = questionText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Alasan (opsional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DEFER_QUICK_REASONS) { reason ->
                        FilterChip(
                            selected = selectedReason == reason,
                            onClick = {
                                selectedReason = if (selectedReason == reason) null else reason
                            },
                            label = { Text(reason) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedReason) }) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
