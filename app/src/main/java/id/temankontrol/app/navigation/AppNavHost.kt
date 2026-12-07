package id.temankontrol.app.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import androidx.navigation.toRoute
import id.temankontrol.app.R
import id.temankontrol.app.feature.about.AboutScreen
import id.temankontrol.app.feature.account.AccountSyncScreen
import id.temankontrol.app.feature.account.AuthScreen
import id.temankontrol.app.feature.backup.BackupScreen
import id.temankontrol.app.feature.consultation.detail.ConsultationWorkspaceScreen
import id.temankontrol.app.feature.consultation.mode.ConsultationModeScreen
import id.temankontrol.app.feature.followup.AllFollowUpsScreen
import id.temankontrol.app.feature.followup.FollowUpScreen
import id.temankontrol.app.feature.history.HistoryScreen
import id.temankontrol.app.feature.home.HomeScreen
import id.temankontrol.app.feature.note.NoteScreen
import id.temankontrol.app.feature.notice.NoticeScreen
import id.temankontrol.app.feature.question.QuestionScreen
import id.temankontrol.app.feature.reminder.ReminderSettingsScreen
import id.temankontrol.app.feature.settings.SettingsScreen
import id.temankontrol.app.feature.summary.SummaryPreviewScreen

private data class TopLevelDestination<T : Any>(
    val route: T,
    val labelRes: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

// v3.0 4-Tab Modern Bottom Navigation (FR-078): Beranda, Jadwal, Alarm, Akun
private val topLevelDestinations = listOf(
    TopLevelDestination(HomeRoute, R.string.nav_home, Icons.Default.Home),
    TopLevelDestination(HistoryRoute, R.string.nav_schedule, Icons.Default.DateRange),
    TopLevelDestination(ReminderSettingsRoute, R.string.nav_alarm, Icons.Default.Alarm),
    TopLevelDestination(SettingsRoute, R.string.nav_account, Icons.Default.AccountCircle)
)

@Composable
fun AppNavHost(
    isNoticeAccepted: Boolean,
    deepLinkConsultationId: String? = null,
    deepLinkOpenBackup: Boolean = false,
    onDeepLinkConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    LaunchedEffect(isNoticeAccepted, deepLinkConsultationId, deepLinkOpenBackup) {
        if (!isNoticeAccepted) return@LaunchedEffect
        if (!deepLinkConsultationId.isNullOrBlank()) {
            navController.navigate(ConsultationWorkspaceRoute(id = deepLinkConsultationId)) {
                launchSingleTop = true
            }
            onDeepLinkConsumed()
        } else if (deepLinkOpenBackup) {
            navController.navigate(BackupRoute) {
                launchSingleTop = true
            }
            onDeepLinkConsumed()
        }
    }

    val isTopLevelDestination = topLevelDestinations.any { topDest ->
        currentDestination?.hierarchy?.any { it.hasRoute(topDest.route::class) } == true
    }

    Scaffold(
        bottomBar = {
            if (isTopLevelDestination) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    topLevelDestinations.forEach { dest ->
                        val isSelected = currentDestination?.hierarchy?.any { it.hasRoute(dest.route::class) } == true
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = {
                                if (!isSelected) {
                                    navigateToTopLevel(navController, dest.route)
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(stringResource(dest.labelRes)) }
                        )
                    }
                }
            }
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = if (isNoticeAccepted) HomeRoute else NoticeRoute,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable<NoticeRoute> {
                NoticeScreen(
                    onNavigateToHome = {
                        navController.navigate(LoginRoute(fromOnboarding = true)) {
                            popUpTo(NoticeRoute) { inclusive = true }
                        }
                    }
                )
            }

            composable<HomeRoute> {
                HomeScreen(
                    onNavigateToDetail = { id ->
                        navController.navigate(ConsultationWorkspaceRoute(id = id))
                    },
                    onNavigateToCreate = {
                        navController.navigate(ConsultationWorkspaceRoute())
                    },
                    onNavigateToHistory = {
                        navigateToTopLevel(navController, HistoryRoute)
                    },
                    onNavigateToFollowUpCenter = {
                        navController.navigate(AllFollowUpsRoute)
                    },
                    onNavigateToSettings = {
                        navController.navigate(AccountSyncRoute)
                    },
                    onNavigateToReminders = {
                        navigateToTopLevel(navController, ReminderSettingsRoute)
                    },
                    onNavigateToBackup = {
                        navController.navigate(BackupRoute)
                    },
                    onNavigateToQuestions = { id ->
                        navController.navigate(ConsultationWorkspaceRoute(id = id))
                    },
                    onNavigateToConsultationMode = { id ->
                        navController.navigate(ConsultationModeRoute(consultationId = id))
                    }
                )
            }

            composable<HistoryRoute> {
                HistoryScreen(
                    onNavigateToDetail = { id ->
                        navController.navigate(ConsultationWorkspaceRoute(id = id))
                    },
                    onNavigateToCreate = {
                        navController.navigate(ConsultationWorkspaceRoute())
                    },
                    onNavigateToConsultationMode = { id ->
                        navController.navigate(ConsultationModeRoute(consultationId = id))
                    }
                )
            }

            composable<AboutRoute> {
                AboutScreen(
                    onNavigateToNotice = {
                        navController.navigate(NoticeRoute)
                    },
                    onNavigateToSettings = {
                        navigateToTopLevel(navController, SettingsRoute)
                    },
                    onNavigateToBackup = {
                        navController.navigate(BackupRoute)
                    },
                    onNavigateToReminders = {
                        navigateToTopLevel(navController, ReminderSettingsRoute)
                    }
                )
            }

            composable<SettingsRoute> {
                SettingsScreen(
                    onNavigateBack = { navigateToTopLevel(navController, HomeRoute) },
                    onNavigateToBackup = { navController.navigate(BackupRoute) },
                    onNavigateToReminders = { navigateToTopLevel(navController, ReminderSettingsRoute) },
                    onNavigateToAbout = { navController.navigate(AboutRoute) },
                    onNavigateToAccount = { navController.navigate(AccountSyncRoute) },
                    onNavigateToLogin = { navController.navigate(LoginRoute()) }
                )
            }

            composable<LoginRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<LoginRoute>()
                AuthScreen(
                    onNavigateBack = if (route.fromOnboarding) null else ({ navController.popBackStack() }),
                    onAuthenticated = {
                        if (route.fromOnboarding) {
                            navController.navigate(HomeRoute) {
                                popUpTo<LoginRoute> { inclusive = true }
                            }
                        } else {
                            navController.navigate(AccountSyncRoute) {
                                popUpTo<LoginRoute> { inclusive = true }
                            }
                        }
                    },
                    onContinueGuest = {
                        if (route.fromOnboarding) {
                            navController.navigate(HomeRoute) {
                                popUpTo<LoginRoute> { inclusive = true }
                            }
                        } else {
                            navController.popBackStack()
                        }
                    }
                )
            }

            composable<AccountSyncRoute> {
                AccountSyncScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToLogin = { navController.navigate(LoginRoute()) },
                    onNavigateToBackup = { navController.navigate(BackupRoute) }
                )
            }

            composable<BackupRoute> {
                BackupScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<ReminderSettingsRoute> {
                ReminderSettingsScreen(
                    onNavigateBack = null
                )
            }

            composable<ConsultationWorkspaceRoute> {
                ConsultationWorkspaceScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNewConsultationSaved = {
                        navigateToTopLevel(navController, HistoryRoute)
                    },
                    onNavigateToNotes = { id ->
                        navController.navigate(NoteRoute(consultationId = id))
                    },
                    onNavigateToFollowUps = { id ->
                        navController.navigate(FollowUpRoute(consultationId = id))
                    },
                    onNavigateToSummary = { id ->
                        navController.navigate(SummaryPreviewRoute(consultationId = id))
                    },
                    onCreateFollowUpConsultation = { sourceId, actionText, dueDateIso ->
                        navController.navigate(
                            ConsultationWorkspaceRoute(
                                sourceConsultationId = sourceId,
                                prefillTitle = actionText,
                                prefillDueDateIso = dueDateIso
                            )
                        )
                    }
                )
            }

            composable<QuestionRoute> {
                QuestionScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<NoteRoute> {
                NoteScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable<FollowUpRoute> {
                FollowUpScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onCreateConsultationFromFollowUp = { action, facility, provider ->
                        navController.navigate(
                            ConsultationWorkspaceRoute(
                                sourceConsultationId = action.consultationId.value,
                                prefillTitle = action.text,
                                prefillFacility = facility,
                                prefillProvider = provider,
                                prefillDueDateIso = action.dueDate?.toString()
                            )
                        )
                    }
                )
            }

            composable<AllFollowUpsRoute> {
                AllFollowUpsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToConsultation = { id ->
                        navController.navigate(ConsultationWorkspaceRoute(id = id))
                    },
                    onNavigateToHistory = {
                        navigateToTopLevel(navController, HistoryRoute)
                    },
                    onCreateConsultationFromFollowUp = { item ->
                        navController.navigate(
                            ConsultationWorkspaceRoute(
                                sourceConsultationId = item.action.consultationId.value,
                                prefillTitle = item.action.text,
                                prefillFacility = item.facilityName,
                                prefillProvider = item.providerName,
                                prefillDueDateIso = item.action.dueDate?.toString()
                            )
                        )
                    }
                )
            }

            composable<ConsultationModeRoute> {
                ConsultationModeScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onCreateFollowUpConsultation = { sourceId, actionText, dueDateIso ->
                        navController.navigate(
                            ConsultationWorkspaceRoute(
                                sourceConsultationId = sourceId,
                                prefillTitle = actionText,
                                prefillDueDateIso = dueDateIso
                            )
                        )
                    }
                )
            }

            composable<SummaryPreviewRoute> {
                SummaryPreviewScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}

private fun navigateToTopLevel(navController: NavHostController, route: Any) {
    if (route is HomeRoute) {
        val popped = navController.popBackStack<HomeRoute>(inclusive = false)
        if (!popped) {
            navController.navigate(HomeRoute) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    } else {
        navController.navigate(route) {
            popUpTo<HomeRoute> {
                inclusive = false
                saveState = false
            }
            launchSingleTop = true
            restoreState = false
        }
    }
}
