"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");

const { readModules, testTaskFor, moduleForFile, withDependents, planGradle } = require("./affected-modules");

const ROOT = path.resolve(__dirname, "..");

function module(modulePath, buildText) {
  return { path: modulePath, dir: modulePath.slice(1).split(":").join("/"), buildText };
}

const KMP = 'plugins { kotlin("multiplatform") }';
const MODULES = [
  module(":core:domain", KMP),
  module(":core:data", `${KMP}\nimplementation(project(":core:domain"))`),
  module(":diary", `${KMP}\nimplementation(project(":core:domain"))`),
  module(":ui-core", 'plugins { id("com.android.library") }\nimplementation(project(":diary"))'),
  module(":app-store", 'plugins { id("com.android.application") }\nimplementation(project(":ui-core"))'),
  module(":tools:cli", 'plugins { kotlin("jvm") }\nimplementation(project(":core:domain"))'),
  module(":arch-test", KMP),
];

describe("testTaskFor", () => {
  it("maps KMP modules to jvmTest and Android modules to testDebugUnitTest", () => {
    assert.equal(testTaskFor(MODULES[0]), ":core:domain:jvmTest");
    assert.equal(testTaskFor(MODULES[3]), ":ui-core:testDebugUnitTest");
    assert.equal(testTaskFor(MODULES[4]), ":app-store:testDebugUnitTest");
  });

  it("returns null for a module the full check runs no unit tests for", () => {
    assert.equal(testTaskFor(MODULES[5]), null);
  });
});

describe("moduleForFile", () => {
  it("picks the longest module directory prefix", () => {
    const nested = [module(":llm", KMP), module(":llm:openai-compat", KMP)];
    assert.equal(moduleForFile("llm/openai-compat/src/A.kt", nested).path, ":llm:openai-compat");
    assert.equal(moduleForFile("llm/src/A.kt", nested).path, ":llm");
    assert.equal(moduleForFile("llmx/src/A.kt", nested), null);
  });
});

describe("withDependents", () => {
  it("adds every module that depends on a touched module, transitively", () => {
    assert.deepEqual(
      [...withDependents(new Set([":diary"]), MODULES)].sort(),
      [":app-store", ":diary", ":ui-core"],
    );
  });
});

describe("planGradle", () => {
  it("runs the touched module, its dependents and nothing else", () => {
    assert.deepEqual(planGradle(["diary/src/commonMain/kotlin/A.kt"], MODULES), {
      mode: "affected",
      testTasks: [":diary:jvmTest", ":ui-core:testDebugUnitTest", ":app-store:testDebugUnitTest"],
    });
  });

  it("runs the full check for root Gradle files and the gradle folder", () => {
    for (const file of ["build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradle/libs.versions.toml"]) {
      assert.deepEqual(planGradle(["diary/src/A.kt", file], MODULES), { mode: "full" }, file);
    }
  });

  it("runs the full check when the change set is unknown or empty", () => {
    assert.deepEqual(planGradle(null, MODULES), { mode: "full" });
    assert.deepEqual(planGradle([], MODULES), { mode: "full" });
  });

  it("skips Gradle when no changed file belongs to a module", () => {
    assert.deepEqual(planGradle(["scripts/check.js", "docs/journal.md", ".claude/skills/a.md"], MODULES), {
      mode: "skip",
    });
  });

  it("runs the base checks for the Markdown files Gradle reads", () => {
    assert.deepEqual(planGradle(["docs/architecture.md"], MODULES), { mode: "affected", testTasks: [] });
  });

  it("ignores Markdown inside a module", () => {
    assert.deepEqual(planGradle(["ui-core/AGENTS.md"], MODULES), { mode: "skip" });
  });

  it("accepts Windows path separators", () => {
    assert.deepEqual(planGradle(["core\\domain\\src\\A.kt"], MODULES).mode, "affected");
  });
});

describe("readModules on this repository", () => {
  it("finds the modules and their test tasks", () => {
    const modules = readModules(ROOT);
    const byPath = new Map(modules.map((m) => [m.path, m]));
    assert.equal(testTaskFor(byPath.get(":core:domain")), ":core:domain:jvmTest");
    assert.equal(testTaskFor(byPath.get(":ui-core")), ":ui-core:testDebugUnitTest");
    assert.equal(testTaskFor(byPath.get(":app-full")), ":app-full:testDebugUnitTest");
    const affected = withDependents(new Set([":core:domain"]), modules);
    assert.ok(affected.has(":ui-full"));
    assert.ok(affected.has(":app-full"));
  });
});
