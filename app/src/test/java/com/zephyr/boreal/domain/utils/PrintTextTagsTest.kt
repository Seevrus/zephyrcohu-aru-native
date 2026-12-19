package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.StockListRow
import com.zephyr.boreal.domain.model.StockListView
import com.zephyr.boreal.domain.model.User
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

class PrintTextTagsTest {
  private val user: User =
    mock {
      on { userName } doReturn "ABC"
      on { name } doReturn "Kiss Béla"
    }

  @Test
  fun `a real print text loses its tags and keeps its words and layout`() {
    val tagged =
      PrintStockListTextBuilder.build(
        storeCode = "R1",
        storeName = "Teherautó",
        user = user,
        view = StockListView.DAY,
        printedOn = "2026.12.14.",
        asOf = "2026.12.14. 14:32",
        isRoundInProgress = true,
        isFullList = true,
        rows = listOf(StockListRow("AB123", "Meggyes süti", "karton", "202706", 20, 10, 8, 1, 23)),
      )
    assertTrue(tagged.contains("{b}"))

    val readable = PrintTextTags.strip(tagged)

    assertFalse(readable.contains("{b}") || readable.contains("{/b}"))
    assertEquals(tagged.replace("{b}", "").replace("{/b}", ""), readable)
    assertTrue(readable.contains("KÉSZLETLISTA | 2026.12.14."))
  }

  @Test
  fun `every formatting tag of the printer is removed`() {
    val tagged = "{reset}{center}{b}A{/b}{u}B{/u}{i}C{/i}{s}D{/s}{w}E{/w}{h}F{/h}{left}G{right}H"

    assertEquals("ABCDEFGH", PrintTextTags.strip(tagged))
  }

  @Test
  fun `braces that are part of a name stay`() {
    assertEquals("Kovács {Kft} {x}\n", PrintTextTags.strip("{b}Kovács {Kft} {x}{/b}\n"))
  }

  @Test
  fun `a text without tags is returned unchanged`() {
    val plain = "Összesen   20\n  -----\n"

    assertEquals(plain, PrintTextTags.strip(plain))
  }
}
