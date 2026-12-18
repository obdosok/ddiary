package com.ddiary.common

/** Why a [SecureSecretStore] call failed; carries no message, so no secret can ride along. */
enum class SecretStoreError { STORAGE_FAILED, UNEXPECTED }
