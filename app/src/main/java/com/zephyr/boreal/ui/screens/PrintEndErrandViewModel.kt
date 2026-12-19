package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.data.repository.SettlementListSource
import com.zephyr.boreal.domain.model.SettlementScope
import com.zephyr.boreal.store.RoundReset
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The screen after a round is closed: its settlement list can be printed, but need not be. */
@HiltViewModel
class PrintEndErrandViewModel
  @Inject
  constructor(
    private val settlementSource: SettlementListSource,
    private val roundReset: RoundReset,
  ) : ViewModel() {
    private val _uiState = MutableStateFlow(SettlementUiState())
    val uiState: StateFlow<SettlementUiState> = _uiState.asStateFlow()

    private val selectedScope = MutableStateFlow(SettlementScope.ROUND)

    private var hasExited = false

    init {
      viewModelScope.launch {
        settlementSource
          .observe(selectedScope, isClosing = true, fetchMissingDay = false)
          .collect { print ->
            if (hasExited) {
              return@collect
            }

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
              )
            }
          }
      }
    }

    fun onScopeSelected(scope: SettlementScope) {
      selectedScope.value = scope
    }

    fun onPrintSuccess() {
      viewModelScope.launch { roundReset.markPrinted() }
    }

    fun exit(onExit: () -> Unit) {
      if (hasExited) {
        return
      }
      hasExited = true

      viewModelScope.launch {
        _uiState.update { it.copy(isLoading = true) }
        roundReset.reset()
        onExit()
      }
    }
  }
