"use strict";

const { describe, it } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { spawnSync } = require("node:child_process");

const {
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
} = require("./docs-check");

const DOCS_CHECK_SCRIPT = path.join(__dirname, "docs-check.js");

function withTempRepo(fileMap, fn) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "ddiary-docs-check-"));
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

describe("slugifyHeading and extractHeadings", () => {
  it("converts headings using GitHub slug rules", () => {
    assert.equal(
      slugifyHeading("3.3 Data Sources (PullSource / PushSource) and Single Write Path"),
      "33-data-sources-pullsource--pushsource-and-single-write-path"
    );
    assert.equal(
      slugifyHeading("6.6 Forecast Curve and What-if Mode (Insulin Injection Simulator) — Level F (`full` only)"),
      "66-forecast-curve-and-what-if-mode-insulin-injection-simulator--level-f-full-only"
    );
    assert.equal(
      slugifyHeading("2.2 Storage, Plausibility, and Refresh Frequency (Level A)"),
      "22-storage-plausibility-and-refresh-frequency-level-a"
    );
    assert.equal(
      slugifyHeading("Hello_world & [link text](foo.md)"),
      "hello_world--link-text"
    );
  });

  it("extracts headings outside fenced code blocks and deduplicates repeated slugs", () => {
    const md = [
      "# Title",
      "",
      "## Overview",
      "```markdown",
      "## Not A Heading",
      "```",
      "~~~",
      "### Also Not A Heading",
      "~~~",
      "## Overview",
      "### Overview",
    ].join("\n");

    const slugs = extractHeadings(md);
    assert.deepEqual(
      [...slugs],
      ["title", "overview", "overview-1", "overview-2"]
    );
  });
});

