package com.zephyr.boreal.domain.utils

import java.text.Collator
import java.util.Locale

/** Sorted by Hungarian alphabetical order, in which accented letters don't come after `z`. */
fun <T> Iterable<T>.sortedInHungarian(selector: (T) -> String): List<T> {
  val collator = Collator.getInstance(Locale.forLanguageTag("hu-HU"))
  return sortedWith { a, b -> collator.compare(selector(a), selector(b)) }
}
