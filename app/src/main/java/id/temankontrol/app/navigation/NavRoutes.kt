package id.temankontrol.app.navigation

import kotlinx.serialization.Serializable

@Serializable
object NoticeRoute

@Serializable
object HomeRoute

@Serializable
object HistoryRoute

@Serializable
object AboutRoute

@Serializable
object SettingsRoute

@Serializable
object BackupRoute

@Serializable
object ReminderSettingsRoute

@Serializable
data class LoginRoute(val fromOnboarding: Boolean = false)

@Serializable
object AccountSyncRoute

@Serializable
data class ConsultationWorkspaceRoute(
    val id: String? = null,
    val sourceConsultationId: String? = null,
    val prefillTitle: String? = null,
    val prefillReason: String? = null,
    val prefillFacility: String? = null,
    val prefillProvider: String? = null,
    val prefillDueDateIso: String? = null,
    val prefillTimeIso: String? = null
)

@Serializable
data class ConsultationDetailRoute(val id: String)

@Serializable
data class ConsultationFormRoute(
    val id: String? = null,
    val prefillTitle: String? = null,
    val prefillReason: String? = null,
    val prefillFacility: String? = null,
    val prefillProvider: String? = null,
    val prefillDueDateIso: String? = null
)

@Serializable
object AllFollowUpsRoute

@Serializable
data class QuestionRoute(val consultationId: String)

@Serializable
data class NoteRoute(val consultationId: String)

@Serializable
data class FollowUpRoute(val consultationId: String)

@Serializable
data class ConsultationModeRoute(val consultationId: String)

@Serializable
data class SummaryPreviewRoute(val consultationId: String)
