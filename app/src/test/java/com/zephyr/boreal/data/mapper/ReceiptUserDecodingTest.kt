package com.zephyr.boreal.data.mapper

import com.zephyr.boreal.api.dto.response.ReceiptUserDto
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ReceiptUserDecodingTest {
  private val json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
    }

  @Test
  fun `a receipt of a seller without a phone number can be read`() {
    val user =
      json.decodeFromString<ReceiptUserDto>(
        """{"id":1,"userName":"teszt","name":"Teszt Elek","phoneNumber":null}""",
      )

    assertNull(user.toDomain().phoneNumber)
  }
}
