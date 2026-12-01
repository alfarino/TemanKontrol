package id.temankontrol.app.feature.followup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.temankontrol.app.core.designsystem.component.*
import id.temankontrol.app.domain.model.FollowUpWithConsultation
import id.temankontrol.app.domain.validation.Validation

@Composable
fun AllFollowUpsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToConsultation: (String) -> Unit,
    onNavigateToHistory: () -> Unit,
    onCreateConsultationFromFollowUp: (FollowUpWithConsultation) -> Unit,
    viewModel: AllFollowUpsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AllFollowUpsContent(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onFilterChanged = viewModel::setShowCompleted,
        onToggleCompleted = viewModel::toggleCompleted,
        onNavigateToConsultation = onNavigateToConsultation,
        onNavigateToHistory = onNavigateToHistory,
        onCreateConsultationFromFollowUp = onCreateConsultationFromFollowUp
    )
}

@Composable
fun AllFollowUpsContent(
    uiState: AllFollowUpsUiState,
    onNavigateBack: () -> Unit,
    onFilterChanged: (Boolean) -> Unit,
    onToggleCompleted: (String, Boolean) -> Unit,
    onNavigateToConsultation: (String) -> Unit,
    onNavigateToHistory: () -> Unit,
    onCreateConsultationFromFollowUp: (FollowUpWithConsultation) -> Unit,
    modifier: Modifier = Modifier
) {
    AppScaffold(
        topBar = {
            AppTopBar(
                title = "Pusat Tindak Lanjut",
                onNavigateBack = onNavigateBack
            )
        },
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                FilterChip(
                    selected = !uiState.showCompleted,
                    onClick = { onFilterChanged(false) },
                    label = { Text("Perlu Dikerjakan (${uiState.openCount})") }
                )
                FilterChip(
                    selected = uiState.showCompleted,
                    onClick = { onFilterChanged(true) },
                    label = { Text("Semua (${uiState.totalCount})") }
                )
            }

            when {
                uiState.isLoading -> {
                    LoadingView(modifier = Modifier.fillMaxSize())
                }
                uiState.groups.isEmpty() -> {
                    EmptyView(
                        title = if (uiState.totalCount == 0) {
                            "Belum ada rencana tindak lanjut."
                        } else {
                            "Semua tindak lanjut sudah selesai."
                        },
                        actionText = if (uiState.totalCount == 0) "Lihat Jadwal Kunjungan" else "Tampilkan Semua",
                        onActionClick = {
                            if (uiState.totalCount == 0) onNavigateToHistory() else onFilterChanged(true)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 32.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(uiState.groups, key = { it.consultationId.value }) { group ->
                            ConsultationFollowUpGroupCard(
                                group = group,
                                onOpenConsultation = { onNavigateToConsultation(group.consultationId.value) },
                                onToggleCompleted = onToggleCompleted,
                                onCreateConsultation = onCreateConsultationFromFollowUp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsultationFollowUpGroupCard(
    group: FollowUpConsultationGroup,
    onOpenConsultation: () -> Unit,
    onToggleCompleted: (String, Boolean) -> Unit,
    onCreateConsultation: (FollowUpWithConsultation) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.consultationTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(DateUtils.formatRelativeDateTime(group.consultationAppointmentAt))
                            if (!group.facilityName.isNullOrBlank()) {
                                append(" • ")
                                append(group.facilityName)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = onOpenConsultation,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Kunjungan", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                group.items.forEach { item ->
                    val isPast = !item.action.isCompleted && Validation.isDueDatePast(item.action.dueDate)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChecklistItem(
                            title = item.action.text,
                            checked = item.action.isCompleted,
                            onCheckedChange = { checked -> onToggleCompleted(item.action.id, checked) },
                            dueDate = item.action.dueDate,
                            isPastDue = isPast
                        )
                        if (!item.action.isCompleted) {
                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = { onCreateConsultation(item) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddCircleOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Buat Kunjungan Baru",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
