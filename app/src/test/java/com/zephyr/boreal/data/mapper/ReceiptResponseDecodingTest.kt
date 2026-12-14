package com.zephyr.boreal.data.mapper

import com.zephyr.boreal.api.dto.response.ReceiptResponseDataDto
import com.zephyr.boreal.di.NetworkModule
import com.zephyr.boreal.domain.model.PartnerType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReceiptResponseDecodingTest {
  @Test
  fun `the answer for an ad-hoc sale decodes although its partner codes are null`() {
    val dto: ReceiptResponseDataDto =
      NetworkModule.provideJson().decodeFromString(
        """{"id":1,"companyId":1,"companyCode":"002","partnerId":1,"partnerCode":null,
          "partnerSiteCode":null,"serialNumber":1,"yearCode":26,
          "vendor":{"name":"V","country":"HU","postalCode":"1","city":"C","address":"A","felir":"F",
            "iban":"I","bankAccount":"B","vatNumber":"T"},
          "buyer":{"id":1,"type":"P","name":"B","country":"HU","postalCode":"1","city":"C","address":"A",
            "deliveryName":"B","deliveryCountry":"HU","deliveryPostalCode":"1","deliveryCity":"C",
            "deliveryAddress":"A","vatNumber":null},
          "invoiceDate":"2026-12-14","fulfillmentDate":"2026-12-14","invoiceType":"P",
          "paidDate":"2026-12-14","user":{"id":1,"userName":"u","name":"n","phoneNumber":"p"},
          "items":[],"otherItems":[],"quantity":1,"netAmount":1,"vatAmount":0,"grossAmount":1,
          "vatAmounts":[],"roundAmount":0,"roundedAmount":1,"createdAt":"","updatedAt":""}""",
      )

    val receipt = dto.toDomain()

    assertEquals("", receipt.partnerCode)
    assertEquals("", receipt.partnerSiteCode)
    assertEquals(PartnerType.PRIVATE_PERSON, receipt.buyer.type)
  }
}
