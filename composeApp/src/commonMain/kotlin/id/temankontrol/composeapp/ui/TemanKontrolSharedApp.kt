package id.temankontrol.composeapp.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import id.temankontrol.composeapp.data.KmpActionOutcome
import id.temankontrol.composeapp.data.KmpAppStore
import id.temankontrol.composeapp.domain.*
import id.temankontrol.composeapp.platform.*
import id.temankontrol.shared.dto.SyncAttachmentMetaDto
import id.temankontrol.shared.dto.SyncConsultationDto
import id.temankontrol.shared.dto.SyncQuestionDto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object SharedThemeTokens {
    val HeroTealStart = Color(0xFF0B6E72)
    val HeroTealEnd = Color(0xFF14919B)
    val AccentCoral = Color(0xFFF97316)
    val PorcelainMint = Color(0xFFF3F8F8)
    val DeepInk = Color(0xFF141D1E)
    val SubtleBorder = Color(0x24141D1E)
}

sealed interface KmpRoute {
    data object Home : KmpRoute
    data object History : KmpRoute
    data object Settings : KmpRoute
    data object ReminderSettings : KmpRoute
    data class Auth(val fromOnboarding: Boolean = false) : KmpRoute
    data object AccountSync : KmpRoute
    data object Backup : KmpRoute
    data object About : KmpRoute
    data object AllFollowUps : KmpRoute
    data class ConsultationForm(
        val editId: String? = null,
        val sourceConsultationId: String? = null,
        val prefillTitle: String? = null,
        val prefillReason: String? = null,
        val prefillFacility: String? = null,
        val prefillProvider: String? = null,
        val prefillDueDateMillis: Long? = null
    ) : KmpRoute
    data class ConsultationDetail(val consultationId: String, val initialStep: Int = 1) : KmpRoute
    data class QuestionManager(val consultationId: String) : KmpRoute
    data class ConsultationMode(val consultationId: String) : KmpRoute
    data class NoteEditor(val consultationId: String) : KmpRoute
    data class FollowUpManager(val consultationId: String) : KmpRoute
    data class SummaryPreview(val consultationId: String) : KmpRoute
}

@Composable
fun TemanKontrolSharedPreviewApp(
    onTriggerTestAlarm: (() -> Unit)? = null
) {
    val store = remember { KmpAppStore(autoStartSyncLoop = true) }
    TemanKontrolCrossPlatformApp(
        store = store,
        biometricAuth = remember { createPlatformBiometricAuth() },
        alarmScheduler = remember { createPlatformAlarmScheduler() },
        mediaActions = remember { createPlatformMediaActions() },
        shareBridge = remember { createPlatformShareBridge() },
        onTriggerTestAlarm = onTriggerTestAlarm
    )
}

