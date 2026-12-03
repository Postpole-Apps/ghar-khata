package com.postpole.gharkhata.ui.month

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.data.SettingsRepository
import com.postpole.gharkhata.domain.WeekStart
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Exposes the display-only "Week starts on" choice to the Month grid. */
@HiltViewModel
class WeekStartViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    val weekStart: StateFlow<WeekStart> = settings.weekStart
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeekStart.SYSTEM)
}
