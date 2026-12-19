package com.zephyr.boreal.domain.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Runs the tag stripper on the device's own regex engine (ICU), which is stricter than the JVM the
 * unit tests use: an unescaped "}" in the pattern compiles on the JVM but crashes on Android.
 */
class PrintTextTagsInstrumentedTest {
  @Test
  fun stripsTagsOnTheDeviceRegexEngine() {
    assertEquals(
      "KÖRELSZÁMOLÓ {Kft}\nAB",
      PrintTextTags.strip("{reset}{b}KÖRELSZÁMOLÓ {Kft}{/b}\n{center}A{u}B{/u}"),
    )
  }
}
