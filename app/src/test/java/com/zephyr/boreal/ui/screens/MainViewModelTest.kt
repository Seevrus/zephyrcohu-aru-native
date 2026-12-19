package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.R
import com.zephyr.boreal.data.repository.ApiResource
import com.zephyr.boreal.data.repository.ItemsRepository
import com.zephyr.boreal.data.repository.PartnersRepository
import com.zephyr.boreal.data.repository.StoresRepository
import com.zephyr.boreal.data.repository.UserRepository
import com.zephyr.boreal.domain.model.DraftReceipt
import com.zephyr.boreal.domain.model.Item
import com.zephyr.boreal.domain.model.OtherItem
import com.zephyr.boreal.domain.model.Partner
import com.zephyr.boreal.domain.model.PartnerList
import com.zephyr.boreal.domain.model.PriceList
import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.Store
import com.zephyr.boreal.domain.model.StoreDetails
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.domain.model.UserRole
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.RoundReset
import com.zephyr.boreal.store.print.PrintSettingsState
import com.zephyr.boreal.store.print.PrintSettingsStore
import com.zephyr.boreal.store.receipts.ReceiptsStore
import com.zephyr.boreal.store.store.StorageSessionStore
import com.zephyr.boreal.store.store.StoreSessionStore
import com.zephyr.boreal.ui.components.TileVariant
import com.zephyr.boreal.update.AppUpdateGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import com.zephyr.boreal.domain.model.UserState as DomainUserState

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LargeClass")
class MainViewModelTest {
  private val roundReset: RoundReset = mock()
  private val cacheMetadataDao: com.zephyr.boreal.data.local.dao.CacheMetadataDao = mock()
  private val userRepository: UserRepository = mock()
  private val connectivityObserver: ConnectivityObserver = mock()
  private val printSettingsStore: PrintSettingsStore = mock()
  private val receiptsStore: ReceiptsStore = mock()
  private val storageSessionStore: StorageSessionStore = mock()
  private val storeSessionStore: StoreSessionStore = mock()
  private val itemsRepository: ItemsRepository = mock()
  private val partnersRepository: PartnersRepository = mock()
  private val storesRepository: StoresRepository = mock()
  private val appUpdateGate: AppUpdateGate = mock()
  private val testDispatcher = StandardTestDispatcher()

  private val isInternetReachableFlow = MutableStateFlow(true)
  private val printSettingsFlow = MutableStateFlow(PrintSettingsState())
  private val currentUserFlow = MutableStateFlow<ApiResource<User>>(ApiResource.Loading())
  private val currentReceiptFlow = MutableStateFlow<DraftReceipt?>(null)
  private val receiptsFlow = MutableStateFlow<List<Receipt>>(emptyList())
  private val isStorageSavedToApiFlow = MutableStateFlow(false)
  private val storageIdempotencyKeyFlow = MutableStateFlow<String?>(null)
  private val storageListItemsFlow = MutableStateFlow<List<com.zephyr.boreal.domain.model.StorageListItem>?>(null)
  private val selectedStoreCurrentStateFlow = MutableStateFlow<StoreDetails?>(null)
  private val itemsFlow = MutableStateFlow<ApiResource<List<Item>>>(ApiResource.Success(emptyList()))
  private val otherItemsFlow = MutableStateFlow<ApiResource<List<OtherItem>>>(ApiResource.Success(emptyList()))
  private val priceListsFlow = MutableStateFlow<ApiResource<List<PriceList>>>(ApiResource.Success(emptyList()))
  private val partnersFlow = MutableStateFlow<ApiResource<List<Partner>>>(ApiResource.Success(emptyList()))
  private val partnerListsFlow = MutableStateFlow<ApiResource<List<PartnerList>>>(ApiResource.Success(emptyList()))
  private val storesFlow = MutableStateFlow<ApiResource<List<Store>>>(ApiResource.Success(emptyList()))

