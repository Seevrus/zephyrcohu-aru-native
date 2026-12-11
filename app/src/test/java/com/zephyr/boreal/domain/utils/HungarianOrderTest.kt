package com.zephyr.boreal.domain.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HungarianOrderTest {
  @Test
  fun `accented letters sort with their base letter, not after z`() {
    val names = listOf("Zab", "Mogyoró", "Őszibarack", "Mák", "alma", "Olaj")

    assertEquals(
      listOf("alma", "Mák", "Mogyoró", "Olaj", "Őszibarack", "Zab"),
      names.sortedInHungarian { it },
    )
  }
}
