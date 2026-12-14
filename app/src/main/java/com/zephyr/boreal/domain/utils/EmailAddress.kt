package com.zephyr.boreal.domain.utils

private const val MAX_ADDRESS_LENGTH = 255
private const val MAX_LOCAL_PART_LENGTH = 64

private const val LOCAL_ATOM = "[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+"
private const val DOMAIN_LABEL = "[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?"

private val ADDRESS = Regex("""${LOCAL_ATOM}(\.${LOCAL_ATOM})*@${DOMAIN_LABEL}(\.${DOMAIN_LABEL})+""")

/**
 * The invoice address may be left empty. Otherwise it has to be a plain `name@domain.tld`: the
 * server rejects the whole receipt upload for an address it cannot take, so this is deliberately
 * stricter than its rule.
 */
fun isValidOptionalEmail(value: String): Boolean {
  val address = value.trim()
  if (address.isEmpty()) return true

  return address.length <= MAX_ADDRESS_LENGTH &&
    address.substringBefore('@').length <= MAX_LOCAL_PART_LENGTH &&
    ADDRESS.matches(address)
}
