#!/usr/bin/env node
"use strict";

/**
 * Git pre-push verification runner.
 * Reads pushed refs from stdin (`<local ref> <local sha> <remote ref> <remote sha>`),
 * skips deletions, and verifies each distinct local SHA in a clean temporary detached
 * worktree using `node scripts/check.js`, removing the worktree afterwards even on failure.
 * A push whose every ref changes only Markdown files runs the check without the Gradle step.
 * Script tests run only when scripts/, .githooks/ or .agents/ changed.
 * Any other push runs Gradle only for the touched modules and their dependents
 * (scripts/affected-modules.js, D165); DDIARY_PRE_PUSH_FULL=1 forces the full check, and CI always runs it.
 */

const crypto = require("node:crypto");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { spawnSync } = require("node:child_process");
const { planGradle, readModules, touchesScriptTests } = require("./affected-modules");

const ROOT = path.resolve(__dirname, "..");
const ZERO_SHA_RE = /^0+$/;
const DOCS_ONLY_EXTENSION = ".md";
const NEW_BRANCH_BASE_REF = "origin/main";
// Gradle reads these two files (:arch-test Konsist tests and gradle/module-graph-check.gradle.kts).
const GRADLE_READ_MARKDOWN_FILES = new Set(["docs/architecture.md", "docs/specs/0001-core-domain.md"]);

function parsePushedRefs(stdinText) {
  const refs = [];

  for (const rawLine of (stdinText || "").split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line) {
      continue;
    }
    const [localRef, localSha, , remoteSha] = line.split(/\s+/);
    if (!localSha || localRef === "(delete)" || ZERO_SHA_RE.test(localSha)) {
      continue;
    }
    refs.push({ localSha, remoteSha: remoteSha || "" });
  }

  return refs;
}

function parsePushedShas(stdinText) {
  return [...new Set(parsePushedRefs(stdinText).map((ref) => ref.localSha))];
}

function runGit(repoRoot, args) {
  return spawnSync("git", args, {
    cwd: repoRoot,
    env: cleanGitEnv(process.env),
    encoding: "utf8",
    stdio: ["ignore", "pipe", "pipe"],
  });
}

/**
 * Files changed by one pushed ref, or null when the range cannot be resolved.
 * A new branch (all-zero remote SHA) is compared with its merge base on origin/main.
 */
function getChangedFilesForRef(repoRoot, localSha, remoteSha, options = {}) {
  const git = options.git || runGit;
  const baseRef = options.baseRef || NEW_BRANCH_BASE_REF;

  if (!localSha || ZERO_SHA_RE.test(localSha) || !remoteSha) {
    return null;
  }

  let fromSha = remoteSha;
  if (ZERO_SHA_RE.test(remoteSha)) {
    const mergeBase = git(repoRoot, ["merge-base", baseRef, localSha]);
    if (mergeBase.status !== 0 || !(mergeBase.stdout || "").trim()) {
      return null;
    }
    fromSha = mergeBase.stdout.trim();
  }

  const diff = git(repoRoot, ["diff", "--name-only", "--no-renames", fromSha, localSha]);
  if (diff.status !== 0) {
    return null;
  }
  return (diff.stdout || "")
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter(Boolean);
}

function isDocsOnlyChangedSet(files) {
  return (
    Array.isArray(files) &&
    files.length > 0 &&
    files.every((file) => file.endsWith(DOCS_ONLY_EXTENSION) && !GRADLE_READ_MARKDOWN_FILES.has(file))
  );
}

/** True only when every pushed ref is docs-only and its changed-file set is known and non-empty. */
function isDocsOnlyPush(refs, options = {}) {
  if (!Array.isArray(refs) || refs.length === 0) {
    return false;
  }
  const repoRoot = options.repoRoot || ROOT;
  return refs.every((ref) => {
    const files = getChangedFilesForRef(repoRoot, ref.localSha, ref.remoteSha, options);
    return files !== null && isDocsOnlyChangedSet(files);
  });
}

function makeWorktreePath(sha, baseDir = os.tmpdir()) {
  const suffix = crypto.randomBytes(3).toString("hex");
  return path.join(baseDir, `dd-pp-${sha.slice(0, 8)}-${suffix}`);
}

function removeWorktree(repoRoot, worktreeDir, options = {}) {
  const env = cleanGitEnv(process.env);
  const rmFn = options.rmFn || fs.rmSync;
  const warn = options.warn || console.warn;
  spawnSync("git", ["worktree", "remove", "--force", worktreeDir], {
    cwd: repoRoot,
    env,
    stdio: "ignore",
  });
  if (fs.existsSync(worktreeDir)) {
    try {
      rmFn(worktreeDir, { recursive: true, force: true, maxRetries: 10, retryDelay: 300 });
    } catch (error) {
      // A Windows file lock can outlive the check; the verdict is already known, so a leftover
      // temporary folder must not fail the push. It is reported, and `git worktree prune` still runs.
      warn(`WARN [pre-push]: could not remove temporary worktree ${worktreeDir}: ${error.code || error.message}`);
    }
  }
  spawnSync("git", ["worktree", "prune"], {
    cwd: repoRoot,
    env,
    stdio: "ignore",
  });
}