describe("extractLinks and relative link/anchor checks", () => {
  it("ignores links inside fenced code blocks and inline code spans", () => {
    const md = [
      "See [real](target.md#sec) and `[inline](missing.md)`.",
      "```md",
      "[fenced](also-missing.md)",
      "```",
    ].join("\n");

    const links = extractLinks(md);
    assert.deepEqual(links, [{ target: "target.md#sec", line: 1 }]);
  });

  it("passes on valid relative file, directory, anchor, self-anchor, and external links", () => {
    withTempRepo(
      {
        "README.md": [
          "# Home",
          "See [Guide](docs/guide.md#getting-started), [Local](#home),",
          "[Dir](docs/), and [External](https://example.invalid/404).",
        ].join("\n"),
        "docs/guide.md": [
          "# Guide",
          "## Getting Started",
          "Back to [Home](../README.md \"Home title\").",
        ].join("\n"),
      },
      (rootDir) => {
        const result = checkDocs({
          rootDir,
          files: ["README.md", "docs/guide.md"],
          changedFiles: [],
        });
        assert.deepEqual(result.errors, []);
        assert.deepEqual(result.warnings, []);
      }
    );
  });

  it("fails on missing relative files, broken cross-file anchors, and broken self-anchors", () => {
    withTempRepo(
      {
        "README.md": [
          "# Home",
          "Broken file: [Missing](docs/nope.md)",
          "Broken anchor: [Bad Anchor](docs/guide.md#nonexistent)",
          "Broken self: [Self](#missing-heading)",
        ].join("\n"),
        "docs/guide.md": "# Guide\n## Real Section\n",
      },
      (rootDir) => {
        const result = checkDocs({
          rootDir,
          files: ["README.md", "docs/guide.md"],
          changedFiles: [],
        });
        assert.equal(result.errors.length, 3);
        assert.match(result.errors[0], /README\.md:2.*docs\/nope\.md/);
        assert.match(result.errors[1], /README\.md:3.*docs\/guide\.md#nonexistent/);
        assert.match(result.errors[2], /README\.md:4.*#missing-heading/);
      }
    );
  });
});

describe("ADR status check", () => {
  it("accepts Proposed, Accepted, Deprecated, and Superseded by status lines", () => {
    const validStatuses = [
      "Proposed (2026-12-09)",
      "Accepted (2026-01-15)",
      "Deprecated (2026-02-20)",
      "Superseded by [ADR 0004](0004-new.md) (2026-03-01)",
    ];
    for (const status of validStatuses) {
      const md = `# ADR 0001: Title\n\n## Status\n${status}\n\n## Context\nText\n`;
      assert.equal(checkAdrStatus(md), null, `expected valid status: ${status}`);
    }
  });

  it("rejects missing ## Status, empty ## Status, and invalid status lines", () => {
    assert.ok(checkAdrStatus("# ADR 0001: Title\n\n## Context\nNo status\n"));
    assert.ok(checkAdrStatus("# ADR 0001: Title\n\n## Status\n\n## Context\nEmpty\n"));
    assert.ok(checkAdrStatus("# ADR 0001: Title\n\n## Status\nDraft (2026-12-09)\n"));
    assert.ok(checkAdrStatus("# ADR 0001: Title\n\n## Status\nAccepted\n"));
    assert.ok(checkAdrStatus("# ADR 0001: Title\n\n## Status\nSuperseded by ADR 0004 (2026-12-09)\n"));
  });

  it("checks docs/adr/NNNN-*.md files in checkDocs and ignores non-ADR markdown files", () => {
    withTempRepo(
      {
        "docs/adr/0001-valid.md": "# ADR 0001\n\n## Status\nAccepted (2026-12-09)\n",
        "docs/adr/0002-bad.md": "# ADR 0002\n\n## Status\nWIP\n",
        "docs/adr/README.md": "# ADR Index\nNo status section required here.\n",
      },
      (rootDir) => {
        const result = checkDocs({
          rootDir,
          files: ["docs/adr/0001-valid.md", "docs/adr/0002-bad.md", "docs/adr/README.md"],
          changedFiles: [],
        });
        assert.equal(result.errors.length, 1);
        assert.match(result.errors[0], /docs\/adr\/0002-bad\.md/);
      }
    );
  });
});

describe("architecture change without ADR warning", () => {
  it("warns (never fails) when docs/architecture.md changed without any docs/adr/ change", () => {
    const warn = checkArchitectureWithoutAdr(["docs/architecture.md", "README.md"]);
    assert.ok(warn);
    assert.match(warn, /docs\/architecture\.md/);
    assert.match(warn, /docs\/adr\//);

    withTempRepo(
      { "docs/architecture.md": "# Architecture\n" },
      (rootDir) => {
        const result = checkDocs({
          rootDir,
          files: ["docs/architecture.md"],
          changedFiles: ["docs/architecture.md"],
        });
        assert.deepEqual(result.errors, []);
        assert.equal(result.warnings.length, 1);
      }
    );
  });

  it("does not warn when an ADR also changed or architecture.md did not change", () => {
    assert.equal(
      checkArchitectureWithoutAdr(["docs/architecture.md", "docs/adr/0004-new.md"]),
      null
    );
    assert.equal(checkArchitectureWithoutAdr(["README.md", "docs/spec.md"]), null);
  });
});

describe("docs-check CLI", () => {
  it("exits 1 on broken link and exits 0 with WARN on architecture-only change", () => {
    withTempRepo(
      {
        "docs/architecture.md": "# Architecture\n",
        "README.md": "# Home\nSee [Arch](docs/architecture.md).\n",
      },
      (rootDir) => {
        const git = (args) =>
          spawnSync("git", args, { cwd: rootDir, encoding: "utf8" });
        git(["init"]);
        git(["config", "user.email", "test@example.com"]);
        git(["config", "user.name", "Test"]);
        git(["add", "."]);
        git(["commit", "-m", "init"]);
        git(["branch", "-M", "main"]);

        // Modify architecture.md without ADR -> WARN, exit 0
        fs.writeFileSync(
          path.join(rootDir, "docs/architecture.md"),
          "# Architecture\nUpdated.\n",
          "utf8"
        );
        const warnRes = spawnSync(
          process.execPath,
          [DOCS_CHECK_SCRIPT, "--root", rootDir, "--base", "main"],
          { encoding: "utf8" }
        );
        assert.equal(warnRes.status, 0);
        assert.match(warnRes.stderr + warnRes.stdout, /WARN:.*docs\/architecture\.md/);

        // Introduce broken link -> FAIL, exit 1
        fs.writeFileSync(
          path.join(rootDir, "README.md"),
          "# Home\nSee [Missing](docs/missing.md).\n",
          "utf8"
        );
        const failRes = spawnSync(
          process.execPath,
          [DOCS_CHECK_SCRIPT, "--root", rootDir, "--base", "main"],
          { encoding: "utf8" }
        );
        assert.equal(failRes.status, 1);
        assert.match(failRes.stderr, /docs\/missing\.md/);
      }
    );
  });

  it("validates relative links and anchors inside docs/research/ and fails when broken", () => {
    withTempRepo(
      {
        "docs/adr/0001-storage.md": [
          "# ADR 0001: Storage",
          "",
          "## Status",
          "Accepted (2026-12-09)",
          "",
          "## Based on research",
          "- [Research 0001](../research/0001-storage.md#findings)",
        ].join("\n"),
        "docs/research/README.md": [
          "# Research",
          "",
          "- [0001-storage.md](0001-storage.md)",
        ].join("\n"),
        "docs/research/0001-storage.md": [
          "# Research 0001: Storage",
          "",
          "## Findings",
          "SQLDelight fits time-series queries.",
          "",
          "## Used by",
          "- [ADR 0001](../adr/0001-storage.md#status)",
        ].join("\n"),
      },
      (rootDir) => {
        const git = (args) =>
          spawnSync("git", args, { cwd: rootDir, encoding: "utf8" });
        git(["init"]);
        git(["config", "user.email", "test@example.com"]);
        git(["config", "user.name", "Test"]);
        git(["add", "."]);
        git(["commit", "-m", "init"]);
        git(["branch", "-M", "main"]);

        const okRes = spawnSync(
          process.execPath,
          [DOCS_CHECK_SCRIPT, "--root", rootDir, "--base", "main"],
          { encoding: "utf8" }
        );
        assert.equal(okRes.status, 0, okRes.stderr);

        // Break an anchor and a relative file link inside docs/research/
        fs.writeFileSync(
          path.join(rootDir, "docs/research/0001-storage.md"),
          [
            "# Research 0001: Storage",
            "",
            "## Findings",
            "Broken anchor: [ADR](../adr/0001-storage.md#nonexistent)",
            "Broken file: [Missing](../adr/9999-missing.md)",
          ].join("\n"),
          "utf8"
        );
        const failRes = spawnSync(
          process.execPath,
          [DOCS_CHECK_SCRIPT, "--root", rootDir, "--base", "main"],
          { encoding: "utf8" }
        );
        assert.equal(failRes.status, 1);
        assert.match(failRes.stderr, /docs\/research\/0001-storage\.md:4.*#nonexistent/);
        assert.match(failRes.stderr, /docs\/research\/0001-storage\.md:5.*9999-missing\.md/);
      }
    );
  });
});

describe("coursework term check (3a)", () => {
  it("fails on hw<n>, hw <n>, and homework (case-insensitive) in non-allowlisted tracked files", () => {
    withTempRepo(
      {
        "docs/notes.md": "# Notes\nImplemented for HW5.\nAlso hw 3 and Homework here.\n",
        "src/App.kt": "val ok = \"clean\"\nval bad = \"hw2 solution\"\n",
      },
      (rootDir) => {
        const errors = checkCourseworkTerms({
          rootDir,
          trackedFiles: ["docs/notes.md", "src/App.kt"],
          allowlist: {},
        });
        assert.equal(errors.length, 3);
        assert.match(errors[0], /docs\/notes\.md:2/);
        assert.match(errors[1], /docs\/notes\.md:3/);
        assert.match(errors[2], /src\/App\.kt:2/);
      }
    );
  });

  it("allows allowlisted files with a non-empty reason and ignores binary files", () => {
    withTempRepo(
      {
        "docs/legacy.md": "Legacy HW5 reference\n",
      },
      (rootDir) => {
        fs.writeFileSync(path.join(rootDir, "bin.dat"), Buffer.from([0x00, 0x68, 0x77, 0x35]));
        const errors = checkCourseworkTerms({
          rootDir,
          trackedFiles: ["docs/legacy.md", "bin.dat"],
          allowlist: { "docs/legacy.md": "Legacy historical reference" },
        });
        assert.deepEqual(errors, []);
      }
    );
  });
});

describe("markdown Cyrillic check (3b)", () => {
  it("fails on Cyrillic characters in tracked Markdown unless allowlisted with a reason", () => {
    withTempRepo(
      {
        "docs/en.md": "# English\nClean text.\n",
        "docs/ru.md": "# Title\nПривет мир\n",
      },
      (rootDir) => {
        const errors = checkMarkdownCyrillic({
          rootDir,
          files: ["docs/en.md", "docs/ru.md"],
          allowlist: {},
        });
        assert.equal(errors.length, 1);
        assert.match(errors[0], /docs\/ru\.md:2/);

        const allowed = checkMarkdownCyrillic({
          rootDir,
          files: ["docs/en.md", "docs/ru.md"],
          allowlist: { "docs/ru.md": "Localized UI glossary per spec 5.1" },
        });
        assert.deepEqual(allowed, []);
      }
    );
  });
});

describe("done task PR reference check (3c)", () => {
  it("accepts Status: done when History contains #N or a PR URL, and ignores non-done tasks", () => {
    const withHash = "# T02.1\n\n- **Status:** done\n\n## History\n\n- 2026-12-10: status -> done (#42)\n";
    const withUrl = "# T02.2\n\n- **Status:** done\n\n## History\n\n- 2026-12-10: merged in https://github.com/org/repo/pull/7\n";
    const inProgress = "# T02.3\n\n- **Status:** in progress\n\n## History\n\n- 2026-12-10: created\n";

    assert.equal(checkDoneTaskPrReference(withHash), null);
    assert.equal(checkDoneTaskPrReference(withUrl), null);
    assert.equal(checkDoneTaskPrReference(inProgress), null);
  });

  it("fails on Status: done when History lacks a PR reference", () => {
    const missingPr = "# T02.4\n\n- **Status:** done\n\n## History\n\n- 2026-12-10: status -> done\n";
    const err = checkDoneTaskPrReference(missingPr);
    assert.ok(err);
    assert.match(err, /PR reference/i);
  });
});

describe("journal unique D-number check (3d)", () => {
  it("passes when all D-numbers are unique and fails on duplicate D-numbers", () => {
    const unique = [
      "# Journal",
      "- D1 2026-12-08 [→ README] [process] First",
      "- D2 2026-12-09 [idea] [process] Second",
    ].join("\n");
    assert.deepEqual(checkUniqueJournalIds(unique), []);

    const dup = [
      "# Journal",
      "- D65 2026-12-10 [idea] [process] First",
      "- D65 2026-12-10 [idea] [process] Parallel branch collision",
    ].join("\n");
    const errors = checkUniqueJournalIds(dup);
    assert.equal(errors.length, 1);
    assert.match(errors[0], /D65/);
    assert.match(errors[0], /docs\/journal\.md:3/);
  });
});

describe("domain concept registry spec check (T02.23)", () => {
  const sampleRegistrySpec = [
    "# Module Spec: `:core:domain`",
    "",
    "## Domain Concepts",
    "",
    "| Concept | Owning module | Owning task | Type-name patterns |",
    "| :--- | :--- | :--- | :--- |",
    "| `GlucoseValue` | `:core:domain` | [T01.3](../tasks/C01/T01.3.md) | `GlucoseValue` |",
    "| `NaturalUnit` | `:core:domain` | [T01.6](../tasks/C01/T01.6.md) | `*Unit` (enum) |",
    "| `MealComponent` | `:core:domain` | [T01.6](../tasks/C01/T01.6.md) | `*Component` (holds `Macronutrients`) |",
    "",
    "## Public Types",
  ].join("\n");

  it("parses the Domain Concepts table from 0001-core-domain.md", () => {
    const entries = parseDomainConceptRegistry(sampleRegistrySpec);
    assert.equal(entries.length, 3);
    assert.equal(entries[0].concept, "GlucoseValue");
    assert.equal(entries[0].owningModule, ":core:domain");
    assert.equal(entries[0].owningTask, "T01.3");
    assert.equal(entries[1].patterns[0].enumOnly, true);
    assert.equal(entries[2].patterns[0].requiresTypeRef, "Macronutrients");
  });

  it("fails when another module spec defines a type matching a registry pattern without linking the owning task", () => {
    withTempRepo(
      {
        "docs/specs/0001-core-domain.md": sampleRegistrySpec,
        "docs/specs/0002-meal-ai.md": [
          "# Module Spec: `:meal-ai` — Meal AI",
          "",
          "- `enum class PortionUnit { G, ML }`",
          "- `data class MealDraftComponent(val macros: Macronutrients)`",
          "- Uses `GlucoseValue` from `:core:domain`.",
        ].join("\n"),
      },
      (rootDir) => {
        const errors = checkSpecConceptOwnership({
          rootDir,
          files: ["docs/specs/0001-core-domain.md", "docs/specs/0002-meal-ai.md"],
        });
        assert.equal(errors.length, 2);
        assert.match(errors[0], /docs\/specs\/0002-meal-ai\.md:3.*PortionUnit.*T01\.6/);
        assert.match(errors[1], /docs\/specs\/0002-meal-ai\.md:4.*MealDraftComponent.*T01\.6/);
      }
    );
  });

  it("passes when the defining line links the owning task", () => {
    withTempRepo(
      {
        "docs/specs/0001-core-domain.md": sampleRegistrySpec,
        "docs/specs/0002-meal-ai.md": [
          "# Module Spec: `:meal-ai` — Meal AI",
          "",
          "- `enum class PortionUnit { G, ML }` (temporary until [T01.6](../tasks/C01/T01.6.md) lands)",
          "- `data class MealDraftComponent(val macros: Macronutrients)` (moved in [T01.6](../tasks/C01/T01.6.md))",
        ].join("\n"),
      },
      (rootDir) => {
        const errors = checkSpecConceptOwnership({
          rootDir,
          files: ["docs/specs/0001-core-domain.md", "docs/specs/0002-meal-ai.md"],
        });
        assert.deepEqual(errors, []);
      }
    );
  });
});

describe("task Uses concepts dependency check (T02.23)", () => {
  it("fails when an in-progress or done task uses a concept whose owning task is not done", () => {
    withTempRepo(
      {
        "docs/tasks/C01/T01.6-meal.md": "# T01.6: Meal\n\n- **Status:** ready\n\n## History\n- 2026-12-11: created\n",
        "docs/tasks/C05/T05.9-refactor.md": [
          "# T05.9: Refactor",
          "",
          "- **Status:** in progress",
          "- **Uses concepts:** [T01.6](../C01/T01.6-meal.md)",
          "",
          "## History",
          "- 2026-12-11: started",
        ].join("\n"),
      },
      (rootDir) => {
        const errors = checkTaskConceptDependencies({
          rootDir,
          files: ["docs/tasks/C01/T01.6-meal.md", "docs/tasks/C05/T05.9-refactor.md"],
        });
        assert.equal(errors.length, 1);
        assert.match(errors[0], /T05\.9-refactor\.md.*T01\.6.*ready/);
      }
    );
  });

  it("passes when owning task is done, when dependent task is blocked/ready, or when History has an owner-approved exception", () => {
    withTempRepo(
      {
        "docs/tasks/C01/T01.3-glucose.md": "# T01.3: Glucose\n\n- **Status:** done\n\n## History\n- 2026-12-10: done (#1)\n",
        "docs/tasks/C01/T01.6-meal.md": "# T01.6: Meal\n\n- **Status:** ready\n\n## History\n- 2026-12-11: created\n",
        "docs/tasks/C04/T04.1-log.md": [
          "# T04.1: Log",
          "",
          "- **Status:** in progress",
          "- **Uses concepts:** [T01.3](../C01/T01.3-glucose.md)",
          "",
          "## History",
          "- 2026-12-11: started",
        ].join("\n"),
        "docs/tasks/C05/T05.9-refactor.md": [
          "# T05.9: Refactor",
          "",
          "- **Status:** blocked",
          "- **Uses concepts:** [T01.6](../C01/T01.6-meal.md)",
          "",
          "## History",
          "- 2026-12-11: blocked on T01.6",
        ].join("\n"),
        "docs/tasks/C05/T05.5-adapter.md": [
          "# T05.5: Adapter",
          "",
          "- **Status:** in progress",
          "- **Uses concepts:** [T01.6](../C01/T01.6-meal.md)",
          "",
          "## History",
          "- 2026-12-11: owner-approved exception to land before T01.6 (D71)",
        ].join("\n"),
      },
      (rootDir) => {
        const errors = checkTaskConceptDependencies({
          rootDir,
          files: [
            "docs/tasks/C01/T01.3-glucose.md",
            "docs/tasks/C01/T01.6-meal.md",
            "docs/tasks/C04/T04.1-log.md",
            "docs/tasks/C05/T05.9-refactor.md",
            "docs/tasks/C05/T05.5-adapter.md",
          ],
        });
        assert.deepEqual(errors, []);
      }
    );
  });
});

describe("generated architecture map staleness check (T02.25)", () => {
  const {
    MARKER_START,
    MARKER_END,
    parseModuleCatalog,
    parseIncludedModules,
    renderArchitectureMap,
  } = require("./arch-map");

  const settingsKts = 'include(":core:domain")\n';
  const catalogSection = [
    "### 2.2. Module Catalog (KMP vs Android)",
    "",
    "| Module | Level | Target | Component | Runtime role | Allowed project dependencies | Responsibility |",
    "| :--- | :---: | :---: | :---: | :---: | :--- | :--- |",
    "| `:core:domain` | A | **KMP** | `C01` | `domain` | `none` | Domain types |",
    "| `:core:data` | A | **KMP** | `C03` | `storage` | `:core:domain` | Storage |",
  ].join("\n");

  it("fails when markers are missing or generated block is stale, and passes when up to date", () => {
    const missingMarkersMd = `# Arch\n\n### 2.1. Module Dependency Graph\n\n${catalogSection}\n`;
    withTempRepo({ "docs/architecture.md": missingMarkersMd, "settings.gradle.kts": settingsKts }, (rootDir) => {
      const result = checkDocs({ rootDir, files: ["docs/architecture.md"], changedFiles: [] });
      assert.equal(result.errors.length, 1);
      assert.match(result.errors[0], /marker/i);
    });

    const staleMd = `# Arch\n\n### 2.1. Module Dependency Graph\n\n${MARKER_START}\nstale\n${MARKER_END}\n\n${catalogSection}\n`;
    withTempRepo({ "docs/architecture.md": staleMd, "settings.gradle.kts": settingsKts }, (rootDir) => {
      const result = checkDocs({ rootDir, files: ["docs/architecture.md"], changedFiles: [] });
      assert.equal(result.errors.length, 1);
      assert.match(result.errors[0], /stale/i);
    });

    const generated = renderArchitectureMap(parseModuleCatalog(staleMd), parseIncludedModules(settingsKts));
    const freshMd = `# Arch\n\n### 2.1. Module Dependency Graph\n\n${MARKER_START}\n${generated}\n${MARKER_END}\n\n${catalogSection}\n`;
    withTempRepo({ "docs/architecture.md": freshMd, "settings.gradle.kts": settingsKts }, (rootDir) => {
      const result = checkDocs({ rootDir, files: ["docs/architecture.md"], changedFiles: [] });
      assert.deepEqual(result.errors, []);
    });
  });
});
