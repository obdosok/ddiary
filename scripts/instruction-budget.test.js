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
  MANDATORY_ITEMS,
  estimateTokens,
  extractMarkdownSection,
  findLargestMarkdownSection,
  findLargestTaskFile,
  measureReadingSet,
  formatReport,
  parseCliArgs,
} = require("./instruction-budget");

const SCRIPT_PATH = path.join(__dirname, "instruction-budget.js");

describe("instruction-budget defaults", () => {
  it("uses 25k token budget, 4 bytes/token, and defines the targeted mandatory reading set", () => {
    assert.equal(DEFAULT_TOKEN_BUDGET, 25000);
    assert.equal(BYTES_PER_TOKEN, 4);
    const labels = MANDATORY_ITEMS.map((i) => i.label);
    assert.ok(labels.includes("AGENTS.md"));
    assert.ok(labels.includes("docs/STATUS.md"));
    assert.ok(labels.includes("docs/tasks/<max task file>"));
    assert.ok(labels.includes("docs/epics.md (max EP section)"));
    assert.ok(labels.includes("docs/architecture.md#2.2-module-catalog"));
    assert.ok(labels.includes("docs/specs/0001-core-domain.md#domain-concepts"));
    assert.ok(labels.includes(".claude/skills/agent-loop/SKILL.md"));
    assert.ok(labels.includes(".claude/skills/planning-and-task-breakdown/SKILL.md"));
    assert.ok(labels.includes(".claude/skills/test-driven-development/SKILL.md"));
    assert.ok(labels.includes(".claude/skills/code-review/SKILL.md"));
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

describe("markdown section extractors", () => {
  it("extracts a single section up to the next heading of same or higher level", () => {
    const md = [
      "# Doc",
      "## 2. Arch",
      "### 2.1. Graph",
      "graph body",
      "### 2.2. Module Catalog (KMP vs Android)",
      "catalog line 1",
      "#### 2.2.1 Sub-note",
      "sub body",
      "### 2.3. Rules",
      "other body",
    ].join("\n");

    const section = extractMarkdownSection(md, /^###\s+2\.2\b/);
    assert.ok(section);
    assert.match(section, /### 2\.2\. Module Catalog/);
    assert.match(section, /#### 2\.2\.1 Sub-note/);
    assert.doesNotMatch(section, /2\.3\. Rules/);
    assert.equal(extractMarkdownSection(md, /^###\s+9\.9\b/), null);
  });

  it("finds the largest matching section", () => {
    const md = [
      "## EP01 — Small",
      "short",
      "## EP02 — Bigger",
      "a".repeat(200),
      "## Later Epics",
      "b".repeat(500),
    ].join("\n");

    const largest = findLargestMarkdownSection(md, /^##\s+EP\d+/);
    assert.ok(largest);
    assert.equal(largest.heading, "## EP02 — Bigger");
    assert.ok(largest.bytes > 200);
  });

  it("finds the largest task file under docs/tasks/ excluding README.md", () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ddiary-tasks-"));
    try {
      fs.mkdirSync(path.join(dir, "docs", "tasks", "C01"), { recursive: true });
      fs.writeFileSync(path.join(dir, "docs", "tasks", "README.md"), "r".repeat(5000), "utf8");
      fs.writeFileSync(path.join(dir, "docs", "tasks", "C01", "T01.1-small.md"), "a".repeat(100), "utf8");
      fs.writeFileSync(path.join(dir, "docs", "tasks", "C01", "T01.2-big.md"), "b".repeat(400), "utf8");

      const largest = findLargestTaskFile(dir);
      assert.ok(largest);
      assert.equal(largest.file, "docs/tasks/C01/T01.2-big.md");
      assert.equal(largest.bytes, 400);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });
});

describe("measureReadingSet and formatReport", () => {
  it("measures full files, sections, and dynamic max items and reports OK at or below budget", () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ddiary-budget-"));
    try {
      fs.mkdirSync(path.join(dir, "docs", "specs"), { recursive: true });
      fs.mkdirSync(path.join(dir, "docs", "tasks", "C01"), { recursive: true });
      fs.writeFileSync(path.join(dir, "AGENTS.md"), "abcd".repeat(50), "utf8");
      fs.writeFileSync(path.join(dir, "docs", "epics.md"), "## EP01 — Test\n" + "e".repeat(80) + "\n", "utf8");
      fs.writeFileSync(
        path.join(dir, "docs", "architecture.md"),
        "### 2.2. Module Catalog\ncatalog\n### 2.3. Next\nother\n",
        "utf8"
      );
      fs.writeFileSync(path.join(dir, "docs", "tasks", "C01", "T01.1-x.md"), "t".repeat(120), "utf8");

      const measurement = measureReadingSet({
        rootDir: dir,
        items: [
          { kind: "file", label: "AGENTS.md", file: "AGENTS.md" },
          { kind: "max-task", label: "docs/tasks/<max task file>" },
          { kind: "max-section", label: "docs/epics.md (max EP section)", file: "docs/epics.md", headingRegex: /^##\s+EP\d+/ },
          { kind: "section", label: "docs/architecture.md#2.2-module-catalog", file: "docs/architecture.md", headingRegex: /^###\s+2\.2\b/ },
          { kind: "file", label: "missing.md", file: "missing.md" },
        ],
      });

      assert.equal(measurement.entries.length, 5);
      assert.equal(measurement.entries[0].bytes, 200);
      assert.equal(measurement.entries[1].bytes, 120);
      assert.equal(measurement.entries[4].missing, true);

      const report = formatReport(measurement, 1000);
      assert.equal(report.isOverBudget, false);
      assert.doesNotMatch(report.text, /^WARN:/m);
      assert.match(report.text, /— OK \(budget: 1000 tokens\)/);
      assert.match(report.text, /missing\.md.*\(missing\)/);
    } finally {
      fs.rmSync(dir, { recursive: true, force: true });
    }
  });

  it("emits a WARN line when total tokens exceed the budget", () => {
    const report = formatReport(
      {
        entries: [{ label: "AGENTS.md", bytes: 100004, tokens: 25001, missing: false }],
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
