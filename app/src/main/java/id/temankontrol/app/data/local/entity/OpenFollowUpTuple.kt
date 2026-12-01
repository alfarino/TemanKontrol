package id.temankontrol.app.data.local.entity

import androidx.room.Embedded

data class OpenFollowUpTuple(
    @Embedded
    val action: FollowUpActionEntity,

    val consultationTitle: String
)

data class FollowUpWithConsultationTuple(
    @Embedded
    val action: FollowUpActionEntity,

    val consultationTitle: String,
    val consultationAppointmentAt: Long,
    val facilityName: String? = null,
    val providerName: String? = null
)
