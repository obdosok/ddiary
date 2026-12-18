package com.ddiary.platform.keystore

import android.content.Context
import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.SecureSecretStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File

object Keystore {
    /** Clock and logger come from the composition root (journal D105, ADR 0007). */
    fun create(
        context: Context,
        logger: Logger,
        clock: Clock,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ): SecureSecretStore =
        BlobSecretStore(
            File(context.noBackupFilesDir, SECRETS_DIRECTORY),
            AndroidKeystoreCipher(),
            SecretStoreLog(logger, clock),
            ioDispatcher,
        )

    private const val SECRETS_DIRECTORY = "secrets"
}
