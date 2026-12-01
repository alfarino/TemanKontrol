package id.temankontrol.app.feature.followup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.temankontrol.app.domain.model.ConsultationId
import id.temankontrol.app.domain.model.FollowUpWithConsultation
import id.temankontrol.app.domain.repository.FollowUpRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

data class FollowUpConsultationGroup(
    val consultationId: ConsultationId,
    val consultationTitle: String,
    val consultationAppointmentAt: Instant,
    val facilityName: String?,
    val providerName: String?,
    val items: List<FollowUpWithConsultation>
)

data class AllFollowUpsUiState(
    val showCompleted: Boolean = false,
    val groups: List<FollowUpConsultationGroup> = emptyList(),
    val openCount: Int = 0,
    val totalCount: Int = 0,
    val isLoading: Boolean = true
)

@HiltViewModel
class AllFollowUpsViewModel @Inject constructor(
    private val followUpRepository: FollowUpRepository
) : ViewModel() {

    private val _showCompleted = MutableStateFlow(false)

    val uiState: StateFlow<AllFollowUpsUiState> = combine(
        followUpRepository.observeAllWithConsultation(),
        _showCompleted
    ) { allItems, showCompleted ->
        val visible = if (showCompleted) allItems else allItems.filter { !it.action.isCompleted }
        AllFollowUpsUiState(
            showCompleted = showCompleted,
            groups = groupFollowUpsByConsultation(visible),
            openCount = allItems.count { !it.action.isCompleted },
            totalCount = allItems.size,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AllFollowUpsUiState(isLoading = true)
    )

    fun setShowCompleted(show: Boolean) {
        _showCompleted.value = show
    }

    fun toggleCompleted(actionId: String, completed: Boolean) {
        viewModelScope.launch {
            followUpRepository.setCompleted(actionId, completed)
        }
    }
}

internal fun groupFollowUpsByConsultation(
    items: List<FollowUpWithConsultation>
): List<FollowUpConsultationGroup> {
    if (items.isEmpty()) return emptyList()
    return items
        .groupBy { it.action.consultationId }
        .values
        .map { groupItems ->
            val first = groupItems.first()
            FollowUpConsultationGroup(
                consultationId = first.action.consultationId,
                consultationTitle = first.consultationTitle,
                consultationAppointmentAt = first.consultationAppointmentAt,
                facilityName = first.facilityName,
                providerName = first.providerName,
                items = groupItems
            )
        }
        .sortedWith(
            compareBy<FollowUpConsultationGroup> { group ->
                if (group.items.any { !it.action.isCompleted }) 0 else 1
            }.thenByDescending { it.consultationAppointmentAt }
        )
}
