#!/usr/bin/env node
"use strict";

/**
 * Documentation consistency check for ddiary.
 */

const fs = require("node:fs");
const path = require("node:path");
const { spawnSync } = require("node:child_process");
const { checkArchitectureMap } = require("./arch-map");

const DEFAULT_ROOT = path.resolve(__dirname, "..");
const DEFAULT_BASE_REF = "origin/main";

function forEachNonCodeLine(markdown, callback) {
  let fenceChar = null;
  let fenceLen = 0;
  const lines = (markdown || "").split(/\r?\n/);

  for (let i = 0; i < lines.length; i++) {
    const rawLine = lines[i];
    const fenceMatch = rawLine.match(/^\s*(`{3,}|~{3,})/);
    if (fenceMatch) {
      const marker = fenceMatch[1];
      if (!fenceChar) {
        fenceChar = marker[0];
        fenceLen = marker.length;
      } else if (marker[0] === fenceChar && marker.length >= fenceLen && rawLine.trim().length === marker.length) {
        fenceChar = null;
        fenceLen = 0;
      }
      continue;
    }
    if (!fenceChar) {
      callback(rawLine, i + 1);
    }
  }
}

function stripInlineMarkdown(text) {
  return text
    .replace(/!\[([^\]]*)\]\([^)]*\)/g, "$1")
    .replace(/\[([^\]]+)\]\([^)]*\)/g, "$1")
    .replace(/`([^`]*)`/g, "$1")
    .replace(/<[^>]+>/g, "")
    .replace(/\*\*([^*]+)\*\*/g, "$1")
    .replace(/__([^_]+)__/g, "$1")
    .replace(/\*([^*]+)\*/g, "$1")
    .replace(/(^|\s)_([^_]+)_(?=\s|$)/g, "$1$2");
}

function slugifyHeading(text) {
  const plain = stripInlineMarkdown(text).trim().toLowerCase();
  return plain
    .replace(/[^\p{L}\p{N} _-]/gu, "")
    .replace(/ /g, "-");
}

function extractHeadings(markdown) {
  const slugs = new Set();
  const counts = new Map();

  forEachNonCodeLine(markdown, (line) => {
    const headingMatch = line.match(/^\s{0,3}#{1,6}\s+(.+?)\s*#*\s*$/);
    if (!headingMatch) {
      return;
    }
    const base = slugifyHeading(headingMatch[1]);
    if (!base) {
      return;
    }
    const seen = counts.get(base) || 0;
    counts.set(base, seen + 1);
    slugs.add(seen === 0 ? base : `${base}-${seen}`);
  });

  return slugs;
}

function stripInlineCode(line) {
  return line.replace(/(`+)[^`]*?\1/g, "");
}

function parseLinkTarget(rawTarget) {
  const trimmed = rawTarget.trim();
  if (!trimmed) {
    return "";
  }
  if (trimmed.startsWith("<")) {
    const end = trimmed.indexOf(">");
    if (end !== -1) {
      return trimmed.slice(1, end).trim();
    }
  }
  const spaceIdx = trimmed.search(/\s/);
  return spaceIdx === -1 ? trimmed : trimmed.slice(0, spaceIdx);
}

function extractLinks(markdown) {
  const links = [];
  const linkRe = /!?\[[^\]]*\]\(([^)]+)\)/g;

  forEachNonCodeLine(markdown, (rawLine, lineNumber) => {
    const line = stripInlineCode(rawLine);
    linkRe.lastIndex = 0;
    let match;
    while ((match = linkRe.exec(line)) !== null) {
      const target = parseLinkTarget(match[1]);
      if (target) {
        links.push({ target, line: lineNumber });
      }
    }
  });

  return links;
}

function safeDecode(value) {
  try {
    return decodeURIComponent(value);
  } catch {
    return value;
  }
}

const ADR_FILE_RE = /^docs\/adr\/\d{4}-.+\.md$/;
const ADR_STATUS_RE =
  /^(?:(?:Proposed|Accepted|Deprecated)|Superseded by \[ADR \d{4}\]\([^)\s]+\)) \(\d{4}-\d{2}-\d{2}\)$/;
const TASK_FILE_RE = /^docs\/tasks\/(?!README\.md$).+\.md$/;
const TASK_STATUS_RE = /^\s*-\s*\*\*Status:\*\*\s*(.+?)\s*$/im;
const TASK_STATUS_DONE_RE = /^\s*-\s*\*\*Status:\*\*\s*done\s*$/im;
const TASK_USES_CONCEPTS_RE = /^\s*-\s*\*\*Uses concepts:\*\*\s*(.+?)\s*$/im;
const TASK_ID_RE = /\bT\d+\.\d+\b/g;
const OWNER_APPROVED_EXCEPTION_RE = /owner[- ]approved\s+exception/i;
const MODULE_SPEC_RE = /^docs\/specs\/(?!0001-core-domain\.md$).+\.md$/;
const REGISTRY_SPEC_PATH = "docs/specs/0001-core-domain.md";
const PR_REF_RE = /(?:^|[\s(])#\d+\b|https?:\/\/\S+\/pull\/\d+/i;
const COURSEWORK_TERM_RE = /\bhw ?[0-9]\b|\bhomework\b/i;
const CYRILLIC_RE = /[\u0400-\u04FF]/;
const JOURNAL_ID_RE = /^\s*-\s+D(\d+)\s+/;

// Allowlist of tracked files permitted to mention legacy coursework terms (each entry needs a reason).
const COURSEWORK_TERM_ALLOWLIST = {
  "README.md": "Legacy EP04 roadmap placeholder referencing T05.5",
  "docs/epics.md": "Legacy EP04 description and permanent T05.5 task filename link",
  "docs/journal.md": "Immutable historical journal entry D36 (journal entries are never edited in meaning)",
  "docs/specs/0002-meal-ai.md": "Legacy Out of Scope placeholder referencing T05.5",
  "docs/tasks/C05/T05.4-meal-draft-composer-controller.md": "Legacy blocker link to permanent T05.5 task filename",
  "docs/tasks/C05/T05.5-llm-meal-analysis-adapter-hw5.md": "Legacy placeholder task file (task files are never deleted or renamed per docs/tasks/README.md)",
  "docs/tasks/C02/T02.21-deterministic-checks.md": "Task specification defining the coursework-term check",
  "scripts/docs-check.js": "Implements the coursework-term regex check",
  "scripts/docs-check.test.js": "Tests the coursework-term check with intentional fixtures",
};

// Allowlist of tracked Markdown files permitted to contain Cyrillic characters (each entry needs a reason).
const MARKDOWN_CYRILLIC_ALLOWLIST = {};

function checkAdrStatus(markdown) {
  const lines = (markdown || "").split(/\r?\n/);
  let statusIdx = -1;
  for (let i = 0; i < lines.length; i++) {
    if (/^##\s+Status\s*$/.test(lines[i].trim())) {
      statusIdx = i;
      break;
    }
  }
  if (statusIdx === -1) {
    return "missing `## Status` section";
  }

  let firstLine = null;
  for (let i = statusIdx + 1; i < lines.length; i++) {
    const trimmed = lines[i].trim();
    if (!trimmed) {
      continue;
    }
    if (/^#{1,6}\s+/.test(trimmed)) {
      break;
    }
    firstLine = trimmed;
    break;
  }

  if (!firstLine) {
    return "`## Status` section is empty";
  }
  if (!ADR_STATUS_RE.test(firstLine)) {
    return (
      `invalid ADR status "${firstLine}" (expected Proposed|Accepted|Deprecated (YYYY-MM-DD) ` +
      `or Superseded by [ADR NNNN](...) (YYYY-MM-DD))`
    );
  }
  return null;
}

function checkArchitectureWithoutAdr(changedFiles) {
  const normalized = (changedFiles || []).map((f) => f.replace(/\\/g, "/"));
  const archChanged = normalized.includes("docs/architecture.md");
  const adrChanged = normalized.some((f) => f.startsWith("docs/adr/"));
  if (archChanged && !adrChanged) {
    return (
      "docs/architecture.md changed without any change under docs/adr/. " +
      "Consider adding or updating an ADR if an architectural decision changed."
    );
  }
  return null;
}

function isAllowlisted(normalizedPath, allowlist) {
  return Boolean(allowlist && typeof allowlist[normalizedPath] === "string" && allowlist[normalizedPath].trim().length > 0);
}

function checkCourseworkTerms({ rootDir, trackedFiles, allowlist = COURSEWORK_TERM_ALLOWLIST }) {
  const errors = [];
  for (const relFile of trackedFiles || []) {
    const normalizedRel = relFile.replace(/\\/g, "/");
    if (isAllowlisted(normalizedRel, allowlist)) {
      continue;
    }
    const fullPath = path.resolve(rootDir, relFile);
    if (!fs.existsSync(fullPath) || !fs.statSync(fullPath).isFile()) {
      continue;
    }
    const buf = fs.readFileSync(fullPath);
    if (buf.includes(0)) {
      continue;
    }
    const lines = buf.toString("utf8").split(/\r?\n/);
    for (let i = 0; i < lines.length; i++) {
      const match = lines[i].match(COURSEWORK_TERM_RE);
      if (match) {
        errors.push(`${normalizedRel}:${i + 1}: forbidden coursework term "${match[0]}"`);
      }
    }
  }
  return errors;
}

function checkMarkdownCyrillic({ rootDir, files, allowlist = MARKDOWN_CYRILLIC_ALLOWLIST }) {
  const errors = [];
  for (const relFile of files || []) {
    const normalizedRel = relFile.replace(/\\/g, "/");
    if (isAllowlisted(normalizedRel, allowlist)) {
      continue;
    }
    const fullPath = path.resolve(rootDir, relFile);
    if (!fs.existsSync(fullPath) || !fs.statSync(fullPath).isFile()) {
      continue;
    }
    const lines = fs.readFileSync(fullPath, "utf8").split(/\r?\n/);
    for (let i = 0; i < lines.length; i++) {
      if (CYRILLIC_RE.test(lines[i])) {
        errors.push(`${normalizedRel}:${i + 1}: Cyrillic characters are not allowed in tracked Markdown (unless allowlisted with reason)`);
      }
    }
  }
  return errors;
}

function checkDoneTaskPrReference(markdown) {
  if (!TASK_STATUS_DONE_RE.test(markdown || "")) {
    return null;
  }
  const lines = (markdown || "").split(/\r?\n/);
  let historyIdx = -1;
  for (let i = 0; i < lines.length; i++) {
    if (/^##\s+History\s*$/.test(lines[i].trim())) {
      historyIdx = i;
      break;
    }
  }
  if (historyIdx === -1) {
    return "task has Status: done but is missing a `## History` section with a PR reference (#<number> or PR URL)";
  }
  for (let i = historyIdx + 1; i < lines.length; i++) {
    const trimmed = lines[i].trim();
    if (/^##\s+/.test(trimmed)) {
      break;
    }
    if (PR_REF_RE.test(trimmed)) {
      return null;
    }
  }
  return "task has Status: done but `## History` has no PR reference (#<number> or PR URL)";
}

function checkUniqueJournalIds(markdown) {
  const errors = [];
  const seen = new Map();
  const lines = (markdown || "").split(/\r?\n/);
  for (let i = 0; i < lines.length; i++) {
    const match = lines[i].match(JOURNAL_ID_RE);
    if (!match) {
      continue;
    }
    const id = `D${match[1]}`;
    const lineNum = i + 1;
    if (seen.has(id)) {
      errors.push(`docs/journal.md:${lineNum}: duplicate journal ID ${id} (first seen at line ${seen.get(id)})`);
    } else {
      seen.set(id, lineNum);
    }
  }
  return errors;
}

function escapeRegex(value) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

function globToRegex(glob) {
  const escaped = glob.split("*").map(escapeRegex).join(".*");
  return new RegExp(`^${escaped}$`);
}

function parseDomainConceptRegistry(markdown) {
  const lines = (markdown || "").split(/\r?\n/);
  const startIdx = lines.findIndex((line) => /^##\s+Domain\s+Concepts\s*$/i.test(line.trim()));
  if (startIdx === -1) {
    return [];
  }

  const tableLines = [];
  for (let i = startIdx + 1; i < lines.length; i++) {
    const trimmed = lines[i].trim();
    if (/^##\s+/.test(trimmed)) {
      break;
    }
    if (trimmed.startsWith("|")) {
      tableLines.push(trimmed);
    }
  }
  if (tableLines.length < 3) {
    return [];
  }

  const entries = [];
  const patternRe = /`([^`]+)`(?:\s*\(\s*(enum|holds\s+`([^`]+)`)\s*\))?/g;
  for (const row of tableLines.slice(1)) {
    const cells = row
      .replace(/^\|/, "")
      .replace(/\|$/, "")
      .split("|")
      .map((cell) => cell.trim());
    if (cells.length < 4 || cells.every((cell) => /^:?-{3,}:?$/.test(cell))) {
      continue;
    }
    const concept = cells[0].replace(/^`|`$/g, "").trim();
    const owningModule = cells[1].replace(/^`|`$/g, "").trim();
    const taskMatch = cells[2].match(/\bT\d+\.\d+\b/);
    const owningTask = taskMatch ? taskMatch[0] : cells[2].replace(/^`|`$/g, "").trim();

    const patterns = [];
    patternRe.lastIndex = 0;
    let m;
    while ((m = patternRe.exec(cells[3])) !== null) {
      const glob = m[1].trim();
      const qualifier = (m[2] || "").trim();
      const requiresTypeRef = (m[3] || "").trim() || null;
      patterns.push({
        glob,
        enumOnly: qualifier === "enum",
        requiresTypeRef,
        nameRegex: globToRegex(glob),
      });
    }

    if (concept && owningModule && patterns.length > 0) {
      entries.push({ concept, owningModule, owningTask, patterns });
    }
  }
  return entries;
}

function detectSpecOwningModules(markdown) {
  const modules = new Set();
  const firstHeading = (markdown || "").split(/\r?\n/).find((line) => /^#\s+/.test(line.trim()));
  if (!firstHeading) {
    return modules;
  }
  const modRe = /`(:[a-z0-9:*_-]+)`/gi;
  let m;
  while ((m = modRe.exec(firstHeading)) !== null) {
    modules.add(m[1]);
  }
  return modules;
}

function extractDefinedTypeNames(line) {
  const names = new Set();
  const declRe = /(?:(?:data|sealed|enum|value|abstract|open|inline)\s+)*(?:class|interface|object|typealias)\s+([A-Z][A-Za-z0-9_]*)\b/g;
  let m;
  while ((m = declRe.exec(line)) !== null) {
    names.add(m[1]);
  }
  const bulletMatch = line.match(
    /^\s*-\s+(?:\*\*)?`([A-Z][A-Za-z0-9_]*)(?:\s*\([^)]*\))?`(?:\*\*)?\s*(?:—|-|:|\s+(?:sealed|enum|closed\s+enum|value\s+type|data\s+class|class|interface|object))/
  );
  if (bulletMatch) {
    names.add(bulletMatch[1]);
  }
  const inlineKindRe = /`(?:[^`]*:\s*)?([A-Z][A-Za-z0-9_]*)`\s+(?:(?:closed\s+)?enum|sealed\s+(?:hierarchy|interface|class)|data\s+class|value\s+type)\b/g;
  while ((m = inlineKindRe.exec(line)) !== null) {
    names.add(m[1]);
  }
  return [...names];
}

function lineLinksTask(line, taskId) {
  if (!taskId) {
    return false;
  }
  const escaped = escapeRegex(taskId);
  const linkByLabel = new RegExp(`\\[[^\\]]*\\b${escaped}\\b[^\\]]*\\]\\([^)]+\\)`);
  const linkByTarget = new RegExp(`\\[[^\\]]+\\]\\([^)]*\\b${escaped}\\b[^)]*\\)`);
  return linkByLabel.test(line) || linkByTarget.test(line);
}

function checkSpecConceptOwnership({ rootDir, files }) {
  const registryPath = path.resolve(rootDir, REGISTRY_SPEC_PATH);
  if (!fs.existsSync(registryPath)) {
    return [];
  }
  const entries = parseDomainConceptRegistry(fs.readFileSync(registryPath, "utf8"));
  if (entries.length === 0) {
    return [];
  }

  const errors = [];
  for (const relFile of files || []) {
    const normalizedRel = relFile.replace(/\\/g, "/");
    if (!MODULE_SPEC_RE.test(normalizedRel)) {
      continue;
    }
    const fullPath = path.resolve(rootDir, relFile);
    if (!fs.existsSync(fullPath) || !fs.statSync(fullPath).isFile()) {
      continue;
    }
    const content = fs.readFileSync(fullPath, "utf8");
    const specModules = detectSpecOwningModules(content);
    const lines = content.split(/\r?\n/);

    for (let i = 0; i < lines.length; i++) {
      const line = lines[i];
      const definedNames = extractDefinedTypeNames(line);
      if (definedNames.length === 0) {
        continue;
      }
      for (const typeName of definedNames) {
        for (const entry of entries) {
          if (specModules.has(entry.owningModule)) {
            continue;
          }
          const matched = entry.patterns.some((pattern) => {
            if (!pattern.nameRegex.test(typeName)) {
              return false;
            }
            if (pattern.enumOnly && !/\benum\b/i.test(line)) {
              return false;
            }
            if (pattern.requiresTypeRef && !new RegExp(`\\b${escapeRegex(pattern.requiresTypeRef)}\\b`).test(line)) {
              return false;
            }
            return true;
          });
          if (matched && !lineLinksTask(line, entry.owningTask)) {
            errors.push(
              `${normalizedRel}:${i + 1}: defines type "${typeName}" matching concept "${entry.concept}" ` +
                `owned by ${entry.owningModule} (${entry.owningTask}); link ${entry.owningTask} on this line or reuse the owning module's type`
            );
          }
        }
      }
    }
  }
  return errors;
}

