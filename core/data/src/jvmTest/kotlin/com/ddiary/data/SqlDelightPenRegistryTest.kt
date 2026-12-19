package com.ddiary.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.common.Clock
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.RememberedPen
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightPenRegistryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val clock = FixedClock(5_000)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun rememberStoresThePenWithTheClockAsUpdateTime() = runTest {
        val registry = registry()
        val pen = pen("serial-1", model = "NovoPen 6", insulinId = "novorapid", lastReadUtcMs = 1_000)

        registry.remember(pen)

        assertEquals(pen, registry.find("serial-1"))
        assertEquals(listOf(pen), registry.observePens().first())
        assertNull(registry.find("unknown-serial"))
        assertEquals(5_000L, storedUpdatedAtMs("serial-1"))
        assertNull(storedDeletedAtMs("serial-1"))
    }

    @Test
    fun rememberExistingSerialReplacesModelInsulinAndLastRead() = runTest {
        val registry = registry()
        registry.remember(pen("serial-1", model = "NovoPen 6", insulinId = "novorapid", lastReadUtcMs = 1_000))
        val replacement = pen("serial-1", model = "NovoPen Echo Plus", insulinId = "humalog", lastReadUtcMs = 2_000)

        clock.epochMs = 6_000
        registry.remember(replacement)

        assertEquals(replacement, registry.find("serial-1"))
        assertEquals(listOf(replacement), registry.observePens().first())
        assertEquals(1L, rowCount())
        assertEquals(6_000L, storedUpdatedAtMs("serial-1"))
    }

    @Test
    fun changeInsulinLeavesModelAndLastReadAndStampsTheClock() = runTest {
        val registry = registry()
        registry.remember(pen("serial-1", model = "NovoPen 6", insulinId = "novorapid", lastReadUtcMs = 1_000))

        clock.epochMs = 6_000
        registry.changeInsulin("serial-1", "fiasp")

        assertEquals(
            pen("serial-1", model = "NovoPen 6", insulinId = "fiasp", lastReadUtcMs = 1_000),
            registry.find("serial-1"),
        )
        assertEquals(6_000L, storedUpdatedAtMs("serial-1"))
    }

    @Test
    fun markReadMovesThePenUpAndStampsTheClock() = runTest {
        val registry = registry()
        registry.remember(pen("older", lastReadUtcMs = 1_000))
        registry.remember(pen("newer", lastReadUtcMs = 2_000))

        clock.epochMs = 7_000
        registry.markRead("older", 9_000)

        assertEquals(9_000L, registry.find("older")?.lastReadUtcMs)
        assertEquals(7_000L, storedUpdatedAtMs("older"))
        assertEquals(listOf("older", "newer"), registry.observePens().first().map { it.serial })
    }

    @Test
    fun forgetSoftDeletesAndHidesThePenFromReadsAndObservations() = runTest {
        val registry = registry()
        registry.remember(pen("serial-1", lastReadUtcMs = 1_000))

        clock.epochMs = 8_000
        registry.forget("serial-1")

        assertNull(registry.find("serial-1"))
        assertEquals(emptyList(), registry.observePens().first())
        assertEquals(8_000L, storedUpdatedAtMs("serial-1"))
        assertEquals(8_000L, storedDeletedAtMs("serial-1"))
        assertEquals(1L, rowCount())
    }

    @Test
    fun forgetOfAnUnknownOrForgottenPenChangesNothing() = runTest {
        val registry = registry()
        registry.remember(pen("serial-1", lastReadUtcMs = 1_000))

        clock.epochMs = 8_000
        registry.forget("serial-1")

        clock.epochMs = 9_000
        registry.forget("serial-1")
        registry.forget("never-remembered")

        assertEquals(8_000L, storedDeletedAtMs("serial-1"))
        assertEquals(8_000L, storedUpdatedAtMs("serial-1"))
        assertEquals(1L, rowCount())
    }

    @Test
    fun rememberingAForgottenSerialClearsTheDeletionAndReplacesTheFields() = runTest {
        val registry = registry()
        registry.remember(pen("serial-1", model = "NovoPen 6", insulinId = "novorapid", lastReadUtcMs = 1_000))
        registry.forget("serial-1")
        val relearned = pen("serial-1", model = "NovoPen Echo Plus", insulinId = "fiasp", lastReadUtcMs = 4_000)

        clock.epochMs = 10_000
        registry.remember(relearned)

        assertEquals(relearned, registry.find("serial-1"))
        assertEquals(listOf(relearned), registry.observePens().first())
        assertNull(storedDeletedAtMs("serial-1"))
        assertEquals(10_000L, storedUpdatedAtMs("serial-1"))
        assertEquals(1L, rowCount())
    }

    @Test
    fun changeInsulinAndMarkReadLeaveAForgottenPenForgotten() = runTest {
        val registry = registry()
        registry.remember(pen("serial-1", insulinId = "novorapid", lastReadUtcMs = 1_000))
        registry.forget("serial-1")

        clock.epochMs = 11_000
        registry.changeInsulin("serial-1", "humalog")
        registry.markRead("serial-1", 12_000)

        assertNull(registry.find("serial-1"))
        assertEquals(emptyList(), registry.observePens().first())
        assertEquals(5_000L, storedUpdatedAtMs("serial-1"))
        assertEquals(1_000L, storedLastReadUtcMs("serial-1"))
    }

    @Test
    fun observePensOrdersByLastReadDescendingWithSerialTieBreakAndHidesForgotten() = runTest {
        val registry = registry()
        registry.remember(pen("b-pen", lastReadUtcMs = 1_000))
        registry.remember(pen("a-pen", lastReadUtcMs = 1_000))
        registry.remember(pen("latest", lastReadUtcMs = 3_000))
        registry.remember(pen("forgotten", lastReadUtcMs = 5_000))
        registry.forget("forgotten")

        assertEquals(listOf("latest", "a-pen", "b-pen"), registry.observePens().first().map { it.serial })
    }

    private fun registry(): SqlDelightPenRegistry =
        SqlDelightPenRegistry(database, clock, UnconfinedTestDispatcher())

    private fun pen(
        serial: String,
        model: String = "NovoPen 6",
        insulinId: String = "novorapid",
        lastReadUtcMs: Long = 1_000,
    ) = RememberedPen(serial = serial, model = model, insulinId = insulinId, lastReadUtcMs = lastReadUtcMs)

    private fun storedUpdatedAtMs(serial: String): Long? = storedLong("updated_at_ms", serial)

    private fun storedDeletedAtMs(serial: String): Long? = storedLong("deleted_at_ms", serial)

    private fun storedLastReadUtcMs(serial: String): Long? = storedLong("last_read_utc_ms", serial)

    private fun storedLong(column: String, serial: String): Long? {
        var value: Long? = null
        driver.executeQuery(
            identifier = null,
            sql = "SELECT $column FROM nfc_pen WHERE serial = ?",
            mapper = { cursor ->
                if (cursor.next().value) value = cursor.getLong(0)
                QueryResult.Unit
            },
            parameters = 1,
        ) {
            bindString(0, serial)
        }.value
        return value
    }

    private fun rowCount(): Long {
        var count = 0L
        driver.executeQuery(
            identifier = null,
            sql = "SELECT COUNT(*) FROM nfc_pen",
            mapper = { cursor ->
                cursor.next().value
                count = cursor.getLong(0) ?: 0L
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return count
    }

    private class FixedClock(var epochMs: Long) : Clock {
        override fun nowUtcEpochMs(): Long = epochMs

        override fun currentUtcOffsetSeconds(): Int = 0
    }
}
