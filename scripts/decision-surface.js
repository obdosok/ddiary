#!/usr/bin/env node
"use strict";

/**
 * Non-failing decision-surface report for ddiary.
 * Inspects added/changed lines vs base branch in Kotlin main source sets and
 * resources/data files, reporting per declaration with category counts,
 * "Hot files", and "Decision candidates".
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
const TEST_SOURCE_RE = /(?:^|\/)src\/(?:[^/]*[Tt]est|test)\//;
const DATA_OR_RESOURCE_MAIN_RE = /(?:^|\/)src\/[^/]*Main\/(?:resources|assets|res|data)\//;
const DATA_OR_RESOURCE_EXT_RE = /(?:^|\/)(?:resources|data)\/.*\.(?:json|csv|xml|yaml|yml|txt|sql)$/i;

const CONST_VAL_RE = /\bconst\s+val\s+\w+/;
const PROP_DECL_RE =
  /^\s*(?:(?:public|internal|private|protected|override|open|final|lateinit)\s+)*(?:val|var)\s+(\w+)\b/;
const FUN_DECL_RE =
  /^\s*(?:(?:public|internal|private|protected|override|open|final|suspend|inline|tailrec|operator|infix|external|actual|expect)\s+)*fun\s+(?:<[^>]+>\s*)?(\w+)\s*\(/;
const INIT_BLOCK_RE = /^\s*init\s*\{/;
const NUMERIC_LITERAL_RE = /=\s*[^/\n]*?(?<![\w.])\d+(?:[._]\d+)*(?:[fFdDlLuU])?\b/;
const COLLECTION_LITERAL_RE =
  /\b(?:listOf|mutableListOf|setOf|mutableSetOf|mapOf|mutableMapOf|linkedSetOf|linkedMapOf|hashSetOf|hashMapOf|arrayOf|intArrayOf|longArrayOf|doubleArrayOf|floatArrayOf|byteArrayOf|booleanArrayOf|buildList|buildSet|buildMap)\s*(?:<[^>]+>)?\s*\(/;
const PUBLIC_TYPE_RE =
  /^\s*(?:(?:public|data|sealed|enum|value|abstract|open|final|inner|annotation|fun)\s+)*(?:class|interface|object)\s+\w+/;
const NON_PUBLIC_MODIFIER_RE = /^\s*(?:private|internal|protected|companion)\b/;
const COMMENT_ONLY_RE = /^\s*(?:\/\/|\/\*|\*)/;
const ERROR_CALL_RE = /\b(?:require|check|error)\s*\(|\bthrow\b|\b\w*Exception\s*\(/;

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

function countDelimitersOutsideStrings(line) {
  let inString = false;
  let escaped = false;
  let braceDelta = 0;
  let parenDelta = 0;
  for (let i = 0; i < line.length; i++) {
    const ch = line[i];
    if (inString) {
      if (escaped) {
        escaped = false;
      } else if (ch === "\\") {
        escaped = true;
      } else if (ch === '"') {
        inString = false;
      }
      continue;
    }
    if (ch === "/" && line[i + 1] === "/") {
      break;
    }
    if (ch === '"') {
      inString = true;
    } else if (ch === "{") {
      braceDelta++;
    } else if (ch === "}") {
      braceDelta--;
    } else if (ch === "(") {
      parenDelta++;
    } else if (ch === ")") {
      parenDelta--;
    }
  }
  return { braceDelta, parenDelta };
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

function analyzeKotlinFile(file, addedLines, emitCandidate) {
  let braceDepth = 0;
  let currentFun = null;
  let funStartDepth = null;
  let inInitBlock = false;
  let initStartDepth = null;
  let currentProp = null;
  let errorCallBalance = 0;

  for (const { line, text } of addedLines) {
    const { braceDelta, parenDelta } = countDelimitersOutsideStrings(text);
    const trimmed = text.trim();

    if (COMMENT_ONLY_RE.test(text) || trimmed.length === 0) {
      braceDepth = Math.max(0, braceDepth + braceDelta);
      if (currentFun && funStartDepth !== null && braceDepth <= funStartDepth) {
        currentFun = null;
        funStartDepth = null;
      }
      if (inInitBlock && initStartDepth !== null && braceDepth <= initStartDepth) {
        inInitBlock = false;
        initStartDepth = null;
      }
      continue;
    }

    const startsErrorCall = ERROR_CALL_RE.test(text);
    const inErrorContext = startsErrorCall || errorCallBalance > 0;
    if (startsErrorCall) {
      errorCallBalance = Math.max(0, parenDelta + braceDelta);
    } else if (errorCallBalance > 0) {
      errorCallBalance = Math.max(0, errorCallBalance + parenDelta + braceDelta);
    }

    if (INIT_BLOCK_RE.test(text)) {
      inInitBlock = true;
      initStartDepth = braceDepth;
      currentProp = null;
    } else if (FUN_DECL_RE.test(text)) {
      currentFun = { key: `fun:${line}`, line, snippet: trimmed };
      funStartDepth = braceDelta > 0 ? braceDepth : null;
      currentProp = null;
    } else if (!currentFun && !inInitBlock) {
      if (PUBLIC_TYPE_RE.test(text) && !NON_PUBLIC_MODIFIER_RE.test(text)) {
        emitCandidate(file, line, "public type", trimmed, `type:${line}`);
        currentProp = null;
      } else if (CONST_VAL_RE.test(text)) {
        emitCandidate(file, line, "const val", trimmed, `const:${line}`);
        currentProp = null;
      } else if (PROP_DECL_RE.test(text)) {
        currentProp = { key: `prop:${line}`, line, snippet: trimmed };
      }
    }

    const hasCollection = COLLECTION_LITERAL_RE.test(text);
    const hasLongStr = !inErrorContext && hasLongStringLiteral(text);
    const hasNumericInit = !currentFun && !inInitBlock && currentProp && currentProp.line === line && NUMERIC_LITERAL_RE.test(text);

    if (currentFun) {
      if (hasCollection) {
        emitCandidate(file, currentFun.line, "collection literal", currentFun.snippet, currentFun.key);
      } else if (hasLongStr) {
        emitCandidate(file, currentFun.line, "string literal (40+ chars)", currentFun.snippet, currentFun.key);
      }
    } else if (!inInitBlock && currentProp) {
      if (hasCollection) {
        emitCandidate(file, currentProp.line, "collection literal", currentProp.snippet, currentProp.key);
      } else if (hasLongStr) {
        emitCandidate(file, currentProp.line, "string literal (40+ chars)", currentProp.snippet, currentProp.key);
      } else if (hasNumericInit) {
        emitCandidate(file, currentProp.line, "numeric property initializer", currentProp.snippet, currentProp.key);
      }
    }

    braceDepth = Math.max(0, braceDepth + braceDelta);
    if (currentFun && funStartDepth !== null && braceDepth <= funStartDepth) {
      currentFun = null;
      funStartDepth = null;
    }
    if (inInitBlock && initStartDepth !== null && braceDepth <= initStartDepth) {
      inInitBlock = false;
      initStartDepth = null;
    }
  }
}

function analyzeDiff(diffText) {
  const fileChanges = parseUnifiedDiff(diffText);
  const candidates = [];
  const countsByFile = new Map();
  const categoryCounts = {};
  const seenKeys = new Set();

  function emitCandidate(file, line, category, text, declKey) {
    const uniqueKey = `${file}::${declKey}`;
    if (seenKeys.has(uniqueKey)) {
      return;
    }
    seenKeys.add(uniqueKey);
    const snippet = text.trim().slice(0, 120);
    candidates.push({ file, line, category, snippet });
    countsByFile.set(file, (countsByFile.get(file) || 0) + 1);
    categoryCounts[category] = (categoryCounts[category] || 0) + 1;
  }

  for (const [file, addedLines] of fileChanges.entries()) {
    if (isDataOrResourceFile(file)) {
      emitCandidate(file, 1, "data/resource file", file, `resource:${file}`);
      continue;
    }
    if (!isKotlinMainFile(file)) {
      continue;
    }
    analyzeKotlinFile(file, addedLines, emitCandidate);
  }

  const hotFiles = [...countsByFile.entries()]
    .map(([file, count]) => ({ file, count }))
    .sort((a, b) => b.count - a.count || a.file.localeCompare(b.file));

  return { hotFiles, categoryCounts, candidates };
}

function formatDecisionSurface({ baseRef, hotFiles, categoryCounts = {}, candidates }) {
  const lines = [`Decision surface vs ${baseRef}:`];
  lines.push(`Hot files (${hotFiles.length}):`);
  if (hotFiles.length === 0) {
    lines.push("  (none)");
  } else {
    for (const { file, count } of hotFiles) {
      lines.push(`  ${file} (${count} candidate${count === 1 ? "" : "s"})`);
    }
  }

  const sortedCategories = Object.entries(categoryCounts).sort(
    (a, b) => b[1] - a[1] || a[0].localeCompare(b[0])
  );
  lines.push(`Counts per category (${candidates.length} total):`);
  if (sortedCategories.length === 0) {
    lines.push("  (none)");
  } else {
    for (const [category, count] of sortedCategories) {
      lines.push(`  ${category}: ${count}`);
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

  const { hotFiles, categoryCounts, candidates } = analyzeDiff(diffRes.stdout);
  console.log(formatDecisionSurface({ baseRef, hotFiles, categoryCounts, candidates }));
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
