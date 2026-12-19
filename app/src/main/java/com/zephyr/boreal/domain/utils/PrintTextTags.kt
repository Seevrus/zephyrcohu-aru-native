package com.zephyr.boreal.domain.utils

/**
 * The print builders write Datecs formatting tags (today only `{b}...{/b}`) that the printer turns
 * into bold, underline and so on. A file has no printer to interpret them, so the "print to file"
 * flow strips them to leave readable text.
 *
 * Only the printer's own tags are removed; any other braces (a partner or item name such as
 * `{Kft}`) stay.
 */
object PrintTextTags {
  // Both braces are escaped: Android's regex engine (ICU) rejects a bare "}" that the JVM accepts.
  private val FORMATTING_TAG = Regex("""\{/?(?:b|u|i|s|w|h)\}|\{(?:reset|left|center|right)\}""")

  fun strip(taggedText: String): String = taggedText.replace(FORMATTING_TAG, "")
}
