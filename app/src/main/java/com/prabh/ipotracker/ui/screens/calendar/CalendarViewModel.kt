package com.prabh.ipotracker.ui.screens.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.domain.repository.IpoRepository
import com.prabh.ipotracker.domain.usecase.BuildIpoCalendarUseCase
import com.prabh.ipotracker.domain.usecase.CalendarEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

data class CalendarUiState(
    val month: YearMonth = YearMonth.now(DateUtils.IST),
    val selectedDate: LocalDate? = null,
    val eventsByDate: Map<LocalDate, List<CalendarEvent>> = emptyMap(),
    val selectedDayEvents: List<CalendarEvent> = emptyList(),
    val isLoading: Boolean = true,
)

class CalendarViewModel(
    private val ipoRepository: IpoRepository,
    private val buildCalendar: BuildIpoCalendarUseCase,
) : ViewModel() {

    private val month = MutableStateFlow(YearMonth.now(DateUtils.IST))
    private val selectedDate = MutableStateFlow<LocalDate?>(DateUtils.today())

    val uiState: StateFlow<CalendarUiState> = combine(
        ipoRepository.observeAll(),
        month,
        selectedDate,
    ) { ipos, currentMonth, selected ->
        val events = buildCalendar(ipos, currentMonth)
        CalendarUiState(
            month = currentMonth,
            selectedDate = selected,
            eventsByDate = events,
            selectedDayEvents = selected?.let { events[it] }.orEmpty(),
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(),
    )

    fun previousMonth() {
        month.value = month.value.minusMonths(1)
        // Clear the selection when leaving its month; a highlighted day that is not on screen is
        // confusing.
        selectedDate.value = null
    }

    fun nextMonth() {
        month.value = month.value.plusMonths(1)
        selectedDate.value = null
    }

    fun selectDate(date: LocalDate) {
        selectedDate.value = if (selectedDate.value == date) null else date
    }

    fun jumpToToday() {
        month.value = YearMonth.now(DateUtils.IST)
        selectedDate.value = DateUtils.today()
    }
}
