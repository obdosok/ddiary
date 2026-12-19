"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");

const {
  SCRIPT_TEST_FILES,
  parseArgs,
  buildGradleArgs,
  findBomFiles,
  findInvalidUtf8Files,
  findLongKotlinFiles,
  kotlinSourceKind,
  resolveAndroidSdk,
  resolveStepEnv,
  shouldRunScriptTests,
  buildCheckPlan,
  coverageLines,
  getStagedSizeWarning,
  formatTail,
} = require("./check");

describe("formatTail", () => {
  it("prints a failing node:test case before the summary tail", () => {
    const lines = ["not ok 3 - flaky case", "  error: 'boom'"];
    for (let i = 0; i < 40; i += 1) lines.push(`ok ${i + 10} - passing case`);
    lines.push("# fail 1");
    const tail = formatTail(lines.join("\n"), "");
    assert.ok(tail.startsWith("not ok 3 - flaky case\n  error: 'boom'"), tail);
    assert.ok(tail.endsWith("# fail 1"), tail);
  });

  it("keeps only the tail when nothing reports not ok", () => {
    const lines = Array.from({ length: 40 }, (_, i) => `line ${i}`);
    assert.equal(formatTail(lines.join("\n"), ""), lines.slice(-25).join("\n"));
  });
});

describe("parseArgs", () => {
  it("defaults to full mode", () => {
    assert.deepEqual(parseArgs([]), { fast: false, skipGradle: false, skipScriptTests: false, affectedTests: null });
  });

  it("enables fast mode when --fast is passed", () => {
    assert.deepEqual(parseArgs(["--fast"]), { fast: true, skipGradle: false, skipScriptTests: false, affectedTests: null });
  });

  it("skips Gradle when --skip-gradle is passed", () => {
    assert.deepEqual(parseArgs(["--skip-gradle"]), { fast: false, skipGradle: true, skipScriptTests: false, affectedTests: null });
  });

  it("reads the affected test tasks", () => {
    assert.deepEqual(parseArgs(["--affected-tests=:diary:jvmTest,:ui-core:testDebugUnitTest"]).affectedTests, [
      ":diary:jvmTest",
      ":ui-core:testDebugUnitTest",
    ]);
    assert.deepEqual(parseArgs(["--affected-tests="]).affectedTests, []);
  });
});

describe("buildCheckPlan --skip-script-tests", () => {
  const opts = { fast: false, skipGradle: true, stagedFiles: [], gitleaksBin: "gitleaks", nodeBin: "node", gradlewBin: "./gradlew" };

  it("leaves out the script tests locally", () => {
    const steps = buildCheckPlan({ ...opts, skipScriptTests: true, env: {} });
    assert.ok(!steps.some((step) => step.label === "Agent hook and script tests"));
  });

  it("keeps them on CI", () => {
    const steps = buildCheckPlan({ ...opts, skipScriptTests: true, env: { CI: "true" } });
    assert.ok(steps.some((step) => step.label === "Agent hook and script tests"));
  });
});

describe("buildGradleArgs affected mode", () => {
  it("runs the base checks and the given tests without Android artifacts", () => {
    assert.deepEqual(buildGradleArgs({}, [":diary:jvmTest", ":arch-test:jvmTest"]), [
      "checkModuleDependencies",
      "verifySqlDelightMigration",
      "detektAll",
      ":arch-test:jvmTest",
      ":diary:jvmTest",
    ]);
  });

  it("ignores the affected tests on CI", () => {
    const ci = buildGradleArgs({ CI: "true" }, [":diary:jvmTest"]);
    assert.ok(ci.includes(":app-full:assembleDebug"));
    assert.ok(ci.includes("jvmTest"));
  });
});

describe("buildGradleArgs", () => {
  const tasks = [
    "checkModuleDependencies",
    "verifySqlDelightMigration",
    "detektAll",
    "jvmTest",
    "testDebugUnitTest",
    ":core:data:assemble",
    ":ui-core:assembleDebug",
    ":ui-full:assembleDebug",
    ":app-store:assembleDebug",
    ":app-full:assembleDebug",
  ];

  it("runs all checks and builds the app-store and app-full APKs in a single invocation without --no-daemon locally", () => {
    assert.deepEqual(buildGradleArgs({}), tasks);
    assert.deepEqual(buildGradleArgs({ CI: "" }), tasks);
    assert.deepEqual(buildGradleArgs({ CI: "false" }), tasks);
  });

  it("adds the coverage report and --no-daemon when CI is set", () => {
    assert.deepEqual(buildGradleArgs({ CI: "true" }), [...tasks, "coverageReport", "--no-daemon"]);
    assert.deepEqual(buildGradleArgs({ CI: "1" }), [...tasks, "coverageReport", "--no-daemon"]);
  });

  it("adds --refresh-dependencies on a CI retry after a transient download failure", () => {
    assert.deepEqual(buildGradleArgs({ CI: "true", DDIARY_GRADLE_REFRESH: "1" }), [...tasks, "coverageReport", "--no-daemon", "--refresh-dependencies"]);
    assert.deepEqual(buildGradleArgs({ DDIARY_GRADLE_REFRESH: "1" }), tasks);
  });
});

