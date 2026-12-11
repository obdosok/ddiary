"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const { spawnSync } = require("node:child_process");
const fs = require("node:fs");
const os = require("node:os");

const {
  isKotlinMainFile,
  isDataOrResourceFile,
  isAlwaysHotFile,
  hasNonEmptyCollectionLiteral,
  formatLineRanges,
  analyzeDiff,
  formatDecisionSurface,
} = require("./decision-surface");

const SCRIPT = path.join(__dirname, "decision-surface.js");

describe("file classifiers and collection helper", () => {
  it("matches Kotlin main source sets and excludes all test source sets", () => {
    assert.equal(isKotlinMainFile("meal-ai/src/commonMain/kotlin/com/ddiary/Foo.kt"), true);
    assert.equal(isKotlinMainFile("app-store/src/androidMain/kotlin/com/ddiary/Bar.kt"), true);
    assert.equal(isKotlinMainFile("meal-ai/src/commonTest/kotlin/com/ddiary/FooTest.kt"), false);
    assert.equal(isKotlinMainFile("arch-test/src/jvmTest/kotlin/com/ddiary/ArchTest.kt"), false);
    assert.equal(isKotlinMainFile("tools/cli/src/test/kotlin/com/ddiary/CliTest.kt"), false);
  });

  it("matches main resources and data files and excludes test resources", () => {
    assert.equal(isDataOrResourceFile("meal-ai/src/commonMain/resources/foods.json"), true);
    assert.equal(isDataOrResourceFile("core/data/src/commonMain/data/units.json"), true);
    assert.equal(isDataOrResourceFile("meal-ai/src/commonTest/resources/fixture.json"), false);
    assert.equal(isDataOrResourceFile("tools/cli/src/test/resources/fixture.json"), false);
  });

  it("distinguishes non-empty collection literals from empty collection constructors", () => {
    assert.equal(hasNonEmptyCollectionLiteral("val a = listOf(\"g\", \"ml\")"), true);
    assert.equal(hasNonEmptyCollectionLiteral("val b = mapOf("), true);
    assert.equal(hasNonEmptyCollectionLiteral("val c = mutableMapOf<Int, String>()"), false);
    assert.equal(hasNonEmptyCollectionLiteral("val d = listOf<String>()"), false);
    assert.equal(hasNonEmptyCollectionLiteral("val e = emptyList<String>()"), false);
    assert.equal(hasNonEmptyCollectionLiteral("val f = setOf( )"), false);
  });

  it("identifies always-hot files (*Prompts.kt, *Guardrail*.kt, *Schema*.kt, resources/data) and formats line ranges", () => {
    assert.equal(isAlwaysHotFile("meal-ai/src/commonMain/kotlin/com/ddiary/MealPrompts.kt"), true);
    assert.equal(isAlwaysHotFile("meal-ai/src/commonMain/kotlin/com/ddiary/DosingAdviceGuardrail.kt"), true);
    assert.equal(isAlwaysHotFile("meal-ai/src/commonMain/kotlin/com/ddiary/MealDraftSchema.kt"), true);
    assert.equal(isAlwaysHotFile("tools/cli/src/main/resources/food-defaults.json"), true);
    assert.equal(isAlwaysHotFile("meal-ai/src/commonTest/kotlin/com/ddiary/MealPrompts.kt"), false);
    assert.equal(isAlwaysHotFile("meal-ai/src/commonMain/kotlin/com/ddiary/MealTools.kt"), false);

    assert.equal(formatLineRanges([1, 2, 3, 10, 11, 20]), "L1-L3, L10-L11, L20");
    assert.equal(formatLineRanges([]), "");
  });
});

