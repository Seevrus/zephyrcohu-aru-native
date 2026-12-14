package com.zephyr.boreal.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The backend's buyer type, which Integra reports to NAV differently. */
@Serializable
enum class PartnerType {
  @SerialName("C")
  COMPANY,

  @SerialName("P")
  PRIVATE_PERSON,
}
