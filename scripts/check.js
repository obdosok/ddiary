#!/usr/bin/env node
"use strict";

/**
 * Unified deterministic verification entrypoint for ddiary.
 * Full mode (default; pre-push and CI):
 *   1. UTF-8 BOM and encoding checks and Kotlin file-length limit of tracked files (a BOM makes some tooling skip a file silently)
 *   2. Secret scan of staged changes and working tree diff (gitleaks)
 *   3. Agent hook and harness script regression tests (node:test)
 *   4. Docs consistency check (scripts/docs-check.js)
 *   5. Module graph check, SQLDelight migration check, Kotlin static analysis, KMP JVM tests, Android library unit tests (testDebugUnitTest), and the Android artifacts (:core:data AAR, :ui-core AAR, :ui-full AAR, :app-store APK, :app-full APK) in one Gradle invocation
 * Docs-only mode (--skip-gradle; pre-push of a push that changes no Gradle module):
 *   the same steps as full mode without the Gradle invocation; CI always runs full mode
 * --skip-script-tests (pre-push when no scripts/, .githooks/ or .agents/ file changed) leaves out the
 *   script tests; CI always runs them
 * Affected mode (--affected-tests=<tasks>; pre-push, D165): the same steps, but Gradle runs only the
 *   module graph, SQLDelight migration, detekt and :arch-test checks plus the given test tasks
 *   (touched modules and their dependents) and no Android artifacts; CI always runs full mode
 * Fast mode (--fast; pre-commit):
 *   1. UTF-8 BOM and encoding checks and Kotlin file-length limit of tracked files
 *   2. Secret scan of staged changes (gitleaks --staged)
 *   3. Agent hook and harness script tests only when scripts/ or .githooks/ are staged
 *   4. Docs consistency check (scripts/docs-check.js)
 */

const fs = require("node:fs");
const path = require("node:path");
const { spawnSync } = require("node:child_process");
const { formatStagedSizeWarning } = require("./pr-size");
const { cleanGitEnv } = require("./pre-push");
const { touchesScriptTests } = require("./affected-modules");
const { runInSlot } = require("./build-slot");

const ROOT = path.resolve(__dirname, "..");
const MAX_FAILURE_LINES = 25;
const REQUIRED_ANDROID_PLATFORM = "android-36";
const GITLEAKS_COMMON_ARGS = ["git", "--pre-commit", "--redact", "--no-banner", "--no-color", "-v"];
const SCRIPT_TEST_FILES = [
  path.join(".agents", "hooks", "check-destructive-command.test.js"),
  path.join("scripts", "check.test.js"),
  path.join("scripts", "pre-push.test.js"),
  path.join("scripts", "pr-size.test.js"),
  path.join("scripts", "docs-check.test.js"),
  path.join("scripts", "arch-map.test.js"),
  path.join("scripts", "agent-run.test.js"),
  path.join("scripts", "pre-review.test.js"),
  path.join("scripts", "affected-modules.test.js"),
  path.join("scripts", "build-slot.test.js"),
];
const BOM_BYTES = [0xef, 0xbb, 0xbf];
const BINARY_EXTENSIONS = new Set([".jar", ".db", ".png", ".webp", ".zip", ".aar", ".apk", ".jks", ".keystore"]);
const KOTLIN_MAX_LINES = { main: 500, test: 800 };

const AFFECTED_TESTS_PREFIX = "--affected-tests=";
const AFFECTED_BASE_TASKS = ["checkModuleDependencies", "verifySqlDelightMigration", "detektAll", ":arch-test:jvmTest"];

function parseArgs(argv) {
  const affectedArg = argv.find((arg) => arg.startsWith(AFFECTED_TESTS_PREFIX));
  return {
    fast: argv.includes("--fast"),
    skipGradle: argv.includes("--skip-gradle"),
    skipScriptTests: argv.includes("--skip-script-tests"),
    affectedTests: affectedArg === undefined
      ? null
      : affectedArg.slice(AFFECTED_TESTS_PREFIX.length).split(",").filter(Boolean),
  };
}

