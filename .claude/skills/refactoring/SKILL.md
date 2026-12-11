---
name: refactoring
description: "Executes the 'Then Make it Right' discipline: pins behavior, eliminates duplication, deletes accidental complexity ('code judo'), and improves architecture without altering observable behavior."
metadata:
   version: 1.3.0
---

# Refactoring ("Then Make it Right" — ddiary)

Restructure code after Red -> Green without changing observable behavior.

*Upstream source: imported in commit `f553813` (`git show f553813:.claude/skills/refactoring/SKILL.md`).*

## Core Rule

1. **Pin behavior:** confirm existing tests (or new characterization tests) cover current behavior.
2. **Simplify structure:** refactor for clarity, cohesion, and conceptual reduction.
3. **Prove invariance:** `node scripts/check.js` stays green (a failing test during refactoring is a regression).

## ddiary Gates

This repo runs **Kotlin/KMP + Node.js** gates via `node scripts/check.js`:
- **Static analysis & complexity:** `detektAll` (`config/detekt/detekt.yml`).
- **Architecture & hygiene:** `:arch-test` (Konsist) and Gradle `checkModuleDependencies`.
- **Tests:** `jvmTest` and Node script tests (`node --test`).
- *Note:* CRAP score (Kover), automated clone-check, and mutation testing (Pitest) are not installed yet (tracked in `D76`); do not invent numbers for unavailable metrics.

## Structural Checklist

- **Delete complexity ("code judo"):** reframe data shapes or dispatch so branches, helpers, or layers disappear instead of moving mess around.
- **No thin wrappers:** remove pass-through helpers and identity abstractions that add indirection without clarity.
- **Eliminate ad-hoc branching:** replace temporary boolean flags and scattered special cases with typed models or dedicated abstractions.
- **Canonical reuse & boundaries:** reuse existing helpers; keep feature logic out of shared layers; parse external data at boundaries; keep domain logic pure and deterministic.
- **Decompose large files:** split files approaching 1,000 lines into focused modules.
- **Prove invariance:** run `node scripts/check.js` in one call after refactoring.
