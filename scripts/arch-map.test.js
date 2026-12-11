"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const {
  MARKER_START,
  MARKER_END,
  parseModuleCatalog,
  parseIncludedModules,
  renderModuleGraph,
  renderRuntimeDataFlow,
  checkArchitectureMap,
} = require("./arch-map");

const ARCH_MAP_SCRIPT = path.join(__dirname, "arch-map.js");

function withTempRepo(fileMap, fn) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ddiary-arch-map-"));
  try {
    for (const [relPath, content] of Object.entries(fileMap)) {
      const fullPath = path.join(dir, relPath);
      fs.mkdirSync(path.dirname(fullPath), { recursive: true });
      fs.writeFileSync(fullPath, content, "utf8");
    }
    return fn(dir);
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
}

const SAMPLE_CATALOG_MD = [
  "# Architecture",
  "### 2.1. Module Dependency Graph",
  MARKER_START,
  MARKER_END,
  "### 2.2. Module Catalog (KMP vs Android)",
  "| Module | Level | Target | Component | Runtime role | Allowed project dependencies | Responsibility |",
  "| :--- | :---: | :---: | :---: | :---: | :--- | :--- |",
  "| `:core:domain` | A | **KMP** | `C01` | `domain` | `none` | Domain types |",
  "| `:core:data` | A | **KMP** | `C03` | `storage` | `:core:domain` | Storage |",
  "| `:diary` | A | **KMP** | `C04` | `use-case` | `:core:data`, `:core:domain` | Diary |",
  "| `:insights` | B | **KMP** | `C07` | `use-case` | `:core:data`, `:core:domain` | Insights |",
  "| `:data-f` | F | **KMP** | `C08` | `storage` | `:core:domain` | Level F DB |",
  "| `:app-store` | App (A) | **Android** | `C11` | `app` | `Level A` | Store app |",
  "| `:app-full` | App (A+B+F) | **Android** | `C11` | `app` | `Level A, Level B, Level F` | Full app |",
  "| `:arch-test` | Dev | **JVM** | `C02` | `dev` | `none` | Konsist |",
  "### 2.3. Edition Dependency Rule",
].join("\n");

describe("parseModuleCatalog and parseIncludedModules", () => {
  it("parses all columns from Section 2.2 Module Catalog", () => {
    const modules = parseModuleCatalog(SAMPLE_CATALOG_MD);
    assert.equal(modules.length, 8);
    assert.deepEqual(modules[0], {
      module: ":core:domain", level: "A", target: "KMP", component: "C01", runtimeRole: "domain", allowedDeps: [],
    });
    assert.deepEqual(modules[6], {
      module: ":app-full", level: "App (A+B+F)", target: "Android", component: "C11", runtimeRole: "app", allowedDeps: ["Level A", "Level B", "Level F"],
    });
    assert.deepEqual(modules[7], {
      module: ":arch-test", level: "Dev", target: "JVM", component: "C02", runtimeRole: "dev", allowedDeps: [],
    });
  });

  it("extracts module paths from include(...) calls in settings.gradle.kts", () => {
    const kts = 'include(":core:domain")\ninclude(":meal-ai", ":meal-ai:openai-compat")\n// include(":ignored")\ninclude(":arch-test")\n';
    assert.deepEqual([...parseIncludedModules(kts)].sort(), [":arch-test", ":core:domain", ":meal-ai", ":meal-ai:openai-compat"]);
  });
});

describe("renderModuleGraph", () => {
  it("groups by level, labels with module/component/target, renders edges and implemented/planned classes without HTML", () => {
    const modules = parseModuleCatalog(SAMPLE_CATALOG_MD);
    const mermaid = renderModuleGraph(modules, new Set([":core:domain", ":arch-test"]));

    assert.match(mermaid, /^flowchart TD$/m);
    assert.match(mermaid, /subgraph App\["App — Composition Roots"\]/);
    assert.match(mermaid, /subgraph LevelF\["Level F — Modeling & Direct CGM \(full only\)"\]/);
    assert.match(mermaid, /subgraph LevelB\["Level B — Analytics & Thresholds \(full only\)"\]/);
    assert.match(mermaid, /subgraph LevelA\["Level A — Core, Diary, UI & Platform Adapters \(store \+ full\)"\]/);
    assert.match(mermaid, /subgraph Dev\["Dev — Developer Tools & Verification \(not shipped\)"\]/);
    assert.match(mermaid, /CORE_DOMAIN\[":core:domain \[C01, KMP\]"\]/);
    assert.match(mermaid, /ARCH_TEST\[":arch-test \[C02, JVM\]"\]/);
    assert.equal(/<[^>]+>/.test(mermaid), false, "Mermaid output must not contain HTML tags");
    assert.match(mermaid, /APP_STORE --> LevelA/);
    assert.match(mermaid, /APP_FULL --> LevelA/);
    assert.match(mermaid, /APP_FULL --> LevelB/);
    assert.match(mermaid, /APP_FULL --> LevelF/);
    assert.match(mermaid, /DIARY --> CORE_DATA/);
    assert.match(mermaid, /classDef implemented /);
    assert.match(mermaid, /classDef planned /);
    assert.match(mermaid, /class CORE_DOMAIN,ARCH_TEST implemented/);
    assert.match(mermaid, /class .*CORE_DATA.* planned/);
  });
});

