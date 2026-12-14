package com.zephyr.boreal.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.data.repository.ApiResource
import com.zephyr.boreal.data.repository.PartnersRepository
import com.zephyr.boreal.domain.model.DraftReceipt
import com.zephyr.boreal.domain.model.InvoiceType
import com.zephyr.boreal.domain.model.PartnerType
import com.zephyr.boreal.domain.model.ReceiptBuyer
import com.zephyr.boreal.domain.model.TaxPayer
import com.zephyr.boreal.store.receipts.ReceiptsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AddPartnerField {
  TAX_NUMBER,
  NAME,
  CENTRAL_POSTAL_CODE,
  CENTRAL_CITY,
  CENTRAL_ADDRESS,
  DELIVERY_NAME,
  DELIVERY_POSTAL_CODE,
  DELIVERY_CITY,
  DELIVERY_ADDRESS,
}

data class AddPartnerUiState(
  val type: PartnerType = PartnerType.COMPANY,
  val taxNumber: String = "",
  val name: String = "",
  val centralPostalCode: String = "",
  val centralCity: String = "",
  val centralAddress: String = "",
  val deliveryName: String = "",
  val deliveryPostalCode: String = "",
  val deliveryCity: String = "",
  val deliveryAddress: String = "",
  val isPreFilled: Boolean = false,
  val isModified: Boolean = false,
  val taxNumberError: String? = null,
  val nameError: String? = null,
  val centralAddressError: String? = null,
  val deliveryNameError: String? = null,
  val deliveryPostalCodeError: String? = null,
  val deliveryCityError: String? = null,
  val deliveryAddressError: String? = null,
  val isSubmitting: Boolean = false,
)

private val TAX_NUMBER_REGEX = Regex("""^\d{8}-\d-\d{2}$""")

@HiltViewModel
class AddPartnerViewModel
  @Inject
  constructor(
    savedStateHandle: SavedStateHandle,
    private val partnersRepository: PartnersRepository,
    private val receiptsStore: ReceiptsStore,
  ) : ViewModel() {
    private val taxNumberArg: String? = savedStateHandle["taxNumber"]
    private val selectedIndexArg: Int = savedStateHandle.get<Int>("selectedIndex") ?: -1

    private val _uiState = MutableStateFlow(AddPartnerUiState(isPreFilled = taxNumberArg != null))
    val uiState: StateFlow<AddPartnerUiState> = _uiState.asStateFlow()

    init {
      if (taxNumberArg != null && selectedIndexArg >= 0) {
        preFillFromSearch(taxNumberArg, selectedIndexArg)
      }
    }

    private fun preFillFromSearch(
      taxNumber: String,
      index: Int,
    ) {
      viewModelScope.launch {
        val resource =
          partnersRepository.searchTaxNumber(taxNumber).first {
            it !is ApiResource.Loading
          }
        if (resource is ApiResource.Success) {
          val taxPayer = resource.data.getOrNull(index) ?: return@launch
          prefillFromTaxPayer(taxPayer)
        }
      }
    }

    private fun prefillFromTaxPayer(taxPayer: TaxPayer) {
      val central = taxPayer.locations["C"]
      val delivery = taxPayer.locations["D"]
      _uiState.update {
        it.copy(
          taxNumber = taxPayer.vatNumber,
          name = central?.name ?: delivery?.name ?: "",
          centralPostalCode = central?.postalCode ?: "",
          centralCity = central?.city ?: "",
          centralAddress = central?.address ?: "",
          deliveryName = delivery?.name ?: central?.name ?: "",
          deliveryPostalCode = delivery?.postalCode ?: "",
          deliveryCity = delivery?.city ?: "",
          deliveryAddress = delivery?.address ?: "",
          isModified = true,
        )
      }
    }

    fun onFieldChanged(
      field: AddPartnerField,
      value: String,
    ) {
      _uiState.update { state ->
        val updated =
          when (field) {
            AddPartnerField.TAX_NUMBER -> state.copy(taxNumber = value, taxNumberError = null)
            AddPartnerField.NAME -> state.copy(name = value, nameError = null)
            AddPartnerField.CENTRAL_POSTAL_CODE ->
              state.copy(centralPostalCode = value, centralAddressError = null)
            AddPartnerField.CENTRAL_CITY ->
              state.copy(centralCity = value, centralAddressError = null)
            AddPartnerField.CENTRAL_ADDRESS ->
              state.copy(centralAddress = value, centralAddressError = null)
            AddPartnerField.DELIVERY_NAME ->
              state.copy(deliveryName = value, deliveryNameError = null)
            AddPartnerField.DELIVERY_POSTAL_CODE ->
              state.copy(deliveryPostalCode = value, deliveryPostalCodeError = null)
            AddPartnerField.DELIVERY_CITY ->
              state.copy(deliveryCity = value, deliveryCityError = null)
            AddPartnerField.DELIVERY_ADDRESS ->
              state.copy(deliveryAddress = value, deliveryAddressError = null)
          }
        updated.copy(isModified = true)
      }
    }

    fun onTypeChanged(type: PartnerType) {
      _uiState.update { it.copy(type = type, taxNumberError = null, isModified = true) }
    }

    fun onSubmit(onSuccess: () -> Unit) {
      val state = _uiState.value
      val errors = validateForm(state)

      if (errors.hasErrors) {
        _uiState.update {
          it.copy(
            taxNumberError = errors.taxNumberError,
            nameError = errors.nameError,
            centralAddressError = errors.centralAddressError,
            deliveryNameError = errors.deliveryNameError,
            deliveryPostalCodeError = errors.deliveryPostalCodeError,
            deliveryCityError = errors.deliveryCityError,
            deliveryAddressError = errors.deliveryAddressError,
          )
        }
        return
      }

      if (state.isSubmitting) return
      _uiState.update { it.copy(isSubmitting = true) }
      viewModelScope.launch {
        writeDraft(state, receiptsStore.nextAdhocPartnerId())
        onSuccess()
      }
    }

    private fun writeDraft(
      state: AddPartnerUiState,
      partnerId: Int,
    ) {
      val buyer =
        ReceiptBuyer(
          id = partnerId,
          type = state.type,
          name = state.name,
          country = "HU",
          postalCode = state.centralPostalCode.ifBlank { state.deliveryPostalCode },
          city = state.centralCity.ifBlank { state.deliveryCity },
          address = state.centralAddress.ifBlank { state.deliveryAddress },
          deliveryName = state.deliveryName,
          deliveryCountry = "HU",
          deliveryPostalCode = state.deliveryPostalCode,
          deliveryCity = state.deliveryCity,
          deliveryAddress = state.deliveryAddress,
          iban = null,
          bankAccount = null,
          vatNumber = state.taxNumber.ifBlank { null },
        )

      receiptsStore.setCurrentReceipt(
        DraftReceipt(
          partnerId = partnerId,
          partnerCode = "",
          partnerSiteCode = "",
          buyer = buyer,
          paymentDays = 0,
          invoiceType = InvoiceType.PAPER,
        ),
      )
    }
  }

