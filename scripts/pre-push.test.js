"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const {
  parsePushedShas,
  parsePushedRefs,
  getChangedFilesForRef,
  isDocsOnlyPush,
  getChangedFilesForPush,
  checkModeArgs,
  makeWorktreePath,
  cleanGitEnv,
  removeWorktree,
  verifyShas,
} = require("./pre-push");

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

function createDocsRepo() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "dd-pp-docs-"));
  git(dir, ["init"]);
  git(dir, ["config", "user.email", "test@example.com"]);
  git(dir, ["config", "user.name", "Test User"]);

  fs.mkdirSync(path.join(dir, "docs"));
  fs.writeFileSync(path.join(dir, "docs", "a.md"), "# A\n");
  fs.writeFileSync(path.join(dir, "docs", "architecture.md"), "# Architecture\n");
  fs.mkdirSync(path.join(dir, "docs", "specs"));
  fs.writeFileSync(path.join(dir, "docs", "specs", "0001-core-domain.md"), "# Domain\n");
  fs.writeFileSync(path.join(dir, "docs", "spec.md"), "# Spec\n");
  git(dir, ["add", "."]);
  git(dir, ["commit", "-m", "base"]);
  const base = git(dir, ["rev-parse", "HEAD"]);
  // Stands in for the fetched origin/main ref that a real clone has.
  git(dir, ["update-ref", "refs/remotes/origin/main", base]);

  fs.writeFileSync(path.join(dir, "docs", "a.md"), "# A\n\nDocs-only change.\n");
  git(dir, ["add", "."]);
  git(dir, ["commit", "-m", "docs"]);
  const docsSha = git(dir, ["rev-parse", "HEAD"]);

  fs.mkdirSync(path.join(dir, "scripts"));
  fs.writeFileSync(path.join(dir, "scripts", "tool.js"), "module.exports = 1;\n");
  git(dir, ["add", "."]);
  git(dir, ["commit", "-m", "code"]);
  const codeSha = git(dir, ["rev-parse", "HEAD"]);

  fs.writeFileSync(path.join(dir, "docs", "architecture.md"), "# Architecture\n\nCatalog changed.\n");
  git(dir, ["add", "."]);
  git(dir, ["commit", "-m", "architecture docs"]);
  const archSha = git(dir, ["rev-parse", "HEAD"]);

  fs.writeFileSync(path.join(dir, "docs", "specs", "0001-core-domain.md"), "# Domain\n\nConcepts changed.\n");
  git(dir, ["add", "."]);
  git(dir, ["commit", "-m", "domain spec docs"]);
  const domainSpecSha = git(dir, ["rev-parse", "HEAD"]);

  fs.writeFileSync(path.join(dir, "docs", "spec.md"), "# Spec\n\nProse changed.\n");
  git(dir, ["add", "."]);
  git(dir, ["commit", "-m", "other docs"]);
  const otherMdSha = git(dir, ["rev-parse", "HEAD"]);

  return { dir, base, docsSha, codeSha, archSha, domainSpecSha, otherMdSha };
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

describe("parsePushedRefs", () => {
  const zeroSha = "0".repeat(40);
  const shaA = "a".repeat(40);
  const shaB = "b".repeat(40);

  it("keeps the local and remote SHA of every ref and drops deletions", () => {
    const stdin = [
      `refs/heads/feature-a ${shaA} refs/heads/feature-a ${shaB}`,
      `(delete) ${zeroSha} refs/heads/old ${shaB}`,
      `refs/heads/new ${shaA} refs/heads/new ${zeroSha}`,
      `refs/heads/feature-a ${shaA} refs/heads/feature-a ${shaB}`,
      "",
    ].join("\n");

    assert.deepEqual(parsePushedRefs(stdin), [
      { localSha: shaA, remoteSha: shaB },
      { localSha: shaA, remoteSha: zeroSha },
      { localSha: shaA, remoteSha: shaB },
    ]);
    assert.deepEqual(parsePushedShas(stdin), [shaA]);
  });

  it("returns no refs for a deletion-only push", () => {
    assert.deepEqual(parsePushedRefs(`(delete) ${zeroSha} refs/heads/old ${shaB}\n`), []);
  });
});

