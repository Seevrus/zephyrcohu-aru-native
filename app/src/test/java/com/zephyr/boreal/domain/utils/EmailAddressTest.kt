package com.zephyr.boreal.domain.utils

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class EmailAddressTest {
  @ParameterizedTest
  @ValueSource(
    strings = [
      "",
      "   ",
      "kovacs@example.hu",
      "  kovacs@example.hu  ",
      "kovacs.janos+szamla@mail.example.co.hu",
      "o'brien_1@ex-ample.com",
    ],
  )
  fun `accepts an empty value or an address the server takes`(value: String) {
    assertTrue(isValidOptionalEmail(value), value)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "kovacs",
      "kovacs@",
      "@example.hu",
      "kovacs@localhost",
      "kovacs@@example.hu",
      "ko vacs@example.hu",
      "kovacs..janos@example.hu",
      ".kovacs@example.hu",
      "kovacs.@example.hu",
      "kovacs@-example.hu",
      "kovacs@example-.hu",
      "kovacs@example..hu",
      "a@b.hu, c@d.hu",
      "a@b.hu;c@d.hu",
      "Kovács <kovacs@example.hu>",
      "kovacs@áruház.hu",
    ],
  )
  fun `rejects anything else`(value: String) {
    assertFalse(isValidOptionalEmail(value), value)
  }

  @ParameterizedTest
  @ValueSource(ints = [65, 250])
  fun `rejects an over-long address`(localLength: Int) {
    assertFalse(isValidOptionalEmail("a".repeat(localLength) + "@example.hu"))
  }
}
