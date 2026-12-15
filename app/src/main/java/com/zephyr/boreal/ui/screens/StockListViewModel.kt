package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.data.repository.StockDayRepository
import com.zephyr.boreal.data.repository.UserRepository
import com.zephyr.boreal.domain.model.StockDay
import com.zephyr.boreal.domain.model.StockListFilter
import com.zephyr.boreal.domain.model.StockListRow
import com.zephyr.boreal.domain.model.StockListView
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.domain.utils.PrintStockListTextBuilder
import com.zephyr.boreal.domain.utils.composeStockList
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.print.PrintSettingsStore
import com.zephyr.boreal.store.receipts.ReceiptsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import javax.inject.Inject

data class StockListUiState(
  val isLoading: Boolean = true,
  val hasSnapshot: Boolean = false,
  val isOnRound: Boolean = false,
  val view: StockListView = StockListView.DAY,
  val filter: StockListFilter = StockListFilter.ALL,
  val rows: List<StockListRow> = emptyList(),
  val storeLabel: String = "",
  val asOf: String = "",
  val hasPrinter: Boolean = false,
  val textToPrint: String? = null,
  val suggestedFileName: String = "",
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class StockListViewModel
  @Inject
  constructor(
    userRepository: UserRepository,
    receiptsStore: ReceiptsStore,
    private val stockDayRepository: StockDayRepository,
    private val connectivityObserver: ConnectivityObserver,
    printSettingsStore: PrintSettingsStore,
  ) : ViewModel() {
    /** Whose stock is listed: the round's store during a round, otherwise the user's own. */
    private data class Subject(
      val user: User,
      val roundId: Int?,
      val storeId: Int?,
    )

    private data class Listing(
      val subject: Subject,
      val stockDay: StockDay?,
      val view: StockListView,
      val rows: List<StockListRow>,
    )

    private val viewFlow = MutableStateFlow(StockListView.DAY)
    private val filterFlow = MutableStateFlow(StockListFilter.ALL)
    private val isRefreshingFlow = MutableStateFlow(false)

    private val subjectFlow =
      userRepository
        .getCurrentUser()
        .mapNotNull { it.getOrNull() }
        .map { user ->
          val round =
            user.lastRound?.takeIf { user.state == UserState.ON_ROUND && it.roundFinished == null }
          Subject(user, round?.id, round?.store?.id ?: user.storeOwnedId ?: user.storeInUseId)
        }.distinctUntilChanged()

    private val snapshotFlow =
      subjectFlow.flatMapLatest { subject ->
        val stockDay = subject.storeId?.let(stockDayRepository::observe) ?: flowOf(null)
        stockDay.map { subject to it }
      }

    private val listingFlow =
      combine(snapshotFlow, receiptsStore.receipts, viewFlow) { (subject, stockDay), receipts, chosenView ->
        val view = if (subject.roundId == null) StockListView.DAY else chosenView
        val rows = stockDay?.let { composeStockList(it, view, subject.roundId, receipts) }.orEmpty()
        Listing(subject, stockDay, view, rows)
      }

    val uiState: StateFlow<StockListUiState> =
      combine(
        listingFlow,
        filterFlow,
        printSettingsStore.printSettingsState,
        isRefreshingFlow,
      ) { listing, filter, printSettings, isRefreshing ->
        val stockDay = listing.stockDay

        StockListUiState(
          isLoading = stockDay == null && isRefreshing,
          hasSnapshot = stockDay != null,
          isOnRound = listing.subject.roundId != null,
          view = listing.view,
          filter = filter,
          rows = listing.rows.filtered(filter),
          storeLabel = stockDay?.let { "${it.storeCode} ${it.storeName}" }.orEmpty(),
          asOf = stockDay?.let { formatAsOf(it.asOf) }.orEmpty(),
          hasPrinter = printSettings.selectedPrinterMacAddress != null,
          textToPrint = textToPrint(listing, printSettings.printFullStorageList),
          suggestedFileName = stockDay?.let { "keszletlista_${it.storeCode}_${it.date}.txt" }.orEmpty(),
        )
      }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StockListUiState(),
      )

    init {
      viewModelScope.launch {
        subjectFlow
          .mapNotNull { it.storeId }
          .distinctUntilChanged()
          .collect { refresh(it) }
      }
    }

    fun onViewChange(view: StockListView) {
      viewFlow.update { view }
    }

    fun onFilterChange(filter: StockListFilter) {
      filterFlow.update { filter }
    }

    private suspend fun refresh(storeId: Int) {
      if (!connectivityObserver.isInternetReachable.value) return

      isRefreshingFlow.value = true
      stockDayRepository.refresh(storeId)
      isRefreshingFlow.value = false
    }

    private fun List<StockListRow>.filtered(filter: StockListFilter): List<StockListRow> =
      if (filter == StockListFilter.CHANGED) filter { it.isChanged } else this

    /** The screen's filter does not reach the paper: that follows the global print setting. */
    private fun textToPrint(
      listing: Listing,
      isFullList: Boolean,
    ): String? {
      val stockDay = listing.stockDay.takeIf { listing.rows.isNotEmpty() } ?: return null

      return PrintStockListTextBuilder.build(
        storeCode = stockDay.storeCode,
        storeName = stockDay.storeName,
        user = listing.subject.user,
        view = listing.view,
        printedOn = LocalDate.now().format(PRINT_DATE_FORMAT),
        asOf = formatAsOf(stockDay.asOf),
        isRoundInProgress = listing.subject.roundId != null,
        isFullList = isFullList,
        rows = listing.rows.filtered(if (isFullList) StockListFilter.ALL else StockListFilter.CHANGED),
      )
    }

    private fun formatAsOf(asOf: String): String =
      try {
        OffsetDateTime.parse(asOf).atZoneSameInstant(ZoneId.systemDefault()).format(AS_OF_FORMAT)
      } catch (
        @Suppress("SwallowedException") e: DateTimeParseException,
      ) {
        asOf
      }

    private companion object {
      val PRINT_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd.")
      val AS_OF_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd. HH:mm")
    }
  }
