package com.zephyr.boreal.data.repository

/** Why a step of the activation did not go through. The screens decide what each one means. */
enum class ActivationFailure {
  /** The server did not like what was sent (for example a malformed user code). */
  INVALID_INPUT,
  THROTTLED,
  OFFLINE,

  /** The request is over: expired, denied, replaced, used or unknown. Start again. */
  REQUEST_DEAD,
  NOT_APPROVED,
  INVALID_CODE,

  /** The fifth wrong code: the request is over. */
  ATTEMPTS_EXHAUSTED,

  /** The server already holds a secret this phone never saw: only a new activation helps. */
  SECRET_ALREADY_SET,

  /** Changing the secret: the old one was wrong. */
  WRONG_OLD_SECRET,

  /** Too many wrong entries: the server takes none for a while. */
  RETRY_LATER,

  /** An administrator locked the phone. */
  DEVICE_LOCKED,

  /** The server computes this phone's fingerprint differently: the key was not sent correctly. */
  FINGERPRINT_MISMATCH,
  UNKNOWN,
}

sealed interface ActivationResult<out T> {
  data class Success<out T>(
    val data: T,
  ) : ActivationResult<T>

  data class Failure(
    val kind: ActivationFailure,
    val attemptsLeft: Int? = null,
    val retryAfterSeconds: Int? = null,
  ) : ActivationResult<Nothing>
}
