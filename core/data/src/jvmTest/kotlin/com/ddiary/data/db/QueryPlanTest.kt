package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

class QueryPlanTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun everyStatementUsesAnIndexOrAReasonedScanAllowlist() {
        val unallowlistedScans = mutableListOf<String>()
        val staleAllowlist = mutableListOf<String>()
        for (source in sqFiles()) {
            for (query in labelledStatements(source)) {
                if (!SELECT_STATEMENT.containsMatchIn(query.sql.trimStart())) continue
                val scans = scanRows(explainQueryPlan(query.sql))
                val reason = ALLOWLIST[query.key]
                if (scans.isNotEmpty() && reason == null) {
                    unallowlistedScans += "${query.key}: ${scans.joinToString("; ")}"
                }
                if (reason != null && scans.isEmpty()) {
                    staleAllowlist += query.key
                }
            }
        }

        assertTrue(
            unallowlistedScans.isEmpty(),
            "Unindexed table scans must be indexed or added to ALLOWLIST with a reason:\n" +
                unallowlistedScans.joinToString("\n"),
        )
        assertTrue(
            staleAllowlist.isEmpty(),
            "ALLOWLIST entries that no longer scan must be removed:\n" + staleAllowlist.joinToString("\n"),
        )
    }

    @Test
    fun aliasedUnindexedQueryOnGuardedTableIsReportedAsAScan() {
        val plan = explainQueryPlan("SELECT * FROM meal AS m")
        assertTrue(
            scanRows(plan).isNotEmpty(),
            "Expected a SCAN row for an aliased unindexed meal query, got: $plan",
        )
    }

    @Test
    fun existsSubqueryScanOnGuardedTableIsReportedAsAScan() {
        val plan = explainQueryPlan("SELECT EXISTS(SELECT 1 FROM meal WHERE text = 'x')")
        assertTrue(
            scanRows(plan).any { it.startsWith("SCAN meal") },
            "Expected a SCAN meal row for a scan inside an EXISTS subquery, got: $plan",
        )
    }

    @Test
    fun newestFirstLimitReadsHaveNoTempBTree() {
        val statements = sqFiles().flatMap(::labelledStatements).associateBy { it.key }
        val missing = LIMIT_WALK_READS.filterNot(statements::containsKey)
        assertTrue(missing.isEmpty(), "Named LIMIT reads not found in the .sq files: $missing")
        val withTempBTree = LIMIT_WALK_READS.filter { key ->
            explainQueryPlan(statements.getValue(key).sql).any { "USE TEMP B-TREE" in it }
        }
        assertTrue(
            withTempBTree.isEmpty(),
            "Newest-first LIMIT reads must walk the timestamp index without a temp B-tree: $withTempBTree",
        )
    }

    @Test
    fun automaticSamplesReadUsesTheTimestampIndex() {
        val statement = sqFiles().flatMap(::labelledStatements)
            .single { it.key == "GlucoseReading.sq:selectAutomaticSamplesBetween" }
        val plan = explainQueryPlan(statement.sql)
        assertTrue(
            plan.any { it.startsWith("SEARCH ") && "glucose_reading_timestamp_utc_ms" in it },
            "Expected a SEARCH row on the timestamp index in the plan, got: $plan",
        )
    }

    private fun scanRows(details: List<String>): List<String> =
        details.filter { it.startsWith("SCAN ") && it != "SCAN CONSTANT ROW" }

    private fun explainQueryPlan(sql: String): List<String> {
        val withNamedParameters = NAMED_LIST_PARAMETER.replace(sql, "IN ($1)")
        val positionalSql = NAMED_PARAMETER.replace(withNamedParameters, "?")
        val parameterCount = POSITIONAL_PARAMETER.findAll(positionalSql).count()
        val details = mutableListOf<String>()
        driver.executeQuery(
            identifier = null,
            sql = "EXPLAIN QUERY PLAN $positionalSql",
            mapper = { cursor ->
                while (cursor.next().value) {
                    cursor.getString(3)?.let(details::add)
                }
                QueryResult.Unit
            },
            parameters = parameterCount,
        ) {
            for (index in 0 until parameterCount) {
                bindLong(index, 1L)
            }
        }.value
        return details
    }

    private fun labelledStatements(source: SqFile): List<LabelledStatement> {
        val lines = source.file.readLines()
        val statements = mutableListOf<LabelledStatement>()
        var label: String? = null
        val sql = mutableListOf<String>()
        for (line in lines) {
            val trimmed = line.trim()
            if (label == null) {
                val match = QUERY_LABEL.matchEntire(trimmed)
                if (match != null) {
                    label = match.groupValues[1]
                    sql.clear()
                }
            } else if (!trimmed.startsWith("--")) {
                if (trimmed.endsWith(";")) {
                    sql += trimmed.removeSuffix(";")
                    statements += LabelledStatement(source.source, requireNotNull(label), sql.joinToString("\n"))
                    label = null
                } else {
                    sql += line.trimEnd()
                }
            }
        }
        check(label == null) { "${source.source} ended inside an unterminated query: $label" }
        return statements
    }

    private fun sqFiles(): List<SqFile> {
        val relative = "src/commonMain/sqldelight/com/ddiary/data/db"
        val roots = generateSequence(File("").absoluteFile) { it.parentFile }.toList()
        val directory = roots.firstNotNullOfOrNull { root ->
            File(root, relative).takeIf(File::isDirectory)
                ?: File(root, "core/data/$relative").takeIf(File::isDirectory)
        } ?: error("Cannot locate $relative from ${File("").absolutePath}")
        return directory.walkTopDown()
            .filter { it.isFile && it.extension == "sq" }
            .map { SqFile(it.relativeTo(directory).invariantSeparatorsPath, it) }
            .sortedBy { it.source }
            .toList()
    }

    private data class SqFile(val source: String, val file: File)

    private data class LabelledStatement(val source: String, val label: String, val sql: String) {
        val key: String = "$source:$label"
    }

    private companion object {
        val QUERY_LABEL = Regex("^([A-Za-z_][A-Za-z0-9_]*):$")
        val SELECT_STATEMENT = Regex("(?i)^SELECT\\b")
        val NAMED_LIST_PARAMETER = Regex("(?i)\\bIN\\s+(:[A-Za-z_][A-Za-z0-9_]*)")
        val NAMED_PARAMETER = Regex(":([A-Za-z_][A-Za-z0-9_]*)")
        val POSITIONAL_PARAMETER = Regex("\\?")

        val LIMIT_WALK_READS = setOf(
            "GlucoseReading.sq:selectLatestVisibleReading",
            "InsulinDose.sq:selectLatestVisibleDoses",
            "InsulinDose.sq:selectLatestVisibleBolusDose",
            "InsulinDose.sq:selectLatestInsulinIdOfCategory",
            "Meal.sq:selectLatestMeals",
        )
        const val LIMIT_WALK_REASON =
            "LIMIT-bounded newest-first walk of the (timestamp_utc_ms, id) index, no temp B-tree."

        // Scan allowlist for QueryPlanTest; see docs/specs/0003-core-data.md.
        val ALLOWLIST = mapOf(
            "BasalSchedule.sq:selectAll" to
                "Basal schedule holds at most two rows (dose_index 0 and 1) and reads them in primary-key order.",
            "Favourite.sq:selectAll" to
                "All favourites are listed newest pin first through the favourite_pinned_at_ms index without a filter.",
            "FoodDefault.sq:selectAll" to
                "Small seeded food library loaded for Unicode-safe name and alias matching in Kotlin.",
            "GlucoseReading.sq:selectVisible" to
                "Whole-table standard glucose observation still used by the manual glucose screens.",
            "GlucoseReading.sq:selectAllForAudit" to
                "Whole-table audit observation keeps IMPLAUSIBLE and soft-deleted readings.",
            "GlucoseReading.sq:selectLatestVisibleReading" to LIMIT_WALK_REASON,
            "GlucoseReading.sq:selectLatestVisibleManualReadings" to
                "Limited latest fingerstick read filters source = 'manual' and sorts in a temp B-tree; " +
                    "no (source, timestamp_utc_ms, id) index exists.",
            "GlucoseReading.sq:selectSearchReadingsBySource" to
                "Glucose has no searchable text; History search loads one source's visible readings.",
            "InjectionSite.sq:selectAll" to
                "Tiny user-editable injection-site catalog ordered by site_order without an index.",
            "InsulinCatalog.sq:selectAll" to
                "Tiny built-in and custom insulin catalog ordered by catalog_order without an index.",
            "InsulinDose.sq:selectAllForAudit" to
                "Whole-table audit observation keeps soft-deleted doses.",
            "InsulinDose.sq:selectVisibleDoses" to
                "Whole-table visible insulin observation still exists outside Home's bounded reads.",
            "InsulinDose.sq:selectLatestVisibleDoses" to LIMIT_WALK_REASON,
            "InsulinDose.sq:selectLatestVisibleBolusDose" to LIMIT_WALK_REASON,
            "InsulinDose.sq:selectDistinctSites" to
                "History search collects distinct injection sites across active doses; injection_site has no index.",
            "InsulinDose.sq:selectSearchDoses" to
                "History search ORs category, insulin, and site predicates across the dose-catalog join.",
            "InsulinDose.sq:selectLatestInsulinIdOfCategory" to LIMIT_WALK_REASON,
            "InsulinDose.sq:countActiveDosesForInsulin" to
                "Catalog lock checks active dose count per insulin; insulin_id has no index.",
            "Meal.sq:selectReferencedPhotoRefs" to
                "Runs once per app start in the photo sweep and must see every meal_photo and cached request row.",
            "Meal.sq:selectAllForAudit" to
                "Whole-table audit observation keeps soft-deleted meals.",
            "Meal.sq:selectLatestMeals" to LIMIT_WALK_REASON,
            "Meal.sq:searchMeals" to
                "instr match over meal.search_key scans meal; newest meals with components bounded by LIMIT.",
            "Meal.sq:searchComponents" to
                "instr match over meal_component.name_key scans meal_component; name_key index resolves newest use.",
            "Meal.sq:observeMealsMatching" to
                "instr match over meal.search_key scans active meals through the time index for History search.",
            "NfcPen.sq:selectActivePens" to
                "nfc_pen holds one row per pen ever read (a handful); forgotten pens are filtered out " +
                    "and the few rows sort in a temp B-tree.",
        )
    }
}