  private val mockUser =
    User(
      id = 1,
      userName = "test@company",
      state = com.zephyr.boreal.domain.model.UserState.IDLE,
      name = "Test User",
      phoneNumber = null,
      isDev = false,
      roles = listOf(UserRole.APP, UserRole.LOAD_OWNED),
      storeInUseId = null,
      storeOwnedId = 1,
      lastActive = "2026-04-03T10:00:00Z",
      createdAt = "2026-04-03T09:00:00Z",
      updatedAt = "2026-04-03T09:00:00Z",
      company = mock(),
      lastRound = null,
    )

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    whenever(userRepository.getCurrentUser()).thenReturn(currentUserFlow)
    whenever(connectivityObserver.isInternetReachable).thenReturn(isInternetReachableFlow)
    whenever(printSettingsStore.printSettingsState).thenReturn(printSettingsFlow)
    whenever(receiptsStore.receipts).thenReturn(receiptsFlow)
    whenever(receiptsStore.currentReceipt).thenReturn(currentReceiptFlow)
    whenever(storageSessionStore.isStorageSavedToApi).thenReturn(isStorageSavedToApiFlow)
    whenever(storageSessionStore.storageListItems).thenReturn(storageListItemsFlow)
    whenever(storageSessionStore.idempotencyKey).thenReturn(storageIdempotencyKeyFlow)
    whenever(storeSessionStore.selectedStoreCurrentState).thenReturn(selectedStoreCurrentStateFlow)
    whenever(itemsRepository.getItems()).thenReturn(itemsFlow)
    whenever(itemsRepository.getOtherItems()).thenReturn(otherItemsFlow)
    whenever(itemsRepository.getPriceLists()).thenReturn(priceListsFlow)
    whenever(partnersRepository.getPartners()).thenReturn(partnersFlow)
    whenever(partnersRepository.getPartnerLists()).thenReturn(partnerListsFlow)
    whenever(storesRepository.getStores()).thenReturn(storesFlow)
    runBlocking { whenever(appUpdateGate.checkForUpdate(any())).thenReturn(false) }
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel() =
    MainViewModel(
      roundReset,
      cacheMetadataDao,
      userRepository,
      connectivityObserver,
      printSettingsStore,
      receiptsStore,
      storageSessionStore,
      storeSessionStore,
      itemsRepository,
      partnersRepository,
      storesRepository,
      appUpdateGate,
    )

  private fun buildReceipt(id: Int) =
    Receipt(
      id = id,
      companyId = 1,
      companyCode = "BOR",
      partnerId = 7,
      partnerCode = "P007",
      partnerSiteCode = "S001",
      serialNumber = id,
      yearCode = 2026,
      cancelSerialNumber = null,
      cancelYearCode = null,
      vendor = mock(),
      buyer = mock(),
      invoiceDate = "2026-07-01",
      fulfillmentDate = "2026-07-09",
      paidDate = "2026-07-09",
      user = null,
      items = emptyList(),
      otherItems = emptyList(),
      quantity = 2.0,
      netAmount = 1000.0,
      vatAmount = 270.0,
      grossAmount = 1270.0,
      vatAmounts = emptyList(),
      roundAmount = 0.0,
      roundedAmount = 1270.0,
      lastDownloadedAt = null,
      createdAt = "2026-07-01T00:00:00Z",
      updatedAt = "2026-07-01T00:00:00Z",
    )

  @Test
  fun `initially should be not ready and perform GC`() =
    runTest {
      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }

