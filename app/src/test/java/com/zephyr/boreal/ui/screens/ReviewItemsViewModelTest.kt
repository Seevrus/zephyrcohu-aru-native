package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.api.dto.request.CreateReceiptRequestDataDto
import com.zephyr.boreal.data.repository.ApiResource
import com.zephyr.boreal.data.repository.ReceiptsRepository
import com.zephyr.boreal.data.repository.SaleResult
import com.zephyr.boreal.data.repository.UserRepository
import com.zephyr.boreal.domain.model.Company
import com.zephyr.boreal.domain.model.CreatedOrder
import com.zephyr.boreal.domain.model.DraftOrder
import com.zephyr.boreal.domain.model.DraftReceipt
import com.zephyr.boreal.domain.model.DraftReceiptItem
import com.zephyr.boreal.domain.model.OrderItem
import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.ReceiptBuyer
import com.zephyr.boreal.domain.model.ReceiptItem
import com.zephyr.boreal.domain.model.ReceiptOtherItem
import com.zephyr.boreal.domain.model.ReceiptUser
import com.zephyr.boreal.domain.model.ReceiptVendor
import com.zephyr.boreal.domain.model.Round
import com.zephyr.boreal.domain.model.RoundPartnerList
import com.zephyr.boreal.domain.model.RoundStore
import com.zephyr.boreal.domain.model.RoundUser
import com.zephyr.boreal.domain.model.StoreDetails
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.receipts.ReceiptsStore
import com.zephyr.boreal.store.store.StoreSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

