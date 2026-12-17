#!/usr/bin/env node
"use strict";

/**
 * Maps a pushed change set to the Gradle test tasks the pre-push hook runs (D165):
 * the touched modules plus every module that depends on them, read from settings.gradle.kts
 * and each module's `project(":...")` dependencies. Root Gradle files force the full check;
 * CI always runs the full check.
 */

const fs = require("node:fs");
const path = require("node:path");

const FULL_CHECK_FILES = new Set(["build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat"]);
const FULL_CHECK_DIRS = ["gradle/"];
// Gradle reads these two files (:arch-test Konsist tests and gradle/module-graph-check.gradle.kts).
const GRADLE_READ_MARKDOWN_FILES = new Set(["docs/architecture.md", "docs/specs/0001-core-domain.md"]);
const SCRIPT_TEST_DIRS = ["scripts/", ".githooks/", ".agents/"];
const INCLUDE_RE = /include\(\s*"(:[^"]+)"\s*\)/g;
const PROJECT_DEP_RE = /project\(\s*"(:[^"]+)"\s*\)/g;

function readModules(root) {
  const settings = fs.readFileSync(path.join(root, "settings.gradle.kts"), "utf8");
  return [...settings.matchAll(INCLUDE_RE)].map((match) => {
    const modulePath = match[1];
    const dir = modulePath.slice(1).split(":").join("/");
    const buildFile = path.join(root, dir, "build.gradle.kts");
    const buildText = fs.existsSync(buildFile) ? fs.readFileSync(buildFile, "utf8") : "";
    return { path: modulePath, dir, buildText };
  });
}

/** The unit-test task the full check runs for a module (root `jvmTest` / `testDebugUnitTest`), or null. */
function testTaskFor(module) {
  if (/kotlin\("multiplatform"\)/.test(module.buildText)) {
    return `${module.path}:jvmTest`;
  }
  if (/id\("com\.android\.(library|application)"\)/.test(module.buildText)) {
    return `${module.path}:testDebugUnitTest`;
  }
  return null;
}

function moduleForFile(file, modules) {
  let best = null;
  for (const module of modules) {
    if (file.startsWith(`${module.dir}/`) && (!best || module.dir.length > best.dir.length)) {
      best = module;
    }
  }
  return best;
}

function withDependents(touched, modules) {
  const dependents = new Map(modules.map((module) => [module.path, []]));
  for (const module of modules) {
    for (const match of module.buildText.matchAll(PROJECT_DEP_RE)) {
      if (dependents.has(match[1])) {
        dependents.get(match[1]).push(module.path);
      }
    }
  }
  const result = new Set(touched);
  const queue = [...touched];
  while (queue.length > 0) {
    for (const dependent of dependents.get(queue.shift()) || []) {
      if (!result.has(dependent)) {
        result.add(dependent);
        queue.push(dependent);
      }
    }
  }
  return result;
}

/**
 * Plan for one pushed SHA: `{ mode: "full" }`, `{ mode: "skip" }` (no Gradle step), or
 * `{ mode: "affected", testTasks }`. An unknown change set (null) runs the full check.
 */
function planGradle(files, modules) {
  if (!Array.isArray(files) || files.length === 0) {
    return { mode: "full" };
  }
  const touched = new Set();
  let gradleReadsDocs = false;
  for (const raw of files) {
    const file = raw.replace(/\\/g, "/");
    if (FULL_CHECK_FILES.has(file) || FULL_CHECK_DIRS.some((dir) => file.startsWith(dir))) {
      return { mode: "full" };
    }
    if (GRADLE_READ_MARKDOWN_FILES.has(file)) {
      gradleReadsDocs = true;
      continue;
    }
    if (file.endsWith(".md")) {
      continue;
    }
    const module = moduleForFile(file, modules);
    if (module) {
      touched.add(module.path);
    }
  }
  if (touched.size === 0 && !gradleReadsDocs) {
    return { mode: "skip" };
  }
  const affected = withDependents(touched, modules);
  const testTasks = modules
    .filter((module) => affected.has(module.path))
    .map(testTaskFor)
    .filter(Boolean);
  return { mode: "affected", testTasks };
}

/** True when a changed file is covered by the agent hook and script tests. */
function touchesScriptTests(files) {
  return files.some((file) => SCRIPT_TEST_DIRS.some((dir) => file.replace(/\\/g, "/").startsWith(dir)));
}

module.exports = { touchesScriptTests, readModules, testTaskFor, moduleForFile, withDependents, planGradle, GRADLE_READ_MARKDOWN_FILES };
