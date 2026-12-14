package com.zephyr.boreal.ui.screens

import androidx.lifecycle.SavedStateHandle
import com.zephyr.boreal.data.repository.ApiResource
import com.zephyr.boreal.data.repository.PartnersRepository
import com.zephyr.boreal.domain.model.DraftReceipt
import com.zephyr.boreal.domain.model.InvoiceType
import com.zephyr.boreal.domain.model.LocationType
import com.zephyr.boreal.domain.model.PartnerLocation
import com.zephyr.boreal.domain.model.PartnerType
import com.zephyr.boreal.domain.model.TaxPayer
import com.zephyr.boreal.store.receipts.ReceiptsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class AddPartnerViewModelTest {
  private val partnersRepository: PartnersRepository = mock()
  private val receiptsStore: ReceiptsStore = mock()
  private val testDispatcher = StandardTestDispatcher()

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel(
    taxNumber: String? = null,
    selectedIndex: Int = -1,
  ): AddPartnerViewModel {
    val handle =
      SavedStateHandle(
        buildMap {
          if (taxNumber != null) put("taxNumber", taxNumber)
          put("selectedIndex", selectedIndex)
        },
      )
    return AddPartnerViewModel(handle, partnersRepository, receiptsStore)
  }

  private fun mockTaxPayer(
    vatNumber: String,
    deliveryName: String,
  ): TaxPayer =
    TaxPayer(
      id = 1,
      vatNumber = vatNumber,
      locations =
        mapOf(
          "C" to
            PartnerLocation(
              name = deliveryName,
              locationType = LocationType.CENTRAL,
              country = "HU",
              postalCode = "1000",
              city = "Budapest",
              address = "HQ Street 1",
              createdAt = "",
              updatedAt = "",
            ),
          "D" to
            PartnerLocation(
              name = deliveryName,
              locationType = LocationType.DELIVERY,
              country = "HU",
              postalCode = "2000",
              city = "Debrecen",
              address = "Delivery Road 5",
              createdAt = "",
              updatedAt = "",
            ),
        ),
    )

  @Test
  fun `initial state is blank and not modified when no nav args`() =
    runTest {
      val vm = viewModel()
      advanceUntilIdle()

      assertEquals("", vm.uiState.value.taxNumber)
      assertEquals("", vm.uiState.value.name)
      assertFalse(vm.uiState.value.isModified)
    }

  @Test
  fun `form is pre-filled from cached tax payer when nav args provided`() =
    runTest {
      val taxpayer = mockTaxPayer("12345678-2-41", "NAV Partner")
      whenever(partnersRepository.searchTaxNumber("12345678", false))
        .thenReturn(flowOf(ApiResource.Success(listOf(taxpayer))))

      val vm = viewModel(taxNumber = "12345678", selectedIndex = 0)
      val job =
        backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
          vm.uiState.collect { }
        }
      advanceUntilIdle()

      assertEquals("12345678-2-41", vm.uiState.value.taxNumber)
      assertEquals("NAV Partner", vm.uiState.value.name)
      assertEquals("NAV Partner", vm.uiState.value.deliveryName)
      assertEquals("2000", vm.uiState.value.deliveryPostalCode)
      assertEquals("Debrecen", vm.uiState.value.deliveryCity)
      assertEquals("Delivery Road 5", vm.uiState.value.deliveryAddress)
      assertEquals("1000", vm.uiState.value.centralPostalCode)
      assertTrue(vm.uiState.value.isPreFilled)
      assertTrue(vm.uiState.value.isModified)
      job.cancel()
    }

  @Test
  fun `isModified becomes true after any field change`() =
    runTest {
      val vm = viewModel()
      advanceUntilIdle()

      assertFalse(vm.uiState.value.isModified)
      vm.onFieldChanged(AddPartnerField.NAME, "x")
      assertTrue(vm.uiState.value.isModified)
    }

  @Test
  fun `onSubmit with missing required fields sets errors and does not write receipt`() =
    runTest {
      val vm = viewModel()
      advanceUntilIdle()

      vm.onSubmit {}

      verify(receiptsStore, never()).setCurrentReceipt(org.mockito.kotlin.any())
      assertNotNull(vm.uiState.value.taxNumberError)
      assertNotNull(vm.uiState.value.nameError)
      assertNotNull(vm.uiState.value.deliveryNameError)
      assertNotNull(vm.uiState.value.deliveryPostalCodeError)
    }

  @Test
  fun `onSubmit with invalid tax number format sets taxNumberError`() =
    runTest {
      val vm = viewModel()
      vm.onFieldChanged(AddPartnerField.TAX_NUMBER, "12345678")
      vm.onFieldChanged(AddPartnerField.NAME, "Test Partner")
      vm.onFieldChanged(AddPartnerField.DELIVERY_NAME, "Test Partner Delivery")
      vm.onFieldChanged(AddPartnerField.DELIVERY_POSTAL_CODE, "1000")
      vm.onFieldChanged(AddPartnerField.DELIVERY_CITY, "Budapest")
      vm.onFieldChanged(AddPartnerField.DELIVERY_ADDRESS, "Street 1")
      advanceUntilIdle()

      vm.onSubmit {}

      verify(receiptsStore, never()).setCurrentReceipt(org.mockito.kotlin.any())
      assertNotNull(vm.uiState.value.taxNumberError)
    }

  @Test
  fun `onSubmit with partial central address sets centralAddress error`() =
    runTest {
      val vm = viewModel()
      vm.onFieldChanged(AddPartnerField.TAX_NUMBER, "12345678-2-41")
      vm.onFieldChanged(AddPartnerField.NAME, "Test Partner")
      vm.onFieldChanged(AddPartnerField.DELIVERY_NAME, "Test Partner Delivery")
      vm.onFieldChanged(AddPartnerField.DELIVERY_POSTAL_CODE, "1000")
      vm.onFieldChanged(AddPartnerField.DELIVERY_CITY, "Budapest")
      vm.onFieldChanged(AddPartnerField.DELIVERY_ADDRESS, "Street 1")
      vm.onFieldChanged(AddPartnerField.CENTRAL_POSTAL_CODE, "2000")
      advanceUntilIdle()

      vm.onSubmit {}

      verify(receiptsStore, never()).setCurrentReceipt(org.mockito.kotlin.any())
      assertNotNull(vm.uiState.value.centralAddressError)
    }

  @Test
  fun `onSubmit valid form writes ad-hoc DraftReceipt and calls onSuccess`() =
    runTest {
      whenever(receiptsStore.nextAdhocPartnerId()).thenReturn(1)
      val vm = viewModel()
      vm.onFieldChanged(AddPartnerField.TAX_NUMBER, "12345678-2-41")
      vm.onFieldChanged(AddPartnerField.NAME, "Test Partner")
      vm.onFieldChanged(AddPartnerField.DELIVERY_NAME, "Test Partner Delivery")
      vm.onFieldChanged(AddPartnerField.DELIVERY_POSTAL_CODE, "1000")
      vm.onFieldChanged(AddPartnerField.DELIVERY_CITY, "Budapest")
      vm.onFieldChanged(AddPartnerField.DELIVERY_ADDRESS, "Street 1")
      advanceUntilIdle()

      var successCalled = false
      vm.onSubmit { successCalled = true }
      advanceUntilIdle()

      val captor = argumentCaptor<DraftReceipt>()
      verify(receiptsStore).setCurrentReceipt(captor.capture())

      val receipt = captor.firstValue
      assertEquals(1, receipt.partnerId)
      assertEquals("", receipt.partnerCode)
      assertEquals("", receipt.partnerSiteCode)
      assertEquals(PartnerType.COMPANY, receipt.buyer?.type)
      assertEquals("Test Partner", receipt.buyer?.name)
      assertEquals("Test Partner Delivery", receipt.buyer?.deliveryName)
      assertEquals("12345678-2-41", receipt.buyer?.vatNumber)
      assertEquals(InvoiceType.PAPER, receipt.invoiceType)
      assertEquals(0, receipt.paymentDays)
      assertTrue(successCalled)
    }

  private fun AddPartnerViewModel.fillDeliveryData() {
    onFieldChanged(AddPartnerField.NAME, "Teszt Elek")
    onFieldChanged(AddPartnerField.DELIVERY_NAME, "Teszt Elek")
    onFieldChanged(AddPartnerField.DELIVERY_POSTAL_CODE, "1000")
    onFieldChanged(AddPartnerField.DELIVERY_CITY, "Budapest")
    onFieldChanged(AddPartnerField.DELIVERY_ADDRESS, "Street 1")
  }

  @Test
  fun `a private person needs no tax number and gets the next temporary id`() =
    runTest {
      whenever(receiptsStore.nextAdhocPartnerId()).thenReturn(4)
      val vm = viewModel()
      vm.onTypeChanged(PartnerType.PRIVATE_PERSON)
      vm.fillDeliveryData()

      vm.onSubmit {}
      advanceUntilIdle()

      val captor = argumentCaptor<DraftReceipt>()
      verify(receiptsStore).setCurrentReceipt(captor.capture())
      assertEquals(4, captor.firstValue.partnerId)
      assertEquals(4, captor.firstValue.buyer?.id)
      assertEquals(PartnerType.PRIVATE_PERSON, captor.firstValue.buyer?.type)
      assertNull(captor.firstValue.buyer?.vatNumber)
    }

  @Test
  fun `a private person may have a tax number but not a malformed one`() =
    runTest {
      val vm = viewModel()
      vm.onTypeChanged(PartnerType.PRIVATE_PERSON)
      vm.fillDeliveryData()
      vm.onFieldChanged(AddPartnerField.TAX_NUMBER, "123")

      vm.onSubmit {}
      advanceUntilIdle()

      assertNotNull(vm.uiState.value.taxNumberError)
      verify(receiptsStore, never()).setCurrentReceipt(org.mockito.kotlin.any())
    }

  @Test
  fun `switching the type clears the tax number error`() =
    runTest {
      val vm = viewModel()
      vm.fillDeliveryData()
      vm.onSubmit {}

      vm.onTypeChanged(PartnerType.PRIVATE_PERSON)

      assertNull(vm.uiState.value.taxNumberError)
      assertTrue(vm.uiState.value.isModified)
    }
}
