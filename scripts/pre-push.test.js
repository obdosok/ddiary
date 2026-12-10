"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const { parsePushedShas, makeWorktreePath, cleanGitEnv, verifyShas } = require("./pre-push");

function git(cwd, args) {
  const res = spawnSync("git", args, {
    cwd,
    env: cleanGitEnv(process.env),
    encoding: "utf8",
    stdio: ["ignore", "pipe", "pipe"],
  });
  if (res.status !== 0) {
    throw new Error(`git ${args.join(" ")} failed: ${res.stderr || res.stdout}`);
  }
  return (res.stdout || "").trim();
}

function createTempRepo() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "dd-pp-test-"));
  git(dir, ["init"]);
  git(dir, ["config", "user.email", "test@example.com"]);
  git(dir, ["config", "user.name", "Test User"]);

  fs.writeFileSync(path.join(dir, "file.txt"), "commit-1\n");
  git(dir, ["add", "file.txt"]);
  git(dir, ["commit", "-m", "first"]);
  const sha1 = git(dir, ["rev-parse", "HEAD"]);

  git(dir, ["checkout", "-b", "other"]);
  fs.writeFileSync(path.join(dir, "file.txt"), "commit-2\n");
  git(dir, ["add", "file.txt"]);
  git(dir, ["commit", "-m", "second"]);
  const sha2 = git(dir, ["rev-parse", "HEAD"]);

  // Dirty uncommitted change in the working tree that must not affect checking sha1
  fs.writeFileSync(path.join(dir, "dirty.txt"), "uncommitted\n");

  return { dir, sha1, sha2 };
}

describe("parsePushedShas", () => {
  const zeroSha = "0".repeat(40);
  const shaA = "a".repeat(40);
  const shaB = "b".repeat(40);

  it("extracts distinct local SHAs in order and skips deletions", () => {
    const stdin = [
      `refs/heads/feature-a ${shaA} refs/heads/feature-a ${zeroSha}`,
      `(delete) ${zeroSha} refs/heads/old ${shaB}`,
      `refs/tags/v1 ${shaA} refs/tags/v1 ${zeroSha}`,
      `refs/heads/feature-b ${shaB} refs/heads/feature-b ${shaA}`,
      "",
    ].join("\n");

    assert.deepEqual(parsePushedShas(stdin), [shaA, shaB]);
  });

  it("returns empty array for empty or deletion-only input", () => {
    assert.deepEqual(parsePushedShas(""), []);
    assert.deepEqual(parsePushedShas(`(delete) ${zeroSha} refs/heads/old ${shaA}\n`), []);
  });
});

describe("makeWorktreePath", () => {
  it("builds a short path under the target base directory", () => {
    const base = path.join(os.tmpdir(), "pp-base");
    const wt = makeWorktreePath("1234567890abcdef1234567890abcdef12345678", base);
    assert.equal(path.dirname(wt), base);
    assert.ok(path.basename(wt).length <= 24, `expected short basename, got ${path.basename(wt)}`);
    assert.match(path.basename(wt), /^dd-pp-12345678-[0-9a-f]+$/);
  });
});

describe("verifyShas", () => {
  it("checks the pushed SHA in a clean detached worktree ignoring working-tree state and removes it afterwards", () => {
    const { dir, sha1 } = createTempRepo();
    const wtBase = fs.mkdtempSync(path.join(os.tmpdir(), "dd-pp-wt-"));
    const observed = [];

    try {
      const code = verifyShas([sha1], {
        repoRoot: dir,
        baseDir: wtBase,
        runCheck: (wtDir, sha) => {
          observed.push({
            wtDir,
            sha,
            fileContent: fs.readFileSync(path.join(wtDir, "file.txt"), "utf8").trim(),
            hasDirtyFile: fs.existsSync(path.join(wtDir, "dirty.txt")),
            checkedOutSha: git(wtDir, ["rev-parse", "HEAD"]),
          });
          return 0;
        },
      });

      assert.equal(code, 0);
      assert.equal(observed.length, 1);
      assert.notEqual(observed[0].wtDir, dir);
      assert.equal(observed[0].fileContent, "commit-1");
      assert.equal(observed[0].hasDirtyFile, false);
      assert.equal(observed[0].checkedOutSha, sha1);
      assert.equal(fs.existsSync(observed[0].wtDir), false);
      assert.equal(fs.readdirSync(wtBase).length, 0);
      assert.equal(git(dir, ["worktree", "list", "--porcelain"]).split("\n\n").length, 1);
    } finally {
      fs.rmSync(wtBase, { recursive: true, force: true });
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("returns non-zero and still removes the worktree when a check fails", () => {
    const { dir, sha1, sha2 } = createTempRepo();
    const wtBase = fs.mkdtempSync(path.join(os.tmpdir(), "dd-pp-wt-"));
    const seen = [];

    try {
      const code = verifyShas([sha1, sha2], {
        repoRoot: dir,
        baseDir: wtBase,
        runCheck: (wtDir, sha) => {
          seen.push({ wtDir, sha });
          return 1;
        },
      });

      assert.equal(code, 1);
      assert.equal(seen.length, 1);
      assert.equal(fs.existsSync(seen[0].wtDir), false);
      assert.equal(fs.readdirSync(wtBase).length, 0);
      assert.equal(git(dir, ["worktree", "list", "--porcelain"]).split("\n\n").length, 1);
    } finally {
      fs.rmSync(wtBase, { recursive: true, force: true });
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });
});
