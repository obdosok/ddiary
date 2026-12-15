#!/usr/bin/env node
"use strict";

/**
 * Advisory PR size check for ddiary.
 * Counts added + deleted lines against the base branch (default: origin/main),
 * excluding generated/lock files and test source sets (D133). Warns per commit above 400 lines, for the
 * whole-branch total above the ~500-line planning target, and above the
 * 1000-line hard limit (D107). All levels are advisory: the script exits 0
 * locally and in CI, and the 1000-line limit is enforced by the agents stopping
 * to propose a split (docs/journal.md D107).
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
const COMMIT_SIZE_WARNING_THRESHOLD = 400;
const BRANCH_TARGET_THRESHOLD = 500;
const BRANCH_HARD_LIMIT_THRESHOLD = 1000;
const SIZE_WARNING_THRESHOLD = COMMIT_SIZE_WARNING_THRESHOLD;
const EXCLUDED_FILES = ["gradle/verification-metadata.xml"];
const EXCLUDED_FILE_PATTERNS = [
  /(?:^|\/)(?:package-lock\.json|yarn\.lock|pnpm-lock\.yaml|Cargo\.lock|Gemfile\.lock|poetry\.lock|composer\.lock|Podfile\.lock|Package\.resolved|gradle\.lockfile)$/,
  /\.lock$/,
  /\.lockfile$/,
  // Test source sets do not count toward the PR size (D133).
  /(?:^|\/)src\/(?:test|[A-Za-z]+Test)\//,
  /\.test\.js$/,
];

function isExcludedFile(filePath, excludedFiles = EXCLUDED_FILES) {
  const normalized = (filePath || "").replace(/\\/g, "/");
  const excludedSet = new Set(excludedFiles.map((f) => f.replace(/\\/g, "/")));
  if (excludedSet.has(normalized)) {
    return true;
  }
  return EXCLUDED_FILE_PATTERNS.some((pattern) => pattern.test(normalized));
}

function parseCliArgs(argv = process.argv.slice(2), env = process.env) {
  let rootDir = ROOT;
  let baseRef = null;

  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === "--root" && i + 1 < argv.length) {
      rootDir = path.resolve(argv[++i]);
    } else if (arg.startsWith("--root=")) {
      rootDir = path.resolve(arg.slice("--root=".length));
    } else if (arg === "--base" && i + 1 < argv.length) {
      baseRef = argv[++i];
    } else if (arg.startsWith("--base=")) {
      const value = arg.slice("--base=".length);
      if (value) {
        baseRef = value;
      }
    } else if (!arg.startsWith("-") && !baseRef) {
      baseRef = arg;
    }
  }

  return {
    rootDir,
    baseRef: baseRef || (env && env.PR_BASE_REF) || DEFAULT_BASE_REF,
  };
}

function resolveBaseRef(argv = process.argv.slice(2), env = process.env) {
  return parseCliArgs(argv, env).baseRef;
}

function parseNumstat(numstatOutput, excludedFiles = EXCLUDED_FILES) {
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

    if (isExcludedFile(filePath, excludedFiles)) {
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
  targetThreshold = BRANCH_TARGET_THRESHOLD,
  hardLimitThreshold = BRANCH_HARD_LIMIT_THRESHOLD,
}) {
  const excludedNote =
    excludedFiles.length > 0
      ? `; excluded ${excludedFiles.length} file${excludedFiles.length === 1 ? "" : "s"}: ${excludedFiles.join(", ")}`
      : "";
  const summary = `PR size vs ${baseRef}: +${added} / -${deleted} (${total} lines${excludedNote})`;

  if (total > hardLimitThreshold) {
    return {
      level: "hard",
      isOverLimit: true,
      message:
        `WARN: ${summary} is over the ${hardLimitThreshold}-line hard limit (D107): ` +
        `stop and propose a split.`,
    };
  }

  if (total > targetThreshold) {
    return {
      level: "target",
      isOverLimit: true,
      message: `WARN: ${summary} is above the ~${targetThreshold}-line planning target (D107).`,
    };
  }

  return {
    level: "ok",
    isOverLimit: false,
    message: `${summary} — OK (planning target: ~${targetThreshold} lines, hard limit: ${hardLimitThreshold}; D107).`,
  };
}

function formatCommitSizes(commits, threshold = COMMIT_SIZE_WARNING_THRESHOLD) {
  if (!commits || commits.length === 0) {
    return [];
  }
  const header = `Per-commit sizes (${commits.length} commit${commits.length === 1 ? "" : "s"}):`;
  const lines = [header];
  for (const c of commits) {
    const excludedNote =
      c.excludedFiles && c.excludedFiles.length > 0
        ? `, excluded ${c.excludedFiles.length}`
        : "";
    const warnNote = c.total > threshold ? ` [WARN > ${threshold}]` : "";
    lines.push(`  ${c.shortHash} +${c.added}/-${c.deleted} (${c.total} lines${excludedNote})${warnNote} ${c.subject}`);
  }
  return lines;
}

function formatStagedSizeWarning(numstatOutput, threshold = COMMIT_SIZE_WARNING_THRESHOLD) {
  const stats = parseNumstat(numstatOutput);
  if (stats.total <= threshold) {
    return null;
  }
  const excludedNote =
    stats.excludedFiles.length > 0
      ? `; excluded ${stats.excludedFiles.length} file${stats.excludedFiles.length === 1 ? "" : "s"}: ${stats.excludedFiles.join(", ")}`
      : "";
  return (
    `WARN: Staged diff is +${stats.added} / -${stats.deleted} (${stats.total} lines${excludedNote}), ` +
    `exceeding advisory limit of ${threshold} lines. Consider splitting into smaller commits.`
  );
}

function collectCommitSizes(diffBase, cwd = ROOT) {
  const logRes = runGit(["log", "--reverse", "--format=%H%x1f%h%x1f%s", `${diffBase}..HEAD`], cwd);
  if (logRes.status !== 0 || !logRes.stdout.trim()) {
    return [];
  }
  const commits = [];
  for (const line of logRes.stdout.split(/\r?\n/)) {
    if (!line.trim()) {
      continue;
    }
    const [hash, shortHash, subject] = line.split("\x1f");
    const numstatRes = runGit(["diff-tree", "--no-commit-id", "--numstat", "-r", "-M", "--root", hash], cwd);
    const stats = numstatRes.status === 0 ? parseNumstat(numstatRes.stdout) : { added: 0, deleted: 0, total: 0, excludedFiles: [] };
    commits.push({
      hash,
      shortHash,
      subject: subject || "",
      ...stats,
    });
  }
  return commits;
}

function runGit(args, cwd = ROOT) {
  return spawnSync("git", args, {
    cwd,
    encoding: "utf8",
    stdio: ["ignore", "pipe", "pipe"],
  });
}

function main() {
  const { rootDir, baseRef } = parseCliArgs();
  const mergeBaseRes = runGit(["merge-base", baseRef, "HEAD"], rootDir);
  const diffBase =
    mergeBaseRes.status === 0 && mergeBaseRes.stdout.trim()
      ? mergeBaseRes.stdout.trim()
      : baseRef;

  const diffRes = runGit(["diff", "-M", "--numstat", diffBase], rootDir);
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

  const commits = collectCommitSizes(diffBase, rootDir);
  for (const line of formatCommitSizes(commits)) {
    console.log(line);
  }
  process.exit(0);
}

if (require.main === module) {
  main();
}

module.exports = {
  DEFAULT_BASE_REF,
  COMMIT_SIZE_WARNING_THRESHOLD,
  BRANCH_TARGET_THRESHOLD,
  BRANCH_HARD_LIMIT_THRESHOLD,
  SIZE_WARNING_THRESHOLD,
  EXCLUDED_FILES,
  EXCLUDED_FILE_PATTERNS,
  isExcludedFile,
  parseCliArgs,
  resolveBaseRef,
  parseNumstat,
  formatReport,
  formatCommitSizes,
  formatStagedSizeWarning,
  collectCommitSizes,
};
