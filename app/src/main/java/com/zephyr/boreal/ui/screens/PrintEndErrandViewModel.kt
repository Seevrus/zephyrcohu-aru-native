package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.repository.InFlightFetches
import com.zephyr.boreal.data.repository.SettlementListSource
import com.zephyr.boreal.domain.model.SettlementScope
import com.zephyr.boreal.store.receipts.ReceiptsStore
import com.zephyr.boreal.store.store.StoreSessionStore
import com.zephyr.boreal.store.user.UserSessionStore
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
    private val cacheMetadataDao: CacheMetadataDao,
    private val receiptsStore: ReceiptsStore,
    private val storeSessionStore: StoreSessionStore,
    private val userSessionStore: UserSessionStore,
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
      viewModelScope.launch { userSessionStore.setPendingResetAfterPrint(true) }
    }

    fun onReturnClick(onExit: () -> Unit) = exit(onExit)

    fun onBackPress(onExit: () -> Unit) = exit(onExit)

    private fun exit(onExit: () -> Unit) {
      if (hasExited) {
        return
      }
      hasExited = true

      viewModelScope.launch {
        _uiState.update { it.copy(isLoading = true) }
        receiptsStore.resetReceipts()
        storeSessionStore.resetSelectedStoreCurrentState()
        userSessionStore.setPendingResetAfterPrint(false)
        // The round is over, so whatever is cached about the user is out of date.
        InFlightFetches.forget("get_current_user")
        cacheMetadataDao.clearCacheMetadata("get_current_user")
        onExit()
      }
    }
  }
