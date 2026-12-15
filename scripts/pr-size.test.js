"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const {
  DEFAULT_BASE_REF,
  COMMIT_SIZE_WARNING_THRESHOLD,
  BRANCH_TARGET_THRESHOLD,
  BRANCH_HARD_LIMIT_THRESHOLD,
  SIZE_WARNING_THRESHOLD,
  EXCLUDED_FILES,
  isExcludedFile,
  parseNumstat,
  formatReport,
  formatCommitSizes,
  formatStagedSizeWarning,
  resolveBaseRef,
} = require("./pr-size");

const PR_SIZE_SCRIPT = path.join(__dirname, "pr-size.js");

describe("pr-size defaults", () => {
  it("uses origin/main, 400-line per-commit, ~500-line target and 1000-line hard limit, and excludes gradle/verification-metadata.xml", () => {
    assert.equal(DEFAULT_BASE_REF, "origin/main");
    assert.equal(COMMIT_SIZE_WARNING_THRESHOLD, 400);
    assert.equal(BRANCH_TARGET_THRESHOLD, 500);
    assert.equal(BRANCH_HARD_LIMIT_THRESHOLD, 1000);
    assert.equal(SIZE_WARNING_THRESHOLD, 400);
    assert.ok(EXCLUDED_FILES.includes("gradle/verification-metadata.xml"));
  });
});

describe("parseNumstat", () => {
  it("sums added and deleted lines across normal files and ignores excluded and binary files", () => {
    const sample = [
      "12\t3\tscripts/check.js",
      "500\t120\tgradle/verification-metadata.xml",
      "-\t-\tassets/logo.png",
      "8\t2\tAGENTS.md",
    ].join("\n");

    const result = parseNumstat(sample);
    assert.equal(result.added, 20);
    assert.equal(result.deleted, 5);
    assert.equal(result.total, 25);
    assert.deepEqual(result.excludedFiles, ["gradle/verification-metadata.xml"]);
  });

  it("excludes lockfiles alongside gradle/verification-metadata.xml", () => {
    assert.equal(isExcludedFile("gradle/verification-metadata.xml"), true);
    assert.equal(isExcludedFile("package-lock.json"), true);
    assert.equal(isExcludedFile("web/pnpm-lock.yaml"), true);
    assert.equal(isExcludedFile("ios/Podfile.lock"), true);
    assert.equal(isExcludedFile("app/gradle.lockfile"), true);
    assert.equal(isExcludedFile("scripts/pr-size.js"), false);
    // D133: test source sets do not count toward the PR size.
    assert.equal(isExcludedFile("diary/src/commonTest/kotlin/com/ddiary/diary/FooTest.kt"), true);
    assert.equal(isExcludedFile("core/data/src/jvmTest/kotlin/Foo.kt"), true);
    assert.equal(isExcludedFile("app-full/src/test/kotlin/com/ddiary/app/full/AppShellSearchTest.kt"), true);
    assert.equal(isExcludedFile("ui-core/src/androidUnitTest/kotlin/Foo.kt"), true);
    assert.equal(isExcludedFile("scripts/pr-size.test.js"), true);
    assert.equal(isExcludedFile("diary/src/commonMain/kotlin/com/ddiary/diary/Test.kt"), false);
    assert.equal(isExcludedFile("docs/tasks/C02/T02.20-test.md"), false);

    const sample = [
      "10\t2\tscripts/pr-size.js",
      "900\t100\tpackage-lock.json",
      "400\t50\tapp/gradle.lockfile",
    ].join("\n");
    const result = parseNumstat(sample);
    assert.equal(result.total, 12);
    assert.deepEqual(result.excludedFiles, ["package-lock.json", "app/gradle.lockfile"]);
  });

  it("handles empty diff output", () => {
    const result = parseNumstat("");
    assert.equal(result.added, 0);
    assert.equal(result.deleted, 0);
    assert.equal(result.total, 0);
    assert.deepEqual(result.excludedFiles, []);
  });
});

describe("formatReport", () => {
  it("does not warn at the 500-line planning target", () => {
    const report = formatReport({
      baseRef: "origin/main",
      added: 400,
      deleted: 100,
      total: 500,
      excludedFiles: [],
    });
    assert.equal(report.level, "ok");
    assert.equal(report.isOverLimit, false);
    assert.doesNotMatch(report.message, /WARN/i);
    assert.match(report.message, /~500 lines/);
    assert.match(report.message, /1000/);
  });

  it("warns above the 500-line planning target but below the 1000-line hard limit", () => {
    const report = formatReport({
      baseRef: "origin/main",
      added: 401,
      deleted: 100,
      total: 501,
      excludedFiles: ["gradle/verification-metadata.xml"],
    });
    assert.equal(report.level, "target");
    assert.equal(report.isOverLimit, true);
    assert.match(report.message, /^WARN:/);
    assert.match(report.message, /501/);
    assert.match(report.message, /~500-line planning target \(D107\)/);
    assert.doesNotMatch(report.message, /hard limit \(D107\)/);
  });

  it("still warns at the planning target level at the 1000-line hard limit", () => {
    const report = formatReport({
      baseRef: "origin/main",
      added: 800,
      deleted: 200,
      total: 1000,
      excludedFiles: [],
    });
    assert.equal(report.level, "target");
    assert.equal(report.isOverLimit, true);
    assert.match(report.message, /~500-line planning target \(D107\)/);
    assert.doesNotMatch(report.message, /stop and propose a split/);
  });

  it("warns over the 1000-line hard limit and tells the agent to split", () => {
    const report = formatReport({
      baseRef: "origin/main",
      added: 801,
      deleted: 200,
      total: 1001,
      excludedFiles: [],
    });
    assert.equal(report.level, "hard");
    assert.equal(report.isOverLimit, true);
    assert.match(report.message, /^WARN:/);
    assert.match(report.message, /1001/);
    assert.match(report.message, /over the 1000-line hard limit \(D107\): stop and propose a split/);
  });
});

