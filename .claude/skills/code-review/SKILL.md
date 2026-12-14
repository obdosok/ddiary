---
name: code-review
description: Conducts multi-axis code review. Use before merging any change. Use when reviewing code written by yourself, another agent, or a human. Use when you need to assess code quality across multiple dimensions before it enters the main branch.
metadata:
   version: 1.4.0
---

# Code Review (ddiary)

Multi-axis review of the git diff against specs, architecture, ADRs, task files, and project rules — never against the development plan.

*Upstream source: imported in commit `f553813` (`git show f553813:.claude/skills/code-review/SKILL.md`); see also [references/security-checklist.md](references/security-checklist.md) and [references/performance-checklist.md](references/performance-checklist.md).*

## 1. Start With Deterministic Reports

Run or verify these outputs before reading the full diff:

- **`node scripts/check.js`:** must pass (covers `gitleaks`, script tests, `docs-check.js`, Gradle `checkModuleDependencies`, `verifySqlDelightMigration`, `detektAll`, `jvmTest` incl. Konsist `:arch-test`, `:core:data:assemble`, `:ui-core:assembleDebug`, `:ui-full:assembleDebug`, `:app-store:assembleDebug`, and `:app-full:assembleDebug`).
- **Placement and ownership:** **FAIL** if any public type in the diff is missing from, or placed differently than, the owner-approved **Placement table**, or if a concept from `docs/specs/0001-core-domain.md` or `docs/tasks/` is duplicated or out of its owner.
- **`node scripts/pr-size.js`:** flag any commit over **400 lines** without a one-line reason in its commit body; check the whole-branch total against the D107 **~500-line** planning target, and treat anything over the **1000-line** hard limit as a required change — the author must stop and propose a split instead of growing the PR (excluding `gradle/verification-metadata.xml` and lockfiles).
- **Journal & domain evidence:** verify run decisions follow `docs/journal.md` rules (no agent-set `[decided]`, no applied `[idea]`, no unaddressed contradiction) and physiological/glucose-impact claims carry an evidence level (`research` | `observation` | `hypothesis`).

## 2. Five-Axis Audit (Tests First, Then Implementation)

1. **Correctness:** matches `docs/spec.md`, module spec, ADRs, and task `Done when`; edge cases and error paths covered; tests verify public-seam behavior rather than mocks or tautologies.
2. **Readability & Simplicity:** clear names, straightforward flow, no dead code or thin pass-through wrappers, complexity deleted rather than rearranged ("code judo"), comments follow [AGENTS.md](../../../AGENTS.md#development--security-rules).
3. **Architecture:** complies with root `AGENTS.md` and every nested `AGENTS.md` for components in the task's `Components:`; matches the approved Placement table and Design check (second consumer, layer, domain vs technical, names, pattern), and a deviation is a required finding; no ad-hoc spaghetti branching/flags; canonical helpers reused; external data parsed at boundaries; state updates atomic/idempotent; no file pushed from <1,000 to >1,000 lines without decomposition.
4. **Security:** complies with [AGENTS.md](../../../AGENTS.md#development--security-rules) and `docs/security/threat-model.md` (untrusted external input validated, no unapproved dependencies, no secret/health-data/token logging, no dynamic eval or weakened TLS).
5. **Performance:** no N+1 queries, unbounded loops/fetches, missing pagination, or unnecessary sequential async work.

## 3. Severity Labels & Output

Label every finding and group output under `## Standards` and `## Spec` headers:

| Prefix | Meaning |
| :--- | :--- |
| **`Critical:`** | Blocks merge (security, data loss, broken core behavior, Placement-table / concept-registry failure). |
| *(no prefix)* | Required change before merge (including presumptive blockers: missed structural simplification, file >1,000 lines, ad-hoc spaghetti branching, boundary leaks, thin wrappers). |
| **`Nit:`** / **`Optional:`** / **`FYI:`** | Non-blocking polish, suggestion, or note. |

Do not rubber-stamp ("LGTM") or accept "I'll clean it up later". Report `0 findings` to approve, or list actionable findings for remediation.
