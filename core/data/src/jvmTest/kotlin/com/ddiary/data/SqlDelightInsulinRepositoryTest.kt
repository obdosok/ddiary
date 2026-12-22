package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.diary.InsulinRecord
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightInsulinRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun savesAndReadsBackAllFields() = runTest {
        val repository = repository()
        val expected = TestRecord(
            insulinId = "lantus",
            category = InsulinCategory.BASAL,
            doseUnits = 4.5,
            source = SourceId.NFC_PEN,
            externalId = "ext-1",
            injectionSite = InjectionSite.ABDOMEN,
            injectionSide = InjectionSide.LEFT,
            isAirShot = true,
        ).toRecord()

        repository.save(expected)

        val row = database.insulinDoseQueries.selectAllForAudit().executeAsList().single()
        assertEquals("id-1", row.id)
        assertEquals("lantus", row.insulin_id)
        assertEquals(4.5, row.dose_units)
        assertEquals(BASE_MS, row.timestamp_utc_ms)
        assertEquals(7200, row.utc_offset_sec)
        assertEquals("abdomen", row.injection_site)
        assertEquals("LEFT", row.injection_side)
        assertEquals(1, row.is_air_shot)
        assertEquals("nfc", row.source)
        assertEquals("ext-1", row.external_id)
        assertNull(row.source_revision)
        assertEquals(1_700_000_001_000, row.updated_at_ms)
        assertNull(row.deleted_at_ms)

        val found = repository.findDuplicateInWindow(
            category = InsulinCategory.BASAL,
            dose = InsulinUnits(4.5),
            fromUtcEpochMs = BASE_MS,
            toUtcEpochMs = BASE_MS,
            anchorUtcEpochMs = BASE_MS,
        )
        assertEquals(expected, found)
    }

    @Test
    fun duplicateQueryIncludesBothEdgesAndExcludesOutside() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "id-1").toRecord())

        assertEquals("id-1", repository.find(from = BASE_MS, to = BASE_MS)?.id)
        assertNull(repository.find(from = BASE_MS + 1, to = BASE_MS + 1_000))
        assertNull(repository.find(from = BASE_MS - 1_000, to = BASE_MS - 1))
    }

    @Test
    fun duplicateQueryMatchesSameCategoryAndDoseOnly() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "bolus-4", doseUnits = 4.0).toRecord())
        repository.save(
            TestRecord(id = "basal-4", insulinId = "lantus", category = InsulinCategory.BASAL, doseUnits = 4.0)
                .toRecord(),
        )
        repository.save(TestRecord(id = "bolus-4.5", doseUnits = 4.5).toRecord())

        assertEquals("bolus-4", repository.find(InsulinCategory.BOLUS, 4.0)?.id)
        assertEquals("basal-4", repository.find(InsulinCategory.BASAL, 4.0)?.id)
        assertEquals("bolus-4.5", repository.find(InsulinCategory.BOLUS, 4.5)?.id)
        assertNull(repository.find(InsulinCategory.BOLUS, 5.0))
    }

    @Test
    fun duplicateQueryOnlyConsidersManualAndNfcAndPicksNearest() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "imported", source = SourceId.LOCAL_COMPANION).toRecord())
        assertNull(repository.find())

        repository.save(TestRecord(id = "manual", utcEpochMs = BASE_MS - 10 * MINUTE_MS).toRecord())
        repository.save(
            TestRecord(
                id = "nfc",
                source = SourceId.NFC_PEN,
                externalId = "ext-1",
                utcEpochMs = BASE_MS + 5 * MINUTE_MS,
            ).toRecord(),
        )

        assertEquals("nfc", repository.find(anchor = BASE_MS)?.id)
        assertEquals("manual", repository.find(anchor = BASE_MS - 20 * MINUTE_MS)?.id)
    }

    @Test
    fun duplicateQueryExcludesSoftDeletedButKeepsAirShots() = runTest {
        val repository = repository()
        database.insulinDoseQueries.insert(
            id = "deleted", insulin_id = "fiasp", dose_units = 4.0, timestamp_utc_ms = BASE_MS,
            utc_offset_sec = 7200, injection_site = null, injection_side = null, is_air_shot = 0,
            source = "manual", external_id = null, source_revision = null,
            updated_at_ms = BASE_MS + 1_000, deleted_at_ms = BASE_MS + 1_000,
        )
        assertNull(repository.find())

        repository.save(TestRecord(id = "air-shot", isAirShot = true).toRecord())

        assertEquals("air-shot", repository.find()?.id)
    }

    @Test
    fun latestInsulinIdPicksTheMostRecentActiveDoseOfThatType() = runTest {
        val repository = repository()
        repository.save(
            TestRecord(id = "humalog-old", insulinId = "humalog", utcEpochMs = BASE_MS - 10 * MINUTE_MS).toRecord(),
        )
        repository.save(TestRecord(id = "lantus", insulinId = "lantus", category = InsulinCategory.BASAL).toRecord())
        repository.save(TestRecord(id = "apidra-newest", insulinId = "apidra").toRecord())

        assertEquals("apidra", repository.latestInsulinIdOf(InsulinCategory.BOLUS))
        assertEquals("lantus", repository.latestInsulinIdOf(InsulinCategory.BASAL))
    }

    @Test
    fun latestInsulinIdIgnoresAirShotsAndSoftDeletedDoses() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "fiasp", insulinId = "fiasp", utcEpochMs = BASE_MS - 60 * MINUTE_MS).toRecord())
        repository.save(
            TestRecord(id = "priming", insulinId = "humalog", doseUnits = 0.5, isAirShot = true).toRecord(),
        )
        database.insulinDoseQueries.insert(
            id = "deleted", insulin_id = "apidra", dose_units = 4.0, timestamp_utc_ms = BASE_MS + MINUTE_MS,
            utc_offset_sec = 7200, injection_site = null, injection_side = null, is_air_shot = 0,
            source = "manual", external_id = null, source_revision = null,
            updated_at_ms = BASE_MS + MINUTE_MS, deleted_at_ms = BASE_MS + MINUTE_MS,
        )

        assertEquals("fiasp", repository.latestInsulinIdOf(InsulinCategory.BOLUS))
    }

    @Test
    fun latestInsulinIdIsNullWithoutADoseOfThatType() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "lantus", insulinId = "lantus", category = InsulinCategory.BASAL).toRecord())

        assertNull(repository.latestInsulinIdOf(InsulinCategory.BOLUS))
    }

    @Test
    fun latestInsulinIdBreaksATimestampTieTheSameWayEveryTime() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "b-dose", insulinId = "humalog").toRecord())
        repository.save(TestRecord(id = "a-dose", insulinId = "apidra").toRecord())

        assertEquals("humalog", repository.latestInsulinIdOf(InsulinCategory.BOLUS))
    }

    @Test
    fun observeVisibleDosesExcludesAirShotsAndSoftDeletedAndOrdersByUtcThenId() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "b", utcEpochMs = BASE_MS + MINUTE_MS).toRecord())
        repository.save(TestRecord(id = "a", utcEpochMs = BASE_MS + MINUTE_MS).toRecord())
        repository.save(TestRecord(id = "air-shot", utcEpochMs = BASE_MS + 2 * MINUTE_MS, isAirShot = true).toRecord())
        database.insulinDoseQueries.insert(
            id = "deleted", insulin_id = "fiasp", dose_units = 4.0, timestamp_utc_ms = BASE_MS + 3 * MINUTE_MS,
            utc_offset_sec = 7200, injection_site = null, injection_side = null, is_air_shot = 0,
            source = "manual", external_id = null, source_revision = null,
            updated_at_ms = BASE_MS + 3 * MINUTE_MS, deleted_at_ms = BASE_MS + 3 * MINUTE_MS,
        )

        val visible = repository.observeVisibleDoses().first()

        assertEquals(listOf("a", "b"), visible.map { it.id })
        assertEquals(InsulinCategory.BOLUS, visible.first().category)
        assertEquals(4.0, visible.first().dose.units)
    }

    @Test
    fun observeLatestVisibleDosesExcludesAirShotsAndSoftDeletedOrdersNewestFirstAndAppliesLimit() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "old", utcEpochMs = BASE_MS - MINUTE_MS).toRecord())
        repository.save(TestRecord(id = "a-tie", utcEpochMs = BASE_MS).toRecord())
        repository.save(TestRecord(id = "b-tie", utcEpochMs = BASE_MS).toRecord())
        repository.save(
            TestRecord(id = "air-shot", utcEpochMs = BASE_MS + MINUTE_MS, isAirShot = true).toRecord(),
        )
        insertRaw(id = "deleted", timestampUtcMs = BASE_MS + 2 * MINUTE_MS, deletedAtMs = 5_000)

        val limited = repository.observeLatestVisibleDoses(2).first()

        assertEquals(listOf("b-tie", "a-tie"), limited.map { it.id })
        assertEquals(InsulinCategory.BOLUS, limited.first().category)
        assertEquals(
            listOf("b-tie", "a-tie", "old"),
            repository.observeLatestVisibleDoses(10).first().map { it.id },
        )
    }

    @Test
    fun observeLatestVisibleBolusDoseSkipsBasalAirShotsAndDeletedAndBreaksTiesById() = runTest {
        val repository = repository()
        assertNull(repository.observeLatestVisibleBolusDose().first())
        repository.save(
            TestRecord(id = "basal-only", insulinId = "lantus", category = InsulinCategory.BASAL).toRecord(),
        )
        assertNull(repository.observeLatestVisibleBolusDose().first())
        repository.save(TestRecord(id = "old", utcEpochMs = BASE_MS - MINUTE_MS).toRecord())
        repository.save(TestRecord(id = "a-tie", utcEpochMs = BASE_MS).toRecord())
        repository.save(TestRecord(id = "b-tie", utcEpochMs = BASE_MS).toRecord())
        repository.save(
            TestRecord(
                id = "basal-newer",
                insulinId = "lantus",
                category = InsulinCategory.BASAL,
                utcEpochMs = BASE_MS + MINUTE_MS,
            ).toRecord(),
        )
        repository.save(
            TestRecord(id = "air-shot", utcEpochMs = BASE_MS + 2 * MINUTE_MS, isAirShot = true).toRecord(),
        )
        insertRaw(id = "deleted", timestampUtcMs = BASE_MS + 3 * MINUTE_MS, deletedAtMs = 5_000)

        val latest = repository.observeLatestVisibleBolusDose().first()

        assertEquals("b-tie", latest?.id)
        assertEquals(InsulinCategory.BOLUS, latest?.category)
    }

    @Test
    fun observeVisibleDosesSinceExcludesAirShotsAndDeletedAndEarlierDoses() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "before", utcEpochMs = 999).toRecord())
        repository.save(TestRecord(id = "from", utcEpochMs = 1_000, injectionSite = InjectionSite.ARM).toRecord())
        repository.save(TestRecord(id = "b", utcEpochMs = 1_500).toRecord())
        repository.save(TestRecord(id = "a", utcEpochMs = 1_500).toRecord())
        repository.save(TestRecord(id = "later", utcEpochMs = 2_000).toRecord())
        repository.save(TestRecord(id = "air-shot", utcEpochMs = 1_200, isAirShot = true).toRecord())
        insertRaw(id = "deleted", timestampUtcMs = 1_300, deletedAtMs = 5_000)

        val rows = repository.observeVisibleDosesSince(1_000).first()

        assertEquals(listOf("from", "a", "b", "later"), rows.map { it.id })
        assertEquals(InjectionSite.ARM, rows.first().injectionSite)
        assertEquals(InsulinCategory.BOLUS, rows.first().category)
        assertTrue(repository.observeVisibleDosesSince(2_001).first().isEmpty())
    }

    @Test
    fun observeDosesFromIncludesAirShotsAndExcludesDeletedRowsAndEarlierDoses() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "before", utcEpochMs = 999).toRecord())
        repository.save(TestRecord(id = "b", utcEpochMs = 1_999).toRecord())
        repository.save(TestRecord(id = "a", utcEpochMs = 1_999).toRecord())
        repository.save(TestRecord(id = "from", utcEpochMs = 1_000, injectionSite = InjectionSite.ARM).toRecord())
        repository.save(TestRecord(id = "later", utcEpochMs = 2_000).toRecord())
        repository.save(TestRecord(id = "air-shot", utcEpochMs = 1_500, isAirShot = true).toRecord())
        insertRaw(id = "deleted", timestampUtcMs = 1_600, deletedAtMs = 5_000)

        val rows = repository.observeDosesFrom(fromUtcEpochMs = 1_000).first()

        assertEquals(listOf("from", "air-shot", "a", "b", "later"), rows.map { it.id })
        assertEquals(InjectionSite.ARM, rows.first().injectionSite)
        assertTrue(rows.single { it.id == "air-shot" }.isAirShot)
        assertEquals(InsulinCategory.BOLUS, rows.first().category)
    }

    @Test
    fun observeDosesBetweenUsesInclusiveFromExclusiveToAndHidesDeletedRows() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "before", utcEpochMs = 999).toRecord())
        repository.save(TestRecord(id = "from", utcEpochMs = 1_000, injectionSite = InjectionSite.ARM).toRecord())
        repository.save(TestRecord(id = "b", utcEpochMs = 1_500).toRecord())
        repository.save(TestRecord(id = "a", utcEpochMs = 1_500).toRecord())
        repository.save(TestRecord(id = "to", utcEpochMs = 2_000).toRecord())
        repository.save(TestRecord(id = "air-shot", utcEpochMs = 1_200, isAirShot = true).toRecord())
        insertRaw(id = "deleted", timestampUtcMs = 1_300, deletedAtMs = 5_000)

        val rows = repository.observeDosesBetween(1_000, 2_000).first()

        assertEquals(listOf("from", "air-shot", "a", "b"), rows.map { it.id })
        assertEquals(InjectionSite.ARM, rows.first().injectionSite)
        assertTrue(rows.single { it.id == "air-shot" }.isAirShot)
        assertEquals(InsulinCategory.BOLUS, rows.first().category)
        assertTrue(repository.observeDosesBetween(2_001, 3_000).first().isEmpty())
    }

    @Test
    fun observeHasDosesBeforeIncludesAirShotsAndExcludesDeletedRows() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "active", utcEpochMs = 1_000, isAirShot = true).toRecord())
        insertRaw(id = "deleted", timestampUtcMs = 100, deletedAtMs = 5_000)

        assertFalse(repository.observeHasDosesBefore(1_000).first())
        assertTrue(repository.observeHasDosesBefore(1_001).first())
    }

    @Test
    fun searchDosesMatchTypeNameAndSiteKeepsAirShotsAndExcludesDeletedRows() = runTest {
        val repository = repository()
        repository.save(
            TestRecord(id = "bolus", insulinId = "fiasp", utcEpochMs = BASE_MS, injectionSite = InjectionSite.ABDOMEN)
                .toRecord(),
        )
        repository.save(
            TestRecord(
                id = "basal",
                insulinId = "lantus",
                category = InsulinCategory.BASAL,
                utcEpochMs = BASE_MS + MINUTE_MS,
                injectionSite = InjectionSite.THIGH,
                isAirShot = true,
            ).toRecord(),
        )
        repository.save(
            TestRecord(id = "humalog", insulinId = "humalog", utcEpochMs = BASE_MS + 2 * MINUTE_MS)
                .toRecord(),
        )
        insertRaw(id = "deleted", timestampUtcMs = BASE_MS + 3 * MINUTE_MS, deletedAtMs = 5_000)

        assertEquals(listOf("bolus", "humalog"), search(repository, "bolus", matchBolus = true).first().map { it.id })
        assertEquals(listOf("basal"), search(repository, "basal", matchBasal = true).first().map { it.id })
        assertEquals(listOf("bolus"), search(repository, "fia").first().map { it.id })
        assertEquals(listOf("bolus"), search(repository, "FIA").first().map { it.id })
        assertEquals(listOf("basal"), search(repository, "lant").first().map { it.id })
        assertEquals(listOf("bolus"), search(repository, "abd").first().map { it.id })
        assertEquals(
            listOf("basal"),
            search(repository, "бедро", matchedSites = setOf("thigh")).first().map { it.id },
        )
        assertEquals(
            listOf("bolus", "basal", "humalog"),
            search(repository, "insulin", matchBolus = true, matchBasal = true).first().map { it.id },
        )
    }

    @Test
    fun searchDosesMatchCyrillicInsulinNamesCaseInsensitively() = runTest {
        driver.execute(
            null,
            "INSERT INTO insulin_catalog(id, name, category, onset, peak, total_duration, is_builtin, catalog_order) " +
                "VALUES ('tresiba-custom', 'Тресиба', 'BASAL', NULL, NULL, NULL, 0, 11)",
            0,
        )
        val repository = repository()
        repository.save(
            TestRecord(
                id = "custom",
                insulinId = "tresiba-custom",
                category = InsulinCategory.BASAL,
                utcEpochMs = BASE_MS,
            ).toRecord(),
        )
        repository.save(TestRecord(id = "fiasp", insulinId = "fiasp", utcEpochMs = BASE_MS + MINUTE_MS).toRecord())

        assertEquals(listOf("custom"), search(repository, "тресиба").first().map { it.id })
        assertEquals(listOf("custom"), search(repository, "ТРЕС").first().map { it.id })
    }

    @Test
    fun searchDosesMatchStoredSiteValuesWithCyrillicCapitalsCaseInsensitively() = runTest {
        val repository = repository()
        repository.save(
            TestRecord(id = "site", injectionSite = InjectionSite("Бедро"), utcEpochMs = BASE_MS).toRecord(),
        )
        repository.save(
            TestRecord(
                id = "other",
                injectionSite = InjectionSite.ARM,
                utcEpochMs = BASE_MS + MINUTE_MS,
            ).toRecord(),
        )

        assertEquals(listOf("site"), search(repository, "бедро").first().map { it.id })
        assertEquals(listOf("site"), search(repository, "БЕД").first().map { it.id })
        assertEquals(listOf("other"), search(repository, "ARM").first().map { it.id })
    }

    @Test
    fun isInsulinUsedCountsActiveDosesIncludingAirShotsAndIgnoresDeletedAndOtherInsulins() = runTest {
        val repository = repository()
        assertFalse(repository.isInsulinUsed("fiasp"))

        repository.save(TestRecord(id = "active", insulinId = "fiasp").toRecord())
        assertTrue(repository.isInsulinUsed("fiasp"))
        assertFalse(repository.isInsulinUsed("humalog"))

        repository.save(TestRecord(id = "air-shot", insulinId = "humalog", isAirShot = true).toRecord())
        assertTrue(repository.isInsulinUsed("humalog"))

        insertRaw(id = "deleted", insulinId = "lantus", deletedAtMs = 5_000)
        assertFalse(repository.isInsulinUsed("lantus"))
    }

    @Test
    fun saveAndDuplicateQueryRunOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightInsulinRepository(database, dispatcher)

        repository.save(TestRecord(id = "id-1").toRecord())
        val dispatchesAfterSave = dispatcher.dispatchCount
        repository.findActiveById("id-1")
        val dispatchesAfterFindById = dispatcher.dispatchCount
        repository.update(TestRecord(id = "id-1").toRecord())
        val dispatchesAfterUpdate = dispatcher.dispatchCount
        repository.softDelete("id-1", 5_000)
        val dispatchesAfterSoftDelete = dispatcher.dispatchCount
        repository.restore("id-1")
        val dispatchesAfterRestore = dispatcher.dispatchCount
        repository.find()
        val dispatchesAfterFind = dispatcher.dispatchCount
        repository.latestInsulinIdOf(InsulinCategory.BOLUS)
        val dispatchesAfterLatest = dispatcher.dispatchCount
        repository.isInsulinUsed("fiasp")
        val dispatchesAfterUsed = dispatcher.dispatchCount
        repository.observeVisibleDoses().first()
        val dispatchesAfterVisible = dispatcher.dispatchCount
        repository.observeLatestVisibleDoses(3).first()
        val dispatchesAfterLatestVisible = dispatcher.dispatchCount
        repository.observeVisibleDosesSince(0).first()
        val dispatchesAfterVisibleSince = dispatcher.dispatchCount
        repository.observeDosesFrom(0).first()
        val dispatchesAfterRange = dispatcher.dispatchCount
        repository.observeDosesBetween(0, 1).first()
        val dispatchesAfterBetween = dispatcher.dispatchCount
        repository.observeHasDosesBefore(1).first()
        val dispatchesAfterBefore = dispatcher.dispatchCount
        search(repository, "fia").first()
        val dispatchesAfterSearch = dispatcher.dispatchCount

        assertTrue(dispatchesAfterSave > 0, "save() must run on the injected I/O dispatcher")
        assertTrue(dispatchesAfterFindById > dispatchesAfterSave, "findActiveById() must use it too")
        assertTrue(dispatchesAfterUpdate > dispatchesAfterFindById, "update() must use it too")
        assertTrue(dispatchesAfterSoftDelete > dispatchesAfterUpdate, "softDelete() must use it too")
        assertTrue(dispatchesAfterRestore > dispatchesAfterSoftDelete, "restore() must use it too")
        assertTrue(dispatchesAfterFind > dispatchesAfterRestore, "findDuplicateInWindow() must use it too")
        assertTrue(dispatchesAfterLatest > dispatchesAfterFind, "latestInsulinIdOf() must use it too")
        assertTrue(dispatchesAfterUsed > dispatchesAfterLatest, "isInsulinUsed() must use it too")
        assertTrue(dispatchesAfterVisible > dispatchesAfterUsed, "observeVisibleDoses() must use it too")
        assertTrue(
            dispatchesAfterLatestVisible > dispatchesAfterVisible,
            "observeLatestVisibleDoses() must use it too",
        )
        assertTrue(
            dispatchesAfterVisibleSince > dispatchesAfterLatestVisible,
            "observeVisibleDosesSince() must use it too",
        )
        assertTrue(dispatchesAfterRange > dispatchesAfterVisibleSince, "observeDosesFrom() must use it too")
        assertTrue(dispatchesAfterBetween > dispatchesAfterRange, "observeDosesBetween() must use it too")
        assertTrue(dispatchesAfterBefore > dispatchesAfterBetween, "observeHasDosesBefore() must use it too")
        assertTrue(dispatchesAfterSearch > dispatchesAfterBefore, "observeSearchDoses() must use it too")
    }

    @Test
    fun updateReplacesEditableFieldsByActiveIdAndKeepsProvenance() = runTest {
        val repository = repository()
        val original = TestRecord(
            id = "id-1",
            source = SourceId.NFC_PEN,
            externalId = "ext-1",
            injectionSite = InjectionSite.ABDOMEN,
            injectionSide = InjectionSide.LEFT,
        ).toRecord()
        repository.save(original)
        val updated = original.copy(
            insulinId = "humalog",
            dose = InsulinUnits(6.5),
            eventTime = EventTime(utcEpochMs = BASE_MS - MINUTE_MS, utcOffsetSeconds = -3_600),
            injectionSite = null,
            injectionSide = null,
            isAirShot = true,
            updatedAtMs = BASE_MS + 99_000,
        )

        repository.update(updated)

        val stored = repository.observeDosesFrom(0).first().single()
        assertEquals(updated, stored)
        assertEquals(updated, repository.findActiveById("id-1"))
        assertNull(repository.findActiveById("missing"))
        assertEquals(SourceId.NFC_PEN, stored.source)
        assertEquals("ext-1", stored.externalId)
        assertTrue(stored.isAirShot)
        assertNull(stored.injectionSite)
    }

    @Test
    fun updateIgnoresSoftDeletedRows() = runTest {
        val repository = repository()
        insertRaw(id = "deleted", deletedAtMs = 5_000)
        val updated = TestRecord(
            id = "deleted",
            doseUnits = 9.0,
            isAirShot = true,
        ).toRecord().copy(updatedAtMs = BASE_MS + 99_000)

        repository.update(updated)

        assertNull(repository.findActiveById("deleted"))
        val audit = database.insulinDoseQueries.selectAllForAudit().executeAsList().single()
        assertEquals(4.0, audit.dose_units)
        assertEquals(0, audit.is_air_shot)
        assertEquals(BASE_MS + 1_000, audit.updated_at_ms)
    }

    @Test
    fun softDeleteSetsDeletedAtFromTheArgumentAndRestoreClearsIt() = runTest {
        val repository = repository()
        repository.save(TestRecord(id = "id-1").toRecord())

        assertTrue(repository.softDelete("id-1", 5_000))
        assertFalse(repository.softDelete("id-1", 6_000))
        assertFalse(repository.softDelete("missing", 6_000))
        assertNull(repository.findActiveById("id-1"))
        val deletedRow = database.insulinDoseQueries.selectAllForAudit().executeAsList().single()
        assertEquals(5_000, deletedRow.deleted_at_ms)
        assertEquals("user", deletedRow.deleted_by)

        assertTrue(repository.restore("id-1"))
        assertFalse(repository.restore("id-1"))
        assertFalse(repository.restore("missing"))
        val restoredRow = database.insulinDoseQueries.selectAllForAudit().executeAsList().single()
        assertNull(restoredRow.deleted_at_ms)
        assertNull(restoredRow.deleted_by)
        assertEquals("id-1", repository.findActiveById("id-1")?.id)
    }

    @Test
    fun softDeletedDoseDisappearsFromEveryReadAndRestoredDoseComesBack() = runTest {
        val repository = repository()
        repository.save(
            TestRecord(
                id = "manual",
                insulinId = "fiasp",
                utcEpochMs = BASE_MS,
                injectionSite = InjectionSite.ABDOMEN,
            ).toRecord(),
        )

        suspend fun assertVisible() {
            assertEquals(listOf("manual"), repository.observeVisibleDoses().first().map { it.id })
            assertEquals(listOf("manual"), repository.observeDosesFrom(0).first().map { it.id })
            assertTrue(repository.observeHasDosesBefore(BASE_MS + 1).first())
            assertEquals(listOf("manual"), search(repository, "fia").first().map { it.id })
            assertEquals("manual", repository.find()?.id)
            assertEquals("fiasp", repository.latestInsulinIdOf(InsulinCategory.BOLUS))
            assertTrue(repository.isInsulinUsed("fiasp"))
            assertEquals("manual", repository.findActiveById("manual")?.id)
            assertEquals(listOf("manual"), repository.observeLatestVisibleDoses(3).first().map { it.id })
            assertEquals(listOf("manual"), repository.observeVisibleDosesSince(0).first().map { it.id })
        }

        suspend fun assertHidden() {
            assertTrue(repository.observeVisibleDoses().first().isEmpty())
            assertTrue(repository.observeDosesFrom(0).first().isEmpty())
            assertFalse(repository.observeHasDosesBefore(BASE_MS + 1).first())
            assertTrue(search(repository, "fia").first().isEmpty())
            assertNull(repository.find())
            assertNull(repository.latestInsulinIdOf(InsulinCategory.BOLUS))
            assertFalse(repository.isInsulinUsed("fiasp"))
            assertNull(repository.findActiveById("manual"))
            assertTrue(repository.observeLatestVisibleDoses(3).first().isEmpty())
            assertTrue(repository.observeVisibleDosesSince(0).first().isEmpty())
        }

        assertVisible()
        assertTrue(repository.softDelete("manual", 5_000))
        assertHidden()
        assertTrue(repository.restore("manual"))
        assertVisible()
    }

    private fun insertRaw(
        id: String,
        timestampUtcMs: Long = BASE_MS,
        deletedAtMs: Long? = null,
        insulinId: String = "fiasp",
    ) {
        database.insulinDoseQueries.insert(
            id = id,
            insulin_id = insulinId,
            dose_units = 4.0,
            timestamp_utc_ms = timestampUtcMs,
            utc_offset_sec = 7200,
            injection_site = null,
            injection_side = null,
            is_air_shot = 0,
            source = "manual",
            external_id = null,
            source_revision = null,
            updated_at_ms = BASE_MS + 1_000,
            deleted_at_ms = deletedAtMs,
        )
    }

    private fun search(
        repository: SqlDelightInsulinRepository,
        query: String,
        matchBolus: Boolean = false,
        matchBasal: Boolean = false,
        matchedSites: Set<String> = emptySet(),
    ): Flow<List<InsulinRecord>> = repository.observeSearchDoses(
        HistorySearchFilter(query, matchGlucose = false, matchBolus, matchBasal, matchMeal = false, matchedSites),
    )

    private suspend fun SqlDelightInsulinRepository.find(
        category: InsulinCategory = InsulinCategory.BOLUS,
        doseUnits: Double = 4.0,
        from: Long = BASE_MS - 45 * MINUTE_MS,
        to: Long = BASE_MS + 45 * MINUTE_MS,
        anchor: Long = BASE_MS,
    ): InsulinRecord? = findDuplicateInWindow(
        category = category,
        dose = InsulinUnits(doseUnits),
        fromUtcEpochMs = from,
        toUtcEpochMs = to,
        anchorUtcEpochMs = anchor,
    )

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }

    private fun TestScope.repository(): SqlDelightInsulinRepository =
        SqlDelightInsulinRepository(database, UnconfinedTestDispatcher(testScheduler))

    private data class TestRecord(
        val id: String = "id-1",
        val insulinId: String = "fiasp",
        val category: InsulinCategory = InsulinCategory.BOLUS,
        val doseUnits: Double = 4.0,
        val utcEpochMs: Long = BASE_MS,
        val source: SourceId = SourceId.MANUAL,
        val externalId: String? = null,
        val injectionSite: InjectionSite? = null,
        val injectionSide: InjectionSide? = null,
        val isAirShot: Boolean = false,
    ) {
        fun toRecord(): InsulinRecord = InsulinRecord(
            id = id,
            insulinId = insulinId,
            category = category,
            dose = InsulinUnits(doseUnits),
            eventTime = EventTime(utcEpochMs, 7200),
            injectionSite = injectionSite,
            injectionSide = injectionSide,
            isAirShot = isAirShot,
            source = source,
            externalId = externalId,
            updatedAtMs = 1_700_000_001_000,
        )
    }

    private companion object {
        const val BASE_MS = 1_700_000_000_000L
        const val MINUTE_MS = 60_000L
    }
}
