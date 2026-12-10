"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const {
  isKotlinMainFile,
  isDataOrResourceFile,
  analyzeDiff,
  formatDecisionSurface,
} = require("./decision-surface");

const SCRIPT = path.join(__dirname, "decision-surface.js");

describe("file classifiers", () => {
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
});

describe("analyzeDiff (per-declaration reporting)", () => {
  it("reports once per declaration, collapses multi-line literals in a function, and ignores error/validation messages", () => {
    const sampleDiff = [
      "diff --git a/meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt b/meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt",
      "--- /dev/null",
      "+++ b/meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt",
      "@@ -0,0 +1,22 @@",
      "+package com.ddiary",
      "+const val MAX_CARBS_G = 500.0",
      "+class MealEstimator {",
      "+    private class HiddenHelper",
      "+    val timeoutMs = 15_000L",
      "+    val allowedUnits = listOf(\"g\", \"ml\", \"cup\")",
      "+    fun validate(x: Int) {",
      "+        require(x > 0) { \"Input value must be strictly positive and within bounds\" }",
      "+        check(x < 100) { \"Input value exceeded the configured upper validation bound\" }",
      "+        if (x == 99) error(\"Unexpected sentinel value encountered during meal validation\")",
      "+        if (x == 98) throw IllegalStateException(\"Transport failure communicating with external provider\")",
      "+    }",
      "+    fun buildPrompt(): String {",
      "+        var attempt = 0",
      "+        return \"You are a nutrition estimation assistant for a personal food diary. \" +",
      "+            \"Return strictly valid JSON with accurate non-negative macronutrients. \" +",
      "+            \"Never suggest insulin doses, bolus calculations, or clinical advice.\"",
      "+    }",
      "+}",
      "diff --git a/meal-ai/src/commonMain/resources/foods.json b/meal-ai/src/commonMain/resources/foods.json",
      "--- /dev/null",
      "+++ b/meal-ai/src/commonMain/resources/foods.json",
      "@@ -0,0 +1,2 @@",
      "+[{\"name\": \"egg\", \"source\": \"USDA\"}]",
      "diff --git a/meal-ai/src/test/kotlin/com/ddiary/EstimatorTest.kt b/meal-ai/src/test/kotlin/com/ddiary/EstimatorTest.kt",
      "--- /dev/null",
      "+++ b/meal-ai/src/test/kotlin/com/ddiary/EstimatorTest.kt",
      "@@ -0,0 +1,2 @@",
      "+const val IGNORED_IN_TEST = 999",
    ].join("\n");

    const { hotFiles, categoryCounts, candidates } = analyzeDiff(sampleDiff);

    assert.equal(hotFiles.length, 2);
    assert.equal(hotFiles[0].file, "meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt");
    assert.equal(hotFiles[1].file, "meal-ai/src/commonMain/resources/foods.json");

    // Expected exactly 6 candidates:
    // 1. const val MAX_CARBS_G
    // 2. public type MealEstimator
    // 3. numeric property initializer timeoutMs
    // 4. collection literal allowedUnits
    // 5. string literal (40+ chars) on fun buildPrompt() (1 candidate, NOT 3; var attempt = 0 ignored)
    // 6. data/resource file foods.json
    // validate() must emit 0 candidates because all strings are in require/check/error/Exception!
    assert.equal(candidates.length, 6, `Unexpected candidates: ${JSON.stringify(candidates, null, 2)}`);
    assert.equal(categoryCounts["const val"], 1);
    assert.equal(categoryCounts["public type"], 1);
    assert.equal(categoryCounts["numeric property initializer"], 1);
    assert.equal(categoryCounts["collection literal"], 1);
    assert.equal(categoryCounts["string literal (40+ chars)"], 1);
    assert.equal(categoryCounts["data/resource file"], 1);

    const promptCand = candidates.find((c) => c.category === "string literal (40+ chars)");
    assert.equal(promptCand.line, 13);
    assert.match(promptCand.snippet, /fun buildPrompt/);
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
  it("exits 0 against HEAD with empty report", () => {
    const res = spawnSync(process.execPath, [SCRIPT, "--base", "HEAD"], { encoding: "utf8" });
    assert.equal(res.status, 0);
    assert.match(res.stdout, /Hot files \(0\):/);
    assert.match(res.stdout, /Counts per category \(0 total\):/);
    assert.match(res.stdout, /Decision candidates \(0\):/);
  });
});
