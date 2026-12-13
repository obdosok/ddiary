package com.ddiary.platform.logging

import com.ddiary.common.Clock
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class FileLogger(
    directory: File,
    clock: Clock,
    private val config: FileLoggerConfig = FileLoggerConfig(),
) : Logger, AutoCloseable {
    private val store = FileLogStore(directory, clock, config)
    // Deliberately unbounded: log() must never block the caller, and repeat aggregation bounds the
    // actual write volume (ADR 0008 Decision 8, T06.10).
    private val commands = LinkedBlockingQueue<Command>()

    @Volatile
    private var closed = false

    private val writer = Thread(::runWriter, WRITER_THREAD_NAME).apply {
        isDaemon = true
        start()
    }

    override fun log(record: LogRecord) {
        if (closed) return
        commands.offer(Command.Write(record))
    }

    fun flushBlocking() {
        if (closed) return
        val latch = CountDownLatch(1)
        commands.offer(Command.Flush(latch))
        await(latch)
    }

    // The crash path cannot wait for the writer thread: the record is appended and flushed on the
    // crashing thread through the same synchronized store (ADR 0008 Decision 10, T06.10).
    internal fun logCrash(record: LogRecord) {
        contained { store.append(record) }
        contained { store.flush() }
    }

    // Test seam: waits until the writer processed every queued record without flushing the pending
    // aggregate, proving the crash write and the writer share one store lock (T06.10 PR4.5b).
    internal fun awaitWriterIdle() {
        if (closed) return
        val latch = CountDownLatch(1)
        commands.offer(Command.Barrier(latch))
        await(latch)
    }

    override fun close() {
        if (closed) return
        closed = true
        val latch = CountDownLatch(1)
        commands.offer(Command.Close(latch))
        await(latch)
        writer.interrupt()
    }

    private fun await(latch: CountDownLatch) {
        try {
            latch.await(AWAIT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun runWriter() {
        while (true) {
            val command = try {
                commands.poll(config.flushIntervalMs, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                return
            }
            when (command) {
                null -> contained { store.flushExpired() }
                is Command.Write -> contained { store.append(command.record) }
                is Command.Barrier -> command.latch.countDown()
                is Command.Flush -> {
                    contained { store.flush() }
                    command.latch.countDown()
                }
                is Command.Close -> {
                    contained { store.flush() }
                    command.latch.countDown()
                    return
                }
            }
        }
    }

    // ADR 0008 Decision 10: the logger cannot log its own failure and must not re-enter crash
    // handling, so a log I/O failure drops the record instead of escalating.
    private inline fun contained(block: () -> Unit) {
        try {
            block()
        } catch (_: IOException) {
        }
    }

    private sealed interface Command {
        class Write(val record: LogRecord) : Command
        class Barrier(val latch: CountDownLatch) : Command
        class Flush(val latch: CountDownLatch) : Command
        class Close(val latch: CountDownLatch) : Command
    }

    private companion object {
        const val WRITER_THREAD_NAME = "ddiary-file-logger"
        const val AWAIT_TIMEOUT_SECONDS = 5L
    }
}
