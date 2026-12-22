package com.ddiary.ingest.healthconnect

import android.content.Context
import android.os.RemoteException
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.changes.DeletionChange
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlin.reflect.KClass

private val SLICE = Duration.ofMinutes(1)

private fun range(startMs: Long, endMs: Long) =
    TimeRangeFilter.between(Instant.ofEpochMilli(startMs), Instant.ofEpochMilli(endMs))

private fun checkAvailable(context: Context) {
    if (HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE) {
        throw HealthConnectUnavailableException()
    }
}

/** [HealthConnectReader] over the platform `HealthConnectClient`; covered by the phone acceptance. */
class HealthConnectClientReader(private val context: Context) : HealthConnectReader {
    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    override suspend fun checkAccess() {
        checkAvailable(context)
        val granted = guarded { client.permissionController.getGrantedPermissions() }
        if (!granted.containsAll(HealthConnectPermissions.required)) throw HealthConnectPermissionException()
    }

    override suspend fun checkSleepAccess() {
        checkAvailable(context)
        val granted = guarded { client.permissionController.getGrantedPermissions() }
        if (!granted.containsAll(HealthConnectPermissions.sleepRequired)) throw HealthConnectPermissionException()
    }

    override suspend fun readSleepSessions(startMs: Long, endMs: Long): List<HcSleepSession> =
        readAll(SleepSessionRecord::class, startMs, endMs).map { it.toHcSleepSession() }

    override suspend fun readHeartRate(startMs: Long, endMs: Long): List<HcHeartRateRecord> =
        readAll(HeartRateRecord::class, startMs, endMs).map { record ->
            HcHeartRateRecord(
                origin = record.metadata.dataOrigin.packageName,
                offsetSeconds = record.startZoneOffset.offsetSeconds(),
                samples = record.samples.map { HcHeartRateSample(it.time.toEpochMilli(), it.beatsPerMinute) },
            )
        }

    override suspend fun readStepMinutes(startMs: Long, endMs: Long): List<HcStepsMinute> {
        val request = AggregateGroupByDurationRequest(
            metrics = setOf(StepsRecord.COUNT_TOTAL),
            timeRangeFilter = range(startMs, endMs),
            timeRangeSlicer = SLICE,
        )
        return guarded { client.aggregateGroupByDuration(request) }.mapNotNull { bucket ->
            val count = bucket.result[StepsRecord.COUNT_TOTAL] ?: return@mapNotNull null
            HcStepsMinute(bucket.startTime.toEpochMilli(), bucket.zoneOffset.offsetSeconds(), count)
        }
    }

    override suspend fun readSessions(startMs: Long, endMs: Long): List<HcSession> =
        readAll(ExerciseSessionRecord::class, startMs, endMs).map { it.toHcSession() }

    override suspend fun changesToken(type: HcRecordType): String =
        guarded { client.getChangesToken(ChangesTokenRequest(recordTypes = setOf(RECORD_TYPES.getValue(type)))) }

    override suspend fun changes(token: String): HcChanges {
        val response = try {
            guarded { client.getChanges(token) }
        } catch (_: IllegalArgumentException) {
            null
        }
        return if (response == null || response.changesTokenExpired) {
            HcChanges(nextToken = token, hasMore = false, tokenExpired = true)
        } else {
            val upserted = response.changes.filterIsInstance<UpsertionChange>().map { it.record }
            HcChanges(
                nextToken = response.nextChangesToken,
                hasMore = response.hasMore,
                upsertedSpans = upserted.filter { it is HeartRateRecord || it is StepsRecord }.map { it.toHcSpan() },
                upsertedSessions = upserted.filterIsInstance<ExerciseSessionRecord>().map { it.toHcSession() },
                upsertedSleep = upserted.filterIsInstance<SleepSessionRecord>().map { it.toHcSleepSession() },
                deletedIds = response.changes.filterIsInstance<DeletionChange>().map { it.recordId },
            )
        }
    }

    private suspend fun <T : Record> readAll(type: KClass<T>, startMs: Long, endMs: Long): List<T> {
        val records = ArrayList<T>()
        var pageToken: String? = null
        do {
            val request = ReadRecordsRequest(type, range(startMs, endMs), pageToken = pageToken)
            val response = guarded { client.readRecords(request) }
            records += response.records
            pageToken = response.pageToken
        } while (pageToken != null)
        return records
    }

    private suspend fun <T> guarded(call: suspend () -> T): T = try {
        call()
    } catch (error: SecurityException) {
        throw HealthConnectPermissionException(error)
    } catch (error: IOException) {
        throw HealthConnectUnavailableException(error)
    } catch (error: RemoteException) {
        throw HealthConnectUnavailableException(error)
    }

    private companion object {
        val RECORD_TYPES: Map<HcRecordType, KClass<out Record>> = mapOf(
            HcRecordType.HEART_RATE to HeartRateRecord::class,
            HcRecordType.STEPS to StepsRecord::class,
            HcRecordType.EXERCISE_SESSION to ExerciseSessionRecord::class,
            HcRecordType.SLEEP to SleepSessionRecord::class,
        )
    }
}
