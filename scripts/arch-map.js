#!/usr/bin/env node
"use strict";

/**
 * Generates deterministic Mermaid architecture maps in docs/architecture.md
 * Section 2.1 from the Section 2.2 Module Catalog and settings.gradle.kts.
 */

const fs = require("node:fs");
const path = require("node:path");

const DEFAULT_ROOT = path.resolve(__dirname, "..");
const ARCHITECTURE_REL = path.join("docs", "architecture.md");
const SETTINGS_REL = "settings.gradle.kts";
const MARKER_START = "<!-- BEGIN GENERATED: arch-map -->";
const MARKER_END = "<!-- END GENERATED: arch-map -->";
const CATALOG_HEADING_RE = /^###\s+2\.2\.\s+Module\s+Catalog\b/i;

const LEVEL_GROUPS = [
  { key: "App", id: "App", title: "App — Composition Roots" },
  { key: "F", id: "LevelF", title: "Level F — Modeling & Direct CGM (full only)" },
  { key: "B", id: "LevelB", title: "Level B — Analytics & Thresholds (full only)" },
  { key: "A", id: "LevelA", title: "Level A — Core, Diary, UI & Platform Adapters (store + full)" },
  { key: "Dev", id: "Dev", title: "Dev — Developer Tools & Verification (not shipped)" },
];
const LEVEL_DEP_TARGETS = { "Level A": "LevelA", "Level B": "LevelB", "Level F": "LevelF" };
const STATUS_CLASS_DEFS = [
  "    classDef implemented fill:#e8f5e9,stroke:#2e7d32,stroke-width:2px,color:#1b5e20",
  "    classDef planned fill:#f5f5f5,stroke:#757575,stroke-dasharray:5 5,color:#424242",
];

const stripCell = (cell) => cell.trim().replace(/^`|`$/g, "").replace(/^\*\*|\*\*$/g, "").trim();
const toNodeId = (modulePath) => modulePath.replace(/^:+/, "").replace(/[^a-zA-Z0-9]+/g, "_").toUpperCase();

function parseAllowedDeps(rawCell) {
  const cleaned = stripCell(rawCell);
  if (!cleaned || cleaned.toLowerCase() === "none") return [];
  return cleaned.split(",").map(stripCell).filter(Boolean);
}

function extractSectionTableLines(markdown, headingRe) {
  const lines = (markdown || "").split(/\r?\n/);
  const startIdx = lines.findIndex((line) => headingRe.test(line.trim()));
  if (startIdx === -1) return [];
  const tableLines = [];
  for (let i = startIdx + 1; i < lines.length; i++) {
    const trimmed = lines[i].trim();
    if (/^#{1,3}\s+/.test(trimmed)) break;
    if (trimmed.startsWith("|")) tableLines.push(trimmed);
  }
  return tableLines;
}

function parseModuleCatalog(markdown) {
  const tableLines = extractSectionTableLines(markdown, CATALOG_HEADING_RE);
  if (tableLines.length < 3) return [];
  const modules = [];
  for (const row of tableLines.slice(1)) {
    const cells = row.replace(/^\|/, "").replace(/\|$/, "").split("|").map((c) => c.trim());
    if (cells.length < 6 || cells.every((c) => /^:?-{3,}:?$/.test(c))) continue;
    const mod = stripCell(cells[0]);
    if (!mod.startsWith(":")) continue;
    modules.push({
      module: mod,
      level: stripCell(cells[1]),
      target: stripCell(cells[2]),
      component: stripCell(cells[3]),
      runtimeRole: stripCell(cells[4]),
      allowedDeps: parseAllowedDeps(cells[5]),
    });
  }
  return modules;
}

function parseIncludedModules(settingsKts) {
  const included = new Set();
  for (const rawLine of (settingsKts || "").split(/\r?\n/)) {
    const line = rawLine.replace(/\/\/.*$/, "");
    for (const callMatch of line.matchAll(/\binclude\s*\(([^)]*)\)/g)) {
      for (const argMatch of callMatch[1].matchAll(/"(:[^"]+)"/g)) included.add(argMatch[1]);
    }
  }
  return included;
}

function formatStatusClasses(modules, includedModules) {
  const implemented = modules.filter((m) => includedModules.has(m.module)).map((m) => toNodeId(m.module));
  const planned = modules.filter((m) => !includedModules.has(m.module)).map((m) => toNodeId(m.module));
  const lines = [...STATUS_CLASS_DEFS];
  if (implemented.length > 0) lines.push(`    class ${implemented.join(",")} implemented`);
  if (planned.length > 0) lines.push(`    class ${planned.join(",")} planned`);
  return lines;
}

