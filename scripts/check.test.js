"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");

const {
  SCRIPT_TEST_FILES,
  parseArgs,
  buildGradleArgs,
  shouldRunScriptTests,
  buildCheckPlan,
  getStagedSizeWarning,
} = require("./check");

describe("parseArgs", () => {
  it("defaults to full mode", () => {
    assert.deepEqual(parseArgs([]), { fast: false });
  });

  it("enables fast mode when --fast is passed", () => {
    assert.deepEqual(parseArgs(["--fast"]), { fast: true });
  });
});

describe("buildGradleArgs", () => {
  it("runs checkModuleDependencies, detektAll, and jvmTest in a single invocation without --no-daemon locally", () => {
    assert.deepEqual(buildGradleArgs({}), ["checkModuleDependencies", "detektAll", "jvmTest"]);
    assert.deepEqual(buildGradleArgs({ CI: "" }), ["checkModuleDependencies", "detektAll", "jvmTest"]);
    assert.deepEqual(buildGradleArgs({ CI: "false" }), ["checkModuleDependencies", "detektAll", "jvmTest"]);
  });

  it("adds --no-daemon when CI is set", () => {
    assert.deepEqual(buildGradleArgs({ CI: "true" }), ["checkModuleDependencies", "detektAll", "jvmTest", "--no-daemon"]);
    assert.deepEqual(buildGradleArgs({ CI: "1" }), ["checkModuleDependencies", "detektAll", "jvmTest", "--no-daemon"]);
  });
});

describe("shouldRunScriptTests", () => {
  it("returns false when no scripts/ or .githooks/ files are staged", () => {
    assert.equal(shouldRunScriptTests([]), false);
    assert.equal(shouldRunScriptTests(["README.md", "core/domain/src/Foo.kt"]), false);
  });

  it("returns true when a file under scripts/ is staged", () => {
    assert.equal(shouldRunScriptTests(["README.md", "scripts/check.js"]), true);
    assert.equal(shouldRunScriptTests(["scripts\\docs-check.js"]), true);
  });

  it("returns true when a file under .githooks/ is staged", () => {
    assert.equal(shouldRunScriptTests([".githooks/pre-commit"]), true);
    assert.equal(shouldRunScriptTests([".githooks/pre-push"]), true);
  });
});

describe("buildCheckPlan", () => {
  const baseOpts = {
    gitleaksBin: "gitleaks",
    nodeBin: "node",
    gradlewBin: "./gradlew",
  };

  it("includes all checks in full mode with a single combined Gradle invocation, decision-surface, and instruction-budget reports", () => {
    const steps = buildCheckPlan({ ...baseOpts, fast: false, env: {}, stagedFiles: [] });

    assert.equal(steps.length, 7);
    assert.ok(steps[0].args.includes("--staged"));
    assert.ok(!steps[1].args.includes("--staged"));
    assert.equal(steps[2].cmd, "node");
    assert.ok(steps[2].args.includes(path.join("scripts", "check.test.js")));
    assert.ok(steps[2].args.includes(path.join("scripts", "pre-push.test.js")));
    assert.ok(steps[2].args.includes(path.join("scripts", "arch-map.test.js")));
    assert.ok(steps[2].args.includes(path.join("scripts", "decision-surface.test.js")));
    assert.ok(steps[2].args.includes(path.join("scripts", "instruction-budget.test.js")));
    assert.equal(steps[3].cmd, "node");
    assert.deepEqual(steps[3].args, [path.join("scripts", "docs-check.js")]);
    assert.equal(steps[4].cmd, "./gradlew");
    assert.deepEqual(steps[4].args, ["checkModuleDependencies", "detektAll", "jvmTest"]);
    assert.equal(steps[5].cmd, "node");
    assert.deepEqual(steps[5].args, [path.join("scripts", "decision-surface.js")]);
    assert.equal(steps[6].cmd, "node");
    assert.deepEqual(steps[6].args, [path.join("scripts", "instruction-budget.js")]);
  });

  it("passes --no-daemon to Gradle in full mode when CI is set", () => {
    const steps = buildCheckPlan({ ...baseOpts, fast: false, env: { CI: "true" }, stagedFiles: [] });
    const gradleSteps = steps.filter((s) => s.cmd === "./gradlew");

    assert.equal(gradleSteps.length, 1);
    assert.deepEqual(gradleSteps[0].args, ["checkModuleDependencies", "detektAll", "jvmTest", "--no-daemon"]);
  });

  it("runs only staged gitleaks and docs-check in fast mode when no script or hook files are staged", () => {
    const steps = buildCheckPlan({
      ...baseOpts,
      fast: true,
      env: {},
      stagedFiles: ["docs/journal.md", "core/domain/Foo.kt"],
    });

    assert.equal(steps.length, 2);
    assert.equal(steps[0].cmd, "gitleaks");
    assert.ok(steps[0].args.includes("--staged"));
    assert.equal(steps[1].cmd, "node");
    assert.deepEqual(steps[1].args, [path.join("scripts", "docs-check.js")]);
  });

  it("includes script tests in fast mode when scripts/ or .githooks/ are staged", () => {
    const steps = buildCheckPlan({
      ...baseOpts,
      fast: true,
      env: {},
      stagedFiles: [".githooks/pre-push"],
    });

    assert.equal(steps.length, 3);
    assert.equal(steps[0].cmd, "gitleaks");
    assert.equal(steps[1].cmd, "node");
    assert.deepEqual(steps[1].args, ["--test", ...SCRIPT_TEST_FILES]);
    assert.equal(steps[2].cmd, "node");
    assert.deepEqual(steps[2].args, [path.join("scripts", "docs-check.js")]);
  });
});

describe("getStagedSizeWarning", () => {
  it("returns null for small staged diffs and a non-blocking WARN above 400 lines (excluding lockfiles)", () => {
    assert.equal(getStagedSizeWarning("200\t50\tsrc/Main.kt\n500\t0\tgradle/verification-metadata.xml\n"), null);
    const warn = getStagedSizeWarning("350\t80\tsrc/Main.kt\n");
    assert.ok(warn);
    assert.match(warn, /^WARN:/);
    assert.match(warn, /430/);
  });
});
