package com.zephyr.boreal.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.zephyr.boreal.domain.model.DraftReceiptItem
import com.zephyr.boreal.ui.components.BorealAlert
import com.zephyr.boreal.ui.components.ButtonVariant
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

class ReviewItemsScreenContentTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private fun buildItem(
    id: Int = 1,
    expirationId: Int = 1,
    grossAmount: Double = 1270.0,
  ) = DraftReceiptItem(
    id = id,
    articleNumber = "ART-00$id",
    name = "Teszt termék $id",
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

  private fun setContent(
    uiState: ReviewItemsUiState,
    onToggleExpanded: (String) -> Unit = {},
    onToggleOtherItemExpanded: (Int) -> Unit = {},
    onRemoveItem: (Int, Int) -> Unit = { _, _ -> },
    onRemoveOtherItem: (Int) -> Unit = {},
    onCancelClick: () -> Unit = {},
    onFinalizeClick: () -> Unit = {},
    onRetryClick: () -> Unit = {},
    onContinueClick: () -> Unit = {},
    onNavigateToOtherItems: () -> Unit = {},
    onNavigateToDiscounts: (Int, Int) -> Unit = { _, _ -> },
    onEmailChange: (String) -> Unit = {},
    onNavigateBack: (() -> Unit)? = null,
  ) {
    composeTestRule.setContent {
      BorealTheme {
        ReviewItemsScreenContent(
          uiState = uiState,
          onToggleExpanded = onToggleExpanded,
          onToggleOtherItemExpanded = onToggleOtherItemExpanded,
          onRemoveItem = onRemoveItem,
          onRemoveOtherItem = onRemoveOtherItem,
          onCancelClick = onCancelClick,
          onFinalizeClick = onFinalizeClick,
          onRetryClick = onRetryClick,
          onContinueClick = onContinueClick,
          onNavigateToOtherItems = onNavigateToOtherItems,
          onNavigateToDiscounts = onNavigateToDiscounts,
          onEmailChange = onEmailChange,
          onNavigateBack = onNavigateBack,
        )
      }
    }
  }

  @Test
  fun theBackArrowCallsTheBackAction() {
    var backCount = 0
    setContent(uiState = ReviewItemsUiState(), onNavigateBack = { backCount++ })

    composeTestRule.onNodeWithContentDescription("Vissza").performClick()

    assertEquals(1, backCount)
  }

  @Test
  fun showsTheEmailFieldWithItsHint() {
    setContent(uiState = ReviewItemsUiState(email = "shop@example.hu"))

    composeTestRule.onNodeWithText("Számla küldése e-mailben").assertIsDisplayed()
    composeTestRule.onNodeWithText("shop@example.hu").assertIsDisplayed()
    composeTestRule.onNodeWithText("Üresen hagyható, ekkor nem küldünk e-mailt.").assertIsDisplayed()
  }

  @Test
  fun showsAnErrorForAnInvalidEmail() {
    setContent(uiState = ReviewItemsUiState(email = "shop@", isEmailInvalid = true))

    composeTestRule.onNodeWithText("Érvénytelen e-mail cím.").assertIsDisplayed()
    composeTestRule.onNodeWithText("Üresen hagyható, ekkor nem küldünk e-mailt.").assertDoesNotExist()
  }

  @Test
  fun typingAnEmailIsReported() {
    val onEmailChange: (String) -> Unit = mock()
    setContent(uiState = ReviewItemsUiState(), onEmailChange = onEmailChange)

    composeTestRule.onNode(hasSetTextAction()).performTextInput("a")

    verify(onEmailChange).invoke("a")
  }

  @Test
  fun theEmailCannotBeChangedOnceTheReceiptIsSent() {
    setContent(uiState = ReviewItemsUiState(email = "shop@example.hu", isSent = true, isSentSuccessfully = true))

    composeTestRule.onNodeWithText("shop@example.hu").assertIsNotEnabled()
    composeTestRule.onNodeWithText("Üresen hagyható, ekkor nem küldünk e-mailt.").assertDoesNotExist()
    composeTestRule.onNodeWithText("Nem kerül elküldésre").assertDoesNotExist()
  }

  @Test
  fun aSentReceiptWithoutEmailSaysThatItIsNotSent() {
    setContent(uiState = ReviewItemsUiState(isSent = true, isSentSuccessfully = true))

    composeTestRule.onNodeWithText("Nem kerül elküldésre").assertIsDisplayed()
    composeTestRule.onNodeWithText("Üresen hagyható, ekkor nem küldünk e-mailt.").assertDoesNotExist()
  }

  @Test
  fun showsScreenTitle() {
    setContent(uiState = ReviewItemsUiState())

    composeTestRule.onNodeWithText("Áttekintés").assertIsDisplayed()
  }

  @Test
  fun showsItemNameAndExpirationInAccordionHeader() {
    val item = buildItem()
    setContent(uiState = ReviewItemsUiState(items = listOf(item)))

    composeTestRule.onNodeWithText("Teszt termék 1").assertIsDisplayed()
    composeTestRule.onNodeWithText("2026-12-31").assertIsDisplayed()
  }

  @Test
  fun articleNumberAndDeleteButtonHiddenWhenCollapsed() {
    val item = buildItem()
    setContent(
      uiState =
        ReviewItemsUiState(
          items = listOf(item),
          expandedItemKeys = emptySet(),
        ),
    )

    composeTestRule.onNodeWithText("Cikkszám:").assertDoesNotExist()
    composeTestRule.onNodeWithText("Törlés").assertDoesNotExist()
  }

  @Test
  fun articleNumberAndDeleteButtonVisibleWhenExpanded() {
    val item = buildItem()
    setContent(
      uiState =
        ReviewItemsUiState(
          items = listOf(item),
          expandedItemKeys = setOf("1_1"),
        ),
    )

    composeTestRule.onNodeWithText("Cikkszám:").assertIsDisplayed()
    composeTestRule.onNodeWithText("ART-001").assertIsDisplayed()
    composeTestRule.onNodeWithText("Törlés").assertIsDisplayed()
  }

  @Test
  fun showsTotalInHungarianCurrencyFormat() {
    val item = buildItem(grossAmount = 1270.0)
    setContent(uiState = ReviewItemsUiState(items = listOf(item), grossTotal = 1270.0))

    composeTestRule.onNodeWithText("Mindösszesen:", substring = true).assertIsDisplayed()
  }

  @Test
  fun cancelButtonTriggersOnCancelClick() {
    val onCancelClick: () -> Unit = mock()
    setContent(uiState = ReviewItemsUiState(), onCancelClick = onCancelClick)

    composeTestRule.onNodeWithText("Elvetés").performClick()

    verify(onCancelClick).invoke()
  }

  @Test
  fun cancelDialogIsShownWhenShowCancelConfirmationIsTrue() {
    val message =
      "Ez a lépés törli a jelenlegi árulevételi munkamenetet és visszairányít " +
        "a kezdőoldalra. Biztosan folytatni szeretné?"
    composeTestRule.setContent {
      BorealTheme {
        BorealAlert(
          title = "Folyamat törlése",
          message = message,
          confirmButtonText = "Folytatás",
          confirmButtonVariant = ButtonVariant.WARNING,
          cancelButtonText = "Mégsem",
          onConfirmClick = {},
          onCancelClick = {},
          onDismissRequest = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Folyamat törlése").assertIsDisplayed()
    composeTestRule.onNodeWithText("Biztosan folytatni szeretné?", substring = true).assertIsDisplayed()
  }

  @Test
  fun confirmCancelDialogCallsOnConfirmClick() {
    val onConfirmClick: () -> Unit = mock()
    composeTestRule.setContent {
      BorealTheme {
        BorealAlert(
          title = "Folyamat törlése",
          message = null,
          confirmButtonText = "Folytatás",
          confirmButtonVariant = ButtonVariant.WARNING,
          cancelButtonText = "Mégsem",
          onConfirmClick = onConfirmClick,
          onCancelClick = {},
          onDismissRequest = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Folytatás").performClick()

    verify(onConfirmClick).invoke()
  }

  @Test
  fun finalizeButtonIsDisabledWhenCanFinalizeIsFalse() {
    val onFinalizeClick: () -> Unit = mock()
    setContent(uiState = ReviewItemsUiState(canFinalize = false), onFinalizeClick = onFinalizeClick)

    composeTestRule.onNodeWithText("Véglegesítés").performClick()

    verify(onFinalizeClick, never()).invoke()
  }

  @Test
  fun finalizeButtonTriggersOnFinalizeClickWhenCanFinalizeIsTrue() {
    val onFinalizeClick: () -> Unit = mock()
    setContent(uiState = ReviewItemsUiState(canFinalize = true), onFinalizeClick = onFinalizeClick)

    composeTestRule.onNodeWithText("Véglegesítés").performClick()

    verify(onFinalizeClick).invoke()
  }

  @Test
  fun showsRetryButtonAndHidesCancelFinalizeWhenSentWithErrors() {
    setContent(uiState = ReviewItemsUiState(isSent = true, isSentWithErrors = true))

    composeTestRule.onNodeWithText("Újraküldés").assertIsDisplayed()
    composeTestRule.onNodeWithText("Elvetés").assertDoesNotExist()
    composeTestRule.onNodeWithText("Véglegesítés").assertDoesNotExist()
  }

  @Test
  fun aFrozenSaleExplainsItselfAndOnlyOffersToSendItAgain() {
    setContent(uiState = ReviewItemsUiState(isSent = true, isSentWithErrors = true, isFrozen = true))

    composeTestRule.onNodeWithText(FROZEN_NOTICE, substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Újraküldés").assertIsDisplayed()
    composeTestRule.onNodeWithText("Elvetés").assertDoesNotExist()
  }

  @Test
  fun aSaleThatIsNotFrozenHasNoFrozenNotice() {
    setContent(uiState = ReviewItemsUiState(isSent = true, isSentWithErrors = true))

    composeTestRule.onNodeWithText(FROZEN_NOTICE, substring = true).assertDoesNotExist()
  }

  @Test
  fun aFrozenSaleCannotLoseItsItems() {
    setContent(
      uiState =
        ReviewItemsUiState(
          items = listOf(buildItem()),
          expandedItemKeys = setOf("1_1"),
          isSent = true,
          isSentWithErrors = true,
          isFrozen = true,
        ),
    )

    composeTestRule.onNodeWithText("Cikkszám:").assertIsDisplayed()
    composeTestRule.onNodeWithText("Törlés").assertDoesNotExist()
  }

  @Test
  fun showsContinueButtonWhenSentSuccessfully() {
    setContent(uiState = ReviewItemsUiState(isSent = true, isSentSuccessfully = true))

    composeTestRule.onNodeWithText("Továbblépés").assertIsDisplayed()
    composeTestRule.onNodeWithText("Elvetés").assertDoesNotExist()
  }

  @Test
  fun showsErrorCardWhenErrorMessageIsSet() {
    setContent(uiState = ReviewItemsUiState(errorMessage = "Számla beküldése sikertelen."))

    composeTestRule.onNodeWithText("Számla beküldése sikertelen.").assertIsDisplayed()
  }

  @Test
  fun showsSuccessCardWhenSuccessMessageIsSet() {
    setContent(uiState = ReviewItemsUiState(successMessage = "Számla sikeresen beküldve."))

    composeTestRule.onNodeWithText("Számla sikeresen beküldve.").assertIsDisplayed()
  }

  @Test
  fun showsNoInternetCardWhenOffline() {
    setContent(uiState = ReviewItemsUiState(isInternetReachable = false))

    composeTestRule.onNodeWithText("A számla véglegesítéséhez internetkapcsolat szükséges.").assertIsDisplayed()
  }

  @Test
  fun showsLoadingIndicatorWhenLoading() {
    setContent(uiState = ReviewItemsUiState(isLoading = true))

    composeTestRule.onNodeWithText("Elvetés").assertDoesNotExist()
    composeTestRule.onNodeWithText("Véglegesítés").assertDoesNotExist()
  }

  @Test
  fun dismissCancelDialogCallsOnCancelClick() {
    val onCancelClick: () -> Unit = mock()
    composeTestRule.setContent {
      BorealTheme {
        BorealAlert(
          title = "Folyamat törlése",
          message = null,
          confirmButtonText = "Folytatás",
          confirmButtonVariant = ButtonVariant.WARNING,
          cancelButtonText = "Mégsem",
          onConfirmClick = {},
          onCancelClick = onCancelClick,
          onDismissRequest = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Mégsem").performClick()

    verify(onCancelClick).invoke()
  }

  private companion object {
    const val FROZEN_NOTICE = "A számla beküldésére nem érkezett válasz"
  }
}