function appendSubgraph(lines, id, title, items, extraNodes = []) {
  if (items.length === 0 && extraNodes.length === 0) return;
  lines.push(`    subgraph ${id}["${title}"]`);
  for (const item of items) lines.push(`        ${item.id}["${item.label}"]`);
  for (const node of extraNodes) lines.push(`        ${node}`);
  lines.push("    end");
}

function appendEdges(lines, fromIds, toIds, edgeLabel = null) {
  const arrow = edgeLabel ? `-->|"${edgeLabel}"|` : "-->";
  for (const fromId of fromIds) {
    for (const toId of toIds) lines.push(`    ${fromId} ${arrow} ${toId}`);
  }
}

function renderModuleGraph(modules, includedModules) {
  const lines = ["flowchart TD"];
  for (const group of LEVEL_GROUPS) {
    const items = modules
      .filter((m) => (m.level.startsWith("App") ? "App" : m.level) === group.key)
      .map((m) => ({ id: toNodeId(m.module), label: `${m.module} [${m.component}, ${m.target}]` }));
    if (items.length > 0) {
      appendSubgraph(lines, group.id, group.title, items);
      lines.push("");
    }
  }
  for (const mod of modules) {
    appendEdges(lines, [toNodeId(mod.module)], mod.allowedDeps.map((dep) => LEVEL_DEP_TARGETS[dep] || toNodeId(dep)));
  }
  lines.push("", ...formatStatusClasses(modules, includedModules));
  return lines.join("\n");
}

function renderRuntimeDataFlow(modules, includedModules) {
  const byRole = (role, level) => modules.filter((m) => m.runtimeRole === role && (!level || m.level === level));
  const toItems = (list, suffixFn) => list.map((m) => ({ id: toNodeId(m.module), label: `${m.module} (${suffixFn(m)})` }));
  const ids = (list) => list.map((m) => toNodeId(m.module));

  const sourcesA = [...byRole("source-pull", "A"), ...byRole("source-push", "A")];
  const diaryUseCases = byRole("use-case", "A");
  const insightsUseCases = byRole("use-case", "B");
  const storageA = byRole("storage", "A");
  const uiNodes = byRole("ui");
  const widgetNodes = byRole("widget");
  const watchNodes = byRole("watch");
  const mealAiNodes = byRole("meal-ai");
  const llmNodes = byRole("llm");
  const llmAdapters = byRole("llm-adapter");
  const dbIds = storageA.length > 0 ? ["SQLITE_DB"] : [];

  const lines = ["flowchart LR"];
  appendSubgraph(lines, "Sources", "Data Sources", toItems(sourcesA, (m) => m.runtimeRole));
  appendSubgraph(lines, "EntryServices", "Router, Entry Services & Ports", toItems(diaryUseCases, () => "router / entry services"));
  appendSubgraph(lines, "Storage", "Persistence Adapter & Storage", toItems(storageA, () => "SQLDelight adapter"), storageA.length > 0 ? ['SQLITE_DB["SQLite Database"]'] : []);
  appendSubgraph(lines, "Analytics", "Analytics & Alerts", toItems(insightsUseCases, (m) => m.runtimeRole));
  appendSubgraph(lines, "Surfaces", "UI, Widget & Watch", toItems([...uiNodes, ...widgetNodes, ...watchNodes], (m) => m.runtimeRole));
  appendSubgraph(lines, "MealAi", "Meal AI & LLM Path", toItems([...mealAiNodes, ...llmNodes, ...llmAdapters], (m) => m.runtimeRole));

  lines.push("");
  appendEdges(lines, ids(sourcesA), ids(diaryUseCases), "per-entity inputs");
  appendEdges(lines, ids(uiNodes), ids(diaryUseCases), "manual entry");
  appendEdges(lines, ids(diaryUseCases), ids(storageA), "repository ports");
  appendEdges(lines, ids(storageA), dbIds);
  appendEdges(lines, ids(diaryUseCases), ids(uiNodes), "queries / change stream");
  appendEdges(lines, ids(diaryUseCases), ids(insightsUseCases), "ports / change stream");
  appendEdges(lines, ids(diaryUseCases), ids([...widgetNodes, ...watchNodes]), "ports / change stream");
  appendEdges(lines, ids(insightsUseCases), ids(uiNodes));
  appendEdges(lines, ids(uiNodes), ids(mealAiNodes), "MealVisionAnalyzer");
  if (llmNodes.length > 0) {
    appendEdges(lines, ids(mealAiNodes), ids(llmNodes), "LlmClient / policy");
    appendEdges(lines, ids(llmNodes), ids(llmAdapters), "LlmClient port");
  } else {
    appendEdges(lines, ids(mealAiNodes), ids(llmAdapters), "LlmClient port");
  }
  appendEdges(lines, ids(mealAiNodes), ids(diaryUseCases), "confirmed MealDraft -> MealEntryService");

  const rendered = [...sourcesA, ...diaryUseCases, ...storageA, ...insightsUseCases, ...uiNodes, ...widgetNodes, ...watchNodes, ...mealAiNodes, ...llmNodes, ...llmAdapters];
  lines.push("", ...formatStatusClasses(rendered, includedModules));
  return lines.join("\n");
}

