package id.temankontrol.app.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.temankontrol.app.R
import id.temankontrol.app.core.designsystem.component.*
import id.temankontrol.app.domain.model.ConsultationSummary

@Composable
fun HomeScreen(
    onNavigateToDetail: (String) -> Unit,
    onNavigateToCreate: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToFollowUpCenter: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToReminders: () -> Unit = {},
    onNavigateToBackup: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToQuestions: (String) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToConsultationMode: (String) -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    HomeContent(
        uiState = uiState,
        onConsultationClick = onNavigateToDetail,
        onCreateClick = onNavigateToCreate,
        onSeeAllConsultationsClick = onNavigateToHistory,
        onPastDueBannerClick = onNavigateToHistory,
        onFollowUpCenterClick = onNavigateToFollowUpCenter,
        onSettingsClick = onNavigateToSettings,
        onBackupClick = onNavigateToBackup
    )
}

@Composable
fun HomeContent(
    uiState: HomeUiState,
    onConsultationClick: (String) -> Unit,
    onCreateClick: () -> Unit,
    onSeeAllConsultationsClick: () -> Unit,
    onPastDueBannerClick: () -> Unit,
    onFollowUpCenterClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onRemindersClick: () -> Unit = {},
    onBackupClick: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onManageQuestionsClick: (String) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onStartConsultationMode: (String) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onToggleFollowUp: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    AppScaffold(
        topBar = {
            AppTopBar(
                title = "Beranda",
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            imageVector = if (uiState.accountSession != null) Icons.Default.CloudDone else Icons.Default.CloudQueue,
                            contentDescription = if (uiState.accountSession != null) "Tersinkron" else "Akun",
                            tint = if (uiState.accountSession != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateClick,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.action_add_consultation)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(14.dp)
            )
        },
        modifier = modifier
    ) { padding ->
        when {
            uiState.isLoading -> {
                LoadingView(modifier = Modifier.padding(padding))
            }
            uiState.isTotalEmpty -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    NoUpcomingCard(onCreateClick = onCreateClick)
                    HomeQuickActionList(
                        openFollowUpCount = 0,
                        onCreateSchedule = onCreateClick,
                        onOpenFollowUpCenter = onFollowUpCenterClick,
                        onOpenBackupSync = onBackupClick
                    )
                }
            }
            else -> {
                val heroConsultation = uiState.upcomingConsultations.firstOrNull()
                val remainingConsultations = if (uiState.upcomingConsultations.size > 1) {
                    uiState.upcomingConsultations.drop(1)
                } else {
                    emptyList()
                }

                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = padding.calculateTopPadding() + 8.dp,
                        bottom = padding.calculateBottomPadding() + 92.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (uiState.pastDueCount > 0) {
                        item {
                            PastDueNoticeStrip(
                                count = uiState.pastDueCount,
                                onClick = onPastDueBannerClick
                            )
                        }
                    }

                    item {
                        if (heroConsultation != null) {
                            UpcomingConsultationFlatCard(
                                summary = heroConsultation,
                                onClick = { onConsultationClick(heroConsultation.id.value) }
                            )
                        } else {
                            NoUpcomingCard(onCreateClick = onCreateClick)
                        }
                    }

                    item {
                        HomeQuickActionList(
                            openFollowUpCount = uiState.openFollowUps.size,
                            onCreateSchedule = onCreateClick,
                            onOpenFollowUpCenter = onFollowUpCenterClick,
                            onOpenBackupSync = onBackupClick
                        )
                    }

                    if (remainingConsultations.isNotEmpty()) {
                        item {
                            SectionCard(
                                title = "Jadwal Berikutnya",
                                action = {
                                    TextButton(onClick = onSeeAllConsultationsClick) {
                                        Text(stringResource(R.string.action_see_all))
                                    }
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    remainingConsultations.forEach { summary ->
                                        ConsultationCard(
                                            summary = summary,
                                            onClick = { onConsultationClick(summary.id.value) }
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
}

@Composable
private fun UpcomingConsultationFlatCard(
    summary: ConsultationSummary,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Kunjungan terdekat",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = DateUtils.formatRelativeDateTime(summary.appointmentAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = summary.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            val metaLine = buildString {
                append("${summary.questionCount} pertanyaan · Pengingat aktif")
                if (!summary.facilityName.isNullOrBlank()) {
                    append(" · ${summary.facilityName}")
                }
            }
            Text(
                text = metaLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Button(
                onClick = onClick,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Buka Kunjungan", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun NoUpcomingCard(
    onCreateClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Belum ada jadwal berikutnya.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Button(
                onClick = onCreateClick,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tambah Kunjungan", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun HomeQuickActionList(
    openFollowUpCount: Int,
    onCreateSchedule: () -> Unit,
    onOpenFollowUpCenter: () -> Unit,
    onOpenBackupSync: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HomeActionRow(
                icon = Icons.Default.AddCircleOutline,
                title = "Tambah Kunjungan",
                trailingText = null,
                onClick = onCreateSchedule
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            HomeActionRow(
                icon = Icons.Default.Checklist,
                title = "Pusat Tindak Lanjut",
                trailingText = if (openFollowUpCount > 0) "$openFollowUpCount aktif" else null,
                onClick = onOpenFollowUpCenter
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            HomeActionRow(
                icon = Icons.Default.Backup,
                title = "Cadangan & Akun",
                trailingText = null,
                onClick = onOpenBackupSync
            )
        }
    }
}

@Composable
private fun HomeActionRow(
    icon: ImageVector,
    title: String,
    trailingText: String?,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PastDueNoticeStrip(
    count: Int,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "$count jadwal terlewat",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