@Composable
fun TemanKontrolCrossPlatformApp(
    store: KmpAppStore,
    biometricAuth: PlatformBiometricAuth = remember { createPlatformBiometricAuth() },
    alarmScheduler: PlatformAlarmScheduler = remember { createPlatformAlarmScheduler() },
    mediaActions: PlatformMediaActions = remember { createPlatformMediaActions() },
    shareBridge: PlatformShareBridge = remember { createPlatformShareBridge() },
    isLockedExternal: Boolean = false,
    onUnlockExternal: () -> Unit = {},
    onTriggerTestAlarm: (() -> Unit)? = null
) {
    val state by store.state.collectAsState()
    val backStack = remember { mutableStateListOf<KmpRoute>(KmpRoute.Home) }
    val currentRoute = backStack.lastOrNull() ?: KmpRoute.Home

    var isLocked by remember { mutableStateOf(state.appLockEnabled && biometricAuth.canAuthenticate()) }
    LaunchedEffect(isLockedExternal) {
        if (isLockedExternal && state.appLockEnabled) {
            isLocked = true
        }
    }

    fun navigate(route: KmpRoute) {
        if (backStack.lastOrNull() != route) {
            backStack.add(route)
        }
    }

    fun navigateToHistoryClean() {
        backStack.clear()
        backStack.add(KmpRoute.Home)
        backStack.add(KmpRoute.History)
    }

    fun navigateBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    val baseDensity = LocalDensity.current
    val appFontScale = KmpAppFontScale.fromNameOrDefault(state.appFontScale)
    val effectiveDensity = Density(
        density = baseDensity.density,
        fontScale = (baseDensity.fontScale * appFontScale.scaleFactor).coerceIn(0.85f, 2.0f)
    )

    CompositionLocalProvider(LocalDensity provides effectiveDensity) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = SharedThemeTokens.HeroTealStart,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD5EFF0),
            onPrimaryContainer = Color(0xFF073E40),
            secondary = SharedThemeTokens.AccentCoral,
            secondaryContainer = Color(0xFFE5F2F2),
            onSecondaryContainer = SharedThemeTokens.DeepInk,
            background = SharedThemeTokens.PorcelainMint,
            onBackground = SharedThemeTokens.DeepInk,
            surface = Color.White,
            onSurface = SharedThemeTokens.DeepInk,
            surfaceVariant = Color(0xFFE7F0F0),
            onSurfaceVariant = Color(0xFF4B5C5E)
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SharedThemeTokens.PorcelainMint
        ) {
            when {
                isLocked -> {
                    KmpLockScreen(
                        onUnlockClick = {
                            biometricAuth.authenticate("Buka Kunci Teman Kontrol") { outcome ->
                                if (outcome == BiometricOutcome.AUTHENTICATED || outcome == BiometricOutcome.UNAVAILABLE) {
                                    isLocked = false
                                    onUnlockExternal()
                                }
                            }
                        }
                    )
                }
                !state.noticeAccepted -> {
                    KmpNoticeScreen(
                        onAccept = {
                            store.acceptNotice()
                            backStack.clear()
                            backStack.add(KmpRoute.Auth(fromOnboarding = true))
                        }
                    )
                }
                else -> {
                    when (val r = currentRoute) {
                        KmpRoute.Home -> KmpHomeScreen(
                            state = state,
                            onNavigate = ::navigate
                        )
                        KmpRoute.History -> KmpHistoryScreen(
                            state = state,
                            onBack = ::navigateBack,
                            onOpenDetail = { id -> navigate(KmpRoute.ConsultationDetail(id)) },
                            onStartConsultationMode = { id -> navigate(KmpRoute.ConsultationMode(id)) }
                        )
                        is KmpRoute.ConsultationForm -> KmpConsultationWorkspaceScreen(
                            state = state,
                            initialConsultationId = r.editId,
                            sourceConsultationId = r.sourceConsultationId,
                            prefillTitle = r.prefillTitle,
                            prefillReason = r.prefillReason,
                            prefillFacility = r.prefillFacility,
                            prefillProvider = r.prefillProvider,
                            prefillDueDateMillis = r.prefillDueDateMillis,
                            initialStep = 0,
                            store = store,
                            mediaActions = mediaActions,
                            onBack = ::navigateBack,
                            onNewConsultationSaved = ::navigateToHistoryClean,
                            onNavigate = ::navigate,
                            onDeleted = { navigateBack() }
                        )
                        is KmpRoute.ConsultationDetail -> KmpConsultationWorkspaceScreen(
                            state = state,
                            initialConsultationId = r.consultationId,
                            initialStep = (r.initialStep - 1).coerceIn(0, 2),
                            store = store,
                            mediaActions = mediaActions,
                            onBack = ::navigateBack,
                            onNewConsultationSaved = ::navigateToHistoryClean,
                            onNavigate = ::navigate,
                            onDeleted = { navigateBack() }
                        )
                        is KmpRoute.QuestionManager -> KmpQuestionManagerScreen(
                            state = state,
                            consultationId = r.consultationId,
                            store = store,
                            mediaActions = mediaActions,
                            onBack = ::navigateBack
                        )
                        is KmpRoute.ConsultationMode -> KmpConsultationModeScreen(
                            state = state,
                            consultationId = r.consultationId,
                            store = store,
                            mediaActions = mediaActions,
                            onBack = ::navigateBack,
                            onCreateFollowUpConsultation = { srcId, actionText, dueMillis ->
                                navigate(
                                    KmpRoute.ConsultationForm(
                                        sourceConsultationId = srcId,
                                        prefillTitle = actionText,
                                        prefillDueDateMillis = dueMillis
                                    )
                                )
                            }
                        )
                        is KmpRoute.NoteEditor -> KmpNoteEditorScreen(
                            state = state,
                            consultationId = r.consultationId,
                            store = store,
                            mediaActions = mediaActions,
                            onBack = ::navigateBack
                        )
                        is KmpRoute.FollowUpManager -> KmpFollowUpScreen(
                            state = state,
                            consultationId = r.consultationId,
                            store = store,
                            onBack = ::navigateBack,
                            onCreateConsultationFromFollowUp = { actionText, dueEpochDay, facility, provider ->
                                navigate(
                                    KmpRoute.ConsultationForm(
                                        sourceConsultationId = r.consultationId,
                                        prefillTitle = actionText,
                                        prefillFacility = facility,
                                        prefillProvider = provider,
                                        prefillDueDateMillis = dueEpochDay?.let { it * 86_400_000L + 7_200_000L }
                                    )
                                )
                            }
                        )
                        KmpRoute.AllFollowUps -> KmpAllFollowUpsScreen(
                            state = state,
                            store = store,
                            onBack = ::navigateBack,
                            onOpenConsultation = { id -> navigate(KmpRoute.ConsultationDetail(id)) },
                            onOpenHistory = ::navigateToHistoryClean,
                            onCreateConsultationFromFollowUp = { action, consult ->
                                navigate(
                                    KmpRoute.ConsultationForm(
                                        sourceConsultationId = consult.id,
                                        prefillTitle = action.text,
                                        prefillFacility = consult.facilityName,
                                        prefillProvider = consult.providerName,
                                        prefillDueDateMillis = action.dueDateEpochDay?.let { it * 86_400_000L + 7_200_000L }
                                    )
                                )
                            }
                        )
                        is KmpRoute.SummaryPreview -> KmpSummaryPreviewScreen(
                            state = state,
                            consultationId = r.consultationId,
                            store = store,
                            shareBridge = shareBridge,
                            onBack = ::navigateBack
                        )
                        KmpRoute.Settings -> KmpSettingsScreen(
                            state = state,
                            biometricAuth = biometricAuth,
                            store = store,
                            onBack = ::navigateBack,
                            onNavigate = ::navigate
                        )
                        KmpRoute.ReminderSettings -> KmpReminderSettingsScreen(
                            state = state,
                            store = store,
                            alarmScheduler = alarmScheduler,
                            onTriggerTestAlarm = onTriggerTestAlarm,
                            onBack = ::navigateBack
                        )
                        is KmpRoute.Auth -> KmpAuthScreen(
                            store = store,
                            onBack = if (r.fromOnboarding) null else ::navigateBack,
                            onAuthSuccess = {
                                backStack.clear()
                                backStack.add(KmpRoute.Home)
                            },
                            onContinueGuest = {
                                if (r.fromOnboarding) {
                                    backStack.clear()
                                    backStack.add(KmpRoute.Home)
                                } else {
                                    navigateBack()
                                }
                            }
                        )
                        KmpRoute.AccountSync -> KmpAccountSyncScreen(
                            state = state,
                            store = store,
                            onBack = ::navigateBack,
                            onNavigateToLogin = { navigate(KmpRoute.Auth()) },
                            onNavigateToBackup = { navigate(KmpRoute.Backup) }
                        )
                        KmpRoute.Backup -> KmpBackupScreen(
                            state = state,
                            store = store,
                            shareBridge = shareBridge,
                            onBack = ::navigateBack
                        )
                        KmpRoute.About -> KmpAboutScreen(onBack = ::navigateBack)
                    }
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KmpTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.White,
            titleContentColor = SharedThemeTokens.DeepInk
        )
    )
}