function renderArchitectureMap(modules, includedModules) {
  return [
    "*Generated from Section 2.2 Module Catalog and `settings.gradle.kts` (`node scripts/arch-map.js --write`). Solid green nodes are implemented; dashed gray nodes are planned.*",
    "", "#### Module Dependency Graph", "", "```mermaid", renderModuleGraph(modules, includedModules), "```",
    "", "#### Runtime Data Flow", "", "```mermaid", renderRuntimeDataFlow(modules, includedModules), "```",
  ].join("\n");
}

function findMarkerBounds(markdown) {
  const startIdx = markdown.indexOf(MARKER_START);
  const endIdx = markdown.indexOf(MARKER_END);
  return startIdx === -1 || endIdx === -1 || endIdx < startIdx ? null : { startIdx, endIdx };
}

function updateArchitectureMarkdown(markdown, generatedBlock) {
  const bounds = findMarkerBounds(markdown);
  if (!bounds) throw new Error(`Missing ${MARKER_START} / ${MARKER_END} markers in docs/architecture.md`);
  const eol = markdown.includes("\r\n") ? "\r\n" : "\n";
  return `${markdown.slice(0, bounds.startIdx + MARKER_START.length)}${eol}${generatedBlock.replace(/\r?\n/g, eol)}${eol}${markdown.slice(bounds.endIdx)}`;
}

function checkArchitectureMap({ rootDir }) {
  const archPath = path.resolve(rootDir, ARCHITECTURE_REL);
  const settingsPath = path.resolve(rootDir, SETTINGS_REL);
  if (!fs.existsSync(archPath)) return [];
  const markdown = fs.readFileSync(archPath, "utf8");
  const modules = parseModuleCatalog(markdown);
  if (modules.length === 0) return [];
  if (!fs.existsSync(settingsPath)) return [`${SETTINGS_REL}: missing file required to verify generated architecture map`];
  const bounds = findMarkerBounds(markdown);
  if (!bounds) {
    return [`docs/architecture.md: missing ${MARKER_START} / ${MARKER_END} markers in Section 2.1 (run: node scripts/arch-map.js --write)`];
  }
  const expected = renderArchitectureMap(modules, parseIncludedModules(fs.readFileSync(settingsPath, "utf8"))).replace(/\r?\n/g, "\n").trim();
  const actual = markdown.slice(bounds.startIdx + MARKER_START.length, bounds.endIdx).replace(/\r?\n/g, "\n").trim();
  return actual === expected ? [] : ["docs/architecture.md: generated architecture map is stale (run: node scripts/arch-map.js --write)"];
}

function parseCliArgs(argv = process.argv.slice(2)) {
  let rootDir = DEFAULT_ROOT;
  let mode = "check";
  for (let i = 0; i < argv.length; i++) {
    if (argv[i] === "--write") mode = "write";
    else if (argv[i] === "--check") mode = "check";
    else if (argv[i] === "--root" && i + 1 < argv.length) rootDir = path.resolve(argv[++i]);
    else if (argv[i].startsWith("--root=")) rootDir = path.resolve(argv[i].slice("--root=".length));
  }
  return { rootDir, mode };
}

function main() {
  const { rootDir, mode } = parseCliArgs();
  if (mode === "write") {
    const archPath = path.resolve(rootDir, ARCHITECTURE_REL);
    const markdown = fs.readFileSync(archPath, "utf8");
    const generated = renderArchitectureMap(parseModuleCatalog(markdown), parseIncludedModules(fs.readFileSync(path.resolve(rootDir, SETTINGS_REL), "utf8")));
    fs.writeFileSync(archPath, updateArchitectureMarkdown(markdown, generated), "utf8");
    console.log("Updated docs/architecture.md generated architecture map.");
    process.exit(0);
  }
  const errors = checkArchitectureMap({ rootDir });
  if (errors.length > 0) {
    for (const err of errors) console.error(`ERROR: ${err}`);
    process.exit(1);
  }
  console.log("Architecture map is up to date.");
  process.exit(0);
}

if (require.main === module) main();

module.exports = {
  MARKER_START, MARKER_END, parseModuleCatalog, parseIncludedModules,
  renderModuleGraph, renderRuntimeDataFlow, renderArchitectureMap,
  updateArchitectureMarkdown, checkArchitectureMap,
};