function cleanGitEnv(env = process.env) {
  const cleaned = {};
  for (const [key, value] of Object.entries(env)) {
    if (!key.startsWith("GIT_")) {
      cleaned[key] = value;
    }
  }
  return cleaned;
}

/** Union of the changed files of every pushed ref, or null when any ref's set is unknown. */
function getChangedFilesForPush(refs, options = {}) {
  const repoRoot = options.repoRoot || ROOT;
  const all = new Set();
  for (const ref of refs) {
    const files = getChangedFilesForRef(repoRoot, ref.localSha, ref.remoteSha, options);
    if (files === null) {
      return null;
    }
    files.forEach((file) => all.add(file));
  }
  return [...all];
}

/** check.js mode arguments for one SHA; `modules` are the pushed tree's Gradle modules. */
function checkModeArgs(checkOptions, modules, env = process.env) {
  const files = checkOptions.changedFiles;
  if (!files || env.DDIARY_PRE_PUSH_FULL === "1") {
    return checkOptions.skipGradle ? ["--skip-gradle"] : [];
  }
  const scriptArgs = touchesScriptTests(files) ? [] : ["--skip-script-tests"];
  if (checkOptions.skipGradle) {
    return ["--skip-gradle", ...scriptArgs];
  }
  return [...scriptArgs, ...gradleModeArgs(files, modules)];
}

function gradleModeArgs(files, modules) {
  const plan = planGradle(files, modules);
  if (plan.mode === "skip") {
    return ["--skip-gradle"];
  }
  return plan.mode === "affected" ? [`--affected-tests=${plan.testTasks.join(",")}`] : [];
}

function defaultRunCheck(worktreeDir, sha, checkOptions = {}) {
  const args = [
    path.join(worktreeDir, "scripts", "check.js"),
    ...checkModeArgs(checkOptions, checkOptions.changedFiles ? readModules(worktreeDir) : []),
  ];
  const res = spawnSync(process.execPath, args, {
    cwd: worktreeDir,
    env: cleanGitEnv(process.env),
    stdio: "inherit",
  });
  if (res.error) {
    console.error(`Failed to run check.js in worktree: ${res.error.message}`);
    return 1;
  }
  return res.status === null ? 1 : res.status;
}

function verifyShas(shas, options = {}) {
  const repoRoot = options.repoRoot || ROOT;
  const baseDir = options.baseDir || os.tmpdir();
  const runCheck = options.runCheck || defaultRunCheck;
  const checkOptions = { skipGradle: Boolean(options.skipGradle) };
  if (options.changedFiles) {
    checkOptions.changedFiles = options.changedFiles;
  }

  for (const sha of shas) {
    const worktreeDir = makeWorktreePath(sha, baseDir);
    const addRes = spawnSync("git", ["worktree", "add", "--detach", worktreeDir, sha], {
      cwd: repoRoot,
      env: cleanGitEnv(process.env),
      encoding: "utf8",
      stdio: ["ignore", "pipe", "pipe"],
    });

    if (addRes.status !== 0) {
      const detail = (addRes.stderr || addRes.stdout || "").trim();
      console.error(`FAIL [pre-push]: could not create worktree for ${sha}: ${detail}`);
      removeWorktree(repoRoot, worktreeDir);
      return addRes.status || 1;
    }

    try {
      console.log(`==> Pre-push verification for ${sha.slice(0, 8)} ...`);
      const status = runCheck(worktreeDir, sha, checkOptions);
      if (status !== 0) {
        return status;
      }
    } finally {
      removeWorktree(repoRoot, worktreeDir);
    }
  }

  return 0;
}

function main() {
  const stdinText = fs.readFileSync(0, "utf8");
  const refs = parsePushedRefs(stdinText);
  if (refs.length === 0) {
    return 0;
  }
  return verifyShas(parsePushedShas(stdinText), {
    skipGradle: isDocsOnlyPush(refs),
    changedFiles: getChangedFilesForPush(refs),
  });
}

module.exports = {
  parsePushedShas,
  parsePushedRefs,
  getChangedFilesForRef,
  isDocsOnlyChangedSet,
  isDocsOnlyPush,
  getChangedFilesForPush,
  checkModeArgs,
  makeWorktreePath,
  cleanGitEnv,
  removeWorktree,
  verifyShas,
};

if (require.main === module) {
  process.exit(main());
}
