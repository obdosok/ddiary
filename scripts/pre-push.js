#!/usr/bin/env node
"use strict";

/**
 * Git pre-push verification runner.
 * Reads pushed refs from stdin (`<local ref> <local sha> <remote ref> <remote sha>`),
 * skips deletions, and verifies each distinct local SHA in a clean temporary detached
 * worktree using `node scripts/check.js`, removing the worktree afterwards even on failure.
 */

const crypto = require("node:crypto");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const ROOT = path.resolve(__dirname, "..");

function parsePushedShas(stdinText) {
  const seen = new Set();
  const shas = [];

  for (const rawLine of (stdinText || "").split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line) {
      continue;
    }
    const [localRef, localSha] = line.split(/\s+/);
    if (!localSha || localRef === "(delete)" || /^0+$/.test(localSha)) {
      continue;
    }
    if (!seen.has(localSha)) {
      seen.add(localSha);
      shas.push(localSha);
    }
  }

  return shas;
}

function makeWorktreePath(sha, baseDir = os.tmpdir()) {
  const suffix = crypto.randomBytes(3).toString("hex");
  return path.join(baseDir, `dd-pp-${sha.slice(0, 8)}-${suffix}`);
}

function removeWorktree(repoRoot, worktreeDir) {
  const env = cleanGitEnv(process.env);
  spawnSync("git", ["worktree", "remove", "--force", worktreeDir], {
    cwd: repoRoot,
    env,
    stdio: "ignore",
  });
  if (fs.existsSync(worktreeDir)) {
    fs.rmSync(worktreeDir, { recursive: true, force: true, maxRetries: 3, retryDelay: 200 });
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

function defaultRunCheck(worktreeDir) {
  const res = spawnSync(process.execPath, [path.join(worktreeDir, "scripts", "check.js")], {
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
      const status = runCheck(worktreeDir, sha);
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
  const shas = parsePushedShas(stdinText);
  if (shas.length === 0) {
    return 0;
  }
  return verifyShas(shas);
}

module.exports = {
  parsePushedShas,
  makeWorktreePath,
  cleanGitEnv,
  removeWorktree,
  verifyShas,
};

if (require.main === module) {
  process.exit(main());
}