describe("resolveAndroidSdk", () => {
  function fakeFs(paths, contents = {}) {
    const normalized = new Set(paths.map((entry) => path.normalize(entry)));
    return {
      existsSync: (candidate) => normalized.has(path.normalize(candidate)),
      readFileSync: (candidate) => contents[path.normalize(candidate)] || "",
    };
  }

  function sdkWithPlatform(sdkDir) {
    return [sdkDir, path.join(sdkDir, "platforms", "android-36")];
  }

  it("prefers ANDROID_HOME when it contains the required platform", () => {
    const sdk = path.join("sdk", "android-home");
    const fs = fakeFs(sdkWithPlatform(sdk));

    assert.equal(
      resolveAndroidSdk({ env: { ANDROID_HOME: sdk }, platform: "linux", fs, root: path.join("repo") }),
      sdk,
    );
  });

  it("falls back to the Windows default SDK path when ANDROID_HOME is unset", () => {
    const localAppData = path.join("Users", "me", "AppData", "Local");
    const sdk = path.join(localAppData, "Android", "Sdk");
    const fs = fakeFs(sdkWithPlatform(sdk));

    assert.equal(
      resolveAndroidSdk({ env: { LOCALAPPDATA: localAppData }, platform: "win32", fs, root: path.join("repo") }),
      sdk,
    );
  });

  it("reads an escaped sdk.dir from local.properties", () => {
    const sdk = "C:\\Android\\Sdk";
    const root = path.join("repo");
    const localProperties = path.join(root, "local.properties");
    const fs = fakeFs([...sdkWithPlatform(sdk), localProperties], {
      [path.normalize(localProperties)]: "sdk.dir=C\\:\\\\Android\\\\Sdk\n",
    });

    assert.equal(resolveAndroidSdk({ env: {}, platform: "win32", fs, root }), sdk);
  });

  it("returns null when no candidate contains platforms/android-36", () => {
    const sdk = path.join("sdk", "without-platform");
    const fs = fakeFs([sdk]);

    assert.equal(
      resolveAndroidSdk({ env: { ANDROID_HOME: sdk }, platform: "linux", fs, root: path.join("repo") }),
      null,
    );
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

describe("kotlinSourceKind", () => {
  it("treats every source set named like a test as test code", () => {
    assert.equal(kotlinSourceKind("diary/src/commonTest/kotlin/A.kt"), "test");
    assert.equal(kotlinSourceKind("ui-core/src/androidUnitTest/kotlin/A.kt"), "test");
    assert.equal(kotlinSourceKind("app-store/src/test/kotlin/A.kt"), "test");
  });

  it("treats other source sets as main code", () => {
    assert.equal(kotlinSourceKind("diary/src/commonMain/kotlin/A.kt"), "main");
    assert.equal(kotlinSourceKind("app-store/src/main/kotlin/A.kt"), "main");
  });

  it("ignores generated code and non-Kotlin files", () => {
    assert.equal(kotlinSourceKind("core/data/build/generated/sqldelight/A.kt"), null);
    assert.equal(kotlinSourceKind("build.gradle.kts"), null);
    assert.equal(kotlinSourceKind("docs/spec.md"), null);
  });
});

describe("findLongKotlinFiles", () => {
  const linesOf = (count) => "line\n".repeat(count);
  const readTextFrom = (map) => (filePath) => {
    const name = path.basename(filePath);
    if (!(name in map)) {
      throw new Error("missing");
    }
    return map[name];
  };

  it("accepts files at the limit and names files above it", () => {
    const files = ["m/src/main/kotlin/AtLimit.kt", "m/src/main/kotlin/Long.kt", "m/src/test/kotlin/LongTest.kt", "m/src/test/kotlin/OkTest.kt"];
    const readText = readTextFrom({
      "AtLimit.kt": linesOf(500),
      "Long.kt": linesOf(501),
      "LongTest.kt": linesOf(801),
      "OkTest.kt": linesOf(800),
    });
    assert.deepEqual(findLongKotlinFiles({ root: "/repo", files, readText }), [
      { file: "m/src/main/kotlin/Long.kt", kind: "main", lines: 501, limit: 500 },
      { file: "m/src/test/kotlin/LongTest.kt", kind: "test", lines: 801, limit: 800 },
    ]);
  });

  it("counts a last line without a newline and CRLF endings", () => {
    const readText = readTextFrom({ "A.kt": "x\r\n".repeat(500) + "y" });
    assert.deepEqual(findLongKotlinFiles({ root: "/repo", files: ["m/src/main/kotlin/A.kt"], readText }), [
      { file: "m/src/main/kotlin/A.kt", kind: "main", lines: 501, limit: 500 },
    ]);
  });

  it("skips generated and unreadable files", () => {
    const readText = readTextFrom({ "Gen.kt": linesOf(5000) });
    const files = ["m/build/generated/Gen.kt", "m/src/main/kotlin/Deleted.kt"];
    assert.deepEqual(findLongKotlinFiles({ root: "/repo", files, readText }), []);
  });
});

describe("findBomFiles", () => {
  const readFirstFrom = (map) => (filePath) => {
    const name = path.basename(filePath);
    return Buffer.from(map[name] || [0x70]);
  };

  it("names every tracked file that starts with a UTF-8 BOM", () => {
    const files = ["a.kt", "b.md", "c.js"];
    const readFirst = readFirstFrom({
      "a.kt": [0xef, 0xbb, 0xbf, 0x70],
      "b.md": [0x23],
      "c.js": [0xef, 0xbb, 0xbf, 0x70],
    });

    assert.deepEqual(findBomFiles({ root: path.join("repo"), files, readFirst }), ["a.kt", "c.js"]);
  });

  it("ignores binary artifacts even when their first bytes match", () => {
    const files = ["schema.db", "app.aar", "gradle/wrapper/gradle-wrapper.jar"];
    const readFirst = () => Buffer.from([0xef, 0xbb, 0xbf]);

    assert.deepEqual(findBomFiles({ root: path.join("repo"), files, readFirst }), []);
  });

  it("returns an empty list for BOM-free files and for an empty file list", () => {
    const readFirst = readFirstFrom({});

    assert.deepEqual(findBomFiles({ root: path.join("repo"), files: ["a.kt"], readFirst }), []);
    assert.deepEqual(findBomFiles({ root: path.join("repo"), files: [], readFirst }), []);
  });

  it("skips files that cannot be read instead of crashing", () => {
    const readFirst = () => {
      throw new Error("ENOENT: no such file or directory");
    };

    assert.deepEqual(findBomFiles({ root: path.join("repo"), files: ["deleted.kt"], readFirst }), []);
  });
});

describe("buildCheckPlan", () => {
  const baseOpts = {
    gitleaksBin: "gitleaks",
    nodeBin: "node",
    gradlewBin: "./gradlew",
  };

  it("includes all checks in full mode with a single combined Gradle invocation", () => {
    const steps = buildCheckPlan({ ...baseOpts, fast: false, env: {}, stagedFiles: [] });

    assert.equal(steps.length, 5);
    assert.ok(steps[0].args.includes("--staged"));
    assert.ok(!steps[1].args.includes("--staged"));
    assert.equal(steps[2].cmd, "node");
    assert.ok(steps[2].args.includes(path.join("scripts", "check.test.js")));
    assert.ok(steps[2].args.includes(path.join("scripts", "pre-push.test.js")));
    assert.ok(steps[2].args.includes(path.join("scripts", "arch-map.test.js")));
    assert.equal(steps[3].cmd, "node");
    assert.deepEqual(steps[3].args, [path.join("scripts", "docs-check.js")]);
    assert.equal(steps[4].cmd, "./gradlew");
    assert.equal(steps[4].inSlot, true);
    assert.ok(steps.slice(0, 4).every((step) => !step.inSlot));
    assert.ok(steps[2].args.includes(path.join("scripts", "build-slot.test.js")));
    assert.deepEqual(steps[4].args, [
      "checkModuleDependencies",
      "verifySqlDelightMigration",
      "detektAll",
      "jvmTest",
      "testDebugUnitTest",
      ":core:data:assemble",
      ":ui-core:assembleDebug",
      ":ui-full:assembleDebug",
      ":app-store:assembleDebug",
      ":app-full:assembleDebug",
    ]);
  });

  it("passes --no-daemon to Gradle in full mode when CI is set", () => {
    const steps = buildCheckPlan({ ...baseOpts, fast: false, env: { CI: "true" }, stagedFiles: [] });
    const gradleSteps = steps.filter((s) => s.cmd === "./gradlew");

    assert.equal(gradleSteps.length, 1);
    assert.deepEqual(gradleSteps[0].args, [
      "checkModuleDependencies",
      "verifySqlDelightMigration",
      "detektAll",
      "jvmTest",
      "testDebugUnitTest",
      ":core:data:assemble",
      ":ui-core:assembleDebug",
      ":ui-full:assembleDebug",
      ":app-store:assembleDebug",
      ":app-full:assembleDebug",
      "coverageReport",
      "--no-daemon",
    ]);
  });

  it("runs every step except the Gradle invocation in docs-only mode", () => {
    const steps = buildCheckPlan({ ...baseOpts, fast: false, skipGradle: true, env: {}, stagedFiles: [] });

    assert.equal(steps.length, 4);
    assert.ok(!steps.some((step) => step.cmd === "./gradlew"));
    assert.ok(steps[0].args.includes("--staged"));
    assert.ok(steps[1].args.includes("--redact"));
    assert.ok(steps[2].args.includes(path.join("scripts", "check.test.js")));
    assert.ok(steps[2].args.includes(path.join("scripts", "pre-push.test.js")));
    assert.deepEqual(steps[3].args, [path.join("scripts", "docs-check.js")]);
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

describe("resolveStepEnv", () => {
  it("strips inherited GIT_* variables for steps that create temporary repositories", () => {
    const env = { GIT_DIR: "C:/repo/.git", GIT_INDEX_FILE: "C:/repo/.git/index", PATH: "/bin", HOME: "/home/me" };

    const cleaned = resolveStepEnv({ cleanGitEnv: true }, env);
    assert.equal(cleaned.GIT_DIR, undefined);
    assert.equal(cleaned.GIT_INDEX_FILE, undefined);
    assert.equal(cleaned.PATH, "/bin");
    assert.equal(cleaned.HOME, "/home/me");

    const untouched = resolveStepEnv({}, env);
    assert.equal(untouched.GIT_DIR, "C:/repo/.git");
  });

  it("marks only the script-test step as needing a clean git environment", () => {
    const steps = buildCheckPlan({
      fast: true,
      env: {},
      stagedFiles: ["scripts/pr-size.js"],
      gitleaksBin: "gitleaks",
      nodeBin: "node",
      gradlewBin: "./gradlew",
    });

    assert.equal(steps[1].label, "Agent hook and script tests");
    assert.equal(steps[1].cleanGitEnv, true);
    assert.equal(steps[2].cleanGitEnv, undefined);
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

describe("coverageLines", () => {
  it("pairs each Kover print task with its line coverage", () => {
    const stdout = [
      "> Task :calibration:koverPrintCoverage",
      "application line coverage: 98.3193%",
      "> Task :jvmTest UP-TO-DATE",
      "> Task :cgm-direct:koverPrintCoverageDebug",
      "application line coverage: 90.7197%",
    ].join("\n");
    assert.deepEqual(coverageLines(stdout), ["Coverage :calibration 98.3%", "Coverage :cgm-direct 90.7%"]);
  });

  it("ignores coverage lines without a Kover task and empty output", () => {
    assert.deepEqual(coverageLines("application line coverage: 50%"), []);
    assert.deepEqual(coverageLines(undefined), []);
  });
});

describe("findInvalidUtf8Files", () => {
  const contents = {
    "ok.md": Buffer.from("Section § and dot ·", "utf8"),
    "latin1.md": Buffer.from([0x53, 0x65, 0x63, 0x20, 0xa7]),
    "dot.kt": Buffer.from([0x61, 0x20, 0xb7, 0x20, 0x62]),
    "1.db": Buffer.from([0xff, 0xfe]),
  };
  const readAll = (file) => {
    const key = path.basename(file);
    if (!(key in contents)) throw new Error("ENOENT");
    return contents[key];
  };

  it("reports text files that are not valid UTF-8 and skips binaries", () => {
    const files = ["ok.md", "latin1.md", "dot.kt", "1.db"];
    assert.deepEqual(findInvalidUtf8Files({ root: "repo", files, readAll }), ["latin1.md", "dot.kt"]);
  });

  it("skips files that cannot be read", () => {
    assert.deepEqual(findInvalidUtf8Files({ root: "repo", files: ["deleted.kt"], readAll }), []);
  });
});
