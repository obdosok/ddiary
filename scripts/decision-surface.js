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
const ALWAYS_HOT_KT_RE = /(?:Prompts\.kt|Guardrail[^/]*\.kt|Schema[^/]*\.kt)$/;
const SEALED_TYPE_RE = /\bsealed\s+(?:class|interface)\b/;

const CONST_VAL_RE = /\bconst\s+val\s+\w+/;
const PROP_DECL_RE =
  /^\s*(?:(?:public|internal|private|protected|override|open|final|lateinit)\s+)*(?:val|var)\s+(\w+)\b/;
const FUN_DECL_RE =
  /^\s*(?:(?:public|internal|private|protected|override|open|final|suspend|inline|tailrec|operator|infix|external|actual|expect)\s+)*fun\s+(?:<[^>]+>\s*)?(?:[\w.<>,?\s]+\.)?(\w+)\s*\(/;
const INIT_BLOCK_RE = /^\s*init\s*\{/;
const NUMERIC_LITERAL_RE = /=\s*[^/\n]*?(?<![\w.])\d+(?:[._]\d+)*(?:[fFdDlLuU])?\b/;
const COLLECTION_CALL_RE =
  /\b(?:listOf|mutableListOf|setOf|mutableSetOf|mapOf|mutableMapOf|linkedSetOf|linkedMapOf|hashSetOf|hashMapOf|arrayOf|intArrayOf|longArrayOf|doubleArrayOf|floatArrayOf|byteArrayOf|booleanArrayOf|buildList|buildSet|buildMap)\s*(?:<[^>]+>)?\s*\(/g;
const ANY_TYPE_DECL_RE =
  /^\s*(?:(?:public|private|internal|protected|data|sealed|enum|value|abstract|open|final|inner|annotation|fun)\s+)*(?:class|interface|object)\s+\w+/;
const NON_PUBLIC_MODIFIER_RE = /^\s*(?:private|internal|protected|companion)\b/;
const PRIVATE_TYPE_MODIFIER_RE = /^\s*(?:private|internal)\b/;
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

function isAlwaysHotFile(relPath) {
  const normalized = (relPath || "").replace(/\\/g, "/");
  if (TEST_SOURCE_RE.test(normalized)) {
    return false;
  }
  return isDataOrResourceFile(normalized) || ALWAYS_HOT_KT_RE.test(normalized);
}

function formatLineRanges(lineNumbers) {
  const unique = [...new Set(lineNumbers || [])].sort((a, b) => a - b);
  if (unique.length === 0) {
    return "";
  }
  const ranges = [];
  let start = unique[0];
  let prev = unique[0];
  for (let i = 1; i < unique.length; i++) {
    const n = unique[i];
    if (n === prev + 1) {
      prev = n;
    } else {
      ranges.push(start === prev ? `L${start}` : `L${start}-L${prev}`);
      start = n;
      prev = n;
    }
  }
  ranges.push(start === prev ? `L${start}` : `L${start}-L${prev}`);
  return ranges.join(", ");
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

function hasNonEmptyCollectionLiteral(line) {
  COLLECTION_CALL_RE.lastIndex = 0;
  let match;
  while ((match = COLLECTION_CALL_RE.exec(line)) !== null) {
    const afterOpenParen = line.slice(match.index + match[0].length);
    const trimmedAfter = afterOpenParen.trimStart();
    if (!trimmedAfter.startsWith(")")) {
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
  let hasEqualsOutside = false;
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
    } else if (ch === "=" && line[i + 1] !== "=" && line[i - 1] !== "!" && line[i - 1] !== "<" && line[i - 1] !== ">") {
      hasEqualsOutside = true;
    }
  }
  return { braceDelta, parenDelta, hasEqualsOutside };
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
  let funStartDepth = null;
  let pendingFunHeader = false;
  let initStartDepth = null;
  let privateTypeStartDepth = null;
  let privateCtorParenBalance = 0;
  let currentProp = null;
  let errorCallBalance = 0;
  let sealedParent = null;

  function finalizeSealedParent() {
    if (sealedParent && sealedParent.subtypeCount > 0) {
      const n = sealedParent.subtypeCount;
      const base = sealedParent.candidate.snippet.replace(/\s*\{\s*$/, "");
      sealedParent.candidate.snippet = `${base} (${n} subtype${n === 1 ? "" : "s"})`;
    }
    sealedParent = null;
  }

  for (const { line, text } of addedLines) {
    const { braceDelta, parenDelta, hasEqualsOutside } = countDelimitersOutsideStrings(text);
    const trimmed = text.trim();

    if (COMMENT_ONLY_RE.test(text) || trimmed.length === 0) {
      braceDepth = Math.max(0, braceDepth + braceDelta);
      if (funStartDepth !== null && braceDepth <= funStartDepth) funStartDepth = null;
      if (initStartDepth !== null && braceDepth <= initStartDepth) initStartDepth = null;
      if (privateTypeStartDepth !== null && braceDepth <= privateTypeStartDepth) privateTypeStartDepth = null;
      if (sealedParent && braceDepth <= sealedParent.startDepth) finalizeSealedParent();
      continue;
    }

    // Track multi-line error/validation calls so their messages are ignored.
    const startsErrorCall = ERROR_CALL_RE.test(text);
    const inErrorContext = startsErrorCall || errorCallBalance > 0;
    if (startsErrorCall) {
      errorCallBalance = Math.max(0, parenDelta + braceDelta);
    } else if (errorCallBalance > 0) {
      errorCallBalance = Math.max(0, errorCallBalance + parenDelta + braceDelta);
    }

    // `const val` is only valid at top-level or inside object/companion in Kotlin; always emit one per const.
    if (CONST_VAL_RE.test(text)) {
      emitCandidate(file, line, "const val", trimmed, `const:${line}`);
      currentProp = null;
      braceDepth = Math.max(0, braceDepth + braceDelta);
      continue;
    }

    // Resolve multi-line function header when `{` or `=` arrives.
    if (pendingFunHeader) {
      if (braceDelta > 0) {
        funStartDepth = braceDepth;
        pendingFunHeader = false;
      } else if (hasEqualsOutside) {
        pendingFunHeader = false;
      }
    }

    const inFunBody = funStartDepth !== null || pendingFunHeader;
    const inInitBody = initStartDepth !== null;
    const inPrivateScope = privateTypeStartDepth !== null || privateCtorParenBalance > 0;

    if (privateCtorParenBalance > 0) {
      privateCtorParenBalance = Math.max(0, privateCtorParenBalance + parenDelta);
    }

    if (!inFunBody && !inInitBody) {
      if (INIT_BLOCK_RE.test(text)) {
        initStartDepth = braceDepth;
        currentProp = null;
      } else if (FUN_DECL_RE.test(text)) {
        currentProp = null;
        if (braceDelta > 0) {
          funStartDepth = braceDepth;
        } else if (!hasEqualsOutside) {
          pendingFunHeader = true;
        }
      } else if (ANY_TYPE_DECL_RE.test(text) && !/^\s*companion\s+object\b/.test(text)) {
        currentProp = null;
        const isNonPublic = NON_PUBLIC_MODIFIER_RE.test(text);
        if (!isNonPublic && !inPrivateScope) {
          if (braceDepth === 0) {
            const candidate = emitCandidate(file, line, "public type", trimmed, `type:${line}`);
            if (candidate && SEALED_TYPE_RE.test(text) && braceDelta > 0) {
              sealedParent = { candidate, startDepth: braceDepth, subtypeCount: 0 };
            }
          } else if (sealedParent && braceDepth === sealedParent.startDepth + 1) {
            sealedParent.subtypeCount += 1;
          }
        } else if (PRIVATE_TYPE_MODIFIER_RE.test(text)) {
          if (braceDelta > 0 && privateTypeStartDepth === null) {
            privateTypeStartDepth = braceDepth;
          }
          if (parenDelta > 0) {
            privateCtorParenBalance = parenDelta;
          }
        }
      } else if (!inPrivateScope && PROP_DECL_RE.test(text)) {
        currentProp = { key: `prop:${line}`, line, snippet: trimmed };
      }
    }

    // Only emit property-level literals (never function-body locals or message strings).
    if (!inFunBody && !inInitBody && !inPrivateScope && currentProp) {
      const hasCollection = hasNonEmptyCollectionLiteral(text);
      const hasLongStr = !inErrorContext && hasLongStringLiteral(text);
      const hasNumericInit = currentProp.line === line && NUMERIC_LITERAL_RE.test(text);

      if (hasCollection) {
        emitCandidate(file, currentProp.line, "collection literal", currentProp.snippet, currentProp.key);
      } else if (hasLongStr) {
        emitCandidate(file, currentProp.line, "string literal (40+ chars)", currentProp.snippet, currentProp.key);
      } else if (hasNumericInit) {
        emitCandidate(file, currentProp.line, "numeric property initializer", currentProp.snippet, currentProp.key);
      }
    }

    braceDepth = Math.max(0, braceDepth + braceDelta);
    if (funStartDepth !== null && braceDepth <= funStartDepth) funStartDepth = null;
    if (initStartDepth !== null && braceDepth <= initStartDepth) initStartDepth = null;
    if (privateTypeStartDepth !== null && braceDepth <= privateTypeStartDepth) privateTypeStartDepth = null;
    if (sealedParent && braceDepth <= sealedParent.startDepth) finalizeSealedParent();
  }

  finalizeSealedParent();
}

function analyzeDiff(diffText) {
  const fileChanges = parseUnifiedDiff(diffText);
  const candidates = [];
  const countsByFile = new Map();
  const rangesByFile = new Map();
  const categoryCounts = {};
  const seenKeys = new Set();

  function emitCandidate(file, line, category, text, declKey) {
    const uniqueKey = `${file}::${declKey}`;
    if (seenKeys.has(uniqueKey)) {
      return null;
    }
    seenKeys.add(uniqueKey);
    const snippet = text.trim().slice(0, 120);
    const candidate = { file, line, category, snippet };
    candidates.push(candidate);
    countsByFile.set(file, (countsByFile.get(file) || 0) + 1);
    categoryCounts[category] = (categoryCounts[category] || 0) + 1;
    return candidate;
  }

  for (const [file, addedLines] of fileChanges.entries()) {
    const alwaysHot = isAlwaysHotFile(file);
    if (alwaysHot) {
      rangesByFile.set(file, formatLineRanges(addedLines.map((l) => l.line)));
      if (!countsByFile.has(file)) {
        countsByFile.set(file, 0);
      }
    }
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
    .map(([file, count]) => ({
      file,
      count,
      ...(rangesByFile.has(file) ? { lineRanges: rangesByFile.get(file) } : {}),
    }))
    .sort((a, b) => b.count - a.count || a.file.localeCompare(b.file));

  return { hotFiles, categoryCounts, candidates };
}

function formatDecisionSurface({ baseRef, hotFiles, categoryCounts = {}, candidates }) {
  const lines = [`Decision surface vs ${baseRef}:`];
  lines.push(`Hot files (${hotFiles.length}):`);
  if (hotFiles.length === 0) {
    lines.push("  (none)");
  } else {
    for (const { file, count, lineRanges } of hotFiles) {
      const countText = `${count} candidate${count === 1 ? "" : "s"}`;
      const detail = lineRanges ? `${lineRanges}, ${countText}` : countText;
      lines.push(`  ${file} (${detail})`);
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
  isAlwaysHotFile,
  formatLineRanges,
  hasLongStringLiteral,
  hasNonEmptyCollectionLiteral,
  parseUnifiedDiff,
  analyzeDiff,
  formatDecisionSurface,
};
