package com.zephyr.boreal.data.mapper

import com.zephyr.boreal.api.dto.response.PartnerResponseDataDto
import com.zephyr.boreal.di.NetworkModule
import com.zephyr.boreal.domain.model.PartnerType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PartnerMapperTest {
  private fun decode(
    type: String,
    isActive: Boolean,
  ): PartnerResponseDataDto =
    NetworkModule.provideJson().decodeFromString(
      """{"id":1,"code":"C","siteCode":"S","type":"$type","isActive":$isActive,"vatNumber":null,
        "invoiceType":"P","invoiceCopies":1,"paymentDays":0,"locations":[],
        "createdAt":"","updatedAt":""}""",
    )

  @Test
  fun `type and active flag travel from the server to the domain`() {
    val partner = decode(type = "P", isActive = false).toEntity().toDomain()

    assertEquals(PartnerType.PRIVATE_PERSON, partner.type)
    assertEquals(false, partner.isActive)
  }

  @Test
  fun `a company partner is read as a company`() {
    assertEquals(PartnerType.COMPANY, decode(type = "C", isActive = true).toEntity().toDomain().type)
  }
}
