#!/usr/bin/env node
"use strict";

/**
 * Unified deterministic verification entrypoint for ddiary.
 * Runs:
 *   1. Secret scan of staged changes and working tree diff (gitleaks)
 *   2. Agent hook and harness script regression tests (node:test)
 *   3. Docs consistency check (scripts/docs-check.js)
 *   4. Kotlin static analysis across all Kotlin modules (./gradlew detektAll)
 *   5. Kotlin Multiplatform JVM tests across all Gradle modules (./gradlew jvmTest)
 */

const fs = require("node:fs");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const ROOT = path.resolve(__dirname, "..");
const MAX_FAILURE_LINES = 25;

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

function formatTail(stdout, stderr) {
  const combined = `${stdout || ""}\n${stderr || ""}`
    .split(/\r?\n/)
    .map((line) => line.trimEnd())
    .filter((line) => line.length > 0);
  return combined.slice(-MAX_FAILURE_LINES).join("\n");
}

function runStep(label, cmd, args, env = process.env) {
  process.stdout.write(`==> ${label} ... `);
  const res = spawnSync(cmd, args, {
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
}

function main() {
  checkHooksPath();

  // 1. Secret scan (staged changes + working tree diff)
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

  const gitleaksCommon = ["git", "--pre-commit", "--redact", "--no-banner", "--no-color", "-v"];
  runStep("Secret scan (staged changes)", gitleaks, [...gitleaksCommon, "--staged"]);
  runStep("Secret scan (working tree diff)", gitleaks, gitleaksCommon);

  // 2. Agent hook and harness script regression tests
  runStep("Agent hook and script tests", process.execPath, [
    "--test",
    path.join(".agents", "hooks", "check-destructive-command.test.js"),
    path.join("scripts", "pr-size.test.js"),
    path.join("scripts", "docs-check.test.js"),
  ]);

  // 3. Docs consistency check (broken relative links/anchors, ADR status, architecture-without-ADR warning)
  runStep("Docs consistency check", process.execPath, [path.join("scripts", "docs-check.js")]);

  // 4. Kotlin static analysis (detekt) and KMP JVM tests across all Gradle modules
  const javaHome = resolveJavaHome();
  const env = javaHome ? { ...process.env, JAVA_HOME: javaHome } : process.env;
  const gradlew = process.platform === "win32" ? path.join(ROOT, "gradlew.bat") : "./gradlew";

  runStep("All-module Kotlin static analysis (detekt)", gradlew, ["detektAll", "--no-daemon"], env);
  runStep("All-module KMP JVM tests", gradlew, ["jvmTest", "--no-daemon"], env);

  console.log("\nAll checks passed.");
}

main();
