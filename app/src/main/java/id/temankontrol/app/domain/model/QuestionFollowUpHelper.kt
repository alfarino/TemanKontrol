package id.temankontrol.app.domain.model

import id.temankontrol.app.domain.validation.Validation

const val DEFERRED_ANSWER_PREFIX = "Ditindaklanjuti"

val DEFER_QUICK_REASONS = listOf(
    "Perlu hasil lab",
    "Perlu pemeriksaan",
    "Tunggu keputusan dokter",
    "Tanya di kunjungan berikutnya"
)

fun Question.isDeferredToFollowUp(): Boolean =
    isDiscussed && answer?.trim()?.startsWith(DEFERRED_ANSWER_PREFIX) == true

fun isDeferredAnswerText(answer: String?): Boolean =
    answer?.trim()?.startsWith(DEFERRED_ANSWER_PREFIX) == true

fun buildDeferredAnswer(reason: String?): String {
    val cleanReason = reason?.trim().orEmpty()
    return if (cleanReason.isEmpty()) {
        DEFERRED_ANSWER_PREFIX
    } else {
        "$DEFERRED_ANSWER_PREFIX — $cleanReason"
    }
}

fun buildDeferredFollowUpText(questionText: String, reason: String?): String {
    val cleanQuestion = questionText.trim()
    val cleanReason = reason?.trim().orEmpty()
    val combined = if (cleanReason.isEmpty()) {
        cleanQuestion
    } else {
        "$cleanQuestion — $cleanReason"
    }
    return combined.take(Validation.MAX_FOLLOW_UP_ACTION_LENGTH)
}

fun buildFollowUpConsultationDescription(
    sourceTitle: String,
    openFollowUpTexts: List<String> = emptyList()
): String {
    val header = "Rencana Tindak Lanjut dari Kunjungan ${sourceTitle.trim()}"
    val bullets = openFollowUpTexts
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(3)
    val full = if (bullets.isEmpty()) {
        header
    } else {
        "$header\n" + bullets.joinToString("\n") { "• $it" }
    }
    return full.take(Validation.MAX_CONSULTATION_REASON_LENGTH)
}

fun buildFollowUpConsultationTitle(
    sourceTitle: String,
    actionText: String? = null
): String {
    val cleanAction = actionText?.trim().orEmpty()
    val raw = if (cleanAction.isNotEmpty()) {
        cleanAction
    } else {
        "${sourceTitle.trim()} · Lanjutan"
    }
    return raw.take(Validation.MAX_CONSULTATION_TITLE_LENGTH)
}

data class UndoDeferToken(
    val questionId: String,
    val followUpId: String,
    val previousDiscussed: Boolean,
    val previousAnswer: String?
)
