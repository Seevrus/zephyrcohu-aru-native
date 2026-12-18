package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.data.repository.SettlementListSource
import com.zephyr.boreal.domain.model.Settlement
import com.zephyr.boreal.domain.model.SettlementScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What a settlement screen shows: the chosen [scope], what it covers, and the text to print. */
data class SettlementUiState(
  val isLoading: Boolean = true,
  val isPrintEnabled: Boolean = false,
  val scope: SettlementScope = SettlementScope.ROUND,
  val textToPrint: String? = null,
  val settlement: Settlement? = null,
  val suggestedFileName: String = "",
  val roundCount: Int = 0,
  val receiptCount: Int = 0,
  val isEarlierRoundsMissing: Boolean = false,
  val isOnRound: Boolean = false,
)

/** The settlement list of the running round, or of the day so far, printable at any time. */
@HiltViewModel
class RoundSettlementViewModel
  @Inject
  constructor(
    private val settlementSource: SettlementListSource,
  ) : ViewModel() {
    private val _uiState = MutableStateFlow(SettlementUiState())
    val uiState: StateFlow<SettlementUiState> = _uiState.asStateFlow()

    private val selectedScope = MutableStateFlow(SettlementScope.ROUND)

    init {
      viewModelScope.launch {
        settlementSource
          .observe(selectedScope, isClosing = false, fetchMissingDay = true)
          .collect { print ->
            _uiState.update {
              it.copy(
                isLoading = false,
                isPrintEnabled = print.text != null,
                scope = selectedScope.value,
                textToPrint = print.text,
                settlement = print.settlement,
                suggestedFileName = print.suggestedFileName,
                roundCount = print.roundCount,
                receiptCount = print.receiptCount,
                isEarlierRoundsMissing = print.isEarlierRoundsMissing,
                isOnRound = print.isOnRound,
              )
            }
          }
      }
    }

    fun onScopeSelected(scope: SettlementScope) {
      selectedScope.value = scope
    }
  }
