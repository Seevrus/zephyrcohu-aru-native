package com.zephyr.boreal.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.zephyr.boreal.domain.model.StorageListItem
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ReviewStorageChangesScreenContentTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private fun buildItem(
    expirationId: Int = 1,
    name: String = "Teszt termék",
    itemBarcode: String = "5990000000011",
    expirationBarcode: String = "5990000000028",
  ) = StorageListItem(
    itemId = expirationId,
    expirationId = expirationId,
    articleNumber = "ART-00$expirationId",
    name = name,
    expiresAt = "261231",
    itemBarcode = itemBarcode,
    expirationBarcode = expirationBarcode,
    unitName = "db",
    primaryStoreQuantity = 50.0,
    originalQuantity = 10.0,
    quantityChange = 4,
  )

  private fun setContent(
    uiState: ReviewStorageChangesUiState,
    onNavigateBack: (() -> Unit)? = null,
  ) {
    composeTestRule.setContent {
      BorealTheme {
        ReviewStorageChangesScreenContent(
          uiState = uiState,
          onForward = {},
          onConfirm = {},
          onCancelConfirm = {},
          onNavigateBack = onNavigateBack,
        )
      }
    }
  }

  @Test
  fun theBackArrowCallsTheBackAction() {
    var backCount = 0
    setContent(ReviewStorageChangesUiState(changedItems = listOf(buildItem())), onNavigateBack = { backCount++ })

    composeTestRule.onNodeWithContentDescription("Vissza").performClick()

    assertEquals(1, backCount)
  }

  @Test
  fun noBackArrowIsShownWithoutABackAction() {
    setContent(ReviewStorageChangesUiState(changedItems = listOf(buildItem())))

    composeTestRule.onNodeWithContentDescription("Vissza").assertDoesNotExist()
  }

  @Test
  fun aCollapsedCardShowsTheNameTheExpiryAndBothQuantities() {
    setContent(ReviewStorageChangesUiState(changedItems = listOf(buildItem()), up = 1))

    composeTestRule.onNodeWithText("Teszt termék").assertIsDisplayed()
    composeTestRule.onNodeWithText("261231").assertIsDisplayed()
    composeTestRule.onNodeWithText("Rakodott mennyiség:").assertIsDisplayed()
    composeTestRule.onNodeWithText("4").assertIsDisplayed()
    composeTestRule.onNodeWithText("Rakodás utáni készlet:").assertIsDisplayed()
    composeTestRule.onNodeWithText("14").assertIsDisplayed()
  }

  @Test
  fun aCollapsedCardHidesTheArticleNumberAndTheBarcodes() {
    setContent(ReviewStorageChangesUiState(changedItems = listOf(buildItem())))

    composeTestRule.onNodeWithText("Cikkszám:").assertDoesNotExist()
    composeTestRule.onNodeWithText("5990000000011").assertDoesNotExist()
    composeTestRule.onNodeWithText("5990000000028").assertDoesNotExist()
  }

  @Test
  fun tappingTheHeaderShowsTheArticleNumberAndEachBarcodeOnItsOwnLine() {
    setContent(ReviewStorageChangesUiState(changedItems = listOf(buildItem())))

    composeTestRule.onNodeWithText("Teszt termék").performClick()

    composeTestRule.onNodeWithText("Cikkszám:").assertIsDisplayed()
    composeTestRule.onNodeWithText("ART-001").assertIsDisplayed()
    composeTestRule.onNodeWithText("Termék vonalkódja:").assertIsDisplayed()
    composeTestRule.onNodeWithText("5990000000011").assertIsDisplayed()
    composeTestRule.onNodeWithText("Lejárat vonalkódja:").assertIsDisplayed()
    composeTestRule.onNodeWithText("5990000000028").assertIsDisplayed()
  }

  @Test
  fun anEmptyBarcodeHasNoRow() {
    setContent(ReviewStorageChangesUiState(changedItems = listOf(buildItem(expirationBarcode = ""))))

    composeTestRule.onNodeWithText("Teszt termék").performClick()

    composeTestRule.onNodeWithText("Termék vonalkódja:").assertIsDisplayed()
    composeTestRule.onNodeWithText("Lejárat vonalkódja:").assertDoesNotExist()
  }

  @Test
  fun tappingTheHeaderAgainCollapsesTheCard() {
    setContent(ReviewStorageChangesUiState(changedItems = listOf(buildItem())))

    composeTestRule.onNodeWithText("Teszt termék").performClick()
    composeTestRule.onNodeWithText("Cikkszám:").assertIsDisplayed()
    composeTestRule.onNodeWithText("Teszt termék").performClick()
    composeTestRule.waitUntil(timeoutMillis = 2_000) {
      composeTestRule
        .onAllNodesWithTextCount("Cikkszám:") == 0
    }
  }

  @Test
  fun everyChangedItemGetsItsOwnCardAndTheFooterKeepsTheTotal() {
    setContent(
      ReviewStorageChangesUiState(
        changedItems = listOf(buildItem(1, "Első termék"), buildItem(2, "Második termék")),
        up = 2,
        down = 0,
      ),
    )

    composeTestRule.onNodeWithText("Első termék").assertIsDisplayed()
    composeTestRule.onNodeWithText("Második termék").assertIsDisplayed()
    composeTestRule.onNodeWithText("Mindösszesen: 2 termék / +2 / -0").assertIsDisplayed()
  }

  private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String): Int =
    onAllNodesWithText(text).fetchSemanticsNodes().size
}
