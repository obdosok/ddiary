package com.ddiary.common

internal class FakeClock(var epochMs: Long, var offsetSeconds: Int) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = offsetSeconds
}

/** One offset change at [transitionEpochMs], enough to model a DST switch or a trip. */
internal class FakeLocalOffsetResolver(
    private val transitionEpochMs: Long,
    private val offsetBefore: Int,
    private val offsetFrom: Int,
) : LocalOffsetResolver {
    override fun offsetSecondsAt(utcEpochMs: Long): Int =
        if (utcEpochMs < transitionEpochMs) offsetBefore else offsetFrom
}

internal class SequentialIdGenerator : IdGenerator {
    private var issued = 0

    override fun nextId(): String = "id-${++issued}"
}

internal class FakeLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}

internal class FakeSecureSecretStore : SecureSecretStore {
    private val secrets = mutableMapOf<SecretName, ApiKey>()

    var failure: SecretStoreError? = null

    override suspend fun put(traceId: TraceId, name: SecretName, value: ApiKey): SecretStoreResult<Unit> =
        failure?.let { SecretStoreResult.Failure(it) } ?: SecretStoreResult.Success(Unit).also { secrets[name] = value }

    override suspend fun get(traceId: TraceId, name: SecretName): SecretStoreResult<ApiKey?> =
        failure?.let { SecretStoreResult.Failure(it) } ?: SecretStoreResult.Success(secrets[name])

    override suspend fun delete(traceId: TraceId, name: SecretName): SecretStoreResult<Unit> =
        failure?.let { SecretStoreResult.Failure(it) } ?: SecretStoreResult.Success(Unit).also { secrets.remove(name) }
}
