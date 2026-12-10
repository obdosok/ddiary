#!/usr/bin/env node
"use strict";

/**
 * Non-failing decision-surface report for ddiary.
 * Inspects added/changed lines vs base branch in Kotlin main source sets and
 * resources/data files, listing "Hot files" and "Decision candidates".
 *
 * Usage:
 *   node scripts/decision-surface.js
 *   node scripts/decision-surface.js --base <ref>
 *   node scripts/decision-surface.js --root <dir> --base <ref>
 */

const path = require("node:path");
const { spawnSync } = require("node:child_process");

const ROOT = path.resolve(__dirname, "..");
const DEFAULT_BASE_REF = "origin/main";
const LONG_STRING_MIN_LENGTH = 40;

const KOTLIN_MAIN_RE = /(?:^|\/)src\/[^/]*Main\/.*\.kt$/;
const TEST_SOURCE_RE = /(?:^|\/)src\/[^/]*Test\//;
const DATA_OR_RESOURCE_MAIN_RE = /(?:^|\/)src\/[^/]*Main\/(?:resources|assets|res|data)\//;
const DATA_OR_RESOURCE_EXT_RE = /(?:^|\/)(?:resources|data)\/.*\.(?:json|csv|xml|yaml|yml|txt|sql)$/i;

const CONST_VAL_RE = /\bconst\s+val\s+\w+/;
const NUMERIC_PROP_INIT_RE =
  /^\s*(?:(?:public|internal|private|protected|override|open|final|lateinit)\s+)*(?:val|var)\s+\w+[^=]*=\s*[^/\n]*?(?<![\w.])\d+(?:[._]\d+)*(?:[fFdDlLuU])?\b/;
const COLLECTION_LITERAL_RE =
  /\b(?:listOf|mutableListOf|setOf|mutableSetOf|mapOf|mutableMapOf|linkedSetOf|linkedMapOf|hashSetOf|hashMapOf|arrayOf|intArrayOf|longArrayOf|doubleArrayOf|floatArrayOf|byteArrayOf|booleanArrayOf|buildList|buildSet|buildMap)\s*\(/;
const PUBLIC_TYPE_RE =
  /^\s*(?:(?:public|data|sealed|enum|value|abstract|open|final|inner|annotation|fun)\s+)*(?:class|interface|object)\s+\w+/;
const NON_PUBLIC_MODIFIER_RE = /^\s*(?:private|internal|protected|companion)\b/;
const COMMENT_ONLY_RE = /^\s*(?:\/\/|\/\*|\*)/;

function isKotlinMainFile(relPath) {
  const normalized = (relPath || "").replace(/\\/g, "/");
  return KOTLIN_MAIN_RE.test(normalized) && !TEST_SOURCE_RE.test(normalized);
}

function isDataOrResourceFile(relPath) {
  const normalized = (relPath || "").replace(/\\/g, "/");
  if (TEST_SOURCE_RE.test(normalized)) {
    return false;
  }
  return DATA_OR_RESOURCE_MAIN_RE.test(normalized) || DATA_OR_RESOURCE_EXT_RE.test(normalized);
}

function hasLongStringLiteral(line, minLen = LONG_STRING_MIN_LENGTH) {
  const tripleRe = /"""([\s\S]*?)"""/g;
  let match;
  while ((match = tripleRe.exec(line)) !== null) {
    if (match[1].length >= minLen) {
      return true;
    }
  }
  const doubleRe = /"((?:\\.|[^"\\])*)"/g;
  while ((match = doubleRe.exec(line)) !== null) {
    if (match[1].length >= minLen) {
      return true;
    }
  }
  return false;
}

function parseUnifiedDiff(diffText) {
  const files = new Map();
  let currentFile = null;
  let currentLine = 0;

  for (const rawLine of (diffText || "").split(/\r?\n/)) {
    if (rawLine.startsWith("+++ b/")) {
      currentFile = rawLine.slice("+++ b/".length).replace(/\\/g, "/");
      if (!files.has(currentFile)) {
        files.set(currentFile, []);
      }
      continue;
    }
    if (rawLine.startsWith("+++ /dev/null")) {
      currentFile = null;
      continue;
    }
    const hunkMatch = rawLine.match(/^@@ -\d+(?:,\d+)? \+(\d+)(?:,\d+)? @@/);
    if (hunkMatch) {
      currentLine = Number.parseInt(hunkMatch[1], 10);
      continue;
    }
    if (!currentFile) {
      continue;
    }
    if (rawLine.startsWith("+") && !rawLine.startsWith("+++")) {
      files.get(currentFile).push({ line: currentLine, text: rawLine.slice(1) });
      currentLine += 1;
    } else if (!rawLine.startsWith("-")) {
      currentLine += 1;
    }
  }

  return files;
}