@Composable
fun KmpSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, SharedThemeTokens.SubtleBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SharedThemeTokens.DeepInk,
                    modifier = Modifier.weight(1f)
                )
                if (actionText != null && onActionClick != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = onActionClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        Text(actionText, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun KmpLockScreen(onUnlockClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().padding(32.dp)
    ) {
        Surface(shape = CircleShape, color = Color(0xFFD5EFF0), modifier = Modifier.size(84.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = SharedThemeTokens.HeroTealStart, modifier = Modifier.size(40.dp))
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text("Teman Kontrol Terkunci", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Verifikasi Face ID / Sandi Perangkat untuk melindungi catatan kesehatan pribadi Anda.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onUnlockClick, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text("Buka Kunci", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun KmpNoticeScreen(onAccept: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().systemBarsPadding().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(SharedThemeTokens.HeroTealStart, SharedThemeTokens.HeroTealEnd)))
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.MedicalInformation, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                    Text("Selamat Datang di Teman Kontrol", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text("Pendamping persiapan konsultasi kesehatan Anda (${platformName()}).", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
                }
            }
            KmpSectionCard(title = "Penting untuk Diketahui") {
                Text("1. Teman Kontrol bukan alat diagnosis medis, bukan layanan telemedicine, dan bukan layanan gawat darurat.", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Text("2. Seluruh data tersimpan offline-first di perangkat Anda dan dapat disinkronkan secara aman ke akun cloud Supabase bila Anda memilih masuk.", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Text("3. Selaras dengan UU PDP No. 27 Tahun 2022, Anda berhak mengekspor cadangan maupun menghapus akun beserta seluruh data secara permanen kapan saja.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onAccept,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("Saya Mengerti & Lanjutkan", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun KmpHomeScreen(
    state: KmpLocalDatabaseState,
    onNavigate: (KmpRoute) -> Unit
) {
    val now = remember { currentTimeMillis() }
    val scheduled = state.consultations.filter { it.status == "SCHEDULED" }.sortedBy { it.appointmentAtMillis }
    val pastDueCount = scheduled.count { it.appointmentAtMillis < now }
    val upcoming = scheduled.firstOrNull { it.appointmentAtMillis >= now } ?: scheduled.firstOrNull()
    val openFollowUpsCount = state.followUps.count { !it.isCompleted }

    Scaffold(
        topBar = {
            KmpTopBar(
                title = "Beranda",
                actions = {
                    IconButton(onClick = {
                        onNavigate(if (state.accountSession != null) KmpRoute.AccountSync else KmpRoute.Auth())
                    }) {
                        Icon(
                            imageVector = if (state.accountSession != null) Icons.Default.CloudDone else Icons.Default.CloudQueue,
                            contentDescription = "Akun",
                            tint = if (state.accountSession != null) SharedThemeTokens.HeroTealStart else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        containerColor = SharedThemeTokens.PorcelainMint,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onNavigate(KmpRoute.ConsultationForm(null)) },
                containerColor = SharedThemeTokens.HeroTealStart,
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Kunjungan")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (pastDueCount > 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFDEDED),
                    border = BorderStroke(1.dp, Color(0xFFD32F2F)),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onNavigate(KmpRoute.History) }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFD32F2F), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("$pastDueCount jadwal terlewat", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFFD32F2F), modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFD32F2F))
                    }
                }
            }

            if (upcoming != null) {
                val qCount = state.questions.count { it.consultationId == upcoming.id }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SharedThemeTokens.HeroTealStart.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onNavigate(KmpRoute.ConsultationDetail(upcoming.id)) }
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Kunjungan terdekat", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = SharedThemeTokens.HeroTealStart)
                            Text(KmpDateUtils.formatRelative(upcoming.appointmentAtMillis, now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(upcoming.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = SharedThemeTokens.DeepInk)
                        Text(
                            text = "$qCount pertanyaan · Pengingat aktif${upcoming.facilityName?.let { " · $it" }.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { onNavigate(KmpRoute.ConsultationDetail(upcoming.id)) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Buka Kunjungan", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                KmpSectionCard(title = "Belum ada jadwal berikutnya.") {
                    Button(onClick = { onNavigate(KmpRoute.ConsultationForm(null)) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Tambah Kunjungan")
                    }
                }
            }

            // 1-column monochrome quick action list (anti-slop)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, SharedThemeTokens.SubtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    KmpHomeActionRow(Icons.Default.AddCircleOutline, "Tambah Kunjungan", null) { onNavigate(KmpRoute.ConsultationForm(null)) }
                    HorizontalDivider(color = SharedThemeTokens.SubtleBorder, modifier = Modifier.padding(horizontal = 16.dp))
                    KmpHomeActionRow(Icons.Default.DateRange, "Jadwal & Riwayat", if (scheduled.isNotEmpty()) "${scheduled.size} jadwal" else null) { onNavigate(KmpRoute.History) }
                    HorizontalDivider(color = SharedThemeTokens.SubtleBorder, modifier = Modifier.padding(horizontal = 16.dp))
                    KmpHomeActionRow(Icons.Default.Checklist, "Pusat Tindak Lanjut", if (openFollowUpsCount > 0) "$openFollowUpsCount aktif" else null) { onNavigate(KmpRoute.AllFollowUps) }
                    HorizontalDivider(color = SharedThemeTokens.SubtleBorder, modifier = Modifier.padding(horizontal = 16.dp))
                    KmpHomeActionRow(Icons.Default.Alarm, "Pengingat", null) { onNavigate(KmpRoute.ReminderSettings) }
                    HorizontalDivider(color = SharedThemeTokens.SubtleBorder, modifier = Modifier.padding(horizontal = 16.dp))
                    KmpHomeActionRow(Icons.Default.Settings, "Pengaturan & Cadangan", null) { onNavigate(KmpRoute.Settings) }
                }
            }
            Spacer(modifier = Modifier.height(64.dp))
        }
    }
}

@Composable
private fun KmpHomeActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    trailing: String?,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = SharedThemeTokens.DeepInk, modifier = Modifier.weight(1f))
        if (!trailing.isNullOrBlank()) {
            Text(trailing, style = MaterialTheme.typography.labelMedium, color = SharedThemeTokens.HeroTealStart, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun sortKmpConsultationsForHistory(
    list: List<SyncConsultationDto>,
    nowMillis: Long
): List<SyncConsultationDto> {
    fun group(c: SyncConsultationDto): Int = when {
        c.status == "SCHEDULED" && c.appointmentAtMillis < nowMillis -> 0
        c.status == "SCHEDULED" -> 1
        else -> 2
    }
    return list.sortedWith { a, b ->
        val gA = group(a)
        val gB = group(b)
        if (gA != gB) {
            gA.compareTo(gB)
        } else {
            when (gA) {
                1 -> a.appointmentAtMillis.compareTo(b.appointmentAtMillis)
                else -> b.appointmentAtMillis.compareTo(a.appointmentAtMillis)
            }
        }
    }
}

@Composable
private fun KmpHistoryScreen(
    state: KmpLocalDatabaseState,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onStartConsultationMode: (String) -> Unit
) {
    var filter by remember { mutableStateOf("ALL") }
    var search by remember { mutableStateOf("") }
    var pendingStartTarget by remember { mutableStateOf<SyncConsultationDto?>(null) }
    val now = remember { currentTimeMillis() }

    pendingStartTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingStartTarget = null },
            title = { Text("Mulai Konsultasi Fokus?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Masuk ke mode layar penuh untuk \"${target.title}\" agar daftar pertanyaan mudah dibaca bersama tenaga kesehatan?")
            },
            confirmButton = {
                Button(onClick = {
                    pendingStartTarget = null
                    onStartConsultationMode(target.id)
                }) {
                    Text("Mulai Konsultasi")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingStartTarget = null }) {
                    Text("Batal")
                }
            }
        )
    }

    val filtered = sortKmpConsultationsForHistory(
        state.consultations.filter { c ->
            (filter == "ALL" || c.status == filter) &&
                (search.isBlank() || c.title.contains(search, ignoreCase = true) || c.reason.contains(search, ignoreCase = true))
        },
        nowMillis = now
    )

    Scaffold(topBar = { KmpTopBar("Jadwal & Riwayat Kunjungan", onBack) }, containerColor = SharedThemeTokens.PorcelainMint) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Cari judul atau keluhan…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "Semua", "SCHEDULED" to "Terjadwal", "COMPLETED" to "Selesai", "CANCELLED" to "Batal").forEach { (key, label) ->
                    FilterChip(selected = filter == key, onClick = { filter = key }, label = { Text(label) })
                }
            }
            if (filtered.isEmpty()) {
                KmpSectionCard(title = "Tidak Ada Kunjungan") {
                    Text("Belum ada kunjungan pada filter ini.", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                filtered.forEach { c ->
                    val isScheduled = c.status == "SCHEDULED"
                    val isPastDue = isScheduled && c.appointmentAtMillis < now
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isPastDue) Color(0xFFFDEDED) else Color.White,
                        border = BorderStroke(
                            width = if (isPastDue) 1.5.dp else 1.dp,
                            color = if (isPastDue) Color(0xFFD32F2F) else SharedThemeTokens.SubtleBorder
                        ),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onOpenDetail(c.id) }
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isPastDue) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFD32F2F).copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFD32F2F), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Terlewat • Perlu Diperbarui", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFFD32F2F))
                                    }
                                }
                            }
                            Text(c.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = SharedThemeTokens.DeepInk)
                            Text(
                                text = KmpDateUtils.formatDateTime(c.appointmentAtMillis),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isPastDue) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Status: ${statusLabel(c.status)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isPastDue) Color(0xFFD32F2F) else SharedThemeTokens.HeroTealStart
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = { onOpenDetail(c.id) }, shape = RoundedCornerShape(12.dp)) {
                                    Text("Lihat Detail")
                                }
                                if (isScheduled) {
                                    FilledTonalButton(
                                        onClick = { pendingStartTarget = c },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Mulai Konsultasi", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Mulai", fontWeight = FontWeight.Bold)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KmpConsultationWorkspaceScreen(
    state: KmpLocalDatabaseState,
    initialConsultationId: String?,
    sourceConsultationId: String? = null,
    prefillTitle: String? = null,
    prefillReason: String? = null,
    prefillFacility: String? = null,
    prefillProvider: String? = null,
    prefillDueDateMillis: Long? = null,
    initialStep: Int = 0,
    store: KmpAppStore,
    mediaActions: PlatformMediaActions,
    onBack: () -> Unit,
    onNewConsultationSaved: () -> Unit,
    onNavigate: (KmpRoute) -> Unit,
    onDeleted: () -> Unit
) {
    val isCreationFlow = initialConsultationId == null
    val activeId = initialConsultationId
    val consultation = activeId?.let { id -> state.consultations.find { it.id == id } }
    val sourceConsultation = sourceConsultationId?.let { id -> state.consultations.find { it.id == id } }
    val sourceOpenFollowUps = remember(sourceConsultationId, state.followUps) {
        if (sourceConsultationId == null) emptyList()
        else state.followUps.filter { it.consultationId == sourceConsultationId && !it.isCompleted }.map { it.text }
    }
    var draftQuestions by remember(initialConsultationId, sourceConsultationId) {
        val preloaded = if (isCreationFlow && sourceConsultationId != null) {
            val now = currentTimeMillis()
            val seen = mutableSetOf<String>()
            state.questions
                .filter { it.consultationId == sourceConsultationId && (!it.isDiscussed || it.answer?.trim()?.startsWith(KMP_DEFERRED_PREFIX) == true) }
                .filter { seen.add(KmpValidation.normalizeDuplicate(it.text)) }
                .mapIndexed { i, q ->
                    SyncQuestionDto(
                        id = "draft-$now-$i",
                        consultationId = "draft",
                        text = q.text,
                        isPriority = q.isPriority,
                        isDiscussed = false,
                        createdAtMillis = now + i,
                        updatedAtMillis = now + i
                    )
                }
                .sortedWith(compareByDescending<SyncQuestionDto> { it.isPriority }.thenBy { it.createdAtMillis })
        } else {
            emptyList()
        }
        mutableStateOf(preloaded)
    }

    val initMillis = remember(initialConsultationId, sourceConsultationId, prefillDueDateMillis) {
        when {
            consultation != null -> consultation.appointmentAtMillis
            prefillDueDateMillis != null && sourceConsultation != null -> {
                val d = KmpDateUtils.toLocalParts(prefillDueDateMillis)
                val t = KmpDateUtils.toLocalParts(sourceConsultation.appointmentAtMillis)
                KmpDateUtils.fromLocalParts(d.year, d.month, d.day, t.hour, t.minute)
            }
            prefillDueDateMillis != null -> prefillDueDateMillis
            sourceConsultation != null -> {
                val t = KmpDateUtils.toLocalParts(sourceConsultation.appointmentAtMillis)
                val tomorrow = KmpDateUtils.toLocalParts(currentTimeMillis() + 86_400_000L)
                KmpDateUtils.fromLocalParts(tomorrow.year, tomorrow.month, tomorrow.day, t.hour, t.minute)
            }
            else -> currentTimeMillis() + 86_400_000L
        }
    }
    val initParts = remember(initMillis) { KmpDateUtils.toLocalParts(initMillis) }

    var title by remember(initialConsultationId, sourceConsultationId) {
        mutableStateOf(
            consultation?.title
                ?: prefillTitle?.trim()?.take(KmpValidation.MAX_CONSULTATION_TITLE)?.takeIf { it.isNotBlank() }
                ?: sourceConsultation?.let { buildKmpFollowUpTitle(it.title) }
                ?: ""
        )
    }
    var reason by remember(initialConsultationId, sourceConsultationId) {
        mutableStateOf(
            consultation?.reason
                ?: prefillReason?.trim()?.take(KmpValidation.MAX_CONSULTATION_REASON)?.takeIf { it.isNotBlank() }
                ?: sourceConsultation?.let { buildKmpFollowUpDescription(it.title, sourceOpenFollowUps) }
                ?: ""
        )
    }
    var facility by remember(initialConsultationId, sourceConsultationId) {
        mutableStateOf(consultation?.facilityName ?: prefillFacility ?: sourceConsultation?.facilityName.orEmpty())
    }
    var provider by remember(initialConsultationId, sourceConsultationId) {
        mutableStateOf(consultation?.providerName ?: prefillProvider ?: sourceConsultation?.providerName.orEmpty())
    }
    var year by remember(initialConsultationId) { mutableStateOf(initParts.year) }
    var month by remember(initialConsultationId) { mutableStateOf(initParts.month) }
    var day by remember(initialConsultationId) { mutableStateOf(initParts.day) }
    var hour by remember(initialConsultationId) { mutableStateOf(initParts.hour) }
    var minute by remember(initialConsultationId) { mutableStateOf(initParts.minute) }
    var formDirty by remember(initialConsultationId) { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var stepOneSaved by remember { mutableStateOf(false) }

    var currentStep by remember(initialConsultationId) {
        mutableStateOf(
            if (consultation?.status == "COMPLETED") 2 else initialStep.coerceIn(0, 2)
        )
    }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCarryOverDialog by remember { mutableStateOf(false) }
    var showUnansweredGuard by remember { mutableStateOf(false) }
    var questionToDefer by remember { mutableStateOf<SyncQuestionDto?>(null) }
    var undoToken by remember { mutableStateOf<KmpUndoDeferToken?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    var showQuestionDialog by remember { mutableStateOf(false) }
    var editingQuestion by remember { mutableStateOf<SyncQuestionDto?>(null) }
    var qInputText by remember { mutableStateOf("") }
    var qInputPriority by remember { mutableStateOf(false) }
    var qInputError by remember { mutableStateOf<String?>(null) }
    var showSuggestionsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(stepOneSaved) {
        if (stepOneSaved) {
            delay(1_200L)
            stepOneSaved = false
        }
    }
    LaunchedEffect(infoMessage) {
        if (infoMessage != null) {
            delay(2_000L)
            infoMessage = null
        }
    }
    LaunchedEffect(undoToken) {
        if (undoToken != null) {
            delay(2_200L)
            undoToken = null
        }
    }

    val questions = if (isCreationFlow) {
        draftQuestions
    } else {
        activeId?.let { cid ->
            state.questions.filter { it.consultationId == cid }
                .sortedWith(compareByDescending<SyncQuestionDto> { it.isPriority }.thenBy { it.createdAtMillis })
        }.orEmpty()
    }
    val note = activeId?.let { cid -> state.notes.find { it.consultationId == cid } }
    val followUps = activeId?.let { cid -> state.followUps.filter { it.consultationId == cid } }.orEmpty()
    val attachments = activeId?.let { cid -> state.attachments.filter { it.consultationId == cid } }.orEmpty()
    val additionalNoteAttachments = attachments.filter { it.target == "ADDITIONAL_NOTE" }
    val unansweredCount = questions.count { !it.isDiscussed }
    val deferredCount = questions.count { it.isDiscussed && it.answer?.trim()?.startsWith(KMP_DEFERRED_PREFIX) == true }
    val answeredCount = questions.count { it.isDiscussed && it.answer?.trim()?.startsWith(KMP_DEFERRED_PREFIX) != true }
    val carryOverEligible = questions.filter { !it.isDiscussed || it.answer?.trim()?.startsWith(KMP_DEFERRED_PREFIX) == true }

    fun validateStepOne(): Boolean {
        val err = KmpValidation.validateConsultation(title, reason, facility.ifBlank { null }, provider.ifBlank { null })
        formError = err
        return err == null
    }

    fun saveExistingStepOne(targetStep: Int?) {
        val cid = activeId ?: return
        val atMillis = KmpDateUtils.fromLocalParts(year, month, day, hour, minute)
        when (val res = store.saveConsultation(cid, title, atMillis, reason, facility.ifBlank { null }, provider.ifBlank { null })) {
            is KmpActionOutcome.Ok -> {
                formDirty = false
                formError = null
                if (targetStep != null) currentStep = targetStep else stepOneSaved = true
            }
            is KmpActionOutcome.Err -> formError = res.message
        }
    }

    fun commitNewConsultation() {
        if (!validateStepOne()) {
            currentStep = 0
            return
        }
        val atMillis = KmpDateUtils.fromLocalParts(year, month, day, hour, minute)
        when (val res = store.saveConsultation(null, title, atMillis, reason, facility.ifBlank { null }, provider.ifBlank { null })) {
            is KmpActionOutcome.Ok -> {
                val newId = res.data
                draftQuestions.forEach { q ->
                    store.saveQuestion(newId, null, q.text, q.isPriority, q.answer)
                }
                formDirty = false
                formError = null
                onNewConsultationSaved()
            }
            is KmpActionOutcome.Err -> {
                formError = res.message
                currentStep = 0
            }
        }
    }

    fun attemptStep(target: Int) {
        when {
            target == currentStep -> Unit
            isCreationFlow -> {
                if (target == 1) {
                    if (validateStepOne()) currentStep = 1
                } else {
                    currentStep = 0
                }
            }
            currentStep == 0 && formDirty -> saveExistingStepOne(target)
            target == 2 && currentStep == 1 && unansweredCount > 0 -> showUnansweredGuard = true
            else -> currentStep = target
        }
    }

    if (showDeleteDialog && activeId != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Hapus Kunjungan?") },
            text = { Text("Seluruh data kunjungan ini akan dihapus permanen.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        store.deleteConsultation(activeId!!)
                        onDeleted()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Batal") } }
        )
    }

    if (showUnansweredGuard && activeId != null) {
        AlertDialog(
            onDismissRequest = { showUnansweredGuard = false },
            title = { Text("$unansweredCount pertanyaan belum terjawab", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih tindakan sebelum masuk ke Hasil & Aksi.", style = MaterialTheme.typography.bodySmall)
                    FilledTonalButton(
                        onClick = {
                            showUnansweredGuard = false
                            val n = store.deferAllUnansweredToFollowUp(activeId!!)
                            currentStep = 2
                            if (n > 0) infoMessage = "$n pertanyaan disimpan ke tindak lanjut."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Simpan ke Tindak Lanjut") }
                }
            },
            confirmButton = { TextButton(onClick = { showUnansweredGuard = false; currentStep = 2 }) { Text("Tetap Lanjut") } },
            dismissButton = { TextButton(onClick = { showUnansweredGuard = false }) { Text("Tinjau") } }
        )
    }

    questionToDefer?.let { targetQ ->
        var selectedReason by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { questionToDefer = null },
            title = { Text("Simpan ke Tindak Lanjut", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(targetQ.text, style = MaterialTheme.typography.bodyMedium)
                    Text("Alasan (opsional)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    KMP_DEFER_QUICK_REASONS.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { r ->
                                FilterChip(
                                    selected = selectedReason == r,
                                    onClick = { selectedReason = if (selectedReason == r) null else r },
                                    label = { Text(r, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    undoToken = store.deferQuestionToFollowUp(targetQ.id, selectedReason)
                    questionToDefer = null
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { questionToDefer = null }) { Text("Batal") } }
        )
    }

    if (showQuestionDialog && (isCreationFlow || activeId != null)) {
        AlertDialog(
            onDismissRequest = { showQuestionDialog = false; qInputError = null },
            title = { Text(if (editingQuestion == null) "Tambah Pertanyaan" else "Ubah Pertanyaan", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (qInputError != null) Text(qInputError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Apa", "Bagaimana", "Mengapa").forEach { starter ->
                            SuggestionChip(
                                onClick = {
                                    qInputText = if (qInputText.isBlank()) "$starter " else "$starter ${qInputText.trimStart().replaceFirstChar { it.lowercase() }}"
                                },
                                label = { Text("$starter…") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = qInputText,
                        onValueChange = { qInputText = it; qInputError = null },
                        label = { Text("Teks pertanyaan") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (KmpValidation.isClosedQuestion(qInputText)) {
                        Text("Tip: mulai dengan Apa / Bagaimana / Mengapa agar penjelasan lebih lengkap.", style = MaterialTheme.typography.labelSmall, color = SharedThemeTokens.AccentCoral)
                    }
                    OutlinedButton(onClick = { showSuggestionsDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Pilih dari 20 Saran Pertanyaan")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = qInputPriority, onCheckedChange = { qInputPriority = it })
                        Text("Tandai sebagai Prioritas")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (isCreationFlow) {
                        val clean = KmpValidation.normalizeLine(qInputText)
                        val norm = KmpValidation.normalizeDuplicate(clean)
                        when {
                            clean.isEmpty() -> qInputError = "Pertanyaan wajib diisi."
                            clean.length > KmpValidation.MAX_QUESTION -> qInputError = "Pertanyaan maksimal ${KmpValidation.MAX_QUESTION} karakter."
                            draftQuestions.any { it.id != editingQuestion?.id && KmpValidation.normalizeDuplicate(it.text) == norm } ->
                                qInputError = "Pertanyaan ini sudah ada di kunjungan ini."
                            else -> {
                                val now = currentTimeMillis()
                                val nextList = if (editingQuestion == null) {
                                    draftQuestions + SyncQuestionDto(
                                        id = "draft-$now-${draftQuestions.size}",
                                        consultationId = "draft",
                                        text = clean,
                                        isPriority = qInputPriority,
                                        isDiscussed = false,
                                        createdAtMillis = now,
                                        updatedAtMillis = now
                                    )
                                } else {
                                    draftQuestions.map { q ->
                                        if (q.id == editingQuestion!!.id) q.copy(text = clean, isPriority = qInputPriority, updatedAtMillis = now) else q
                                    }
                                }.sortedWith(compareByDescending<SyncQuestionDto> { it.isPriority }.thenBy { it.createdAtMillis })
                                draftQuestions = nextList
                                formDirty = true
                                showQuestionDialog = false
                                editingQuestion = null
                                qInputText = ""
                                qInputPriority = false
                                qInputError = null
                            }
                        }
                    } else {
                        when (val res = store.saveQuestion(activeId!!, editingQuestion?.id, qInputText, qInputPriority, editingQuestion?.answer)) {
                            is KmpActionOutcome.Ok -> {
                                showQuestionDialog = false
                                editingQuestion = null
                                qInputText = ""
                                qInputPriority = false
                                qInputError = null
                            }
                            is KmpActionOutcome.Err -> qInputError = res.message
                        }
                    }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showQuestionDialog = false }) { Text("Batal") } }
        )
    }

    if (showSuggestionsDialog) {
        AlertDialog(
            onDismissRequest = { showSuggestionsDialog = false },
            title = { Text("Saran Pertanyaan Terbuka", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                    KmpSuggestionCatalog.all.forEach { sug ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SharedThemeTokens.PorcelainMint,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                qInputText = sug.text
                                showSuggestionsDialog = false
                            }
                        ) {
                            Text(sug.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSuggestionsDialog = false }) { Text("Tutup") } }
        )
    }

    if (showCarryOverDialog && activeId != null) {
        val targets = state.consultations.filter { it.id != activeId && it.status == "SCHEDULED" }
        AlertDialog(
            onDismissRequest = { showCarryOverDialog = false },
            title = { Text("Bawa Pertanyaan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (targets.isEmpty()) {
                        Text("Belum ada kunjungan terjadwal tujuan.")
                    } else {
                        targets.forEach { target ->
                            OutlinedButton(
                                onClick = {
                                    val moved = store.carryOverUnfinishedQuestions(activeId!!, target.id)
                                    showCarryOverDialog = false
                                    infoMessage = "$moved pertanyaan dibawa ke ${target.title}."
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(target.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCarryOverDialog = false }) { Text("Tutup") } }
        )
    }

    Scaffold(
        topBar = {
            KmpTopBar(
                title = if (isCreationFlow) "Tambah Kunjungan" else (consultation?.title ?: "Detail Kunjungan"),
                onBack = {
                    if (isCreationFlow && currentStep == 1) currentStep = 0 else onBack()
                },
                actions = {
                    if (!isCreationFlow && activeId != null) {
                        IconButton(onClick = { onNavigate(KmpRoute.SummaryPreview(activeId)) }) {
                            Icon(Icons.Default.Share, contentDescription = "Bagikan")
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus")
                        }
                    }
                }
            )
        },
        containerColor = SharedThemeTokens.PorcelainMint
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            val kmpTabs = if (isCreationFlow) {
                listOf("1 · Persiapan", "2 · Saat Kontrol")
            } else {
                listOf("1 · Persiapan", "2 · Saat Kontrol", "3 · Hasil")
            }
            val safeStep = currentStep.coerceIn(0, kmpTabs.lastIndex)
            PrimaryTabRow(
                selectedTabIndex = safeStep,
                containerColor = Color.White,
                contentColor = SharedThemeTokens.HeroTealStart
            ) {
                kmpTabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = safeStep == idx,
                        onClick = { attemptStep(idx) },
                        text = {
                            Text(label, fontWeight = if (safeStep == idx) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    )
                }
            }

            if (undoToken != null) {
                Surface(color = SharedThemeTokens.DeepInk, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Disimpan ke tindak lanjut.", color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            undoToken?.let { store.undoDeferQuestion(it) }
                            undoToken = null
                        }) { Text("Urungkan", color = Color(0xFF8CF2F8)) }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (infoMessage != null) {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(infoMessage!!, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                    }
                }

                when (currentStep) {
                    0 -> {
                        if (sourceConsultation != null) {
                            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFD5EFF0)) {
                                Text("Dari: ${sourceConsultation.title}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                        if (formError != null) {
                            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                                Text(formError!!, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                            }
                        }
                        KmpSectionCard(title = "Data Kunjungan") {
                            OutlinedTextField(value = title, onValueChange = { title = it; formDirty = true; formError = null }, label = { Text("Judul Kunjungan*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(value = reason, onValueChange = { reason = it; formDirty = true; formError = null }, label = { Text("Deskripsi Kunjungan*") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(value = facility, onValueChange = { facility = it; formDirty = true }, label = { Text("Fasilitas Kesehatan (Opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(value = provider, onValueChange = { provider = it; formDirty = true }, label = { Text("Tenaga Kesehatan (Opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        KmpSectionCard(title = "Tanggal & Waktu") {
                            Text(KmpDateUtils.formatDateTime(KmpDateUtils.fromLocalParts(year, month, day, hour, minute)), fontWeight = FontWeight.Bold, color = SharedThemeTokens.HeroTealStart)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    val s = KmpDateUtils.toLocalParts(KmpDateUtils.fromLocalParts(year, month, day, hour, minute) + 86_400_000L)
                                    year = s.year; month = s.month; day = s.day; formDirty = true
                                }, modifier = Modifier.weight(1f)) { Text("+1 Hari") }
                                OutlinedButton(onClick = {
                                    val s = KmpDateUtils.toLocalParts(KmpDateUtils.fromLocalParts(year, month, day, hour, minute) - 86_400_000L)
                                    year = s.year; month = s.month; day = s.day; formDirty = true
                                }, modifier = Modifier.weight(1f)) { Text("-1 Hari") }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { hour = (hour + 1) % 24; formDirty = true }, modifier = Modifier.weight(1f)) { Text("Jam: ${hour.toString().padStart(2, '0')} (+)") }
                                OutlinedButton(onClick = { minute = (minute + 15) % 60; formDirty = true }, modifier = Modifier.weight(1f)) { Text("Menit: ${minute.toString().padStart(2, '0')} (+)") }
                            }
                        }
                        if (!isCreationFlow && activeId != null && (formDirty || stepOneSaved)) {
                            FilledTonalButton(
                                onClick = { saveExistingStepOne(null) },
                                enabled = !stepOneSaved,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) { Text(if (stepOneSaved) "✓ Tersimpan" else "Simpan Perubahan", fontWeight = FontWeight.SemiBold) }
                        }
                        Button(
                            onClick = { attemptStep(1) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text("Lanjut ke Tahap 2: Saat Kontrol", fontWeight = FontWeight.Bold) }
                    }

                    1 -> {
                        val progress = if (isCreationFlow) {
                            "${questions.size} disiapkan"
                        } else {
                            buildString {
                                append("$answeredCount/${questions.size} terjawab")
                                if (deferredCount > 0) append(" · $deferredCount ditindaklanjuti")
                            }
                        }
                        KmpSectionCard(
                            title = if (questions.isEmpty()) "Daftar Pertanyaan" else "Pertanyaan · $progress",
                            actionText = "+ Tambah",
                            onActionClick = {
                                editingQuestion = null
                                qInputText = ""
                                qInputPriority = false
                                qInputError = null
                                showQuestionDialog = true
                            }
                        ) {
                            if (questions.isEmpty()) {
                                Text("Belum ada pertanyaan.", style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        editingQuestion = null
                                        qInputText = ""
                                        qInputPriority = false
                                        qInputError = null
                                        showQuestionDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Tambah Pertanyaan") }
                            } else if (isCreationFlow) {
                                questions.forEachIndexed { idx, q ->
                                    if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = SharedThemeTokens.SubtleBorder)
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            if (q.isPriority) Text("Prioritas", style = MaterialTheme.typography.labelSmall, color = SharedThemeTokens.HeroTealStart, fontWeight = FontWeight.Bold)
                                            Text(q.text, fontWeight = FontWeight.Medium)
                                        }
                                        IconButton(onClick = {
                                            editingQuestion = q
                                            qInputText = q.text
                                            qInputPriority = q.isPriority
                                            qInputError = null
                                            showQuestionDialog = true
                                        }) { Icon(Icons.Default.Edit, contentDescription = "Ubah", modifier = Modifier.size(18.dp)) }
                                        IconButton(onClick = {
                                            draftQuestions = draftQuestions.filterNot { it.id == q.id }
                                        }) { Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) }
                                    }
                                }
                            } else {
                                val cid = activeId ?: return@KmpSectionCard
                                questions.forEachIndexed { idx, q ->
                                    var draftAnswer by remember(q.id, q.answer) { mutableStateOf(q.answer.orEmpty()) }
                                    var editing by remember(q.id) { mutableStateOf(false) }
                                    var savedTick by remember(q.id) { mutableStateOf(false) }
                                    val isDeferred = q.isDiscussed && q.answer?.trim()?.startsWith(KMP_DEFERRED_PREFIX) == true
                                    val qAtts = attachments.filter { it.questionId == q.id }
                                    LaunchedEffect(savedTick) {
                                        if (savedTick) {
                                            delay(1_200L)
                                            savedTick = false
                                        }
                                    }
                                    if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = SharedThemeTokens.SubtleBorder)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = q.isDiscussed, onCheckedChange = { store.setQuestionDiscussed(q.id, it) })
                                            Column(modifier = Modifier.weight(1f)) {
                                                if (q.isPriority || isDeferred) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        if (q.isPriority) Text("Prioritas", style = MaterialTheme.typography.labelSmall, color = SharedThemeTokens.HeroTealStart, fontWeight = FontWeight.Bold)
                                                        if (isDeferred) Text("Ditindaklanjuti", style = MaterialTheme.typography.labelSmall, color = SharedThemeTokens.AccentCoral, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                                Text(
                                                    text = q.text,
                                                    fontWeight = FontWeight.SemiBold,
                                                    textDecoration = if (q.isDiscussed && !isDeferred) TextDecoration.LineThrough else TextDecoration.None
                                                )
                                            }
                                            IconButton(onClick = {
                                                editingQuestion = q
                                                qInputText = q.text
                                                qInputPriority = q.isPriority
                                                qInputError = null
                                                showQuestionDialog = true
                                            }) { Icon(Icons.Default.Edit, contentDescription = "Ubah", modifier = Modifier.size(18.dp)) }
                                        }
                                        if (!q.answer.isNullOrBlank() && !editing) {
                                            Surface(shape = RoundedCornerShape(8.dp), color = SharedThemeTokens.PorcelainMint, modifier = Modifier.fillMaxWidth()) {
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(10.dp)) {
                                                    Text("Catatan Jawaban", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text(q.answer!!, style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                        }
                                        if (editing) {
                                            OutlinedTextField(value = draftAnswer, onValueChange = { draftAnswer = it }, label = { Text("Catatan Jawaban") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(onClick = {
                                                    store.saveQuestionAnswer(q.id, draftAnswer)
                                                    if (draftAnswer.isNotBlank()) store.setQuestionDiscussed(q.id, true)
                                                    editing = false
                                                    savedTick = true
                                                }) { Text("Simpan") }
                                                TextButton(onClick = { editing = false }) { Text("Batal") }
                                            }
                                        } else {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                TextButton(onClick = { editing = true }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                                    Text(if (savedTick) "✓ Tersimpan" else if (q.answer.isNullOrBlank()) "Catat jawaban" else "Ubah jawaban")
                                                }
                                                TextButton(onClick = { questionToDefer = q }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                                    Text("Ke Tindak Lanjut")
                                                }
                                            }
                                        }
                                        KmpAttachmentSection(qAtts, cid, q.id, "QUESTION", store, mediaActions)
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { currentStep = 0 }, modifier = Modifier.weight(1f)) { Text("Persiapan") }
                            if (isCreationFlow) {
                                Button(onClick = { commitNewConsultation() }, modifier = Modifier.weight(1.2f)) {
                                    Text("Simpan Kunjungan", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(onClick = { attemptStep(2) }, modifier = Modifier.weight(1.2f)) { Text("Tahap 3: Hasil") }
                            }
                        }
                    }

                    else -> {
                        val cid = activeId ?: return@Column
                        KmpSectionCard(title = "Catatan Hasil", actionText = "Ubah", onActionClick = { onNavigate(KmpRoute.NoteEditor(cid)) }) {
                            if (note == null || (note.summary.isNullOrBlank() && note.providerInstruction.isNullOrBlank() && note.additionalNotes.isNullOrBlank())) {
                                Text("Belum ada catatan hasil.", style = MaterialTheme.typography.bodySmall)
                            } else {
                                if (!note.summary.isNullOrBlank()) Text("Ringkasan: ${note.summary}", style = MaterialTheme.typography.bodySmall)
                                if (!note.providerInstruction.isNullOrBlank()) Text("Arahan: ${note.providerInstruction}", style = MaterialTheme.typography.bodySmall)
                                if (!note.additionalNotes.isNullOrBlank()) Text("Catatan: ${note.additionalNotes}", style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            KmpAttachmentSection(additionalNoteAttachments, cid, null, "ADDITIONAL_NOTE", store, mediaActions)
                        }

                        KmpSectionCard(title = "Tindak Lanjut (${followUps.size})", actionText = "Kelola", onActionClick = { onNavigate(KmpRoute.FollowUpManager(cid)) }) {
                            if (followUps.isEmpty()) {
                                Text("Belum ada tindak lanjut.", style = MaterialTheme.typography.bodySmall)
                            } else {
                                followUps.forEach { f ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                            Checkbox(checked = f.isCompleted, onCheckedChange = { store.toggleFollowUpCompleted(f.id) })
                                            Text(f.text, textDecoration = if (f.isCompleted) TextDecoration.LineThrough else TextDecoration.None, modifier = Modifier.weight(1f))
                                        }
                                        if (!f.isCompleted) {
                                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                                TextButton(onClick = {
                                                    onNavigate(
                                                        KmpRoute.ConsultationForm(
                                                            sourceConsultationId = cid,
                                                            prefillTitle = f.text,
                                                            prefillDueDateMillis = f.dueDateEpochDay?.let { it * 86_400_000L + 7_200_000L }
                                                        )
                                                    )
                                                }) { Text("Buat Kunjungan Baru", style = MaterialTheme.typography.labelSmall) }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            FilledTonalButton(
                                onClick = { onNavigate(KmpRoute.ConsultationForm(sourceConsultationId = cid)) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Buat Kunjungan Lanjutan") }
                        }

                        KmpSectionCard(title = "Tindakan Akhir") {
                            if (consultation?.status != "COMPLETED") {
                                Button(
                                    onClick = {
                                        store.setConsultationStatus(cid, "COMPLETED")
                                        infoMessage = "Kunjungan ditandai selesai."
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Tandai Kunjungan Selesai") }
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            OutlinedButton(
                                onClick = { onNavigate(KmpRoute.SummaryPreview(cid)) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Bagikan / Ekspor PDF") }
                            if (carryOverEligible.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(onClick = { showCarryOverDialog = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Bawa ${carryOverEligible.size} pertanyaan")
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(onClick = { currentStep = 1 }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                Text("Kembali ke Saat Kontrol")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KmpAttachmentSection(
    attachments: List<SyncAttachmentMetaDto>,
    consultationId: String,
    questionId: String?,
    target: String,
    store: KmpAppStore,
    mediaActions: PlatformMediaActions
) {
    var isRecording by remember { mutableStateOf(false) }
    var playingId by remember { mutableStateOf<String?>(null) }
    var mediaMsg by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    mediaActions.capturePhoto { picked ->
                        if (picked != null) store.addAttachment(consultationId, questionId, target, "PHOTO", picked)
                        else mediaMsg = "Tidak ada foto diambil."
                    }
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Kamera", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = {
                    mediaActions.pickPhoto { picked ->
                        if (picked != null) store.addAttachment(consultationId, questionId, target, "PHOTO", picked)
                    }
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Galeri", style = MaterialTheme.typography.labelSmall)
            }
            if (!isRecording) {
                OutlinedButton(
                    onClick = {
                        val started = mediaActions.startVoiceRecording { err -> mediaMsg = err }
                        if (started) isRecording = true
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Rekam VN", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                Button(
                    onClick = {
                        isRecording = false
                        mediaActions.stopVoiceRecording { picked ->
                            if (picked != null) store.addAttachment(consultationId, questionId, target, "VOICE", picked)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stop VN", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (mediaMsg != null) {
            Text(mediaMsg!!, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        attachments.forEach { att ->
            var captionText by remember(att.id, att.caption) { mutableStateOf(att.caption.orEmpty()) }
            var editCaption by remember(att.id) { mutableStateOf(false) }

            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF3F8F8), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (att.kind == "VOICE") Icons.Default.Mic else Icons.Default.Image,
                            contentDescription = null,
                            tint = SharedThemeTokens.HeroTealStart,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(att.caption ?: att.fileName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${KmpDateUtils.formatFileSize(att.sizeBytes)}${if (att.kind == "VOICE") " • ${KmpDateUtils.formatDurationMs(att.durationMs)}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (att.kind == "VOICE") {
                            IconButton(onClick = {
                                if (playingId == att.id) {
                                    mediaActions.stopVoice()
                                    playingId = null
                                } else {
                                    val bytes = store.readAttachmentBytes(att)
                                    if (bytes != null) {
                                        playingId = att.id
                                        mediaActions.playVoice(bytes, att.fileName) { playingId = null }
                                    } else {
                                        mediaMsg = "File audio sedang dipulihkan dari cloud."
                                    }
                                }
                            }) {
                                Icon(if (playingId == att.id) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = "Putar")
                            }
                        }
                        IconButton(onClick = { editCaption = !editCaption }) {
                            Icon(Icons.Default.Edit, contentDescription = "Judul Lampiran", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { store.deleteAttachment(att.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus", modifier = Modifier.size(18.dp))
                        }
                    }
                    if (editCaption) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = captionText, onValueChange = { captionText = it }, label = { Text("Keterangan") }, singleLine = true, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                store.updateAttachmentCaption(att.id, captionText)
                                editCaption = false
                            }) { Text("Simpan") }
                        }
                    }
                }
            }
        }
    }
}

fun statusLabel(status: String): String = when (status) {
    "COMPLETED" -> "Selesai"
    "CANCELLED" -> "Dibatalkan"
    else -> "Terjadwal"
}
