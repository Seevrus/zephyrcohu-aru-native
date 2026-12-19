package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.data.mapper.toDto
import com.zephyr.boreal.data.repository.ApiResource
import com.zephyr.boreal.data.repository.ReceiptsRepository
import com.zephyr.boreal.data.repository.SaleResult
import com.zephyr.boreal.data.repository.UserRepository
import com.zephyr.boreal.domain.model.DraftReceipt
import com.zephyr.boreal.domain.model.DraftReceiptItem
import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.ReceiptOtherItem
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.domain.utils.AmountRounding
import com.zephyr.boreal.domain.utils.ReceiptDates
import com.zephyr.boreal.domain.utils.buildCreateReceiptRequest
import com.zephyr.boreal.domain.utils.calculateReceiptTotals
import com.zephyr.boreal.domain.utils.isValidOptionalEmail
import com.zephyr.boreal.domain.utils.toggle
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.receipts.ReceiptsStore
import com.zephyr.boreal.store.store.StoreSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlin.math.round

private const val ROUNDING_STEP = 5.0
private const val RECEIPT_DATE_FORMAT_PATTERN = "yyyy-MM-dd"
private val RECEIPT_DATE_FORMAT = DateTimeFormatter.ofPattern(RECEIPT_DATE_FORMAT_PATTERN)

data class ReviewItemsUiState(
  val items: List<DraftReceiptItem> = emptyList(),
  val otherItems: List<ReceiptOtherItem> = emptyList(),
  val email: String = "",
  val isEmailInvalid: Boolean = false,
  val grossTotal: Double = 0.0,
  val expandedItemKeys: Set<String> = emptySet(),
  val expandedOtherItemIds: Set<Int> = emptySet(),
  val showCancelConfirmation: Boolean = false,
  val showFinalizeConfirmation: Boolean = false,
  val isLoading: Boolean = false,
  val isInternetReachable: Boolean = true,
  val canFinalize: Boolean = false,
  val isSent: Boolean = false,
  val isSentSuccessfully: Boolean = false,
  val isSentWithErrors: Boolean = false,
  val isFrozen: Boolean = false,
  val errorMessage: String? = null,
  val successMessage: String? = null,
  val createdReceiptSerialNumber: Int? = null,
)

