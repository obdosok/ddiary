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
  it("matches Kotlin main source sets and excludes test source sets", () => {
    assert.equal(isKotlinMainFile("meal-ai/src/commonMain/kotlin/com/ddiary/Foo.kt"), true);
    assert.equal(isKotlinMainFile("app-store/src/androidMain/kotlin/com/ddiary/Bar.kt"), true);
    assert.equal(isKotlinMainFile("meal-ai/src/commonTest/kotlin/com/ddiary/FooTest.kt"), false);
    assert.equal(isKotlinMainFile("arch-test/src/jvmTest/kotlin/com/ddiary/ArchTest.kt"), false);
  });

  it("matches main resources and data files and excludes test resources", () => {
    assert.equal(isDataOrResourceFile("meal-ai/src/commonMain/resources/foods.json"), true);
    assert.equal(isDataOrResourceFile("core/data/src/commonMain/data/units.json"), true);
    assert.equal(isDataOrResourceFile("meal-ai/src/commonTest/resources/fixture.json"), false);
  });
});

describe("analyzeDiff", () => {
  it("detects const vals, numeric property initializers, 40+ char strings, collection literals, public types, and resource files", () => {
    const sampleDiff = [
      "diff --git a/meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt b/meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt",
      "--- /dev/null",
      "+++ b/meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt",
      "@@ -0,0 +1,11 @@",
      "+package com.ddiary",
      "+const val MAX_CARBS_G = 500.0",
      "+class MealEstimator {",
      "+    private class HiddenHelper",
      "+    val timeoutMs = 15_000L",
      "+    val prompt = \"You are a nutrition assistant estimating meal macros from photos.\"",
      "+    val allowedUnits = listOf(\"g\", \"ml\", \"cup\")",
      "+}",
      "diff --git a/meal-ai/src/commonMain/resources/foods.json b/meal-ai/src/commonMain/resources/foods.json",
      "--- /dev/null",
      "+++ b/meal-ai/src/commonMain/resources/foods.json",
      "@@ -0,0 +1,2 @@",
      "+[{\"name\": \"egg\", \"source\": \"USDA\"}]",
      "diff --git a/meal-ai/src/commonTest/kotlin/com/ddiary/EstimatorTest.kt b/meal-ai/src/commonTest/kotlin/com/ddiary/EstimatorTest.kt",
      "--- /dev/null",
      "+++ b/meal-ai/src/commonTest/kotlin/com/ddiary/EstimatorTest.kt",
      "@@ -0,0 +1,2 @@",
      "+const val IGNORED_IN_TEST = 999",
    ].join("\n");

    const { hotFiles, candidates } = analyzeDiff(sampleDiff);

    assert.equal(hotFiles.length, 2);
    assert.equal(hotFiles[0].file, "meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt");
    assert.equal(hotFiles[1].file, "meal-ai/src/commonMain/resources/foods.json");

    const categories = candidates.map((c) => `${c.file}:${c.line}:${c.category}`);
    assert.ok(categories.includes("meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt:2:const val"));
    assert.ok(categories.includes("meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt:3:public type"));
    assert.ok(!categories.some((c) => c.includes(":4:public type")), "private class must not be reported as public type");
    assert.ok(categories.includes("meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt:5:numeric property initializer"));
    assert.ok(categories.includes("meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt:6:string literal (40+ chars)"));
    assert.ok(categories.includes("meal-ai/src/commonMain/kotlin/com/ddiary/Estimator.kt:7:collection literal"));
    assert.ok(categories.includes("meal-ai/src/commonMain/resources/foods.json:1:data/resource file"));
    assert.ok(!categories.some((c) => c.includes("EstimatorTest.kt")), "test files must be ignored");
  });

  it("formats Hot files and Decision candidates sections", () => {
    const out = formatDecisionSurface({
      baseRef: "origin/main",
      hotFiles: [{ file: "a/src/commonMain/A.kt", count: 1 }],
      candidates: [{ file: "a/src/commonMain/A.kt", line: 4, category: "const val", snippet: "const val X = 1" }],
    });
    assert.match(out, /Hot files \(1\):/);
    assert.match(out, /Decision candidates \(1\):/);
    assert.match(out, /a\/src\/commonMain\/A\.kt:4 \[const val\] const val X = 1/);
  });
});

describe("decision-surface CLI", () => {
  it("exits 0 against HEAD with empty report", () => {
    const res = spawnSync(process.execPath, [SCRIPT, "--base", "HEAD"], { encoding: "utf8" });
    assert.equal(res.status, 0);
    assert.match(res.stdout, /Hot files \(0\):/);
    assert.match(res.stdout, /Decision candidates \(0\):/);
  });
});