      assertFalse(viewModel.uiState.value.isReady)
      runCurrent()
      verify(cacheMetadataDao).deleteOldEntries(any())
      uiStateJob.cancel()
    }

  @Test
  fun `should transition to ready after delay`() =
    runTest {
      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }

      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      assertTrue(viewModel.uiState.value.isReady)
      uiStateJob.cancel()
    }

  @Test
  fun `Storage tile should be OK when idle, online, and has printer`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser)
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      isInternetReachableFlow.value = true

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }
      assertNotNull(storageTile)
      assertEquals(TileVariant.OK, storageTile?.variant)
      uiStateJob.cancel()
    }

  @Test
  fun `Storage tile should be DISABLED with offline message when offline`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser)
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      isInternetReachableFlow.value = false

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }
      assertEquals(TileVariant.DISABLED, storageTile?.variant)
      assertEquals(R.string.disabled_tile_offline, storageTile?.disabledMessageResId)
      uiStateJob.cancel()
    }

  @Test
  fun `Storage tile should be DISABLED with no printer message when printer is missing`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser)
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = null)
      isInternetReachableFlow.value = true

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }
      assertEquals(TileVariant.DISABLED, storageTile?.variant)
      assertEquals(R.string.disabled_tile_no_printer, storageTile?.disabledMessageResId)
      uiStateJob.cancel()
    }

  @Test
  fun `Sell tile should be NEUTRAL when user is ON_ROUND`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val sellTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.SELL }
      assertEquals(TileVariant.NEUTRAL, sellTile?.variant)
      uiStateJob.cancel()
    }

  @Test
  fun `Clicking disabled tile should trigger alert`() =
    runTest {
      isInternetReachableFlow.value = false // Disables storage tile
      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }!!
      viewModel.onTileClick(storageTile)
      runCurrent()

      assertNotNull(viewModel.uiState.value.alertState)
      assertEquals(
        R.string.disabled_tile_offline,
        viewModel.uiState.value.alertState
          ?.messageResId,
      )
      uiStateJob.cancel()
    }

  @Test
  fun `Alert dismissal should clear alert state`() =
    runTest {
      isInternetReachableFlow.value = false
      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }!!
      viewModel.onTileClick(storageTile)
      runCurrent()
      assertNotNull(viewModel.uiState.value.alertState)

      viewModel.dismissAlert()
      runCurrent()
      assertNull(viewModel.uiState.value.alertState)
      uiStateJob.cancel()
    }

  @Test
  fun `Receipts tile should be NEUTRAL when logged in, has printer, round in progress, and receipts exist`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      receiptsFlow.value = listOf(buildReceipt(1))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val receiptsTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.RECEIPTS }
      assertEquals(TileVariant.NEUTRAL, receiptsTile?.variant)
      assertEquals(1, receiptsTile?.titleArg)
      uiStateJob.cancel()
    }

  @Test
  fun `Receipts tile should be DISABLED with no-receipts message when receipts list is empty`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      receiptsFlow.value = emptyList()

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val receiptsTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.RECEIPTS }
      assertEquals(TileVariant.DISABLED, receiptsTile?.variant)
      assertEquals(R.string.disabled_tile_no_receipts, receiptsTile?.disabledMessageResId)
      uiStateJob.cancel()
    }

  @Test
  fun `Receipts tile should be DISABLED with no-receipts message when round not in progress`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.IDLE))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      receiptsFlow.value = listOf(buildReceipt(1))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val receiptsTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.RECEIPTS }
      assertEquals(TileVariant.DISABLED, receiptsTile?.variant)
      assertEquals(R.string.disabled_tile_no_receipts, receiptsTile?.disabledMessageResId)
      assertEquals(0, receiptsTile?.titleArg)
      uiStateJob.cancel()
    }

  @Test
  fun `Clicking Receipts tile should navigate to Receipts List screen`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      receiptsFlow.value = listOf(buildReceipt(1))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      val events = mutableListOf<MainScreenEvent>()
      val job = launch { viewModel.events.collect { events.add(it) } }

      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val receiptsTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.RECEIPTS }!!
      viewModel.onTileClick(receiptsTile)
      runCurrent()

      assertTrue(events.contains(MainScreenEvent.NavigateToReceiptsList))
      job.cancel()
      uiStateJob.cancel()
    }

  @Test
  fun `Storage tile should be NEUTRAL when user state is LOADING`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.LOADING))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }
      assertEquals(TileVariant.NEUTRAL, storageTile?.variant)
      uiStateJob.cancel()
    }

  @Test
  fun `Storage tile should be DISABLED with no role message when roles missing`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(roles = listOf(UserRole.APP)))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }
      assertEquals(TileVariant.DISABLED, storageTile?.variant)
      assertEquals(R.string.disabled_tile_no_role, storageTile?.disabledMessageResId)
      uiStateJob.cancel()
    }

  @Test
  fun `Errands tile should be NEUTRAL when idle, online, and has printer`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser)
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      isInternetReachableFlow.value = true

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val errandsTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.ERRANDS }
      assertNotNull(errandsTile)
      assertEquals(TileVariant.NEUTRAL, errandsTile?.variant)
      uiStateJob.cancel()
    }

  @Test
  fun `Errands tile opens offline too, for the settlement list`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser)
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      isInternetReachableFlow.value = false

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      runCurrent()

      assertEquals(
        TileVariant.NEUTRAL,
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.ERRANDS }
          ?.variant,
      )
      uiStateJob.cancel()
    }

  @Test
  fun `Clicking Errands tile should navigate to Errands screen`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser)
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      isInternetReachableFlow.value = true

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      val events = mutableListOf<MainScreenEvent>()
      val job = launch { viewModel.events.collect { events.add(it) } }

      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val errandsTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.ERRANDS }!!
      viewModel.onTileClick(errandsTile)
      runCurrent()

      assertTrue(events.contains(MainScreenEvent.NavigateToErrands))
      job.cancel()
      uiStateJob.cancel()
    }

  @Test
  fun `Clicking Sell tile should navigate to Select Partner screen`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      isInternetReachableFlow.value = true

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      val events = mutableListOf<MainScreenEvent>()
      val job = launch { viewModel.events.collect { events.add(it) } }

      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val sellTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.SELL }!!
      viewModel.onTileClick(sellTile)
      runCurrent()

      assertTrue(events.contains(MainScreenEvent.NavigateToSelectPartner))
      job.cancel()
      uiStateJob.cancel()
    }

  @Test
  fun `Clicking Storage tile navigates to select store when no storage session is in progress`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser)
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      val events = mutableListOf<MainScreenEvent>()
      val job = launch { viewModel.events.collect { events.add(it) } }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }!!
      viewModel.onTileClick(storageTile)
      runCurrent()

      assertTrue(events.contains(MainScreenEvent.NavigateToSelectStore))
      job.cancel()
      uiStateJob.cancel()
    }

  @Test
  fun `Clicking Storage tile resumes at select items when a storage session is in progress but not saved`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.LOADING))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      storageListItemsFlow.value = emptyList()

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      val events = mutableListOf<MainScreenEvent>()
      val job = launch { viewModel.events.collect { events.add(it) } }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }!!
      viewModel.onTileClick(storageTile)
      runCurrent()

      assertTrue(events.contains(MainScreenEvent.NavigateToSelectItemsFromStore))
      job.cancel()
      uiStateJob.cancel()
    }

  @Test
  fun `Clicking Storage tile resumes at review while a sent load is unsettled`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.LOADING))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      storageListItemsFlow.value = emptyList()
      storageIdempotencyKeyFlow.value = "key"

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      val events = mutableListOf<MainScreenEvent>()
      val job = launch { viewModel.events.collect { events.add(it) } }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }!!
      viewModel.onTileClick(storageTile)
      runCurrent()

      assertEquals(listOf<MainScreenEvent>(MainScreenEvent.NavigateToReviewStorageChanges), events)
      job.cancel()
      uiStateJob.cancel()
    }

  @Test
  fun `Clicking Sell tile resumes at review while a sent sale is unsettled`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      currentReceiptFlow.value = DraftReceipt(idempotencyKey = "key", isCreateOutcomeUnknown = true)

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      val events = mutableListOf<MainScreenEvent>()
      val job = launch { viewModel.events.collect { events.add(it) } }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val sellTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.SELL }!!
      viewModel.onTileClick(sellTile)
      runCurrent()

      assertEquals(listOf<MainScreenEvent>(MainScreenEvent.NavigateToReviewItems), events)
      job.cancel()
      uiStateJob.cancel()
    }

  @Test
  fun `Clicking Storage tile resumes at summary when changes were already saved to the API`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.LOADING))
      printSettingsFlow.value = PrintSettingsState(selectedPrinterMacAddress = "00:11:22:33:44:55")
      storageListItemsFlow.value = emptyList()
      isStorageSavedToApiFlow.value = true

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      val events = mutableListOf<MainScreenEvent>()
      val job = launch { viewModel.events.collect { events.add(it) } }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val storageTile =
        viewModel.uiState.value.tiles
          .find { it.id == MainTileId.STORAGE }!!
      viewModel.onTileClick(storageTile)
      runCurrent()

      assertTrue(events.contains(MainScreenEvent.NavigateToStorageSummary))
      job.cancel()
      uiStateJob.cancel()
    }

  @Test
  fun `roundInfo should be populated when user has active round`() =
    runTest {
      val activeRound =
        com.zephyr.boreal.domain.model.Round(
          id = 1,
          user =
            com.zephyr.boreal.domain.model
              .RoundUser(1, "test", "Test User"),
          store =
            com.zephyr.boreal.domain.model
              .RoundStore(1, "S01", "Test Store"),
          partnerList =
            com.zephyr.boreal.domain.model
              .RoundPartnerList(1, "Test Partner List"),
          yearCode = null,
          roundStarted = "2026-06-08T10:00:00Z",
          roundFinished = null,
          lastSerialNumber = null,
          receipts = emptyList(),
        )
      currentUserFlow.value = ApiResource.Success(mockUser.copy(lastRound = activeRound))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val roundInfo = viewModel.uiState.value.roundInfo
      assertNotNull(roundInfo)
      assertEquals("Test Partner List", roundInfo?.partnerListName)
      assertEquals("Test Store", roundInfo?.storeName)
      assertEquals("2026-06-08", roundInfo?.roundStartedDate)

      uiStateJob.cancel()
    }

  @Test
  fun `roundInfo should be null when user has finished round`() =
    runTest {
      val finishedRound =
        com.zephyr.boreal.domain.model.Round(
          id = 1,
          user =
            com.zephyr.boreal.domain.model
              .RoundUser(1, "test", "Test User"),
          store =
            com.zephyr.boreal.domain.model
              .RoundStore(1, "S01", "Test Store"),
          partnerList =
            com.zephyr.boreal.domain.model
              .RoundPartnerList(1, "Test Partner List"),
          yearCode = null,
          roundStarted = "2026-06-08T10:00:00Z",
          roundFinished = "2026-06-08T12:00:00Z",
          lastSerialNumber = null,
          receipts = emptyList(),
        )
      currentUserFlow.value = ApiResource.Success(mockUser.copy(lastRound = finishedRound))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      val roundInfo = viewModel.uiState.value.roundInfo
      assertNull(roundInfo)

      uiStateJob.cancel()
    }

  private fun buildStoreDetails(id: Int) =
    StoreDetails(
      id = id,
      name = "Store $id",
      code = "S0$id",
      type = "SECONDARY",
      state = "I",
      createdAt = "2026-01-01T00:00:00Z",
      updatedAt = "2026-01-01T00:00:00Z",
      expirations = emptyList(),
    )

  @Test
  fun `LOADING state triggers items and stores refresh when online`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.LOADING))
      isInternetReachableFlow.value = true

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      verify(itemsRepository).getItems()
      verify(storesRepository).getStores()
      verify(itemsRepository, never()).getOtherItems()
      uiStateJob.cancel()
    }

  @Test
  fun `ON_ROUND state triggers items, otherItems, partners, partnerLists and priceLists refresh when online`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND))
      isInternetReachableFlow.value = true

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      verify(itemsRepository).getItems()
      verify(itemsRepository).getOtherItems()
      verify(itemsRepository).getPriceLists()
      verify(partnersRepository).getPartners()
      verify(partnersRepository).getPartnerLists()
      uiStateJob.cancel()
    }

  @Test
  fun `ON_ROUND state waits for each download, which leaving at the loading state would stop`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND))
      isInternetReachableFlow.value = true
      var isDownloaded = false
      whenever(itemsRepository.getItems()).thenReturn(
        flow {
          emit(ApiResource.Loading(emptyList()))
          isDownloaded = true
          emit(ApiResource.Success(emptyList()))
        },
      )

      createViewModel()
      runCurrent()

      assertTrue(isDownloaded)
    }

  @Test
  fun `ON_ROUND state repopulates an empty store session from the user's storeInUseId`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND, storeInUseId = 5))
      isInternetReachableFlow.value = true
      val storeDetails = buildStoreDetails(5)
      whenever(storesRepository.getStoreDetails(5)).thenReturn(ApiResource.Success(storeDetails))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      verify(storesRepository).getStoreDetails(5)
      verify(storeSessionStore).setStore(storeDetails)
      uiStateJob.cancel()
    }

  @Test
  fun `ON_ROUND state does not refetch store details when the store session is already populated`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND, storeInUseId = 5))
      isInternetReachableFlow.value = true
      selectedStoreCurrentStateFlow.value = buildStoreDetails(5)

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      verify(storesRepository, never()).getStoreDetails(any(), any())
      uiStateJob.cancel()
    }

  @Test
  fun `ON_ROUND state refills a saved store session that belongs to another store`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND, storeInUseId = 5))
      isInternetReachableFlow.value = true
      selectedStoreCurrentStateFlow.value = buildStoreDetails(9)
      val storeDetails = buildStoreDetails(5)
      whenever(storesRepository.getStoreDetails(5)).thenReturn(ApiResource.Success(storeDetails))

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      verify(storeSessionStore).setStore(storeDetails)
      uiStateJob.cancel()
    }

  @Test
  fun `ON_ROUND state looks at the store session only once it is restored`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND, storeInUseId = 5))
      isInternetReachableFlow.value = true
      selectedStoreCurrentStateFlow.value = buildStoreDetails(5)

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      verify(storeSessionStore).awaitRestored()
      uiStateJob.cancel()
    }

  @Test
  fun `no state-driven refresh happens while offline`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND))
      isInternetReachableFlow.value = false

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      verify(itemsRepository, never()).getItems()
      uiStateJob.cancel()
    }

  @Test
  fun `a round reset missed before a restart is made up for`() =
    runTest {
      createViewModel()
      runCurrent()

      verify(roundReset).resumeIfPending()
    }

  @Test
  fun `isUpdateAvailable becomes true when the update gate reports an update`() =
    runTest {
      whenever(appUpdateGate.checkForUpdate(any())).thenReturn(true)

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      assertTrue(viewModel.uiState.value.isUpdateAvailable)
      uiStateJob.cancel()
    }

  @Test
  fun `isUpdateAvailable stays false when the update gate reports no update`() =
    runTest {
      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()

      assertFalse(viewModel.uiState.value.isUpdateAvailable)
      uiStateJob.cancel()
    }

  @Test
  fun `dismissUpdateAlert clears isUpdateAvailable`() =
    runTest {
      whenever(appUpdateGate.checkForUpdate(any())).thenReturn(true)

      val viewModel = createViewModel()
      val uiStateJob = backgroundScope.launch { viewModel.uiState.collect() }
      advanceTimeBy(MainViewModel.FONT_WARMUP_DELAY_MS + 100)
      runCurrent()
      assertTrue(viewModel.uiState.value.isUpdateAvailable)

      viewModel.dismissUpdateAlert()
      runCurrent()
      assertFalse(viewModel.uiState.value.isUpdateAvailable)
      uiStateJob.cancel()
    }

  private fun TestScope.stockTile(): TileUiModel<MainTileId> {
    val viewModel = createViewModel()
    backgroundScope.launch { viewModel.uiState.collect() }
    advanceUntilIdle()
    return viewModel.uiState.value.tiles
      .single { it.id == MainTileId.STOCK }
  }

  @Test
  fun `Stock list tile should be offered during a round, offline and without a printer too`() =
    runTest {
      isInternetReachableFlow.value = false
      currentUserFlow.value = ApiResource.Success(mockUser.copy(state = DomainUserState.ON_ROUND, storeOwnedId = null))

      assertEquals(TileVariant.NEUTRAL, stockTile().variant)
    }

  @Test
  fun `Stock list tile should stay after the round, for the user's own store`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser)

      assertEquals(TileVariant.NEUTRAL, stockTile().variant)
    }

  @Test
  fun `Stock list tile should be disabled without a round or a store`() =
    runTest {
      currentUserFlow.value = ApiResource.Success(mockUser.copy(storeOwnedId = null))

      val tile = stockTile()

      assertEquals(TileVariant.DISABLED, tile.variant)
      assertEquals(R.string.disabled_tile_no_store, tile.disabledMessageResId)
    }
}