@HiltViewModel
class ReviewItemsViewModel
  @Inject
  constructor(
    private val receiptsStore: ReceiptsStore,
    private val receiptsRepository: ReceiptsRepository,
    private val userRepository: UserRepository,
    private val storeSessionStore: StoreSessionStore,
    connectivityObserver: ConnectivityObserver,
  ) : ViewModel() {
    private val _uiState = MutableStateFlow(ReviewItemsUiState())
    val uiState: StateFlow<ReviewItemsUiState> = _uiState.asStateFlow()

    private var isOrderSubmitted = false

    init {
      viewModelScope.launch {
        receiptsStore.currentReceipt.collect { draft ->
          val items = draft?.items ?: emptyList()
          val otherItems = draft?.otherItems ?: emptyList()
          val isFrozen = draft?.isCreateOutcomeUnknown == true
          _uiState.update {
            it.copy(
              isFrozen = isFrozen,
              // A sale sent before the app was closed comes back as it was left: sent, without an answer
              isSent = it.isSent || (isFrozen && !it.isLoading),
              isSentWithErrors = it.isSentWithErrors || (isFrozen && !it.isLoading && !it.isSentSuccessfully),
              items = items,
              otherItems = otherItems,
              email = draft?.email.orEmpty(),
              isEmailInvalid = !isValidOptionalEmail(draft?.email.orEmpty()),
              grossTotal = items.sumOf { item -> item.grossAmount } + otherItems.sumOf { item -> item.grossAmount },
            )
          }
        }
      }

      viewModelScope.launch {
        combine(
          receiptsStore.currentReceipt,
          userRepository.getCurrentUser(),
          storeSessionStore.selectedStoreCurrentState,
          connectivityObserver.isInternetReachable,
        ) { draft, userResource, store, isOnline ->
          val user = userResource.getOrNull()
          val hasItems = !(draft?.items.isNullOrEmpty() && draft?.otherItems.isNullOrEmpty())
          val hasValidEmail = isValidOptionalEmail(draft?.email.orEmpty())
          isOnline to (isOnline && hasItems && hasValidEmail && user?.lastRound != null && store != null)
        }.collect { (isOnline, canFinalize) ->
          _uiState.update { it.copy(isInternetReachable = isOnline, canFinalize = canFinalize) }
        }
      }
    }

    fun onToggleExpanded(key: String) {
      _uiState.update { state -> state.copy(expandedItemKeys = state.expandedItemKeys.toggle(key)) }
    }

    fun onToggleOtherItemExpanded(id: Int) {
      _uiState.update { state -> state.copy(expandedOtherItemIds = state.expandedOtherItemIds.toggle(id)) }
    }

    fun removeItem(
      id: Int,
      expirationId: Int,
      onNavigateHome: () -> Unit,
    ) {
      if (_uiState.value.isFrozen) {
        return
      }
      receiptsStore.upsertSelectedItem(id, expirationId, null)
      receiptsStore.updateCurrentReceipt { draft ->
        draft.copy(
          items = draft.items.filter { !(it.id == id && it.expirationId == expirationId) },
        )
      }
      if (receiptsStore.currentReceipt.value
          ?.items
          .isNullOrEmpty()
      ) {
        viewModelScope.launch {
          receiptsStore.resetSellFlowDraft()
          onNavigateHome()
        }
      }
    }

    fun removeOtherItem(id: Int) {
      if (_uiState.value.isFrozen) {
        return
      }
      receiptsStore.updateCurrentReceipt { draft ->
        draft.copy(otherItems = draft.otherItems.filter { it.id != id })
      }
    }

    fun onEmailChange(email: String) {
      receiptsStore.updateCurrentReceipt { it.copy(email = email) }
    }

    fun showCancelDialog() {
      if (_uiState.value.isFrozen) {
        return
      }
      _uiState.update { it.copy(showCancelConfirmation = true) }
    }

    fun dismissCancelDialog() {
      _uiState.update { it.copy(showCancelConfirmation = false) }
    }

    fun cancelReceipt(onNavigateHome: () -> Unit) {
      if (_uiState.value.isFrozen) {
        return
      }
      viewModelScope.launch {
        receiptsStore.resetSellFlowDraft()
        onNavigateHome()
      }
    }

    fun showFinalizeDialog() {
      _uiState.update { it.copy(showFinalizeConfirmation = true) }
    }

    fun dismissFinalizeDialog() {
      _uiState.update { it.copy(showFinalizeConfirmation = false) }
    }

    fun confirmFinalize() {
      _uiState.update { it.copy(showFinalizeConfirmation = false) }
      viewModelScope.launch {
        _uiState.update { it.copy(isLoading = true) }
        submitReceipt()
        _uiState.update { it.copy(isLoading = false) }
      }
    }

    fun retryReceipt() {
      viewModelScope.launch {
        _uiState.update { it.copy(isLoading = true) }
        submitReceipt()
        _uiState.update { it.copy(isLoading = false) }
      }
    }

    private suspend fun submitReceipt() {
      storeSessionStore.awaitRestored()
      val draft = receiptsStore.currentReceipt.value
      if (_uiState.value.isSentSuccessfully || !isValidOptionalEmail(draft?.email.orEmpty())) {
        return
      }

      val user = userRepository.getCurrentUser().first().getOrNull()
      val store = storeSessionStore.selectedStoreCurrentState.value

      val missingComponents =
        buildList {
          if (draft == null) add("aktuális számla")
          if (user?.lastRound == null) add("aktuális kör")
          if (store == null) add("kör raktár")
          // company.id == 0 is the CacheDecodeGuard placeholder UserConverters.toCompanyDto
          // falls back to on a decode failure — never a real company id.
          if (user != null && user.company.id == 0) add("cégadatok")
        }

      if (missingComponents.isNotEmpty()) {
        _uiState.update {
          it.copy(
            errorMessage = "Hiányzó adatok: ${missingComponents.joinToString(", ")}",
            isSentWithErrors = true,
            isSent = true,
          )
        }
        return
      }

      try {
        submitValidatedReceipt(draft = requireNotNull(draft), user = requireNotNull(user))
      } catch (e: IllegalArgumentException) {
        handleSubmitError(user = requireNotNull(user), message = e.message)
      }
    }

    private suspend fun submitValidatedReceipt(
      draft: DraftReceipt,
      user: User,
    ) {
      if (!submitOrderIfNeeded(user)) {
        return
      }

      val store = requireNotNull(storeSessionStore.selectedStoreCurrentState.value)
      val round = requireNotNull(user.lastRound)

      val totals = calculateReceiptTotals(draft.items, draft.otherItems)

      val invoiceDate = parseRoundStartedDate(round.roundStarted)
      val fulfillmentDate = invoiceDate.plusDays((draft.paymentDays ?: 0).toLong())

      val roundedAmount =
        if ((draft.paymentDays ?: 0) == 0) {
          round(totals.grossAmount / ROUNDING_STEP) * ROUNDING_STEP
        } else {
          totals.grossAmount
        }
      val roundAmount = roundedAmount - totals.grossAmount

      val serialNumber = receiptsStore.nextAvailableSerialNumber(store.firstAvailableSerialNumber ?: 0)
      // From here the sale cannot change until the server has answered, and a send again carries this key
      val idempotencyKey = receiptsStore.beginSubmission()

      val request =
        buildCreateReceiptRequest(
          draft = draft,
          company = user.company,
          store = store,
          idempotencyKey = idempotencyKey,
          serialNumber = serialNumber,
          totals = totals,
          dates =
            ReceiptDates(
              invoiceDate = invoiceDate.format(RECEIPT_DATE_FORMAT),
              fulfillmentDate = fulfillmentDate.format(RECEIPT_DATE_FORMAT),
              paidDate = fulfillmentDate.format(RECEIPT_DATE_FORMAT),
            ),
          rounding = AmountRounding(roundAmount = roundAmount, roundedAmount = roundedAmount),
        )

      when (val result = receiptsRepository.createReceipt(request)) {
        is SaleResult.Created -> bookCreatedSale(draft, result.receipt)
        is SaleResult.Rejected -> {
          receiptsStore.rejectSubmission()
          handleSubmitError(user, result.message)
        }
        // The key stays, which keeps the sale frozen until a send again is answered
        is SaleResult.Unknown -> handleSubmitError(user, result.message)
      }
    }

    private suspend fun bookCreatedSale(
      draft: DraftReceipt,
      receipt: Receipt,
    ) {
      receiptsStore.addReceipt(receipt)
      storeSessionStore.sellItems(
        draft.items
          .groupBy { it.id }
          .mapValues { (_, items) -> items.associate { it.expirationId to it.quantity } },
      )
      // Last: the sale has to be booked here before it counts as settled, or a restart would lose it
      receiptsStore.confirmSubmission()
      _uiState.update {
        it.copy(
          errorMessage = null,
          isSentWithErrors = false,
          successMessage = "Számla sikeresen beküldve.",
          isSentSuccessfully = true,
          isSent = true,
          createdReceiptSerialNumber = receipt.serialNumber,
        )
      }
    }

    /**
     * Submits the order built when items were confirmed on the select-items screen, if any.
     * Guarded by [isOrderSubmitted] so a retry after a receipt-only failure doesn't resubmit an
     * order that already succeeded (mirrors the RN app's saveOrder/saveReceipt/saveStorage steps).
     * @return true if the order step succeeded (or there was nothing to submit), false on error.
     */
    private suspend fun submitOrderIfNeeded(user: User): Boolean {
      val order = receiptsStore.currentOrder.value

      return when {
        isOrderSubmitted -> true
        order == null || order.items.isEmpty() -> {
          isOrderSubmitted = true
          true
        }
        else ->
          when (val result = receiptsRepository.createOrders(listOf(order.toDto()))) {
            is ApiResource.Success -> {
              isOrderSubmitted = true
              true
            }
            is ApiResource.Error -> {
              handleSubmitError(user, result.message)
              false
            }
            is ApiResource.Loading -> false
          }
      }
    }

    private fun handleSubmitError(
      user: User,
      message: String?,
    ) {
      val errorMessage = if (user.isDev) message ?: "Számla beküldése sikertelen." else "Számla beküldése sikertelen."
      _uiState.update {
        it.copy(
          errorMessage = errorMessage,
          isSentWithErrors = true,
          isSent = true,
        )
      }
    }

    /**
     * The backend sends [Round.roundStarted] as a plain "yyyy-MM-dd" date (see RoundResource),
     * but some responses/tests use a full ISO-8601 instant. Try the instant format first,
     * falling back to a plain local date (same dual-format handling as [MainViewModel]).
     */
    private fun parseRoundStartedDate(roundStarted: String): LocalDate =
      try {
        Instant.parse(roundStarted).atZone(ZoneOffset.UTC).toLocalDate()
      } catch (e: DateTimeParseException) {
        LocalDate.parse(roundStarted)
      }
  }
