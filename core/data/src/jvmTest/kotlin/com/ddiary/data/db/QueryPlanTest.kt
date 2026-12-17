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
        for (source in QUERY_SOURCES) {
            for (query in labelledStatements(source)) {
                val scans = explainQueryPlan(query.sql).filter { TABLE_SCAN.containsMatchIn(it) }
                if (scans.isEmpty()) continue
                val reason = ALLOWLIST[query.key]
                if (reason == null) {
                    unallowlistedScans += "${query.key}: ${scans.joinToString("; ")}"
                }
            }
        }

        assertTrue(
            unallowlistedScans.isEmpty(),
            "Unindexed table scans must be indexed or added to ALLOWLIST with a reason:\n" +
                unallowlistedScans.joinToString("\n"),
        )
    }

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

    private fun labelledStatements(source: String): List<LabelledStatement> {
        val lines = resolveSqFile(source).readLines()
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
                    statements += LabelledStatement(source, requireNotNull(label), sql.joinToString("\n"))
                    label = null
                } else {
                    sql += line.trimEnd()
                }
            }
        }
        check(label == null) { "$source ended inside an unterminated query: $label" }
        return statements
    }

    private fun resolveSqFile(source: String): File {
        val relative = "src/commonMain/sqldelight/com/ddiary/data/db/$source"
        val roots = generateSequence(File("").absoluteFile) { it.parentFile }.toList()
        return roots.firstNotNullOfOrNull { root ->
            File(root, relative).takeIf(File::isFile)
                ?: File(root, "core/data/$relative").takeIf(File::isFile)
        } ?: error("Cannot locate $source from ${File("").absolutePath}")
    }

    private data class LabelledStatement(val source: String, val label: String, val sql: String) {
        val key: String = "$source:$label"
    }

    private companion object {
        val QUERY_SOURCES = listOf("GlucoseReading.sq", "InsulinDose.sq", "Meal.sq")

        val QUERY_LABEL = Regex("^([A-Za-z_][A-Za-z0-9_]*):$")
        val NAMED_LIST_PARAMETER = Regex("(?i)\\bIN\\s+(:[A-Za-z_][A-Za-z0-9_]*)")
        val NAMED_PARAMETER = Regex(":([A-Za-z_][A-Za-z0-9_]*)")
        val POSITIONAL_PARAMETER = Regex("\\?")
        val TABLE_SCAN = Regex("\\bSCAN\\s+(glucose_reading|insulin_dose|meal|meal_component)\\b")

        // Every entry is an intentional full scan without a matching B-tree index; new scans fail the test.
        val ALLOWLIST = mapOf(
            "GlucoseReading.sq:selectVisible" to
                "Whole-table standard glucose observation still used by the manual glucose screens.",
            "GlucoseReading.sq:selectAllForAudit" to
                "Whole-table audit observation keeps IMPLAUSIBLE and soft-deleted readings.",
            "GlucoseReading.sq:selectLatestVisibleReading" to
                "Existing LIMIT 1 latest reading read orders by timestamp then id without a covering index.",
            "GlucoseReading.sq:selectLatestVisibleManualReadings" to
                "Existing limited latest fingerstick read orders by timestamp then id without a covering index.",
            "GlucoseReading.sq:selectSearchReadingsBySource" to
                "Glucose has no searchable text; History search loads one source's visible readings.",
            "InsulinDose.sq:selectAllForAudit" to
                "Whole-table audit observation keeps soft-deleted doses.",
            "InsulinDose.sq:selectVisibleDoses" to
                "Whole-table visible insulin observation still exists outside Home's bounded reads.",
            "InsulinDose.sq:selectLatestVisibleDoses" to
                "Existing limited latest doses read orders by timestamp then id without a covering index.",
            "InsulinDose.sq:selectDistinctSites" to
                "History search collects distinct injection sites across active doses; injection_site has no index.",
            "InsulinDose.sq:selectSearchDoses" to
                "History search ORs category, insulin, and site predicates across the dose-catalog join.",
            "InsulinDose.sq:selectLatestInsulinIdOfCategory" to
                "Latest insulin of a category joins the catalog and orders by timestamp then id without an index.",
            "InsulinDose.sq:countActiveDosesForInsulin" to
                "Catalog lock checks active dose count per insulin; insulin_id has no index.",
            "Meal.sq:selectAllForAudit" to
                "Whole-table audit observation keeps soft-deleted meals.",
            "Meal.sq:selectLatestMeals" to
                "Existing limited latest meals read orders by timestamp then id without a covering index.",
        )
    }
}
