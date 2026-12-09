#!/usr/bin/env node
"use strict";

/**
 * Unified deterministic verification entrypoint for ddiary.
 * Runs:
 *   1. Antigravity destructive-command hook tests (node:test)
 *   2. Shared Kotlin Multiplatform domain JVM tests (./gradlew :shared:jvmTest)
 */

const fs = require("node:fs");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const ROOT = path.resolve(__dirname, "..");

function resolveJavaHome() {
  if (process.env.JAVA_HOME && fs.existsSync(process.env.JAVA_HOME)) {
    return process.env.JAVA_HOME;
  }

  // Check if `java` is already available on PATH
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

function runStep(label, cmd, args, env = process.env) {
  console.log(`\n==> ${label}`);
  const res = spawnSync(cmd, args, {
    cwd: ROOT,
    env,
    stdio: "inherit",
    shell: process.platform === "win32" && /\.(bat|cmd)$/i.test(cmd),
  });
  if (res.error) {
    console.error(`Failed to start "${cmd}": ${res.error.message}`);
    process.exit(1);
  }
  if (res.status !== 0) {
    process.exit(res.status || 1);
  }
}

function main() {
  // 1. Agent hook regression tests
  runStep("Running agent hook tests", process.execPath, [
    "--test",
    path.join(".agents", "hooks", "check-destructive-command.test.js"),
  ]);

  // 2. Kotlin Multiplatform shared domain JVM tests
  const javaHome = resolveJavaHome();
  const env = javaHome ? { ...process.env, JAVA_HOME: javaHome } : process.env;
  const gradlew = process.platform === "win32" ? path.join(ROOT, "gradlew.bat") : "./gradlew";

  runStep("Running shared KMP JVM tests", gradlew, [":shared:jvmTest", "--no-daemon"], env);

  console.log("\nAll checks passed.");
}

main();
