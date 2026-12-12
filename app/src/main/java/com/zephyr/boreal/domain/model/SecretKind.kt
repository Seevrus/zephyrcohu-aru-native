package com.zephyr.boreal.domain.model

/** What the user unlocks the phone with. [wireName] is what the server calls it. */
enum class SecretKind(
  val wireName: String,
) {
  PIN("pin"),
  PATTERN("pattern"),
  ;

  companion object {
    fun fromWireName(name: String?): SecretKind? = entries.firstOrNull { it.wireName == name }
  }
}
