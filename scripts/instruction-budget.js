#!/usr/bin/env node
"use strict";

/**
 * Advisory instruction-budget report for ddiary.
 * Reports bytes and approximate tokens (~bytes / 4) for the targeted per-task
 * mandatory reading set, warns above 25,000 tokens, and never fails.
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

const MANDATORY_ITEMS = [
  { kind: "file", label: "AGENTS.md", file: "AGENTS.md" },
  { kind: "file", label: "docs/STATUS.md", file: "docs/STATUS.md" },
  { kind: "max-task", label: "docs/tasks/<max task file>" },
  {
    kind: "max-section",
    label: "docs/epics.md (max EP section)",
    file: "docs/epics.md",
    headingRegex: /^##\s+EP\d+\b/,
  },
  {
    kind: "section",
    label: "docs/architecture.md#2.2-module-catalog",
    file: "docs/architecture.md",
    headingRegex: /^###\s+2\.2\b/,
  },
  {
    kind: "section",
    label: "docs/specs/0001-core-domain.md#domain-concepts",
    file: "docs/specs/0001-core-domain.md",
    headingRegex: /^##\s+Domain\s+Concepts\s*$/i,
  },
  { kind: "file", label: ".claude/skills/agent-loop/SKILL.md", file: ".claude/skills/agent-loop/SKILL.md" },
  {
    kind: "file",
    label: ".claude/skills/planning-and-task-breakdown/SKILL.md",
    file: ".claude/skills/planning-and-task-breakdown/SKILL.md",
  },
  {
    kind: "file",
    label: ".claude/skills/test-driven-development/SKILL.md",
    file: ".claude/skills/test-driven-development/SKILL.md",
  },
  { kind: "file", label: ".claude/skills/code-review/SKILL.md", file: ".claude/skills/code-review/SKILL.md" },
];

function estimateTokens(bytes) {
  if (!bytes || bytes <= 0) {
    return 0;
  }
  return Math.ceil(bytes / BYTES_PER_TOKEN);
}

function headingLevel(line) {
  const m = (line || "").match(/^(#{1,6})\s+/);
  return m ? m[1].length : 0;
}

function extractMarkdownSection(markdown, headingRegex) {
  const lines = (markdown || "").split(/\r?\n/);
  let start = -1;
  let startLevel = 0;

  for (let i = 0; i < lines.length; i++) {
    if (headingRegex.test(lines[i])) {
      start = i;
      startLevel = headingLevel(lines[i]);
      break;
    }
  }
  if (start === -1) {
    return null;
  }

  let end = lines.length;
  for (let i = start + 1; i < lines.length; i++) {
    const level = headingLevel(lines[i]);
    if (level > 0 && level <= startLevel) {
      end = i;
      break;
    }
  }

  return lines.slice(start, end).join("\n");
}

function findLargestMarkdownSection(markdown, headingRegex) {
  const lines = (markdown || "").split(/\r?\n/);
  let best = null;

  for (let i = 0; i < lines.length; i++) {
    if (!headingRegex.test(lines[i])) {
      continue;
    }
    const level = headingLevel(lines[i]);
    let end = lines.length;
    for (let j = i + 1; j < lines.length; j++) {
      const nextLevel = headingLevel(lines[j]);
      if (nextLevel > 0 && nextLevel <= level) {
        end = j;
        break;
      }
    }
    const section = lines.slice(i, end).join("\n");
    const bytes = Buffer.byteLength(section, "utf8");
    if (!best || bytes > best.bytes) {
      best = { heading: lines[i].trim(), bytes };
    }
  }

  return best;
}

function findLargestTaskFile(rootDir) {
  const tasksDir = path.resolve(rootDir, "docs", "tasks");
  if (!fs.existsSync(tasksDir) || !fs.statSync(tasksDir).isDirectory()) {
    return null;
  }

  let best = null;
  const stack = [tasksDir];
  while (stack.length > 0) {
    const dir = stack.pop();
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) {
        stack.push(full);
      } else if (entry.isFile() && entry.name.endsWith(".md") && entry.name !== "README.md") {
        const bytes = fs.statSync(full).size;
        const rel = path.relative(rootDir, full).replace(/\\/g, "/");
        if (!best || bytes > best.bytes) {
          best = { file: rel, bytes };
        }
      }
    }
  }

  return best;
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

function measureItem(rootDir, item) {
  if (item.kind === "file") {
    const fullPath = path.resolve(rootDir, item.file);
    if (!fs.existsSync(fullPath) || !fs.statSync(fullPath).isFile()) {
      return { label: item.label, bytes: 0, tokens: 0, missing: true };
    }
    const bytes = fs.statSync(fullPath).size;
    return { label: item.label, bytes, tokens: estimateTokens(bytes), missing: false };
  }

  if (item.kind === "max-task") {
    const largest = findLargestTaskFile(rootDir);
    if (!largest) {
      return { label: item.label, bytes: 0, tokens: 0, missing: true };
    }
    return {
      label: item.label,
      detail: largest.file,
      bytes: largest.bytes,
      tokens: estimateTokens(largest.bytes),
      missing: false,
    };
  }

  const fullPath = path.resolve(rootDir, item.file);
  if (!fs.existsSync(fullPath) || !fs.statSync(fullPath).isFile()) {
    return { label: item.label, bytes: 0, tokens: 0, missing: true };
  }
  const content = fs.readFileSync(fullPath, "utf8");

  if (item.kind === "section") {
    const section = extractMarkdownSection(content, item.headingRegex);
    if (section === null) {
      return { label: item.label, bytes: 0, tokens: 0, missing: true };
    }
    const bytes = Buffer.byteLength(section, "utf8");
    return { label: item.label, bytes, tokens: estimateTokens(bytes), missing: false };
  }

  if (item.kind === "max-section") {
    const largest = findLargestMarkdownSection(content, item.headingRegex);
    if (!largest) {
      return { label: item.label, bytes: 0, tokens: 0, missing: true };
    }
    return {
      label: item.label,
      detail: largest.heading,
      bytes: largest.bytes,
      tokens: estimateTokens(largest.bytes),
      missing: false,
    };
  }

  return { label: item.label, bytes: 0, tokens: 0, missing: true };
}

function measureReadingSet({ rootDir = ROOT, items = MANDATORY_ITEMS } = {}) {
  const entries = [];
  let totalBytes = 0;

  for (const item of items) {
    const measured = measureItem(rootDir, item);
    totalBytes += measured.bytes;
    entries.push(measured);
  }

  return {
    entries,
    totalBytes,
    totalTokens: estimateTokens(totalBytes),
  };
}

function formatReport(measurement, budget = DEFAULT_TOKEN_BUDGET) {
  const lines = ["Instruction budget (targeted mandatory reading set, ~bytes/4):"];
  const maxNameLen = measurement.entries.reduce((max, e) => Math.max(max, e.label.length), 0);

  for (const entry of measurement.entries) {
    const padded = entry.label.padEnd(maxNameLen);
    if (entry.missing) {
      lines.push(`  ${padded}  (missing)`);
    } else {
      const note = entry.detail ? `  [${entry.detail}]` : "";
      lines.push(`  ${padded}  ${String(entry.bytes).padStart(7)} B  (~${String(entry.tokens).padStart(6)} tok)${note}`);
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
  MANDATORY_ITEMS,
  estimateTokens,
  extractMarkdownSection,
  findLargestMarkdownSection,
  findLargestTaskFile,
  parseCliArgs,
  measureReadingSet,
  formatReport,
};