describe("analyzeDiff (real T05.5 declaration fixtures)", () => {
  it("reports every const val in objects/companions even after single-expression functions, and excludes noise", () => {
    const sampleDiff = [
      "diff --git a/meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealDraft.kt b/meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealDraft.kt",
      "--- /dev/null",
      "+++ b/meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealDraft.kt",
      "@@ -0,0 +1,42 @@",
      "+package com.ddiary.mealai",
      "+data class MealAnalysisInput(val text: String) {",
      "+    companion object {",
      "+        const val MAX_TEXT_LENGTH: Int = 2000",
      "+    }",
      "+}",
      "+enum class NaturalUnit(val code: String) {",
      "+    GRAM(\"g\");",
      "+    companion object {",
      "+        fun fromCode(raw: String): NaturalUnit? = entries.firstOrNull { it.code == raw }",
      "+    }",
      "+}",
      "+object MealDraftValidator {",
      "+    private const val MAX_NOTES_LENGTH = 200",
      "+    private const val MAX_COMPONENTS = 25",
      "+    private const val MAX_UNIT_COUNT = 100.0",
      "+    private const val MAX_MACRO_PER_UNIT_G = 500.0",
      "+    private const val MAX_TOTAL_GRAMS = 5000.0",
      "+    private val emptyCache = mutableMapOf<Int, String>()",
      "+    val allowedUnits = listOf(\"g\", \"ml\", \"cup\")",
      "+    val systemNotice = \"Personal food diary estimate only; never medical or dosing advice.\"",
      "+    suspend fun validate(",
      "+        raw: String,",
      "+    ): String {",
      "+        var attempt = 0",
      "+        val tmp = mutableListOf<String>()",
      "+        require(raw.isNotBlank()) { \"Input must not be blank when validating meal draft JSON\" }",
      "+        return \"Validation failed because the JSON payload did not match expected schema\"",
      "+    }",
      "+    private suspend fun ProducerScope<String>.streamWithRetries(",
      "+        body: String,",
      "+    ) {",
      "+        var attempt = 0",
      "+        val attemptsSoFar = attempt + 1",
      "+    }",
      "+    private sealed interface ComponentCheck {",
      "+        data class Valid(val name: String) : ComponentCheck",
      "+        data class Invalid(val reason: String) : ComponentCheck",
      "+    }",
      "+    private class HiddenHelper(val index: Int = 0)",
      "+}",
      "diff --git a/meal-ai/src/commonMain/resources/foods.json b/meal-ai/src/commonMain/resources/foods.json",
      "--- /dev/null",
      "+++ b/meal-ai/src/commonMain/resources/foods.json",
      "@@ -0,0 +1,2 @@",
      "+[{\"name\": \"egg\", \"source\": \"USDA\"}]",
      "diff --git a/meal-ai/src/test/kotlin/com/ddiary/MealDraftTest.kt b/meal-ai/src/test/kotlin/com/ddiary/MealDraftTest.kt",
      "--- /dev/null",
      "+++ b/meal-ai/src/test/kotlin/com/ddiary/MealDraftTest.kt",
      "@@ -0,0 +1,2 @@",
      "+const val IGNORED_IN_TEST = 999",
    ].join("\n");

    const { hotFiles, categoryCounts, candidates } = analyzeDiff(sampleDiff);

    assert.equal(hotFiles.length, 2);

    const constSnippets = candidates
      .filter((c) => c.category === "const val")
      .map((c) => c.snippet);
    assert.equal(constSnippets.length, 6, `Expected 6 const vals, got: ${JSON.stringify(constSnippets)}`);
    for (const name of [
      "MAX_TEXT_LENGTH",
      "MAX_NOTES_LENGTH",
      "MAX_COMPONENTS",
      "MAX_UNIT_COUNT",
      "MAX_MACRO_PER_UNIT_G",
      "MAX_TOTAL_GRAMS",
    ]) {
      assert.ok(constSnippets.some((s) => s.includes(name)), `Missing const val ${name}`);
    }

    // Must NOT report local var attempt = 0, empty mutableMapOf/mutableListOf, private nested types,
    // or fun validate() flagged only for a message string.
    const allSnippets = candidates.map((c) => `${c.category}:${c.snippet}`);
    assert.ok(!allSnippets.some((s) => s.includes("attempt")), "Local var attempt must not be reported");
    assert.ok(!allSnippets.some((s) => s.includes("attemptsSoFar")), "Local val attemptsSoFar must not be reported");
    assert.ok(!allSnippets.some((s) => s.includes("emptyCache")), "Empty mutableMapOf() must not be reported");
    assert.ok(!allSnippets.some((s) => s.includes("validate(")), "Function message string must not be reported");
    assert.ok(!allSnippets.some((s) => s.includes("ComponentCheck")), "Private sealed interface must not be reported");
    assert.ok(!allSnippets.some((s) => s.includes("Valid(")), "Nested type inside private interface must not be reported");
    assert.ok(!allSnippets.some((s) => s.includes("HiddenHelper")), "Private class must not be reported");
    assert.ok(!allSnippets.some((s) => s.includes("index: Int = 0")), "Private class constructor param must not be reported");

    assert.equal(categoryCounts["const val"], 6);
    assert.equal(categoryCounts["public type"], 3); // MealAnalysisInput, NaturalUnit, MealDraftValidator
    assert.equal(categoryCounts["collection literal"], 1); // allowedUnits
    assert.equal(categoryCounts["string literal (40+ chars)"], 1); // systemNotice
    assert.equal(categoryCounts["data/resource file"], 1); // foods.json
    assert.equal(candidates.length, 12);
  });

  it("folds nested sealed subtypes into their top-level parent and lists always-hot files with line ranges", () => {
    const sampleDiff = [
      "diff --git a/meal-ai/src/commonMain/kotlin/com/ddiary/mealai/Errors.kt b/meal-ai/src/commonMain/kotlin/com/ddiary/mealai/Errors.kt",
      "--- /dev/null",
      "+++ b/meal-ai/src/commonMain/kotlin/com/ddiary/mealai/Errors.kt",
      "@@ -0,0 +1,8 @@",
      "+package com.ddiary.mealai",
      "+sealed interface MealAiError {",
      "+    data class ContractViolation(val reason: String) : MealAiError",
      "+    data object Refusal : MealAiError",
      "+    data object Truncated : MealAiError",
      "+}",
      "+class OuterHelper {",
      "+    class NestedPublicHelper",
      "+}",
      "diff --git a/meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealPrompts.kt b/meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealPrompts.kt",
      "--- /dev/null",
      "+++ b/meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealPrompts.kt",
      "@@ -0,0 +1,4 @@",
      "+package com.ddiary.mealai",
      "+internal object MealPrompts {",
      "+    fun systemPrompt(): String = \"short\"",
      "+}",
    ].join("\n");

    const { hotFiles, categoryCounts, candidates } = analyzeDiff(sampleDiff);

    assert.equal(categoryCounts["public type"], 2);
    const errorType = candidates.find((c) => c.snippet.includes("MealAiError"));
    assert.ok(errorType);
    assert.match(errorType.snippet, /MealAiError \(3 subtypes\)/);
    assert.ok(!candidates.some((c) => c.snippet.includes("ContractViolation")));
    assert.ok(!candidates.some((c) => c.snippet.includes("NestedPublicHelper")));

    const promptsHot = hotFiles.find((h) => h.file.endsWith("MealPrompts.kt"));
    assert.ok(promptsHot, "MealPrompts.kt must always appear in Hot files");
    assert.equal(promptsHot.lineRanges, "L1-L4");

    const rendered = formatDecisionSurface({ baseRef: "origin/main", hotFiles, categoryCounts, candidates });
    assert.match(rendered, /MealPrompts\.kt \(L1-L4/);
  });

  it("formats Hot files, Counts per category, and Decision candidates sections", () => {
    const out = formatDecisionSurface({
      baseRef: "origin/main",
      hotFiles: [{ file: "a/src/commonMain/A.kt", count: 1 }],
      categoryCounts: { "const val": 1 },
      candidates: [{ file: "a/src/commonMain/A.kt", line: 4, category: "const val", snippet: "const val X = 1" }],
    });
    assert.match(out, /Hot files \(1\):/);
    assert.match(out, /Counts per category \(1 total\):/);
    assert.match(out, /const val: 1/);
    assert.match(out, /Decision candidates \(1\):/);
    assert.match(out, /a\/src\/commonMain\/A\.kt:4 \[const val\] const val X = 1/);
  });
});

describe("decision-surface CLI", () => {
  it("exits 0 against a clean temporary repo with an empty report", () => {
    const repo = fs.mkdtempSync(path.join(os.tmpdir(), "decision-surface-"));
    try {
      const git = (...args) => spawnSync("git", ["-c", "user.name=t", "-c", "user.email=t@example.com", ...args], { cwd: repo });
      git("init", "-q");
      fs.writeFileSync(path.join(repo, "README.md"), "x\n");
      git("add", ".");
      git("-c", "commit.gpgsign=false", "commit", "-q", "-m", "init");

      const res = spawnSync(process.execPath, [SCRIPT, "--root", repo, "--base", "HEAD"], { encoding: "utf8" });

      assert.equal(res.status, 0);
      assert.match(res.stdout, /Hot files \(0\):/);
      assert.match(res.stdout, /Counts per category \(0 total\):/);
      assert.match(res.stdout, /Decision candidates \(0\):/);
    } finally {
      fs.rmSync(repo, { recursive: true, force: true });
    }
  });
});