describe("renderRuntimeDataFlow", () => {
  it("derives runtime flow purely from runtimeRole without hardcoded module names", () => {
    const m = (module, level, target, component, runtimeRole) => ({ module, level, target, component, runtimeRole, allowedDeps: [] });
    const customModules = [
      m(":src:alpha", "A", "KMP", "C06", "source-pull"), m(":src:beta", "A", "Android", "C06", "source-push"),
      m(":db:level-a", "A", "KMP", "C03", "storage"), m(":uc:main", "A", "KMP", "C04", "use-case"),
      m(":uc:analytics", "B", "KMP", "C07", "use-case"), m(":ui:shared", "A", "Android", "C10", "ui"),
      m(":surf:widget", "A", "Android", "C11", "widget"), m(":surf:watch", "A", "Android", "C11", "watch"),
      m(":ai:core", "A", "KMP", "C05", "meal-ai"), m(":ai:llm", "A", "KMP", "C05", "llm"),
      m(":ai:provider", "A", "KMP", "C05", "llm-adapter"),
    ];
    const mermaid = renderRuntimeDataFlow(customModules, new Set([":ai:core", ":ai:provider"]));

    assert.match(mermaid, /^flowchart LR$/m);
    assert.equal(/<[^>]+>/.test(mermaid), false, "Mermaid output must not contain HTML tags");
    assert.match(mermaid, /SRC_ALPHA -->\|"per-entity inputs"\| UC_MAIN/);
    assert.match(mermaid, /SRC_BETA -->\|"per-entity inputs"\| UC_MAIN/);
    assert.match(mermaid, /UI_SHARED -->\|"manual entry"\| UC_MAIN/);
    assert.match(mermaid, /UC_MAIN -->\|"repository ports"\| DB_LEVEL_A/);
    assert.match(mermaid, /DB_LEVEL_A --> SQLITE_DB/);
    assert.match(mermaid, /UC_MAIN -->\|"queries \/ change stream"\| UI_SHARED/);
    assert.match(mermaid, /UC_MAIN -->\|"ports \/ change stream"\| UC_ANALYTICS/);
    assert.match(mermaid, /UC_MAIN -->\|"ports \/ change stream"\| SURF_WIDGET/);
    assert.match(mermaid, /UC_MAIN -->\|"ports \/ change stream"\| SURF_WATCH/);
    assert.match(mermaid, /UI_SHARED -->\|"MealVisionAnalyzer"\| AI_CORE/);
    assert.match(mermaid, /AI_CORE -->\|"LlmClient \/ policy"\| AI_LLM/);
    assert.match(mermaid, /AI_LLM -->\|"LlmClient port"\| AI_PROVIDER/);
    assert.match(mermaid, /AI_CORE -->\|"confirmed MealDraft -> MealEntryService"\| UC_MAIN/);
    assert.match(mermaid, /class AI_CORE,AI_PROVIDER implemented/);
    assert.match(mermaid, /class .*DB_LEVEL_A.* planned/);
  });
});

describe("checkArchitectureMap and CLI (--write / --check)", () => {
  const sampleSettings = 'include(":core:domain")\ninclude(":arch-test")\n';

  it("reports missing markers and stale blocks, then passes after --write and detects drift", () => {
    const withoutMarkers = SAMPLE_CATALOG_MD.replace(`${MARKER_START}\n`, "").replace(`${MARKER_END}\n`, "");
    withTempRepo({ "docs/architecture.md": withoutMarkers, "settings.gradle.kts": sampleSettings }, (rootDir) => {
      const errs = checkArchitectureMap({ rootDir });
      assert.equal(errs.length, 1);
      assert.match(errs[0], /marker/i);
    });

    withTempRepo({ "docs/architecture.md": SAMPLE_CATALOG_MD, "settings.gradle.kts": sampleSettings }, (rootDir) => {
      assert.equal(checkArchitectureMap({ rootDir }).length, 1);
      assert.equal(spawnSync(process.execPath, [ARCH_MAP_SCRIPT, "--check", "--root", rootDir]).status, 1);
      assert.equal(spawnSync(process.execPath, [ARCH_MAP_SCRIPT, "--write", "--root", rootDir]).status, 0);
      assert.equal(spawnSync(process.execPath, [ARCH_MAP_SCRIPT, "--check", "--root", rootDir]).status, 0);
      assert.deepEqual(checkArchitectureMap({ rootDir }), []);

      fs.writeFileSync(path.join(rootDir, "settings.gradle.kts"), `${sampleSettings}include(":core:data")\n`, "utf8");
      assert.equal(checkArchitectureMap({ rootDir }).length, 1);
    });
  });
});
