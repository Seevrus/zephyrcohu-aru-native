package com.zephyr.boreal.domain.model

/** What the server is asked to allow with a step-up, under the names it knows them by. */
enum class StepUpPurpose(
  val wireName: String,
) {
  START_ROUND("start_round"),
  START_LOADING("start_loading"),
}
