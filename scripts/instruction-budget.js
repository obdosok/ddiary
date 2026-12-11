#!/usr/bin/env node
"use strict";

/**
 * Advisory instruction-budget report for ddiary.
 * Reports bytes and approximate tokens (~bytes / 4) for the mandatory agent
 * reading set, warns above 25,000 tokens, and never fails.
 *
 * Usage:
 *   node scripts/instruction-budget.js
 *   node scripts/instruction-budget.js --root <dir> --budget <tokens>
 */

const fs = require("node:fs");
const path = require("node:path");

const ROOT = path.resolve(__dirname, "..");
const DEFAULT_TOKEN_BUDGET = 25000;
const BYTES_PER_TOKEN = 4;
const MANDATORY_READING_SET = [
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
];

function estimateTokens(bytes) {
  if (!bytes || bytes <= 0) {
    return 0;
  }
  return Math.ceil(bytes / BYTES_PER_TOKEN);
}

function parseCliArgs(argv = process.argv.slice(2)) {
  let rootDir = ROOT;
  let budget = DEFAULT_TOKEN_BUDGET;

  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === "--root" && i + 1 < argv.length) {
      rootDir = path.resolve(argv[++i]);
    } else if (arg.startsWith("--root=")) {
      rootDir = path.resolve(arg.slice("--root=".length));
    } else if (arg === "--budget" && i + 1 < argv.length) {
      const parsed = Number.parseInt(argv[++i], 10);
      if (!Number.isNaN(parsed) && parsed > 0) {
        budget = parsed;
      }
    } else if (arg.startsWith("--budget=")) {
      const parsed = Number.parseInt(arg.slice("--budget=".length), 10);
      if (!Number.isNaN(parsed) && parsed > 0) {
        budget = parsed;
      }
    }
  }

  return { rootDir, budget };
}

function measureReadingSet({ rootDir = ROOT, files = MANDATORY_READING_SET } = {}) {
  const entries = [];
  let totalBytes = 0;

  for (const relFile of files) {
    const fullPath = path.resolve(rootDir, relFile);
    if (!fs.existsSync(fullPath) || !fs.statSync(fullPath).isFile()) {
      entries.push({ file: relFile, bytes: 0, tokens: 0, missing: true });
      continue;
    }
    const bytes = fs.statSync(fullPath).size;
    const tokens = estimateTokens(bytes);
    totalBytes += bytes;
    entries.push({ file: relFile, bytes, tokens, missing: false });
  }

  return {
    entries,
    totalBytes,
    totalTokens: estimateTokens(totalBytes),
  };
}

function formatReport(measurement, budget = DEFAULT_TOKEN_BUDGET) {
  const lines = ["Instruction budget (mandatory reading set, ~bytes/4):"];
  const maxNameLen = measurement.entries.reduce((max, e) => Math.max(max, e.file.length), 0);

  for (const entry of measurement.entries) {
    const padded = entry.file.padEnd(maxNameLen);
    if (entry.missing) {
      lines.push(`  ${padded}  (missing)`);
    } else {
      lines.push(`  ${padded}  ${String(entry.bytes).padStart(7)} B  (~${String(entry.tokens).padStart(6)} tok)`);
    }
  }

  const isOverBudget = measurement.totalTokens > budget;
  if (isOverBudget) {
    const warn =
      `WARN: Instruction budget ${measurement.totalBytes} bytes (~${measurement.totalTokens} tokens) ` +
      `exceeds advisory budget of ${budget} tokens.`;
    lines.push(warn);
    return { isOverBudget: true, warning: warn, text: lines.join("\n") };
  }

  lines.push(
    `Total: ${measurement.totalBytes} bytes (~${measurement.totalTokens} tokens) — OK (budget: ${budget} tokens).`
  );
  return { isOverBudget: false, warning: null, text: lines.join("\n") };
}

function main() {
  const { rootDir, budget } = parseCliArgs();
  const measurement = measureReadingSet({ rootDir });
  const report = formatReport(measurement, budget);
  console.log(report.text);
  if (report.isOverBudget && process.env.GITHUB_ACTIONS === "true") {
    console.log(`::warning::${report.warning}`);
  }
  process.exit(0);
}

if (require.main === module) {
  main();
}

module.exports = {
  DEFAULT_TOKEN_BUDGET,
  BYTES_PER_TOKEN,
  MANDATORY_READING_SET,
  estimateTokens,
  parseCliArgs,
  measureReadingSet,
  formatReport,
};
