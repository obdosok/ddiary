package com.ddiary.common

/** Typed outcome of a secret store call; a failure is never thrown to the UI. */
sealed interface SecretStoreResult<out T> {
    data class Success<out T>(val value: T) : SecretStoreResult<T>

    data class Failure(val error: SecretStoreError) : SecretStoreResult<Nothing>
}