describe("resolveBaseRef", () => {
  it("defaults to origin/main", () => {
    assert.equal(resolveBaseRef([], {}), "origin/main");
  });

  it("accepts --base <ref>, --base=<ref>, positional arg, and PR_BASE_REF env var", () => {
    assert.equal(resolveBaseRef(["--base", "main"], {}), "main");
    assert.equal(resolveBaseRef(["--base=abc123"], {}), "abc123");
    assert.equal(resolveBaseRef(["origin/release"], {}), "origin/release");
    assert.equal(resolveBaseRef([], { PR_BASE_REF: "deadbeef" }), "deadbeef");
  });
});

describe("formatCommitSizes and formatStagedSizeWarning", () => {
  it("formats per-commit sizes and flags commits over 400 lines", () => {
    const lines = formatCommitSizes([
      { shortHash: "aaa1111", subject: "feat: small step", added: 80, deleted: 20, total: 100, excludedFiles: [] },
      { shortHash: "bbb2222", subject: "feat: big step", added: 350, deleted: 80, total: 430, excludedFiles: ["package-lock.json"] },
    ]);
    assert.equal(lines.length, 3);
    assert.match(lines[0], /Per-commit sizes \(2 commits\):/);
    assert.match(lines[1], /aaa1111.*\+80\/-20 \(100 lines\)/);
    assert.doesNotMatch(lines[1], /WARN/);
    assert.match(lines[2], /bbb2222.*\+350\/-80 \(430 lines.*WARN > 400/);
  });

  it("returns null for staged diffs <= 400 lines and a WARN message above 400 lines", () => {
    assert.equal(formatStagedSizeWarning("300\t100\tsrc/A.kt\n900\t0\tpackage-lock.json\n"), null);
    const warn = formatStagedSizeWarning("350\t60\tsrc/A.kt\n");
    assert.ok(warn);
    assert.match(warn, /^WARN:/);
    assert.match(warn, /410/);
  });
});

describe("pr-size CLI", () => {
  it("reports per-commit sizes on a branch with commits ahead of base", () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ddiary-pr-size-"));
    try {
      const git = (args) => spawnSync("git", args, { cwd: dir, encoding: "utf8" });
      git(["init"]);
      git(["config", "user.email", "test@example.com"]);
      git(["config", "user.name", "Test"]);
      fs.writeFileSync(path.join(dir, "base.txt"), "one\n", "utf8");
      git(["add", "."]);
      git(["commit", "-m", "base"]);
      git(["branch", "-M", "main"]);
      git(["checkout", "-b", "feat/test"]);

      fs.writeFileSync(path.join(dir, "a.txt"), "1\n2\n3\n", "utf8");
      fs.writeFileSync(path.join(dir, "package-lock.json"), "a\n".repeat(500), "utf8");
      git(["add", "."]);
      git(["commit", "-m", "feat: add a"]);

      const res = spawnSync(process.execPath, [PR_SIZE_SCRIPT, "--root", dir, "--base", "main"], {
        encoding: "utf8",
      });
      assert.equal(res.status, 0);
      assert.match(res.stdout, /PR size vs main: \+3 \/ -0 \(3 lines; excluded 1 file: package-lock\.json\)/);
      assert.match(res.stdout, /Per-commit sizes \(1 commit\):/);
      assert.match(res.stdout, /\+3\/-0 \(3 lines.*feat: add a/);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("applies separate 400-line per-commit, 500-line target and 1000-line hard-limit levels", () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ddiary-pr-size-dual-"));
    try {
      const git = (args) => spawnSync("git", args, { cwd: dir, encoding: "utf8" });
      git(["init"]);
      git(["config", "user.email", "test@example.com"]);
      git(["config", "user.name", "Test"]);
      fs.writeFileSync(path.join(dir, "base.txt"), "one\n", "utf8");
      git(["add", "."]);
      git(["commit", "-m", "base"]);
      git(["branch", "-M", "main"]);
      git(["checkout", "-b", "feat/dual"]);

      // Commit 1: 450 lines (> 400 per-commit WARN, <= 500 whole-branch target OK)
      fs.writeFileSync(path.join(dir, "a.txt"), "a\n".repeat(450), "utf8");
      git(["add", "."]);
      git(["commit", "-m", "feat: commit one"]);

      const midRes = spawnSync(process.execPath, [PR_SIZE_SCRIPT, "--root", dir, "--base", "main"], {
        encoding: "utf8",
      });
      assert.equal(midRes.status, 0);
      assert.match(midRes.stdout, /PR size vs main: \+450 \/ -0 \(450 lines\) — OK \(planning target: ~500 lines, hard limit: 1000; D107\)/);
      assert.match(midRes.stdout, /\[WARN > 400\].*feat: commit one/);

      // Commit 2: +400 lines (<= 400 per-commit OK, 850 whole-branch > 500 target, <= 1000 hard limit)
      fs.writeFileSync(path.join(dir, "b.txt"), "b\n".repeat(400), "utf8");
      git(["add", "."]);
      git(["commit", "-m", "feat: commit two"]);

      const endRes = spawnSync(process.execPath, [PR_SIZE_SCRIPT, "--root", dir, "--base", "main"], {
        encoding: "utf8",
      });
      assert.equal(endRes.status, 0);
      assert.match(endRes.stdout, /WARN: PR size vs main: \+850 \/ -0 \(850 lines\) is above the ~500-line planning target \(D107\)/);
      assert.doesNotMatch(endRes.stdout, /hard limit \(D107\): stop/);
      assert.match(endRes.stdout, /\[WARN > 400\].*feat: commit one/);
      assert.doesNotMatch(endRes.stdout, /\[WARN > 400\].*feat: commit two/);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });
  it("exits 0 above the 1000-line hard limit and tells the agent to propose a split", () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ddiary-pr-size-hard-"));
    try {
      const git = (args) => spawnSync("git", args, { cwd: dir, encoding: "utf8" });
      git(["init"]);
      git(["config", "user.email", "test@example.com"]);
      git(["config", "user.name", "Test"]);
      fs.writeFileSync(path.join(dir, "base.txt"), "one\n", "utf8");
      git(["add", "."]);
      git(["commit", "-m", "base"]);
      git(["branch", "-M", "main"]);
      git(["checkout", "-b", "feat/hard"]);

      for (const [name, count] of [
        ["a.txt", 400],
        ["b.txt", 400],
        ["c.txt", 250],
      ]) {
        fs.writeFileSync(path.join(dir, name), "x\n".repeat(count), "utf8");
        git(["add", "."]);
        git(["commit", "-m", `feat: add ${name}`]);
      }

      const res = spawnSync(process.execPath, [PR_SIZE_SCRIPT, "--root", dir, "--base", "main"], {
        encoding: "utf8",
      });
      assert.equal(res.status, 0);
      assert.match(res.stdout, /WARN: PR size vs main: \+1050 \/ -0 \(1050 lines\) is over the 1000-line hard limit \(D107\): stop and propose a split/);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("counts renamed files with -M rename detection so pure moves only count real edits", () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ddiary-pr-size-rename-"));
    try {
      const git = (args) => spawnSync("git", args, { cwd: dir, encoding: "utf8" });
      git(["init"]);
      git(["config", "user.email", "test@example.com"]);
      git(["config", "user.name", "Test"]);
      git(["config", "diff.renames", "false"]);

      const oldDir = path.join(dir, "old");
      fs.mkdirSync(oldDir, { recursive: true });
      const body = Array.from({ length: 49 }, (_, i) => `val line${i} = ${i}`).join("\n");
      fs.writeFileSync(path.join(oldDir, "Foo.kt"), `package com.old\n${body}\n`, "utf8");
      git(["add", "."]);
      git(["commit", "-m", "base"]);
      git(["branch", "-M", "main"]);
      git(["checkout", "-b", "feat/rename"]);

      const newDir = path.join(dir, "new");
      fs.mkdirSync(newDir, { recursive: true });
      fs.rmSync(path.join(oldDir, "Foo.kt"));
      fs.writeFileSync(path.join(newDir, "Foo.kt"), `package com.new\n${body}\n`, "utf8");
      git(["add", "."]);
      git(["commit", "-m", "refactor: move Foo"]);

      const res = spawnSync(process.execPath, [PR_SIZE_SCRIPT, "--root", dir, "--base", "main"], {
        encoding: "utf8",
      });
      assert.equal(res.status, 0);
      assert.match(res.stdout, /PR size vs main: \+1 \/ -1 \(2 lines\)/);
      assert.match(res.stdout, /\+1\/-1 \(2 lines\).*refactor: move Foo/);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("exits 0 against HEAD", () => {
    const res = spawnSync(process.execPath, [PR_SIZE_SCRIPT, "--base", "HEAD"], {
      encoding: "utf8",
    });
    assert.equal(res.status, 0);
    assert.match(res.stdout, /PR size vs HEAD:/);
  });

  it("never fails even if base ref does not exist", () => {
    const res = spawnSync(process.execPath, [PR_SIZE_SCRIPT, "--base", "refs/heads/nonexistent-ref-xyz"], {
      encoding: "utf8",
    });
    assert.equal(res.status, 0);
    assert.match(res.stderr, /WARN:/);
  });
});
