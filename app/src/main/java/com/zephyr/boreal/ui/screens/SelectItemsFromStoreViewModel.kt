package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.data.repository.ApiResource
import com.zephyr.boreal.data.repository.ItemsRepository
import com.zephyr.boreal.data.repository.StoresRepository
import com.zephyr.boreal.data.repository.UserRepository
import com.zephyr.boreal.domain.model.LoadConflictNotice
import com.zephyr.boreal.domain.model.StorageListItem
import com.zephyr.boreal.domain.utils.loadChangeRange
import com.zephyr.boreal.domain.utils.sortedInHungarian
import com.zephyr.boreal.domain.utils.visibleStorageItems
import com.zephyr.boreal.store.store.StorageSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.floor

private const val EXPIRES_AT_LENGTH = 6

/** The typed load change, clamped to [loadChangeRange]; `null` stands for "no change". */
fun resolveQuantityChange(
  rawText: String,
  ownQuantity: Double?,
  primaryQuantity: Double?,
): Int? =
  rawText
    .trim()
    .replace(',', '.')
    .toDoubleOrNull()
    ?.let { floor(it).toInt() }
    ?.coerceIn(loadChangeRange(ownQuantity, primaryQuantity))
    ?.takeIf { it != 0 }

/** One tile of the item selection: an article with its expiration rows. */
data class StorageArticle(
  val itemId: Int,
  val name: String,
  val articleNumber: String,
  val expirations: List<StorageListItem>,
) {
  /** Quantity in the driver's store at load start. */
  val ownQuantity: Int
    get() = expirations.sumOf { (it.originalQuantity ?: 0.0).toInt() }

  /** `null` while no expiration has a pending change. */
  val netChange: Int?
    get() = expirations.mapNotNull { it.quantityChange }.takeIf { it.isNotEmpty() }?.sum()
}

/** Name or expiration prefix, or a part of the joined article and expiration barcode, as when selling. */
private fun StorageListItem.matches(query: String): Boolean =
  query.isBlank() ||
    name.contains(query, ignoreCase = true) ||
    expiresAt.startsWith(query) ||
    (itemBarcode + expirationBarcode).contains(query)

private fun articlesMatching(
  items: List<StorageListItem>,
  query: String,
): List<StorageArticle> =
  visibleStorageItems(items)
    .groupBy { it.itemId }
    .values
    .filter { rows -> rows.any { it.matches(query) } }
    .map { rows ->
      StorageArticle(
        itemId = rows.first().itemId,
        name = rows.first().name,
        articleNumber = rows.first().articleNumber,
        expirations = rows.sortedBy { it.expiresAt },
      )
    }.sortedInHungarian { it.name }

data class SelectItemsFromStoreUiState(
  val items: List<StorageListItem> = emptyList(),
  val searchQuery: String = "",
  val isLoading: Boolean = true,
  val isAbandoning: Boolean = false,
  val showAbandonConfirm: Boolean = false,
  val conflicts: List<LoadConflictNotice> = emptyList(),
  val expandedItemIds: Set<Int> = emptySet(),
) {
  val articles: List<StorageArticle>
    get() = articlesMatching(items, searchQuery)

  val isAnyItemChanged: Boolean
    get() = items.any { it.quantityChange != null }
}

@HiltViewModel
class SelectItemsFromStoreViewModel
  @Inject
  constructor(
    private val itemsRepository: ItemsRepository,
    private val storesRepository: StoresRepository,
    private val storageSessionStore: StorageSessionStore,
    private val userRepository: UserRepository,
  ) : ViewModel() {
    private val searchQueryFlow = MutableStateFlow("")
    private val expandedItemIdsFlow = MutableStateFlow<Set<Int>>(emptySet())
    private val isAbandoningFlow = MutableStateFlow(false)
    private val showAbandonConfirmFlow = MutableStateFlow(false)

    init {
      if (storageSessionStore.storageListItems.value == null) {
        viewModelScope.launch {
          val itemsResource = itemsRepository.getItems().first { it !is ApiResource.Loading }
          val catalogItems = itemsResource.getOrNull() ?: emptyList()
          val primary = storageSessionStore.primaryStoreDetails.value
          val selectedInitial = storageSessionStore.selectedStoreInitialState.value

          val storageListItems =
            catalogItems.flatMap { item ->
              item.expirations.map { exp ->
                StorageListItem(
                  itemId = item.id,
                  expirationId = exp.id,
                  articleNumber = item.articleNumber,
                  name = item.name,
                  expiresAt = exp.expiresAt.take(EXPIRES_AT_LENGTH),
                  itemBarcode = item.barcode.orEmpty(),
                  expirationBarcode = exp.barcode.orEmpty(),
                  unitName = item.unitName,
                  primaryStoreQuantity =
                    primary
                      ?.expirations
                      ?.find {
                        it.itemId == item.id && it.expirationId == exp.id
                      }?.quantity,
                  originalQuantity =
                    selectedInitial
                      ?.expirations
                      ?.find {
                        it.itemId == item.id && it.expirationId == exp.id
                      }?.quantity,
                )
              }
            }

          storageSessionStore.setStorageListItems(storageListItems)
        }
      }
    }

    val uiState: StateFlow<SelectItemsFromStoreUiState> =
      combine(
        storageSessionStore.storageListItems.combine(storageSessionStore.conflicts, ::Pair),
        searchQueryFlow,
        expandedItemIdsFlow,
        isAbandoningFlow,
        showAbandonConfirmFlow,
      ) { (items, conflicts), search, expandedIds, isAbandoning, showConfirm ->
        SelectItemsFromStoreUiState(
          items = items ?: emptyList(),
          searchQuery = search,
          expandedItemIds = expandedIds,
          isLoading = items == null,
          isAbandoning = isAbandoning,
          showAbandonConfirm = showConfirm,
          conflicts = conflicts,
        )
      }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SelectItemsFromStoreUiState(),
      )

    fun onSearchQueryChanged(query: String) {
      searchQueryFlow.value = query
    }

    /** Searches for the scanned code and opens the tiles it finds. */
    fun onBarcodeScanned(barcode: String) {
      searchQueryFlow.value = barcode
      val found = articlesMatching(storageSessionStore.storageListItems.value.orEmpty(), barcode)
      expandedItemIdsFlow.update { current -> current + found.map { it.itemId } }
    }

    fun onToggleExpanded(itemId: Int) {
      expandedItemIdsFlow.update { current ->
        if (current.contains(itemId)) current - itemId else current + itemId
      }
    }

    fun onQuantityChanged(
      itemId: Int,
      expirationId: Int,
      quantityChange: Int?,
    ) {
      storageSessionStore.updateQuantityChange(itemId, expirationId, quantityChange)
    }

    fun requestAbandon(onAbandoned: () -> Unit) {
      if (uiState.value.isAnyItemChanged) {
        showAbandonConfirmFlow.value = true
      } else {
        abandon(onAbandoned)
      }
    }

    fun confirmAbandon(onAbandoned: () -> Unit) {
      showAbandonConfirmFlow.value = false
      abandon(onAbandoned)
    }

    fun dismissAbandonConfirm() {
      showAbandonConfirmFlow.value = false
    }

    private fun abandon(onAbandoned: () -> Unit) {
      viewModelScope.launch {
        isAbandoningFlow.value = true
        storesRepository.deselectStore()
        userRepository.refreshCurrentUser()
        storageSessionStore.clearStores()
        isAbandoningFlow.value = false
        onAbandoned()
      }
    }

    private companion object {
      const val STOP_TIMEOUT_MS = 5000L
    }
  }