function analyzeDiff(diffText) {
  const fileChanges = parseUnifiedDiff(diffText);
  const candidates = [];
  const countsByFile = new Map();

  function addCandidate(file, line, category, text) {
    const snippet = text.trim().slice(0, 120);
    candidates.push({ file, line, category, snippet });
    countsByFile.set(file, (countsByFile.get(file) || 0) + 1);
  }

  for (const [file, addedLines] of fileChanges.entries()) {
    if (isDataOrResourceFile(file)) {
      addCandidate(file, 1, "data/resource file", file);
      continue;
    }
    if (!isKotlinMainFile(file)) {
      continue;
    }

    for (const { line, text } of addedLines) {
      if (COMMENT_ONLY_RE.test(text)) {
        continue;
      }
      const isConstVal = CONST_VAL_RE.test(text);
      if (isConstVal) {
        addCandidate(file, line, "const val", text);
      } else if (NUMERIC_PROP_INIT_RE.test(text)) {
        addCandidate(file, line, "numeric property initializer", text);
      }
      if (hasLongStringLiteral(text)) {
        addCandidate(file, line, "string literal (40+ chars)", text);
      }
      if (COLLECTION_LITERAL_RE.test(text)) {
        addCandidate(file, line, "collection literal", text);
      }
      if (PUBLIC_TYPE_RE.test(text) && !NON_PUBLIC_MODIFIER_RE.test(text)) {
        addCandidate(file, line, "public type", text);
      }
    }
  }

  const hotFiles = [...countsByFile.entries()]
    .map(([file, count]) => ({ file, count }))
    .sort((a, b) => b.count - a.count || a.file.localeCompare(b.file));

  return { hotFiles, candidates };
}

function formatDecisionSurface({ baseRef, hotFiles, candidates }) {
  const lines = [`Decision surface vs ${baseRef}:`];
  lines.push(`Hot files (${hotFiles.length}):`);
  if (hotFiles.length === 0) {
    lines.push("  (none)");
  } else {
    for (const { file, count } of hotFiles) {
      lines.push(`  ${file} (${count} candidate${count === 1 ? "" : "s"})`);
    }
  }

  lines.push(`Decision candidates (${candidates.length}):`);
  if (candidates.length === 0) {
    lines.push("  (none)");
  } else {
    for (const c of candidates) {
      lines.push(`  ${c.file}:${c.line} [${c.category}] ${c.snippet}`);
    }
  }
  return lines.join("\n");
}

function parseCliArgs(argv = process.argv.slice(2), env = process.env) {
  let rootDir = ROOT;
  let baseRef = (env && env.PR_BASE_REF) || DEFAULT_BASE_REF;

  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === "--root" && i + 1 < argv.length) {
      rootDir = path.resolve(argv[++i]);
    } else if (arg.startsWith("--root=")) {
      rootDir = path.resolve(arg.slice("--root=".length));
    } else if (arg === "--base" && i + 1 < argv.length) {
      baseRef = argv[++i];
    } else if (arg.startsWith("--base=")) {
      baseRef = arg.slice("--base=".length);
    }
  }

  return { rootDir, baseRef };
}

function runGit(args, cwd) {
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

  const diffRes = runGit(["diff", "-U0", diffBase], rootDir);
  if (diffRes.status !== 0) {
    const detail = (diffRes.stderr || diffRes.stdout || "").trim();
    console.warn(`WARN: Could not compute decision surface vs ${baseRef}: ${detail || "git diff failed"}`);
    process.exit(0);
  }

  const { hotFiles, candidates } = analyzeDiff(diffRes.stdout);
  console.log(formatDecisionSurface({ baseRef, hotFiles, candidates }));
  process.exit(0);
}

if (require.main === module) {
  main();
}

module.exports = {
  DEFAULT_BASE_REF,
  LONG_STRING_MIN_LENGTH,
  isKotlinMainFile,
  isDataOrResourceFile,
  hasLongStringLiteral,
  parseUnifiedDiff,
  analyzeDiff,
  formatDecisionSurface,
};
