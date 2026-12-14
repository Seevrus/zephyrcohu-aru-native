package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.api.dto.response.ReceiptResponseDataDto
import com.zephyr.boreal.data.mapper.toDomain
import com.zephyr.boreal.domain.model.Company
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.domain.model.UserState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import java.io.File
import java.security.MessageDigest

/**
 * The golden receipt texts shared with the backend's `ReceiptTextBuilder`. The files are identical
 * copies of BE `tests/Fixtures/receipt-text/`; `manifest.json` is what keeps them that way.
 */
class ReceiptTextFixturesTest {
  @Serializable
  private data class Fixture(
    val isCancel: Boolean,
    val companyPhoneNumber: String? = null,
    val receipt: ReceiptResponseDataDto,
  )

  private val json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
    }

  private val directory = File(requireNotNull(javaClass.getResource("/receipt-text")).toURI())

  private val cases =
    directory
      .listFiles { file -> file.extension == "json" && file.name !in setOf("manifest.json", "ordering.json") }
      .orEmpty()
      .sortedBy { it.name }

  @TestFactory
  fun `every fixture prints its golden text`(): List<DynamicTest> =
    cases.map { case ->
      DynamicTest.dynamicTest(case.nameWithoutExtension) {
        val fixture = json.decodeFromString<Fixture>(case.readText())
        val expected = File(directory, "${case.nameWithoutExtension}.txt").readText()

        assertEquals(expected, print(fixture))
      }
    }

  @Test
  fun `the fixtures match the manifest shared with the backend`() {
    val manifest = json.decodeFromString<Map<String, String>>(File(directory, "manifest.json").readText())
    val actual =
      directory
        .listFiles()
        .orEmpty()
        .filter { it.name != "manifest.json" }
        .associate { it.name to sha256(it) }

    assertEquals(manifest.toSortedMap(), actual.toSortedMap())
  }

  private fun sha256(file: File): String =
    MessageDigest
      .getInstance("SHA-256")
      .digest(file.readBytes())
      .joinToString("") { "%02x".format(it) }

  private fun print(fixture: Fixture): String {
    val receipt = fixture.receipt.toDomain()
    val seller = requireNotNull(receipt.user)
    val company =
      Company(
        id = receipt.companyId,
        name = receipt.vendor.name,
        code = receipt.companyCode,
        country = receipt.vendor.country,
        postalCode = receipt.vendor.postalCode,
        city = receipt.vendor.city,
        address = receipt.vendor.address,
        felir = receipt.vendor.felir,
        vatNumber = receipt.vendor.vatNumber,
        iban = receipt.vendor.iban,
        bankAccount = receipt.vendor.bankAccount,
        phoneNumber = fixture.companyPhoneNumber,
      )
    val user =
      User(
        id = seller.id,
        userName = seller.userName,
        state = UserState.ON_ROUND,
        name = seller.name,
        phoneNumber = seller.phoneNumber,
        isDev = false,
        roles = emptyList(),
        storeInUseId = null,
        storeOwnedId = null,
        lastActive = receipt.createdAt,
        createdAt = receipt.createdAt,
        updatedAt = receipt.updatedAt,
        company = company,
        lastRound = null,
      )

    return PrintReceiptTextBuilder.build(fixture.isCancel, user, receipt)
  }
}