@Suppress("LargeClass")
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewItemsViewModelTest {
  private val receiptsStore: ReceiptsStore = mock()
  private val receiptsRepository: ReceiptsRepository = mock()
  private val userRepository: UserRepository = mock()
  private val storeSessionStore: StoreSessionStore = mock()
  private val connectivityObserver: ConnectivityObserver = mock()

  private val currentReceiptFlow = MutableStateFlow<DraftReceipt?>(null)
  private val currentOrderFlow = MutableStateFlow<DraftOrder?>(null)
  private val userFlow = MutableStateFlow<ApiResource<User?>>(ApiResource.Success(null))
  private val storeFlow = MutableStateFlow<StoreDetails?>(null)
  private val isInternetReachableFlow = MutableStateFlow(true)

  private val testDispatcher = StandardTestDispatcher()

  private val buyer =
    ReceiptBuyer(
      id = 7,
      name = "Partner Ltd.",
      country = "HU",
      postalCode = "2000",
      city = "Szentendre",
      address = "Kossuth utca 2.",
      deliveryName = "Partner Ltd.",
      deliveryCountry = "HU",
      deliveryPostalCode = "2000",
      deliveryCity = "Szentendre",
      deliveryAddress = "Kossuth utca 2.",
      iban = null,
      bankAccount = null,
      vatNumber = "87654321-1-13",
    )

  private fun buildDraft(withItems: Boolean = true) =
    DraftReceipt(
      partnerId = 7,
      partnerCode = "P007",
      partnerSiteCode = "S001",
      buyer = buyer,
      paymentDays = 8,
      items = if (withItems) listOf(buildItem()) else emptyList(),
      otherItems = emptyList(),
    )

  private fun buildRound(roundStarted: String = "2026-07-01T08:00:00.000000Z") =
    Round(
      id = 1,
      user = RoundUser(id = 1, userName = "user", name = "User"),
      store = RoundStore(id = 5, code = "S5", name = "Store 5"),
      partnerList = RoundPartnerList(id = 1, name = "List"),
      yearCode = 2026,
      roundStarted = roundStarted,
      roundFinished = null,
      lastSerialNumber = null,
    )

  private fun buildUser(
    lastRound: Round? = buildRound(),
    isDev: Boolean = false,
    company: Company = buildCompany(),
  ) = User(
    id = 1,
    userName = "user",
    state = UserState.ON_ROUND,
    name = "User",
    phoneNumber = null,
    isDev = isDev,
    roles = emptyList(),
    storeInUseId = 5,
    storeOwnedId = null,
    lastActive = "2026-07-01T08:00:00Z",
    createdAt = "2026-01-01T00:00:00Z",
    updatedAt = "2026-01-01T00:00:00Z",
    company = company,
    lastRound = lastRound,
  )

  private fun buildCompany(id: Int = 1) =
    Company(
      id = id,
      name = "Boreal Kft.",
      code = "BOR",
      country = "HU",
      postalCode = "1000",
      city = "Budapest",
      address = "Fő utca 1.",
      felir = "FELIR1",
      vatNumber = "12345678-1-42",
      iban = "HU00",
      bankAccount = "11111111",
    )

  private fun buildStore() =
    StoreDetails(
      id = 5,
      name = "Store 5",
      code = "S5",
      type = "VAN",
      state = "ACTIVE",
      firstAvailableSerialNumber = 100,
      lastAvailableSerialNumber = 999,
      yearCode = 2026,
      createdAt = "2026-01-01T00:00:00Z",
      updatedAt = "2026-01-01T00:00:00Z",
      expirations = emptyList(),
    )

  private fun buildReceipt(id: Int = 501) =
    Receipt(
      id = id,
      companyId = 1,
      companyCode = "BOR",
      partnerId = 7,
      partnerCode = "P007",
      partnerSiteCode = "S001",
      serialNumber = 100,
      yearCode = 2026,
      cancelSerialNumber = null,
      cancelYearCode = null,
      vendor =
        ReceiptVendor(
          name = "Boreal Kft.",
          country = "HU",
          postalCode = "1000",
          city = "Budapest",
          address = "Fő utca 1.",
          felir = "FELIR1",
          iban = "HU00",
          bankAccount = "11111111",
          vatNumber = "12345678-1-42",
        ),
      buyer = buyer,
      invoiceDate = "2026-07-01",
      fulfillmentDate = "2026-07-09",
      paidDate = "2026-07-09",
      user = ReceiptUser(id = 1, userName = "user", name = "User", phoneNumber = ""),
      items = listOf(buildReceiptItem()),
      otherItems = emptyList(),
      quantity = 2.0,
      netAmount = 200.0,
      vatAmount = 54.0,
      grossAmount = 254.0,
      vatAmounts = emptyList(),
      roundAmount = 0.0,
      roundedAmount = 254.0,
      lastDownloadedAt = null,
      createdAt = "2026-07-01T00:00:00Z",
      updatedAt = "2026-07-01T00:00:00Z",
    )

  private fun createViewModel(): ReviewItemsViewModel =
    ReviewItemsViewModel(
      receiptsStore = receiptsStore,
      receiptsRepository = receiptsRepository,
      userRepository = userRepository,
      storeSessionStore = storeSessionStore,
      connectivityObserver = connectivityObserver,
    )

  @BeforeEach
  fun setUp() {
    runBlocking {
      Dispatchers.setMain(testDispatcher)
      whenever(receiptsStore.currentReceipt).thenReturn(currentReceiptFlow)
      whenever(receiptsStore.currentOrder).thenReturn(currentOrderFlow)
      whenever(receiptsStore.setCurrentOrder(anyOrNull())).thenAnswer { currentOrderFlow.value = it.getArgument(0) }
      whenever(receiptsStore.nextAvailableSerialNumber(any())).thenReturn(100)
      whenever(receiptsStore.beginSubmission()).thenReturn(SALE_KEY)
      whenever(userRepository.getCurrentUser()).thenReturn(userFlow)
      whenever(storeSessionStore.selectedStoreCurrentState).thenReturn(storeFlow)
      whenever(connectivityObserver.isInternetReachable).thenReturn(isInternetReachableFlow)
    }
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun buildItem(
    id: Int = 1,
    expirationId: Int = 1,
    grossAmount: Double = 1000.0,
  ) = DraftReceiptItem(
    id = id,
    articleNumber = "ART-$id",
    name = "Item $id",
    quantity = 2.0,
    unitName = "db",
    netPrice = 500.0,
    netAmount = 1000.0,
    vatRate = "27%",
    vatAmount = 270.0,
    grossAmount = grossAmount,
    discountName = null,
    expirationId = expirationId,
    cnCode = "CN001",
    expiresAt = "2026-12-31",
  )

  private fun buildReceiptItem(
    id: Int = 1,
    grossAmount: Double = 1000.0,
  ) = ReceiptItem(
    id = id,
    articleNumber = "ART-$id",
    name = "Item $id",
    quantity = 2.0,
    unitName = "db",
    netPrice = 500.0,
    netAmount = 1000.0,
    vatRate = "27%",
    vatAmount = 270.0,
    grossAmount = grossAmount,
    discountName = null,
    cnCode = "CN001",
    expiresAt = "2026-12-31",
  )

  private fun buildOtherItem(
    id: Int = 10,
    grossAmount: Double = 500.0,
  ) = ReceiptOtherItem(
    id = id,
    articleNumber = "OTH-$id",
    name = "Other Item $id",
    quantity = 1.0,
    unitName = "db",
    netPrice = grossAmount / 1.27,
    netAmount = grossAmount / 1.27,
    vatRate = "27",
    vatAmount = grossAmount - (grossAmount / 1.27),
    grossAmount = grossAmount,
    comment = null,
  )

  private fun applyDraftUpdatesToFlow() {
    whenever(receiptsStore.updateCurrentReceipt(any())).thenAnswer { invocation ->
      val update = invocation.getArgument<(DraftReceipt) -> DraftReceipt>(0)
      currentReceiptFlow.value = update(currentReceiptFlow.value ?: DraftReceipt())
    }
  }

  private fun TestScope.createFinalizableViewModel(email: String?): ReviewItemsViewModel {
    applyDraftUpdatesToFlow()
    currentReceiptFlow.value = buildDraft().copy(email = email)
    userFlow.value = ApiResource.Success(buildUser())
    storeFlow.value = buildStore()

    val viewModel = createViewModel()
    runCurrent()
    return viewModel
  }

  private fun TestScope.emailSentWhenFinalizing(draftEmail: String?): String? {
    runBlocking {
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
    }
    val viewModel = createFinalizableViewModel(draftEmail)

    viewModel.confirmFinalize()
    advanceUntilIdle()

    val request = argumentCaptor<CreateReceiptRequestDataDto>()
    runBlocking { verify(receiptsRepository).createReceipt(request.capture()) }
    return request.firstValue.email
  }

  @Test
  fun `the email of the draft is shown`() =
    runTest {
      val viewModel = createFinalizableViewModel("shop@example.hu")

      assertEquals("shop@example.hu", viewModel.uiState.value.email)
      assertFalse(viewModel.uiState.value.isEmailInvalid)
      assertTrue(viewModel.uiState.value.canFinalize)
    }

  @Test
  fun `editing the email writes it to the draft`() =
    runTest {
      val viewModel = createFinalizableViewModel("shop@example.hu")

      viewModel.onEmailChange("billing@example.hu")
      runCurrent()

      assertEquals("billing@example.hu", currentReceiptFlow.value?.email)
      assertEquals("billing@example.hu", viewModel.uiState.value.email)
    }

  @Test
  fun `an invalid email blocks finalizing until it is cleared`() =
    runTest {
      val viewModel = createFinalizableViewModel("shop@example.hu")

      viewModel.onEmailChange("shop@")
      runCurrent()

      assertTrue(viewModel.uiState.value.isEmailInvalid)
      assertFalse(viewModel.uiState.value.canFinalize)

      viewModel.onEmailChange("")
      runCurrent()

      assertFalse(viewModel.uiState.value.isEmailInvalid)
      assertTrue(viewModel.uiState.value.canFinalize)
    }

  @Test
  fun `a receipt with an invalid email is not submitted`() =
    runTest {
      val viewModel = createFinalizableViewModel("shop@")

      viewModel.confirmFinalize()
      advanceUntilIdle()

      verifyNoInteractions(receiptsRepository)
    }

  @Test
  fun `the request carries the trimmed email`() =
    runTest {
      assertEquals("shop@example.hu", emailSentWhenFinalizing(" shop@example.hu "))
    }

  @Test
  fun `a blank email is sent as null`() =
    runTest {
      assertNull(emailSentWhenFinalizing("  "))
    }

  @Test
  fun `initially should populate items and grossTotal from store`() =
    runTest {
      val item1 = buildItem(id = 1, grossAmount = 1000.0)
      val item2 = buildItem(id = 2, expirationId = 2, grossAmount = 2000.0)
      currentReceiptFlow.value = DraftReceipt(items = listOf(item1, item2))

      val viewModel = createViewModel()
      runCurrent()

      assertEquals(listOf(item1, item2), viewModel.uiState.value.items)
      assertEquals(3000.0, viewModel.uiState.value.grossTotal)
      assertEquals(emptyList<ReceiptOtherItem>(), viewModel.uiState.value.otherItems)
    }

  @Test
  fun `onToggleExpanded adds key when not yet expanded`() =
    runTest {
      val viewModel = createViewModel()
      runCurrent()

      viewModel.onToggleExpanded("1_1")

      assertTrue(
        viewModel.uiState.value.expandedItemKeys
          .contains("1_1"),
      )
    }

  @Test
  fun `onToggleExpanded removes key when already expanded`() =
    runTest {
      val viewModel = createViewModel()
      runCurrent()

      viewModel.onToggleExpanded("1_1")
      viewModel.onToggleExpanded("1_1")

      assertFalse(
        viewModel.uiState.value.expandedItemKeys
          .contains("1_1"),
      )
    }

  @Test
  fun `showCancelDialog should set showCancelConfirmation to true`() =
    runTest {
      val viewModel = createViewModel()

      viewModel.showCancelDialog()

      assertTrue(viewModel.uiState.value.showCancelConfirmation)
    }

  @Test
  fun `dismissCancelDialog should set showCancelConfirmation to false`() =
    runTest {
      val viewModel = createViewModel()
      viewModel.showCancelDialog()

      viewModel.dismissCancelDialog()

      assertFalse(viewModel.uiState.value.showCancelConfirmation)
    }

  @Test
  fun `removeItem calls upsertSelectedItem and updateCurrentReceipt`() =
    runTest {
      currentReceiptFlow.value = DraftReceipt(items = listOf(buildItem(id = 1), buildItem(id = 2, expirationId = 2)))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.removeItem(id = 1, expirationId = 1, onNavigateHome = {})

      verify(receiptsStore).upsertSelectedItem(1, 1, null)
      verify(receiptsStore).updateCurrentReceipt(any())
    }

  @Test
  fun `removeItem navigates home when receipt becomes empty`() =
    runTest {
      currentReceiptFlow.value = DraftReceipt(items = emptyList())
      val onNavigateHome: () -> Unit = mock()
      val viewModel = createViewModel()
      runCurrent()

      viewModel.removeItem(id = 1, expirationId = 1, onNavigateHome = onNavigateHome)
      advanceUntilIdle()

      verify(receiptsStore).resetSellFlowDraft()
      verify(onNavigateHome).invoke()
    }

  @Test
  fun `removeItem does not navigate when items remain`() =
    runTest {
      currentReceiptFlow.value = DraftReceipt(items = listOf(buildItem(id = 2, expirationId = 2)))
      val onNavigateHome: () -> Unit = mock()
      val viewModel = createViewModel()
      runCurrent()

      viewModel.removeItem(id = 1, expirationId = 1, onNavigateHome = onNavigateHome)

      verifyNoInteractions(onNavigateHome)
    }

  @Test
  fun `cancelReceipt clears the sale draft and navigates home`() =
    runTest {
      val onNavigateHome: () -> Unit = mock()
      val viewModel = createViewModel()

      viewModel.cancelReceipt(onNavigateHome)
      advanceUntilIdle()

      verify(receiptsStore).resetSellFlowDraft()
      verify(onNavigateHome).invoke()
    }

  @Test
  fun `grossTotal includes other items gross amounts`() =
    runTest {
      val item = buildItem(id = 1, grossAmount = 1000.0)
      val otherItem = buildOtherItem(id = 10, grossAmount = 500.0)
      currentReceiptFlow.value = DraftReceipt(items = listOf(item), otherItems = listOf(otherItem))

      val viewModel = createViewModel()
      runCurrent()

      assertEquals(1500.0, viewModel.uiState.value.grossTotal)
    }

  @Test
  fun `otherItems are populated from store`() =
    runTest {
      val otherItem = buildOtherItem(id = 10, grossAmount = 500.0)
      currentReceiptFlow.value = DraftReceipt(items = listOf(buildItem()), otherItems = listOf(otherItem))

      val viewModel = createViewModel()
      runCurrent()

      assertEquals(listOf(otherItem), viewModel.uiState.value.otherItems)
    }

  @Test
  fun `onToggleOtherItemExpanded adds id when not expanded`() =
    runTest {
      val viewModel = createViewModel()
      runCurrent()

      viewModel.onToggleOtherItemExpanded(10)

      assertTrue(
        viewModel.uiState.value.expandedOtherItemIds
          .contains(10),
      )
    }

  @Test
  fun `onToggleOtherItemExpanded removes id when already expanded`() =
    runTest {
      val viewModel = createViewModel()
      runCurrent()

      viewModel.onToggleOtherItemExpanded(10)
      viewModel.onToggleOtherItemExpanded(10)

      assertFalse(
        viewModel.uiState.value.expandedOtherItemIds
          .contains(10),
      )
    }

  @Test
  fun `removeOtherItem calls updateCurrentReceipt`() =
    runTest {
      currentReceiptFlow.value = DraftReceipt(items = listOf(buildItem()), otherItems = listOf(buildOtherItem(id = 10)))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.removeOtherItem(10)

      verify(receiptsStore).updateCurrentReceipt(any())
    }

  @Test
  fun `removeOtherItem does not reset flow even when other items become empty`() =
    runTest {
      currentReceiptFlow.value = DraftReceipt(items = listOf(buildItem()), otherItems = listOf(buildOtherItem(id = 10)))
      val onNavigateHome: () -> Unit = mock()
      val viewModel = createViewModel()
      runCurrent()

      viewModel.removeOtherItem(10)

      verifyNoInteractions(onNavigateHome)
      verify(receiptsStore, never()).resetSellFlowDraft()
    }

  @Test
  fun `canFinalize is true when online with items round and store present`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      isInternetReachableFlow.value = true

      val viewModel = createViewModel()
      runCurrent()

      assertTrue(viewModel.uiState.value.canFinalize)
    }

  @Test
  fun `canFinalize is false when offline`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      isInternetReachableFlow.value = false

      val viewModel = createViewModel()
      runCurrent()

      assertFalse(viewModel.uiState.value.canFinalize)
      assertFalse(viewModel.uiState.value.isInternetReachable)
    }

  @Test
  fun `canFinalize is false when draft has no items`() =
    runTest {
      currentReceiptFlow.value = buildDraft(withItems = false)
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()

      val viewModel = createViewModel()
      runCurrent()

      assertFalse(viewModel.uiState.value.canFinalize)
    }

  @Test
  fun `canFinalize is false when user has no active round`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser(lastRound = null))
      storeFlow.value = buildStore()

      val viewModel = createViewModel()
      runCurrent()

      assertFalse(viewModel.uiState.value.canFinalize)
    }

  @Test
  fun `canFinalize is false when store is missing`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = null

      val viewModel = createViewModel()
      runCurrent()

      assertFalse(viewModel.uiState.value.canFinalize)
    }

  @Test
  fun `showFinalizeDialog and dismissFinalizeDialog toggle showFinalizeConfirmation`() =
    runTest {
      val viewModel = createViewModel()
      runCurrent()

      viewModel.showFinalizeDialog()
      assertTrue(viewModel.uiState.value.showFinalizeConfirmation)

      viewModel.dismissFinalizeDialog()
      assertFalse(viewModel.uiState.value.showFinalizeConfirmation)
    }

  @Test
  fun `confirmFinalize sets missing-data error when round is missing`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser(lastRound = null))
      storeFlow.value = buildStore()
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      assertEquals("Hiányzó adatok: aktuális kör", viewModel.uiState.value.errorMessage)
      assertTrue(viewModel.uiState.value.isSentWithErrors)
      assertFalse(viewModel.uiState.value.isSentSuccessfully)
      verifyNoInteractions(receiptsRepository)
    }

  @Test
  fun `confirmFinalize sets missing-data error when company is a degraded placeholder`() =
    runTest {
      // id == 0 is the CacheDecodeGuard placeholder UserConverters.toCompanyDto falls back to on
      // a decode failure — never a real company id. Must not reach receiptsRepository.
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser(company = buildCompany(id = 0)))
      storeFlow.value = buildStore()
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      assertEquals("Hiányzó adatok: cégadatok", viewModel.uiState.value.errorMessage)
      assertTrue(viewModel.uiState.value.isSentWithErrors)
      assertFalse(viewModel.uiState.value.isSentSuccessfully)
      verifyNoInteractions(receiptsRepository)
    }

  @Test
  fun `confirmFinalize sets missing-data error when store is missing`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = null
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      assertEquals("Hiányzó adatok: kör raktár", viewModel.uiState.value.errorMessage)
      assertTrue(viewModel.uiState.value.isSentWithErrors)
    }

  @Test
  fun `confirmFinalize computes invoiceDate when roundStarted is a date-only string`() =
    runTest {
      // The real backend (RoundResource) formats roundStarted as a plain "yyyy-MM-dd" date,
      // not a full ISO-8601 instant.
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser(lastRound = buildRound(roundStarted = "2026-07-05")))
      storeFlow.value = buildStore()
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      val captor = argumentCaptor<CreateReceiptRequestDataDto>()
      verify(receiptsRepository).createReceipt(captor.capture())
      assertEquals("2026-07-05", captor.firstValue.invoiceDate)
      assertFalse(viewModel.uiState.value.isSentWithErrors)
      assertTrue(viewModel.uiState.value.isSentSuccessfully)
    }

  @Test
  fun `confirmFinalize computes invoiceDate when roundStarted is a full ISO instant`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser(lastRound = buildRound(roundStarted = "2026-07-05T08:00:00Z")))
      storeFlow.value = buildStore()
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      val captor = argumentCaptor<CreateReceiptRequestDataDto>()
      verify(receiptsRepository).createReceipt(captor.capture())
      assertEquals("2026-07-05", captor.firstValue.invoiceDate)
      assertTrue(viewModel.uiState.value.isSentSuccessfully)
    }

  @Test
  fun `confirmFinalize submits receipt and appends it to receiptsStore on success`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      val createdReceipt = buildReceipt()
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(createdReceipt))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.showFinalizeDialog()
      viewModel.confirmFinalize()
      runCurrent()

      verify(storeSessionStore).awaitRestored()
      verify(receiptsStore).addReceipt(createdReceipt)
      verify(receiptsStore, never()).setCurrentReceipt(any())
      verify(receiptsStore, never()).updateCurrentReceipt(any())
      assertEquals("Számla sikeresen beküldve.", viewModel.uiState.value.successMessage)
      assertNull(viewModel.uiState.value.errorMessage)
      assertFalse(viewModel.uiState.value.isSentWithErrors)
      assertTrue(viewModel.uiState.value.isSentSuccessfully)
      assertFalse(viewModel.uiState.value.showFinalizeConfirmation)
      assertFalse(viewModel.uiState.value.isLoading)
    }

  @Test
  fun `confirmFinalize allocates the serial number from receiptsStore and records it on success`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      whenever(receiptsStore.nextAvailableSerialNumber(100)).thenReturn(150)
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      val captor = argumentCaptor<CreateReceiptRequestDataDto>()
      verify(receiptsRepository).createReceipt(captor.capture())
      assertEquals(150, captor.firstValue.serialNumber)
      assertEquals(buildReceipt().serialNumber, viewModel.uiState.value.createdReceiptSerialNumber)
    }

  private suspend fun TestScope.submittedRequest(paymentDays: Int): CreateReceiptRequestDataDto {
    currentReceiptFlow.value =
      buildDraft().copy(paymentDays = paymentDays, items = listOf(buildItem(grossAmount = 1002.0)))
    userFlow.value = ApiResource.Success(buildUser())
    storeFlow.value = buildStore()
    whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
    val viewModel = createViewModel()
    runCurrent()

    viewModel.confirmFinalize()
    runCurrent()

    val captor = argumentCaptor<CreateReceiptRequestDataDto>()
    verify(receiptsRepository).createReceipt(captor.capture())
    return captor.firstValue
  }

  @Test
  fun `a cash sale is rounded to 5 forints`() =
    runTest {
      val request = submittedRequest(paymentDays = 0)

      assertEquals(1000.0, request.roundedAmount)
      assertEquals(-2.0, request.roundAmount)
    }

  @Test
  fun `a wire transfer sale is not rounded`() =
    runTest {
      val request = submittedRequest(paymentDays = 8)

      assertEquals(1002.0, request.roundedAmount)
      assertEquals(0.0, request.roundAmount)
    }

  @Test
  fun `confirmFinalize shows raw error message for dev users`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser(isDev = true))
      storeFlow.value = buildStore()
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Unknown("boom"))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      assertEquals("boom", viewModel.uiState.value.errorMessage)
      assertTrue(viewModel.uiState.value.isSentWithErrors)
    }

  @Test
  fun `confirmFinalize shows generic error message for non-dev users`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser(isDev = false))
      storeFlow.value = buildStore()
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Unknown("boom"))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      assertEquals("Számla beküldése sikertelen.", viewModel.uiState.value.errorMessage)
      assertTrue(viewModel.uiState.value.isSentWithErrors)
    }

  @Test
  fun `retryReceipt resubmits after a previous error`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      whenever(receiptsRepository.createReceipt(any()))
        .thenReturn(SaleResult.Unknown("boom"))
        .thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()
      assertTrue(viewModel.uiState.value.isSentWithErrors)

      viewModel.retryReceipt()
      runCurrent()

      verify(receiptsRepository, times(2)).createReceipt(any())
      assertTrue(viewModel.uiState.value.isSentSuccessfully)
      assertFalse(viewModel.uiState.value.isSentWithErrors)
    }

  @Test
  fun `confirmFinalize is a no-op after a successful submit`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()
      viewModel.confirmFinalize()
      runCurrent()

      verify(receiptsRepository, times(1)).createReceipt(any())
    }

  private fun buildOrder(items: List<OrderItem> = listOf(OrderItem("ART-1", "Item 1", 3.0))) =
    DraftOrder(partnerId = 7, orderedAt = "2026-07-05 08:00:00", items = items)

  private suspend fun stubOrderSuccess() {
    whenever(receiptsRepository.createOrders(any()))
      .thenReturn(ApiResource.Success(listOf(CreatedOrder(1, 7, "2026-07-05 08:00:00", emptyList()))))
  }

  @Test
  fun `confirmFinalize submits the order, then the receipt, then decrements store quantities`() =
    runTest {
      val item = buildItem(id = 1, expirationId = 3, grossAmount = 254.0)
      currentReceiptFlow.value = buildDraft().copy(items = listOf(item))
      currentOrderFlow.value = buildOrder()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      stubOrderSuccess()
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      val orderCaptor = argumentCaptor<List<com.zephyr.boreal.api.dto.request.OrderRequestDataDto>>()
      verify(receiptsRepository).createOrders(orderCaptor.capture())
      assertEquals(7, orderCaptor.firstValue.first().partnerId)
      assertEquals(
        1,
        orderCaptor.firstValue
          .first()
          .items.size,
      )

      val storeCaptor = argumentCaptor<Map<Int, Map<Int, Double>>>()
      verify(storeSessionStore).sellItems(storeCaptor.capture())
      assertEquals(mapOf(1 to mapOf(3 to 2.0)), storeCaptor.firstValue)

      assertTrue(viewModel.uiState.value.isSentSuccessfully)
    }

  @Test
  fun `confirmFinalize skips order submission when currentOrder has no items`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      currentOrderFlow.value = buildOrder(items = emptyList())
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      verify(receiptsRepository, never()).createOrders(any())
      verify(receiptsRepository).createReceipt(any())
      assertTrue(viewModel.uiState.value.isSentSuccessfully)
    }

  @Test
  fun `confirmFinalize stops before creating a receipt when order submission fails`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      currentOrderFlow.value = buildOrder()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      whenever(receiptsRepository.createOrders(any())).thenReturn(ApiResource.Error("order boom"))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()

      verify(receiptsRepository, never()).createReceipt(any())
      assertTrue(viewModel.uiState.value.isSentWithErrors)
      assertFalse(viewModel.uiState.value.isSentSuccessfully)
    }

  @Test
  fun `retryReceipt does not resubmit an already-succeeded order`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      currentOrderFlow.value = buildOrder()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      stubOrderSuccess()
      whenever(receiptsRepository.createReceipt(any()))
        .thenReturn(SaleResult.Unknown("boom"))
        .thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = createViewModel()
      runCurrent()

      viewModel.confirmFinalize()
      runCurrent()
      viewModel.retryReceipt()
      runCurrent()

      verify(receiptsRepository, times(1)).createOrders(any())
      verify(receiptsRepository, times(2)).createReceipt(any())
      assertTrue(viewModel.uiState.value.isSentSuccessfully)
    }

  @Test
  fun `a sale sent again after a restart does not order again`() =
    runTest {
      currentReceiptFlow.value = buildDraft()
      currentOrderFlow.value = buildOrder()
      userFlow.value = ApiResource.Success(buildUser())
      storeFlow.value = buildStore()
      stubOrderSuccess()
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Unknown("timeout"))

      repeat(2) {
        val viewModel = createViewModel()
        runCurrent()
        viewModel.retryReceipt()
        runCurrent()
      }

      verify(receiptsRepository, times(1)).createOrders(any())
      verify(receiptsRepository, times(2)).createReceipt(any())
    }

  @Test
  fun `a second tap while the sale is being sent does nothing`() =
    runTest {
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = finalizableViewModel()

      viewModel.retryReceipt()
      viewModel.retryReceipt()
      runCurrent()

      verify(receiptsRepository, times(1)).createReceipt(any())
      verify(storeSessionStore, times(1)).sellItems(any())
    }

  private fun TestScope.finalizableViewModel(draft: DraftReceipt = buildDraft()): ReviewItemsViewModel {
    currentReceiptFlow.value = draft
    userFlow.value = ApiResource.Success(buildUser())
    storeFlow.value = buildStore()
    return createViewModel().also { runCurrent() }
  }

  private fun stubConfirmClearsTheMark() {
    runBlocking {
      whenever(receiptsStore.confirmSubmission()).thenAnswer {
        currentReceiptFlow.value = currentReceiptFlow.value?.copy(isCreateOutcomeUnknown = false)
      }
    }
  }

  @Test
  fun `the request carries the key the store hands out for the sale`() =
    runTest {
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = finalizableViewModel()

      viewModel.confirmFinalize()
      runCurrent()

      val captor = argumentCaptor<CreateReceiptRequestDataDto>()
      verify(receiptsRepository).createReceipt(captor.capture())
      assertEquals(SALE_KEY, captor.firstValue.idempotencyKey)
    }

  @Test
  fun `a retry sends the same key again`() =
    runTest {
      whenever(receiptsRepository.createReceipt(any()))
        .thenReturn(SaleResult.Unknown("timeout"))
        .thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = finalizableViewModel()

      viewModel.confirmFinalize()
      runCurrent()
      viewModel.retryReceipt()
      runCurrent()

      val captor = argumentCaptor<CreateReceiptRequestDataDto>()
      verify(receiptsRepository, times(2)).createReceipt(captor.capture())
      assertEquals(listOf(SALE_KEY, SALE_KEY), captor.allValues.map { it.idempotencyKey })
    }

  @Test
  fun `the sale is settled when the server has it`() =
    runTest {
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel = finalizableViewModel()

      viewModel.confirmFinalize()
      runCurrent()

      verify(receiptsStore).confirmSubmission()
      verify(receiptsStore, never()).rejectSubmission()
    }

  @Test
  fun `a sale without an answer stays sent and is not settled either way`() =
    runTest {
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Unknown("timeout"))
      val viewModel = finalizableViewModel()

      viewModel.confirmFinalize()
      runCurrent()

      verify(receiptsStore, never()).confirmSubmission()
      verify(receiptsStore, never()).rejectSubmission()
      verify(receiptsStore, never()).addReceipt(any())
      assertTrue(viewModel.uiState.value.isSentWithErrors)
    }

  @Test
  fun `a refused sale is handed back to the user`() =
    runTest {
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Rejected("nope"))
      val viewModel = finalizableViewModel()

      viewModel.confirmFinalize()
      runCurrent()

      verify(receiptsStore).rejectSubmission()
      verify(receiptsStore, never()).addReceipt(any())
      assertTrue(viewModel.uiState.value.isSentWithErrors)
      assertFalse(viewModel.uiState.value.isFrozen)
    }

  @Test
  fun `a sale whose outcome is unknown is frozen, also after a restart`() =
    runTest {
      val viewModel =
        finalizableViewModel(buildDraft().copy(idempotencyKey = SALE_KEY, isCreateOutcomeUnknown = true))

      val state = viewModel.uiState.value
      assertTrue(state.isFrozen)
      assertTrue(state.isSent)
      assertTrue(state.isSentWithErrors)
    }

  @Test
  fun `a sale that is not frozen can still be edited`() =
    runTest {
      val viewModel = finalizableViewModel()

      assertFalse(viewModel.uiState.value.isFrozen)
      assertFalse(viewModel.uiState.value.isSent)
    }

  @Test
  fun `a frozen sale cannot lose items or be cancelled`() =
    runTest {
      val viewModel =
        finalizableViewModel(buildDraft().copy(idempotencyKey = SALE_KEY, isCreateOutcomeUnknown = true))
      var wentHome = false

      viewModel.removeItem(id = 1, expirationId = 1) { wentHome = true }
      viewModel.removeOtherItem(10)
      viewModel.showCancelDialog()
      viewModel.cancelReceipt { wentHome = true }
      runCurrent()

      verify(receiptsStore, never()).upsertSelectedItem(any(), any(), anyOrNull())
      verify(receiptsStore, never()).updateCurrentReceipt(any())
      verify(receiptsStore, never()).resetSellFlowDraft()
      assertFalse(viewModel.uiState.value.showCancelConfirmation)
      assertFalse(wentHome)
    }

  @Test
  fun `a frozen sale can be sent again, and is not frozen once the server has it`() =
    runTest {
      stubConfirmClearsTheMark()
      whenever(receiptsRepository.createReceipt(any())).thenReturn(SaleResult.Created(buildReceipt()))
      val viewModel =
        finalizableViewModel(buildDraft().copy(idempotencyKey = SALE_KEY, isCreateOutcomeUnknown = true))

      viewModel.retryReceipt()
      runCurrent()

      verify(receiptsRepository).createReceipt(any())
      verify(receiptsStore).addReceipt(any())
      assertTrue(viewModel.uiState.value.isSentSuccessfully)
      assertFalse(viewModel.uiState.value.isFrozen)
      assertFalse(viewModel.uiState.value.isSentWithErrors)
    }

  private companion object {
    const val SALE_KEY = "5d6e3a0e-4a38-4d2f-9a53-1b2c3d4e5f60"
  }
}