describe("getChangedFilesForRef", () => {
  it("diffs an existing branch against the remote SHA", () => {
    const { dir, base, docsSha, codeSha } = createDocsRepo();

    try {
      assert.deepEqual(getChangedFilesForRef(dir, docsSha, base), ["docs/a.md"]);
      assert.deepEqual(getChangedFilesForRef(dir, codeSha, docsSha), ["scripts/tool.js"]);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("diffs a new branch against the merge base with origin/main", () => {
    const { dir, codeSha } = createDocsRepo();
    const zeroSha = "0".repeat(40);

    try {
      assert.deepEqual(getChangedFilesForRef(dir, codeSha, zeroSha), ["docs/a.md", "scripts/tool.js"]);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("returns null when the range cannot be resolved", () => {
    const { dir, docsSha } = createDocsRepo();

    try {
      assert.equal(getChangedFilesForRef(dir, docsSha, "c".repeat(40)), null);
      assert.equal(getChangedFilesForRef(dir, docsSha, ""), null);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });
});

describe("isDocsOnlyPush", () => {
  it("is true when every changed file in every pushed ref is Markdown", () => {
    const { dir, base, docsSha } = createDocsRepo();
    const zeroSha = "0".repeat(40);

    try {
      assert.equal(
        isDocsOnlyPush(
          [
            { localSha: docsSha, remoteSha: base },
            { localSha: docsSha, remoteSha: zeroSha },
          ],
          { repoRoot: dir },
        ),
        true,
      );
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("is false when only docs/architecture.md changes, because Gradle reads it", () => {
    const { dir, codeSha, archSha } = createDocsRepo();

    try {
      assert.equal(isDocsOnlyPush([{ localSha: archSha, remoteSha: codeSha }], { repoRoot: dir }), false);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("is false when only docs/specs/0001-core-domain.md changes, because Gradle reads it", () => {
    const { dir, archSha, domainSpecSha } = createDocsRepo();

    try {
      assert.equal(isDocsOnlyPush([{ localSha: domainSpecSha, remoteSha: archSha }], { repoRoot: dir }), false);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("is true for any other Markdown file", () => {
    const { dir, domainSpecSha, otherMdSha } = createDocsRepo();

    try {
      assert.equal(isDocsOnlyPush([{ localSha: otherMdSha, remoteSha: domainSpecSha }], { repoRoot: dir }), true);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("is false when a single changed file is not Markdown", () => {
    const { dir, base, codeSha } = createDocsRepo();

    try {
      assert.equal(isDocsOnlyPush([{ localSha: codeSha, remoteSha: base }], { repoRoot: dir }), false);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("is false when any of several pushed refs is not docs-only", () => {
    const { dir, base, docsSha, codeSha } = createDocsRepo();

    try {
      const refs = [
        { localSha: docsSha, remoteSha: base },
        { localSha: codeSha, remoteSha: docsSha },
      ];
      assert.equal(isDocsOnlyPush(refs, { repoRoot: dir }), false);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("is false for an empty changed-file set, an unknown range, or no refs", () => {
    const { dir, docsSha } = createDocsRepo();

    try {
      assert.equal(isDocsOnlyPush([{ localSha: docsSha, remoteSha: docsSha }], { repoRoot: dir }), false);
      assert.equal(isDocsOnlyPush([{ localSha: docsSha, remoteSha: "c".repeat(40) }], { repoRoot: dir }), false);
      assert.equal(isDocsOnlyPush([], { repoRoot: dir }), false);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("returns no work for a branch-deletion push", () => {
    const zeroSha = "0".repeat(40);
    const refs = parsePushedRefs(`(delete) ${zeroSha} refs/heads/old ${"b".repeat(40)}\n`);

    assert.deepEqual(refs, []);
    assert.equal(isDocsOnlyPush(refs), false);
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

  it("hands the docs-only Gradle skip to the check runner", () => {
    const { dir, base, docsSha } = createDocsRepo();
    const wtBase = fs.mkdtempSync(path.join(os.tmpdir(), "dd-pp-wt-"));
    const observed = [];

    try {
      const skipGradle = isDocsOnlyPush([{ localSha: docsSha, remoteSha: base }], { repoRoot: dir });
      const code = verifyShas([docsSha], {
        repoRoot: dir,
        baseDir: wtBase,
        skipGradle,
        runCheck: (wtDir, sha, checkOptions) => {
          observed.push(checkOptions);
          return 0;
        },
      });

      assert.equal(code, 0);
      assert.deepEqual(observed, [{ skipGradle: true }]);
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

describe("checkModeArgs", () => {
  const modules = [{ path: ":diary", dir: "diary", buildText: 'kotlin("multiplatform")' }];

  it("passes the affected tests for a module change", () => {
    assert.deepEqual(checkModeArgs({ changedFiles: ["diary/src/A.kt"] }, modules, {}), [
      "--skip-script-tests",
      "--affected-tests=:diary:jvmTest",
    ]);
    assert.deepEqual(checkModeArgs({ changedFiles: ["diary/src/A.kt", "scripts/a.js"] }, modules, {}), [
      "--affected-tests=:diary:jvmTest",
    ]);
  });

  it("keeps the docs-only skip and skips Gradle when no module is touched", () => {
    assert.deepEqual(checkModeArgs({ skipGradle: true }, modules, {}), ["--skip-gradle"]);
    assert.deepEqual(checkModeArgs({ skipGradle: true, changedFiles: ["docs/a.md"] }, modules, {}), [
      "--skip-gradle",
      "--skip-script-tests",
    ]);
    assert.deepEqual(checkModeArgs({ changedFiles: ["scripts/a.js"] }, modules, {}), ["--skip-gradle"]);
  });

  it("runs the full check without a change set, for root Gradle files, or when forced", () => {
    assert.deepEqual(checkModeArgs({}, modules, {}), []);
    assert.deepEqual(checkModeArgs({ changedFiles: ["build.gradle.kts"] }, modules, {}), ["--skip-script-tests"]);
    assert.deepEqual(
      checkModeArgs({ changedFiles: ["diary/src/A.kt"] }, modules, { DDIARY_PRE_PUSH_FULL: "1" }),
      [],
    );
  });
});

describe("getChangedFilesForPush", () => {
  it("unions the refs' files and returns null when any ref is unknown", () => {
    const { dir, base, docsSha, codeSha } = createDocsRepo();
    try {
      const files = getChangedFilesForPush([{ localSha: codeSha, remoteSha: base }], { repoRoot: dir });
      assert.ok(files.length > 0);
      assert.equal(
        getChangedFilesForPush(
          [{ localSha: docsSha, remoteSha: base }, { localSha: codeSha, remoteSha: "" }],
          { repoRoot: dir },
        ),
        null,
      );
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });
});

describe("removeWorktree", () => {
  it("warns instead of throwing when the temporary folder cannot be removed (Windows file lock)", () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "dd-pp-test-"));
    const warnings = [];
    const locked = () => {
      const error = new Error("ENOTEMPTY: directory not empty");
      error.code = "ENOTEMPTY";
      throw error;
    };
    try {
      assert.doesNotThrow(() =>
        removeWorktree(os.tmpdir(), dir, { rmFn: locked, warn: (message) => warnings.push(message) }),
      );
      assert.equal(warnings.length, 1);
      assert.match(warnings[0], /ENOTEMPTY/);
      assert.ok(warnings[0].includes(dir));
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("removes the folder when nothing locks it", () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "dd-pp-test-"));
    const warnings = [];
    removeWorktree(os.tmpdir(), dir, { warn: (message) => warnings.push(message) });
    assert.equal(fs.existsSync(dir), false);
    assert.deepEqual(warnings, []);
  });
});
