"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const {
  DEFAULT_TOKEN_BUDGET,
  BYTES_PER_TOKEN,
  MANDATORY_READING_SET,
  estimateTokens,
  measureReadingSet,
  formatReport,
  parseCliArgs,
} = require("./instruction-budget");

const SCRIPT_PATH = path.join(__dirname, "instruction-budget.js");

describe("instruction-budget defaults", () => {
  it("uses 25k token budget, 4 bytes/token, and includes the 11 mandatory reading files", () => {
    assert.equal(DEFAULT_TOKEN_BUDGET, 25000);
    assert.equal(BYTES_PER_TOKEN, 4);
    assert.deepEqual(MANDATORY_READING_SET, [
      "AGENTS.md",
      "docs/STATUS.md",
      "docs/epics.md",
      "docs/journal.md",
      "docs/spec.md",
      "docs/architecture.md",
      "docs/tasks/README.md",
      ".claude/skills/agent-loop/SKILL.md",
      ".claude/skills/planning-and-task-breakdown/SKILL.md",
      ".claude/skills/test-driven-development/SKILL.md",
      ".claude/skills/code-review/SKILL.md",
    ]);
  });
});

describe("estimateTokens", () => {
  it("approximates tokens as ceil(bytes / 4)", () => {
    assert.equal(estimateTokens(0), 0);
    assert.equal(estimateTokens(1), 1);
    assert.equal(estimateTokens(4), 1);
    assert.equal(estimateTokens(5), 2);
    assert.equal(estimateTokens(100000), 25000);
  });
});

describe("measureReadingSet and formatReport", () => {
  it("measures existing and missing files and reports OK at or below budget", () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ddiary-budget-"));
    try {
      fs.writeFileSync(path.join(dir, "a.md"), "abcd".repeat(100), "utf8");
      fs.writeFileSync(path.join(dir, "b.md"), "efgh".repeat(50), "utf8");

      const measurement = measureReadingSet({
        rootDir: dir,
        files: ["a.md", "b.md", "missing.md"],
      });

      assert.equal(measurement.totalBytes, 600);
      assert.equal(measurement.totalTokens, 150);
      assert.equal(measurement.entries.length, 3);
      assert.equal(measurement.entries[2].missing, true);
      assert.equal(measurement.entries[2].bytes, 0);

      const report = formatReport(measurement, 150);
      assert.equal(report.isOverBudget, false);
      assert.doesNotMatch(report.text, /^WARN:/m);
      assert.match(report.text, /Total: 600 bytes \(~150 tokens\) — OK \(budget: 150 tokens\)/);
      assert.match(report.text, /missing\.md.*\(missing\)/);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("emits a WARN line when total tokens exceed the budget", () => {
    const report = formatReport(
      {
        entries: [{ file: "AGENTS.md", bytes: 100004, tokens: 25001, missing: false }],
        totalBytes: 100004,
        totalTokens: 25001,
      },
      25000
    );
    assert.equal(report.isOverBudget, true);
    assert.match(report.text, /^WARN: Instruction budget .* exceeds advisory budget of 25000 tokens/m);
  });
});

describe("parseCliArgs", () => {
  it("parses --root and --budget options", () => {
    const parsed = parseCliArgs(["--root", "/tmp/x", "--budget", "12345"]);
    assert.equal(parsed.rootDir, path.resolve("/tmp/x"));
    assert.equal(parsed.budget, 12345);

    const parsedEq = parseCliArgs(["--root=/tmp/y", "--budget=5000"]);
    assert.equal(parsedEq.rootDir, path.resolve("/tmp/y"));
    assert.equal(parsedEq.budget, 5000);
  });
});

describe("instruction-budget CLI", () => {
  it("exits 0 even when over budget (non-failing advisory report)", () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ddiary-budget-cli-"));
    try {
      fs.writeFileSync(path.join(dir, "AGENTS.md"), "x".repeat(400), "utf8");
      const res = spawnSync(process.execPath, [SCRIPT_PATH, "--root", dir, "--budget", "50"], {
        encoding: "utf8",
      });
      assert.equal(res.status, 0);
      assert.match(res.stdout, /WARN: Instruction budget/);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });
});