private data class ValidationErrors(
  val taxNumberError: String? = null,
  val nameError: String? = null,
  val centralAddressError: String? = null,
  val deliveryNameError: String? = null,
  val deliveryPostalCodeError: String? = null,
  val deliveryCityError: String? = null,
  val deliveryAddressError: String? = null,
) {
  val hasErrors: Boolean
    get() =
      listOfNotNull(
        taxNumberError,
        nameError,
        centralAddressError,
        deliveryNameError,
        deliveryPostalCodeError,
        deliveryCityError,
        deliveryAddressError,
      ).isNotEmpty()
}

/** A private person may have no tax number at all. */
private fun isTaxNumberAcceptable(state: AddPartnerUiState): Boolean =
  TAX_NUMBER_REGEX.matches(state.taxNumber) ||
    (state.type == PartnerType.PRIVATE_PERSON && state.taxNumber.isBlank())

private fun validateForm(state: AddPartnerUiState): ValidationErrors {
  val centralFields = listOf(state.centralPostalCode, state.centralCity, state.centralAddress)
  return ValidationErrors(
    taxNumberError =
      if (isTaxNumberAcceptable(state)) null else "Hibás adószám formátum (XXXXXXXX-X-XX)",
    nameError = if (state.name.isBlank()) "A bolt neve kötelező" else null,
    deliveryNameError = if (state.deliveryName.isBlank()) "A bolt neve kötelező" else null,
    deliveryPostalCodeError = if (state.deliveryPostalCode.isBlank()) "Irányítószám kötelező" else null,
    deliveryCityError = if (state.deliveryCity.isBlank()) "Város kötelező" else null,
    deliveryAddressError = if (state.deliveryAddress.isBlank()) "Cím kötelező" else null,
    centralAddressError =
      if (centralFields.any { it.isNotBlank() } && centralFields.any { it.isBlank() }) {
        "A székhely adatok hiányosak"
      } else {
        null
      },
  )
}
