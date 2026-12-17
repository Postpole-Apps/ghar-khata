package com.postpole.gharkhata.ui.month

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.postpole.gharkhata.billing.BillingRepository
import com.postpole.gharkhata.data.SettingsRepository
import com.postpole.gharkhata.domain.BillPersonalization
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** The greeting and footer to print on shared bills: empty unless the user is Pro and has set them. */
@HiltViewModel
class BillPersonalizationViewModel @Inject constructor(
    billing: BillingRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val personalization: StateFlow<BillPersonalization> =
        combine(billing.isPro, settings.billGreeting, settings.billFooter, BillPersonalization::of)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BillPersonalization.NONE)
}

@Composable
fun rememberBillPersonalization(viewModel: BillPersonalizationViewModel = hiltViewModel()): BillPersonalization =
    viewModel.personalization.collectAsStateWithLifecycle().value