function isCiEnv(env) {
  return Boolean(env && env.CI && env.CI !== "0" && env.CI !== "false");
}

function buildGradleArgs(env = process.env, affectedTests = null) {
  const isCi = isCiEnv(env);
  if (affectedTests && !isCi) {
    return [...new Set([...AFFECTED_BASE_TASKS, ...affectedTests])];
  }
  return isCi
    ? [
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
        // Coverage report only, no threshold (D220); CI uploads the HTML reports.
        "coverageReport",
        "--no-daemon",
        // CI retries after a transient download failure set this: Gradle otherwise reuses the
        // failed resolution it cached on the same runner and fails again in seconds (T02.40).
        ...(env.DDIARY_GRADLE_REFRESH === "1" ? ["--refresh-dependencies"] : []),
      ]
    : [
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
}

function readSdkDirFromLocalProperties(file, fs) {
  if (typeof fs.readFileSync !== "function" || !fs.existsSync(file)) {
    return null;
  }
  const line = fs
    .readFileSync(file, "utf8")
    .split(/\r?\n/)
    .map((entry) => entry.trim())
    .find((entry) => entry.startsWith("sdk.dir="));
  if (!line) {
    return null;
  }
  return line.slice("sdk.dir=".length).replace(/\\(.)/g, "$1");
}

function resolveAndroidSdk({ env = process.env, platform = process.platform, fs = require("node:fs"), root = ROOT } = {}) {
  const candidates = [];
  if (env.ANDROID_HOME) candidates.push(env.ANDROID_HOME);
  if (env.ANDROID_SDK_ROOT) candidates.push(env.ANDROID_SDK_ROOT);
  candidates.push(readSdkDirFromLocalProperties(path.join(root, "local.properties"), fs));
  if (platform === "win32") {
    if (env.LOCALAPPDATA) candidates.push(path.join(env.LOCALAPPDATA, "Android", "Sdk"));
  } else if (platform === "darwin") {
    candidates.push(path.join(env.HOME || "", "Library", "Android", "sdk"));
  } else {
    candidates.push(path.join(env.HOME || "", "Android", "Sdk"));
  }
  return (
    candidates.find(
      (candidate) =>
        Boolean(candidate) &&
        fs.existsSync(candidate) &&
        fs.existsSync(path.join(candidate, "platforms", REQUIRED_ANDROID_PLATFORM)),
    ) || null
  );
}

function requireAndroidSdk(options = {}) {
  const sdk = resolveAndroidSdk(options);
  if (sdk) {
    return sdk;
  }
  console.error(
    "FAIL [Android SDK]: no Android SDK with platform " +
      `${REQUIRED_ANDROID_PLATFORM} was found. The APK step (:app-store:assembleDebug, :app-full:assembleDebug) is never skipped.\n` +
      "Set ANDROID_HOME, or add sdk.dir=<path> to the (untracked) local.properties.\n" +
      "Defaults: Windows %LOCALAPPDATA%\\Android\\Sdk; macOS ~/Library/Android/sdk; Linux ~/Android/Sdk.",
  );
  process.exit(1);
}

function shouldRunScriptTests(stagedFiles) {
  return touchesScriptTests(stagedFiles);
}

function getTrackedFiles(root = ROOT) {
  const res = spawnSync("git", ["ls-files"], { cwd: root, encoding: "utf8", stdio: ["ignore", "pipe", "pipe"] });
  if (res.status !== 0) {
    throw new Error(`git ls-files failed: ${(res.stderr || res.stdout || "").trim()}`);
  }
  return (res.stdout || "")
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter(Boolean);
}

function readFirstBytes(filePath, length) {
  const fd = fs.openSync(filePath, "r");
  try {
    const buffer = Buffer.alloc(length);
    const read = fs.readSync(fd, buffer, 0, length, 0);
    return buffer.subarray(0, read);
  } finally {
    fs.closeSync(fd);
  }
}

function findBomFiles({ root = ROOT, files = [], readFirst = readFirstBytes } = {}) {
  return files.filter((file) => {
    if (BINARY_EXTENSIONS.has(path.extname(file).toLowerCase())) {
      return false;
    }
    let bytes;
    try {
      bytes = readFirst(path.resolve(root, file), BOM_BYTES.length);
    } catch {
      return false;
    }
    return bytes.length >= BOM_BYTES.length && BOM_BYTES.every((byte, index) => bytes[index] === byte);
  });
}

/** Tracked text files whose bytes are not valid UTF-8 (a Latin-1 "§" or "·" slips past the BOM check). */
function findInvalidUtf8Files({ root = ROOT, files = [], readAll = fs.readFileSync } = {}) {
  const decoder = new TextDecoder("utf-8", { fatal: true });
  return files.filter((file) => {
    if (BINARY_EXTENSIONS.has(path.extname(file).toLowerCase())) {
      return false;
    }
    let bytes;
    try {
      bytes = readAll(path.resolve(root, file));
    } catch {
      return false;
    }
    try {
      decoder.decode(bytes);
      return false;
    } catch {
      return true;
    }
  });
}

function runUtf8Check(options = {}) {
  const invalid = findInvalidUtf8Files({ root: ROOT, files: getTrackedFiles(ROOT), ...options });
  process.stdout.write("==> UTF-8 encoding check (tracked files) ... ");
  if (invalid.length === 0) {
    console.log("OK");
    return;
  }
  console.log("FAIL");
  console.error(
    "FAIL [UTF-8 encoding]: tracked text files must be valid UTF-8 (D224); re-save them as UTF-8:\n" +
      invalid.map((file) => ` - ${file}`).join("\n"),
  );
  process.exit(1);
}

function runBomCheck(options = {}) {
  let bomFiles;
  try {
    bomFiles = findBomFiles({ root: ROOT, files: getTrackedFiles(ROOT), ...options });
  } catch (error) {
    console.log("==> UTF-8 BOM check (tracked files) ... FAIL");
    console.error(`FAIL [UTF-8 BOM]: cannot enumerate tracked files: ${error.message}`);
    process.exit(1);
  }
  process.stdout.write("==> UTF-8 BOM check (tracked files) ... ");
  if (bomFiles.length === 0) {
    console.log("OK");
    return;
  }
  console.log("FAIL");
  console.error(
    "FAIL [UTF-8 BOM]: tracked files must not start with a UTF-8 BOM (BOM-prefixed sources are skipped by some tooling):\n" +
      bomFiles.map((file) => ` - ${file}`).join("\n"),
  );
  process.exit(1);
}

function kotlinSourceKind(file) {
  const normalized = file.replace(/\\/g, "/");
  if (!normalized.endsWith(".kt") || /(^|\/)build\//.test(normalized)) {
    return null;
  }
  const sourceSet = normalized.match(/(?:^|\/)src\/([^/]+)\//);
  return sourceSet && /test/i.test(sourceSet[1]) ? "test" : "main";
}

function countLines(text) {
  if (text.length === 0) {
    return 0;
  }
  const lines = text.split(/\r?\n/);
  return lines[lines.length - 1] === "" ? lines.length - 1 : lines.length;
}

function findLongKotlinFiles({ root = ROOT, files = [], readText = (file) => fs.readFileSync(file, "utf8") } = {}) {
  const tooLong = [];
  for (const file of files) {
    const kind = kotlinSourceKind(file);
    if (!kind) {
      continue;
    }
    let text;
    try {
      text = readText(path.resolve(root, file));
    } catch {
      // A tracked file deleted in the working tree has no length to check.
      continue;
    }
    const lines = countLines(text);
    if (lines > KOTLIN_MAX_LINES[kind]) {
      tooLong.push({ file, kind, lines, limit: KOTLIN_MAX_LINES[kind] });
    }
  }
  return tooLong;
}

function runKotlinFileLengthCheck(options = {}) {
  let tooLong;
  try {
    tooLong = findLongKotlinFiles({ root: ROOT, files: getTrackedFiles(ROOT), ...options });
  } catch (error) {
    console.log("==> Kotlin file-length limit (tracked files) ... FAIL");
    console.error(`FAIL [Kotlin file length]: cannot enumerate tracked files: ${error.message}`);
    process.exit(1);
  }
  process.stdout.write("==> Kotlin file-length limit (tracked files) ... ");
  if (tooLong.length === 0) {
    console.log("OK");
    return;
  }
  console.log("FAIL");
  console.error(
    `FAIL [Kotlin file length]: split these files by responsibility (limit ${KOTLIN_MAX_LINES.main} lines in main, ` +
      `${KOTLIN_MAX_LINES.test} in test source sets; never compress formatting to fit):\n` +
      tooLong.map(({ file, kind, lines, limit }) => ` - ${file}: ${lines} lines (${kind} limit ${limit})`).join("\n"),
  );
  process.exit(1);
}

function buildCheckPlan({
  fast,
  skipGradle = false,
  skipScriptTests = false,
  affectedTests = null,
  env = process.env,
  stagedFiles = [],
  gitleaksBin,
  nodeBin,
  gradlewBin,
}) {
  const steps = [
    {
      label: "Secret scan (staged changes)",
      cmd: gitleaksBin,
      args: [...GITLEAKS_COMMON_ARGS, "--staged"],
    },
  ];

  if (!fast) {
    steps.push({
      label: "Secret scan (working tree diff)",
      cmd: gitleaksBin,
      args: [...GITLEAKS_COMMON_ARGS],
    });
  }

  if (fast ? shouldRunScriptTests(stagedFiles) : !skipScriptTests || isCiEnv(env)) {
    steps.push({
      label: "Agent hook and script tests",
      cmd: nodeBin,
      args: ["--test", ...SCRIPT_TEST_FILES],
      // Script tests create throwaway repositories; git exports GIT_DIR/GIT_INDEX_FILE to hooks,
      // which would redirect those temp-repo commands into this worktree.
      cleanGitEnv: true,
    });
  }

  steps.push({
    label: "Docs consistency check",
    cmd: nodeBin,
    args: [path.join("scripts", "docs-check.js")],
  });

  if (!fast && !skipGradle) {
    const affected = Boolean(affectedTests) && !isCiEnv(env);
    steps.push({
      label: affected
        ? "Module graph check, SQLDelight migration check, detekt, :arch-test, and the affected modules' tests (pre-push; CI runs the full check)"
        : "Module graph check, SQLDelight migration check, Kotlin static analysis (detekt), KMP JVM tests, Android unit tests, :core:data AAR, :ui-core AAR, :ui-full AAR, :app-store debug APK, and :app-full debug APK",
      cmd: gradlewBin,
      args: buildGradleArgs(env, affectedTests),
      useJavaEnv: true,
      inSlot: true,
    });
  }

  return steps;
}

function getStagedFiles() {
  const res = spawnSync("git", ["diff", "--cached", "--name-only"], {
    cwd: ROOT,
    encoding: "utf8",
    stdio: ["ignore", "pipe", "ignore"],
  });
  if (res.status !== 0) {
    return [];
  }
  return (res.stdout || "")
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0);
}

function getStagedNumstat() {
  const res = spawnSync("git", ["diff", "--cached", "--numstat"], {
    cwd: ROOT,
    encoding: "utf8",
    stdio: ["ignore", "pipe", "ignore"],
  });
  if (res.status !== 0) {
    return "";
  }
  return res.stdout || "";
}

function getStagedSizeWarning(numstatOutput) {
  return formatStagedSizeWarning(numstatOutput);
}

function checkHooksPath() {
  const res = spawnSync("git", ["config", "--get", "core.hooksPath"], {
    cwd: ROOT,
    encoding: "utf8",
    stdio: ["ignore", "pipe", "ignore"],
  });
  const current = (res.stdout || "").trim();
  if (current !== ".githooks") {
    console.warn(
      `WARN: git core.hooksPath is ${current ? `"${current}"` : "not set"} (expected ".githooks"). ` +
        `Run: git config core.hooksPath .githooks`
    );
  }
}

function resolveGitleaks() {
  const probe = spawnSync("gitleaks", ["version"], { stdio: "ignore" });
  if (probe.status === 0) {
    return "gitleaks";
  }

  if (process.platform === "win32" && process.env.LOCALAPPDATA) {
    const wingetRoot = path.join(process.env.LOCALAPPDATA, "Microsoft", "WinGet");
    const linkCandidate = path.join(wingetRoot, "Links", "gitleaks.exe");
    if (fs.existsSync(linkCandidate)) {
      return linkCandidate;
    }

    const packagesDir = path.join(wingetRoot, "Packages");
    if (fs.existsSync(packagesDir)) {
      for (const entry of fs.readdirSync(packagesDir)) {
        if (entry.startsWith("Gitleaks.Gitleaks_")) {
          const bin = path.join(packagesDir, entry, "gitleaks.exe");
          if (fs.existsSync(bin)) {
            return bin;
          }
        }
      }
    }
  }

  return null;
}

function resolveJavaHome() {
  if (process.env.JAVA_HOME && fs.existsSync(process.env.JAVA_HOME)) {
    return process.env.JAVA_HOME;
  }

  const probe = spawnSync("java", ["-version"], { stdio: "ignore" });
  if (probe.status === 0) {
    return null;
  }

  const candidates =
    process.platform === "win32"
      ? [
          "C:\\Program Files\\Android\\Android Studio\\jbr",
          path.join(process.env.LOCALAPPDATA || "", "Programs", "Android Studio", "jbr"),
        ]
      : process.platform === "darwin"
        ? ["/Applications/Android Studio.app/Contents/jbr/Contents/Home"]
        : ["/opt/android-studio/jbr", "/usr/local/android-studio/jbr"];

  for (const dir of candidates) {
    const javaBin = path.join(dir, "bin", process.platform === "win32" ? "java.exe" : "java");
    if (dir && fs.existsSync(javaBin)) {
      return dir;
    }
  }

  return null;
}

// A failing node:test case prints its "not ok" line far above the summary, so the tail alone hid
// which test failed when one flaked (EP03); its line and error block are printed first.
function formatTail(stdout, stderr) {
  const combined = `${stdout || ""}\n${stderr || ""}`
    .split(/\r?\n/)
    .map((line) => line.trimEnd())
    .filter((line) => line.length > 0);
  const failures = [];
  combined.forEach((line, index) => {
    if (/^\s*not ok\b/.test(line)) {
      failures.push(...combined.slice(index, index + MAX_FAILURE_LINES));
    }
  });
  return [...failures, ...combined.slice(-MAX_FAILURE_LINES)].join("\n");
}

function runStep(label, cmd, args, env = process.env, { inSlot = false } = {}) {
  process.stdout.write(`==> ${label} ... `);
  // Gradle steps wait for a machine-wide build slot (D216); runInSlot skips it on CI.
  const run = inSlot ? (c, a, o) => runInSlot(c, a, o, { env }) : spawnSync;
  const res = run(cmd, args, {
    cwd: ROOT,
    env,
    encoding: "utf8",
    stdio: ["ignore", "pipe", "pipe"],
    shell: process.platform === "win32" && /\.(bat|cmd)$/i.test(cmd),
  });

  if (res.error) {
    console.log("FAIL");
    console.error(`Failed to start "${cmd}": ${res.error.message}`);
    process.exit(1);
  }

  if (res.status !== 0) {
    console.log(`FAIL (exit ${res.status})`);
    const tail = formatTail(res.stdout, res.stderr);
    if (tail) {
      console.error(tail);
    }
    process.exit(res.status || 1);
  }

  console.log("OK");
  const warnLines = (res.stderr || "")
    .split(/\r?\n/)
    .map((line) => line.trimEnd())
    .filter((line) => line.startsWith("WARN:"));
  for (const line of warnLines) {
    console.warn(line);
  }
  for (const line of coverageLines(res.stdout)) {
    console.log(line);
  }
}

/** Pairs each Kover print task with its "line coverage" result line (D220): "Coverage :module 98.3%". */
function coverageLines(stdout) {
  const result = [];
  let module = null;
  for (const line of (stdout || "").split(/\r?\n/)) {
    const task = line.match(/^> Task (:\S+):koverPrintCoverage/);
    if (task) {
      module = task[1];
      continue;
    }
    const value = line.match(/line coverage: ([\d.]+)%/);
    if (value && module) {
      result.push(`Coverage ${module} ${Number(value[1]).toFixed(1)}%`);
      module = null;
    }
  }
  return result;
}

function resolveStepEnv(step, env = process.env) {
  return step.cleanGitEnv ? cleanGitEnv(env) : env;
}

function main(argv = process.argv.slice(2)) {
  checkHooksPath();

  const { fast, skipGradle, skipScriptTests, affectedTests } = parseArgs(argv);
  const gitleaks = resolveGitleaks();
  if (!gitleaks) {
    console.error(
      "FAIL [Secret scan (gitleaks)]: gitleaks is not installed or not on PATH.\n" +
        "Install it and re-run:\n" +
        "  Windows: winget install Gitleaks.Gitleaks\n" +
        "  macOS:   brew install gitleaks"
    );
    process.exit(1);
  }

  const stagedFiles = fast ? getStagedFiles() : [];
  runBomCheck();
  runUtf8Check();
  runKotlinFileLengthCheck();
  const gradlewBin = process.platform === "win32" ? path.join(ROOT, "gradlew.bat") : "./gradlew";
  const steps = buildCheckPlan({
    fast,
    skipGradle,
    skipScriptTests,
    affectedTests,
    env: process.env,
    stagedFiles,
    gitleaksBin: gitleaks,
    nodeBin: process.execPath,
    gradlewBin,
  });

  const runGradle = !fast && !skipGradle;
  const androidSdk = runGradle ? requireAndroidSdk() : null;
  const javaHome = runGradle ? resolveJavaHome() : null;
  const javaEnv = {
    ...process.env,
    ...(javaHome ? { JAVA_HOME: javaHome } : {}),
    ...(androidSdk ? { ANDROID_HOME: androidSdk, ANDROID_SDK_ROOT: androidSdk } : {}),
  };

  if (skipGradle && !fast) {
    console.log(
      "==> Gradle step skipped: no changed file in this push belongs to a Gradle module " +
        "(pre-push; CI still runs the full check).",
    );
  }

  for (const step of steps) {
    runStep(step.label, step.cmd, step.args, resolveStepEnv(step, step.useJavaEnv ? javaEnv : process.env), {
      inSlot: Boolean(step.inSlot),
    });
  }

  if (fast) {
    const sizeWarning = getStagedSizeWarning(getStagedNumstat());
    if (sizeWarning) {
      console.warn(sizeWarning);
    }
  }

  console.log(fast ? "\nFast checks passed." : "\nAll checks passed.");
}

module.exports = {
  SCRIPT_TEST_FILES,
  parseArgs,
  buildGradleArgs,
  findBomFiles,
  findInvalidUtf8Files,
  findLongKotlinFiles,
  kotlinSourceKind,
  getTrackedFiles,
  runBomCheck,
  resolveAndroidSdk,
  resolveStepEnv,
  shouldRunScriptTests,
  buildCheckPlan,
  getStagedSizeWarning,
  formatTail,
  coverageLines,
};

if (require.main === module) {
  main();
}