function hasOwnerApprovedExceptionInHistory(markdown) {
  const lines = (markdown || "").split(/\r?\n/);
  let inHistory = false;
  for (const line of lines) {
    const trimmed = line.trim();
    if (/^##\s+History\s*$/.test(trimmed)) {
      inHistory = true;
      continue;
    }
    if (inHistory && /^##\s+/.test(trimmed)) {
      break;
    }
    if (inHistory && OWNER_APPROVED_EXCEPTION_RE.test(trimmed)) {
      return true;
    }
  }
  return false;
}

function checkTaskConceptDependencies({ rootDir, files }) {
  const tasks = [];
  const statusByTaskId = new Map();

  for (const relFile of files || []) {
    const normalizedRel = relFile.replace(/\\/g, "/");
    if (!TASK_FILE_RE.test(normalizedRel)) {
      continue;
    }
    const fullPath = path.resolve(rootDir, relFile);
    if (!fs.existsSync(fullPath) || !fs.statSync(fullPath).isFile()) {
      continue;
    }
    const content = fs.readFileSync(fullPath, "utf8");
    const idMatch = content.match(/^#\s+(T\d+\.\d+)\b/m) || normalizedRel.match(/\b(T\d+\.\d+)\b/);
    const statusMatch = content.match(TASK_STATUS_RE);
    const taskId = idMatch ? idMatch[1] : null;
    const status = statusMatch ? statusMatch[1].trim().toLowerCase() : "";
    if (taskId) {
      statusByTaskId.set(taskId, status);
    }

    const usesMatch = content.match(TASK_USES_CONCEPTS_RE);
    const usesLine = usesMatch ? usesMatch[1].trim() : "";
    const usesConcepts =
      usesLine && !/^none$/i.test(usesLine) ? [...new Set(usesLine.match(TASK_ID_RE) || [])] : [];
    tasks.push({
      normalizedRel,
      status,
      usesConcepts,
      hasException: hasOwnerApprovedExceptionInHistory(content),
    });
  }

  const errors = [];
  for (const task of tasks) {
    if ((task.status !== "in progress" && task.status !== "done") || task.usesConcepts.length === 0) {
      continue;
    }
    if (task.hasException) {
      continue;
    }
    for (const depId of task.usesConcepts) {
      if (!statusByTaskId.has(depId)) {
        errors.push(`${task.normalizedRel}: Uses concepts lists unknown owning task ${depId}`);
      } else {
        const depStatus = statusByTaskId.get(depId);
        if (depStatus !== "done") {
          errors.push(
            `${task.normalizedRel}: task is "${task.status}" while concept-owning task ${depId} is "${depStatus}" ` +
              `(expected "done", or record an owner-approved exception in ## History)`
          );
        }
      }
    }
  }
  return errors;
}

function isExternalLink(target) {
  return /^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(target);
}

function checkDocs({
  rootDir,
  files,
  trackedFiles = [],
  changedFiles = [],
  courseworkAllowlist = COURSEWORK_TERM_ALLOWLIST,
  cyrillicAllowlist = MARKDOWN_CYRILLIC_ALLOWLIST,
}) {
  const errors = [];
  const warnings = [];
  const headingsCache = new Map();

  function getHeadingsFor(fullPath) {
    if (!headingsCache.has(fullPath)) {
      const content = fs.readFileSync(fullPath, "utf8");
      headingsCache.set(fullPath, extractHeadings(content));
    }
    return headingsCache.get(fullPath);
  }

  for (const relFile of files) {
    const normalizedRel = relFile.replace(/\\/g, "/");
    const fullPath = path.resolve(rootDir, relFile);
    if (!fs.existsSync(fullPath)) {
      errors.push(`${normalizedRel}: file not found`);
      continue;
    }

    const content = fs.readFileSync(fullPath, "utf8");
    headingsCache.set(fullPath, extractHeadings(content));

    if (ADR_FILE_RE.test(normalizedRel)) {
      const statusError = checkAdrStatus(content);
      if (statusError) {
        errors.push(`${normalizedRel}: ${statusError}`);
      }
    }

    if (TASK_FILE_RE.test(normalizedRel)) {
      const prError = checkDoneTaskPrReference(content);
      if (prError) {
        errors.push(`${normalizedRel}: ${prError}`);
      }
    }

    if (normalizedRel === "docs/journal.md") {
      errors.push(...checkUniqueJournalIds(content));
    }

    for (const { target, line } of extractLinks(content)) {
      if (isExternalLink(target)) {
        continue;
      }

      const hashIdx = target.indexOf("#");
      const rawPathPart = hashIdx === -1 ? target : target.slice(0, hashIdx);
      const rawAnchor = hashIdx === -1 ? "" : target.slice(hashIdx + 1);
      const pathPart = safeDecode(rawPathPart.split("?")[0]);
      const anchor = safeDecode(rawAnchor).toLowerCase();

      const targetFullPath = pathPart
        ? path.resolve(path.dirname(fullPath), pathPart)
        : fullPath;

      if (!fs.existsSync(targetFullPath)) {
        errors.push(`${normalizedRel}:${line}: broken link target "${target}" (file not found)`);
        continue;
      }

      if (anchor) {
        const stat = fs.statSync(targetFullPath);
        if (!stat.isFile()) {
          errors.push(`${normalizedRel}:${line}: broken anchor "${target}" (target is not a file)`);
          continue;
        }
        const headings = getHeadingsFor(targetFullPath);
        if (!headings.has(anchor)) {
          errors.push(`${normalizedRel}:${line}: broken anchor "${target}" (no matching heading "#${anchor}")`);
        }
      }
    }
  }

  errors.push(...checkMarkdownCyrillic({ rootDir, files, allowlist: cyrillicAllowlist }));
  errors.push(...checkCourseworkTerms({ rootDir, trackedFiles, allowlist: courseworkAllowlist }));
  errors.push(...checkSpecConceptOwnership({ rootDir, files }));
  errors.push(...checkTaskConceptDependencies({ rootDir, files }));
  if (files.some((f) => f.replace(/\\/g, "/") === "docs/architecture.md")) {
    errors.push(...checkArchitectureMap({ rootDir }));
  }

  const archWarning = checkArchitectureWithoutAdr(changedFiles);
  if (archWarning) {
    warnings.push(archWarning);
  }

  return { errors, warnings };
}

function runGit(args, cwd) {
  return spawnSync("git", args, {
    cwd,
    encoding: "utf8",
    stdio: ["ignore", "pipe", "pipe"],
  });
}

function parseCliArgs(argv = process.argv.slice(2), env = process.env) {
  let rootDir = DEFAULT_ROOT;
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

function getTrackedFiles(rootDir) {
  const res = runGit(["ls-files"], rootDir);
  if (res.status !== 0) {
    throw new Error(`git ls-files failed: ${(res.stderr || res.stdout || "").trim()}`);
  }
  return (res.stdout || "")
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter(Boolean);
}

function getTrackedMarkdownFiles(rootDir) {
  const res = runGit(["ls-files", "*.md"], rootDir);
  if (res.status !== 0) {
    throw new Error(`git ls-files failed: ${(res.stderr || res.stdout || "").trim()}`);
  }
  return (res.stdout || "")
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter(Boolean);
}

function getChangedFilesSinceBase(rootDir, baseRef) {
  const mergeBaseRes = runGit(["merge-base", baseRef, "HEAD"], rootDir);
  const diffBase =
    mergeBaseRes.status === 0 && mergeBaseRes.stdout.trim()
      ? mergeBaseRes.stdout.trim()
      : baseRef;

  const diffRes = runGit(["diff", "--name-only", diffBase], rootDir);
  if (diffRes.status !== 0) {
    return [];
  }
  return (diffRes.stdout || "")
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter(Boolean);
}

function main() {
  const { rootDir, baseRef } = parseCliArgs();
  const files = getTrackedMarkdownFiles(rootDir);
  const trackedFiles = getTrackedFiles(rootDir);
  const changedFiles = getChangedFilesSinceBase(rootDir, baseRef);
  const { errors, warnings } = checkDocs({ rootDir, files, trackedFiles, changedFiles });

  for (const warning of warnings) {
    console.warn(`WARN: ${warning}`);
    if (process.env.GITHUB_ACTIONS === "true") {
      console.log(`::warning::${warning}`);
    }
  }

  if (errors.length > 0) {
    for (const err of errors) {
      console.error(`ERROR: ${err}`);
    }
    process.exit(1);
  }

  console.log(`Docs check passed (${files.length} markdown files).`);
  process.exit(0);
}

if (require.main === module) {
  main();
}

module.exports = {
  COURSEWORK_TERM_ALLOWLIST,
  MARKDOWN_CYRILLIC_ALLOWLIST,
  slugifyHeading,
  extractHeadings,
  extractLinks,
  checkAdrStatus,
  checkArchitectureWithoutAdr,
  checkCourseworkTerms,
  checkMarkdownCyrillic,
  checkDoneTaskPrReference,
  checkUniqueJournalIds,
  parseDomainConceptRegistry,
  checkSpecConceptOwnership,
  checkTaskConceptDependencies,
  checkDocs,
};
