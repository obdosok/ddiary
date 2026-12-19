package com.ddiary.app.store

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.platform.watch.WatchReadings
import com.ddiary.platform.watch.WatchServerDependencies
import com.ddiary.platform.watch.WatchServerHost
import com.ddiary.platform.watch.WatchServerState
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class WatchServerJobTest {
    private val port = MutableStateFlow<Int?>(null)
    private val job = WatchServerJob(WatchServerHost(dependencies()), port)

    private fun dependencies() = WatchServerDependencies(
        readings = object : WatchReadings {
            override fun latest(): Flow<GlucoseReading?> = flowOf(null)

            override fun between(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<GlucoseReading>> =
                flowOf(emptyList())

            override fun displayUnit(): Flow<DisplayUnit> = flowOf(DisplayUnit.MG_DL)
        },
        clock = object : Clock {
            override fun nowUtcEpochMs() = 0L

            override fun currentUtcOffsetSeconds() = 0
        },
        idGenerator = object : IdGenerator {
            override fun nextId() = "id"
        },
        logger = object : Logger {
            override fun log(record: LogRecord) = Unit
        },
    )

    private suspend fun awaitState(expected: WatchServerState) =
        withTimeout(10_000) { job.host.state.first { it == expected } }

    @Test
    fun theServerFollowsTheWatchServerPreferenceWithoutRestartingTheService() = runBlocking {
        val free = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        val serviceScope = CoroutineScope(Dispatchers.IO + Job())
        job.onStart(serviceScope)

        awaitState(WatchServerState.Off)
        port.value = free
        awaitState(WatchServerState.Listening(free))
        port.value = null
        awaitState(WatchServerState.Off)
        ServerSocket(free, 1, InetAddress.getLoopbackAddress()).close()

        serviceScope.cancel()
        assertEquals(WatchServerState.Off, job.host.state.value)
    }
}
