package com.ddiary.platform.keystore

import android.content.Context
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.common.SecureSecretStore
import java.io.File

object Keystore {
    /** Clock, id generator and logger come from the composition root (journal D105, ADR 0007). */
    fun create(context: Context, logger: Logger, clock: Clock, idGenerator: IdGenerator): SecureSecretStore =
        BlobSecretStore(
            File(context.noBackupFilesDir, SECRETS_DIRECTORY),
            AndroidKeystoreCipher(),
            SecretStoreLog(logger, clock, idGenerator),
        )

    private const val SECRETS_DIRECTORY = "secrets"
}
