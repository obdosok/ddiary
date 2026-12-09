#!/usr/bin/env node
"use strict";

/**
 * Advisory PR size check for ddiary.
 * Counts added + deleted lines against the base branch (default: origin/main),
 * excluding generated/lock files. Prints a warning above 400 lines and never fails.
 *
 * Usage:
 *   node scripts/pr-size.js
 *   node scripts/pr-size.js --base <ref>
 *   node scripts/pr-size.js <ref>
 *   PR_BASE_REF=<ref> node scripts/pr-size.js
 */

const path = require("node:path");
const { spawnSync } = require("node:child_process");

const ROOT = path.resolve(__dirname, "..");
const DEFAULT_BASE_REF = "origin/main";
const SIZE_WARNING_THRESHOLD = 400;
const EXCLUDED_FILES = ["gradle/verification-metadata.xml"];

function resolveBaseRef(argv = process.argv.slice(2), env = process.env) {
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === "--base" && i + 1 < argv.length) {
      return argv[i + 1];
    }
    if (arg.startsWith("--base=")) {
      const value = arg.slice("--base=".length);
      if (value) {
        return value;
      }
    }
    if (!arg.startsWith("-")) {
      return arg;
    }
  }
  return (env && env.PR_BASE_REF) || DEFAULT_BASE_REF;
}

function parseNumstat(numstatOutput, excludedFiles = EXCLUDED_FILES) {
  const excludedSet = new Set(excludedFiles.map((f) => f.replace(/\\/g, "/")));
  let added = 0;
  let deleted = 0;
  const matchedExcluded = [];

  for (const rawLine of (numstatOutput || "").split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line) {
      continue;
    }
    const parts = line.split("\t");
    if (parts.length < 3) {
      continue;
    }
    const [addedStr, deletedStr, ...pathParts] = parts;
    const filePath = pathParts.join("\t").replace(/\\/g, "/");

    if (excludedSet.has(filePath)) {
      matchedExcluded.push(filePath);
      continue;
    }
    if (addedStr === "-" || deletedStr === "-") {
      continue;
    }

    const addedCount = Number.parseInt(addedStr, 10);
    const deletedCount = Number.parseInt(deletedStr, 10);
    if (!Number.isNaN(addedCount)) {
      added += addedCount;
    }
    if (!Number.isNaN(deletedCount)) {
      deleted += deletedCount;
    }
  }

  return {
    added,
    deleted,
    total: added + deleted,
    excludedFiles: matchedExcluded,
  };
}

function formatReport({
  baseRef,
  added,
  deleted,
  total,
  excludedFiles = [],
  threshold = SIZE_WARNING_THRESHOLD,
}) {
  const excludedNote =
    excludedFiles.length > 0
      ? `; excluded ${excludedFiles.length} file${excludedFiles.length === 1 ? "" : "s"}: ${excludedFiles.join(", ")}`
      : "";
  const summary = `PR size vs ${baseRef}: +${added} / -${deleted} (${total} lines${excludedNote})`;
  const isOverLimit = total > threshold;

  if (isOverLimit) {
    return {
      isOverLimit: true,
      message: `WARN: ${summary} exceeds advisory limit of ${threshold} lines. Consider splitting the PR.`,
    };
  }

  return {
    isOverLimit: false,
    message: `${summary} — OK (advisory limit: ${threshold} lines).`,
  };
}

function runGit(args, cwd = ROOT) {
  return spawnSync("git", args, {
    cwd,
    encoding: "utf8",
    stdio: ["ignore", "pipe", "pipe"],
  });
}

function main() {
  const baseRef = resolveBaseRef();
  const mergeBaseRes = runGit(["merge-base", baseRef, "HEAD"]);
  const diffBase =
    mergeBaseRes.status === 0 && mergeBaseRes.stdout.trim()
      ? mergeBaseRes.stdout.trim()
      : baseRef;

  const diffRes = runGit(["diff", "--numstat", diffBase]);
  if (diffRes.status !== 0) {
    const detail = (diffRes.stderr || diffRes.stdout || "").trim();
    console.warn(`WARN: Could not compute PR size vs ${baseRef}: ${detail || "git diff failed"}`);
    process.exit(0);
  }

  const stats = parseNumstat(diffRes.stdout);
  const report = formatReport({ baseRef, ...stats });
  console.log(report.message);
  if (report.isOverLimit && process.env.GITHUB_ACTIONS === "true") {
    console.log(`::warning::${report.message}`);
  }
  process.exit(0);
}

if (require.main === module) {
  main();
}

module.exports = {
  DEFAULT_BASE_REF,
  SIZE_WARNING_THRESHOLD,
  EXCLUDED_FILES,
  resolveBaseRef,
  parseNumstat,
  formatReport,
};
