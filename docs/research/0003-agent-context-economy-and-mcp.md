# 0003: Developer-agent context economy and where MCP fits

## Question

The developer agent (OpenCode, headless) spends most of its input tokens on context it carries from step to step. Which change cuts that context most without losing quality? The candidates are:

- a code-navigation MCP server (symbol lookup instead of whole-file reads);
- a deterministic "context pack" of the task and the spec sections it links;
- moving tasks into an MCP server.

And where in ddiary does a custom MCP server pay off?

## Date

2026-12-17

## Sources

- Lead analysis of one EP03 developer run (T03.14, exported OpenCode session), summarised in journal D149.
- Lead metrics for EP02a and EP03 developer runs (kept outside the repository, D111).
- Model Context Protocol specification: <https://modelcontextprotocol.io/specification>
- Serena (LSP-backed code navigation over MCP): <https://github.com/oraios/serena>
- USDA FoodData Central API: <https://fdc.nal.usda.gov/api-guide>
- Open Food Facts API: <https://openfoodfacts.github.io/openfoodfacts-server/api/>
- Node.js `node:sqlite` (FTS5 built in, Node 22.5+): <https://nodejs.org/api/sqlite.html>

## Findings

### Where the tokens go

The analysed run had 92 steps, and its context grew from 13k to 281k tokens; total input was about 16.5M tokens. Tool output in that run:

| Tool output | Share |
| :--- | :--- |
| File reads | 62% |
| Gradle | 13% |
| grep | 11% |

Every read stays in the context for the rest of the run, so an early whole-file read is paid on every later step.

Fixed context is small by comparison:

| Document | Approx. tokens |
| :--- | :--- |
| Task file | 300 |
| `AGENTS.md` | 2,500 |
| A spec | 6,000–7,000 |
| `architecture.md` | 9,500 |
| Journal | 12,000 |

D149 (fresh fix sessions, lead-written Context list, quiet Gradle) and the RTK trial already target Gradle and grep output.

### Options

1. **Tasks in an MCP server — not recommended.**
   - It saves at most a few hundred tokens per run.
   - It loses the atomic status change in the same PR as the code, review, and `docs-check` link validation.
   - MCP tool schemas are sent with every request.
   - Status changes are the lead's, not the developer's.
2. **Code navigation over MCP (LSP-backed, e.g. Serena) — highest expected gain.**
   - It targets the 62%: "find symbol", "read function", "find references" return tens of lines instead of whole files.
   - It is a new third-party tool that runs code on the machine, so the owner approves it (D132).
   - It is evaluated by the experiment below.
3. **Context pack — cheap and deterministic.**
   - Input: a task id. Output: the task file plus only the spec, ADR and journal sections named in its `Related:` field, cut by heading.
   - It replaces the hand-written Context list (D149) and stops whole-spec reads.
   - It can be a Node script first and an MCP tool later; the code is the same.
4. **Docs search (SQLite FTS5 with a heading-level reranker).**
   - It is for "where is X decided?" questions that today cost a grep plus several reads.
   - It can share the context pack's code and is a natural home for retrieval practice.
5. **Sourced food values (USDA FoodData Central, Open Food Facts) for development.**
   - Growing the food library ("Later: Meals Follow-ups", D155) needs a source behind every number.
   - An MCP wrapper returns values with their FDC id, so agents never invent macros.
   - The API key is the owner's.
6. **Phone tooling over MCP (adb).**
   - It wraps the `phone-acceptance` skill's steps as fixed tools: install with `-r`, filtered logcat, screenshot, database copy.
   - The tools are an enum with no `uninstall` or `pm clear`, and logcat comes back already filtered, so it costs less context.
   - It stays local to the lead's machine.
7. **Rejected: an MCP server over the owner's diary or companion data.**
   - It would send glucose history to an LLM, against spec 7.4 and the Lethal Trifecta analysis in `docs/security/threat-model.md`.
   - It is allowed only with synthetic fixtures.

### Recommended first MCP

The first server is `ddiary-docs`, a dev-tooling server with options 3 and 4 behind one read-only server:

| Tool | What it returns |
| :--- | :--- |
| `context_pack(task_id)` | The task file plus the linked sections |
| `get_section(file, heading)` | One section, cut by heading |
| `search_docs(query, limit)` | Ranked sections |

Design rules:

- Inputs are validated: a task-id regex, and files inside `docs/` only, against path traversal.
- Results are capped, with pagination and clear errors.
- There are no writes and no network access.
- It is placed in the repository's tooling, not in the apps, and does not reach `store` or `full`.
- It needs an architecture and dependency decision by the owner (the MCP SDK is a new dependency group). The no-dependency route waits for Node 22.5+ (`node:sqlite`); the machines run Node 20 today.

### Experiment

Run three arms on **one EP02b task** of Size M from the same base commit. Each arm runs in a fresh clone with the same model rung and the same prompt, apart from the context mechanism:

| Arm | Context mechanism |
| :--- | :--- |
| A, baseline | The D149 prompt with a lead-written Context list. |
| B, context pack | The Context list is replaced by the `context_pack` output. |
| C, code navigation | Baseline plus an LSP-backed code-navigation MCP, with the prompt asking for symbol reads before file reads. |

Record per arm:

- input tokens (with and without cache reads);
- steps;
- peak context;
- minutes and cost;
- pre-review findings;
- lead-review defects;
- mutation-probe results;
- main lines changed.

Success criterion: at least 30% fewer input tokens than A, with no more review defects and the same probe results. Repeat the winner on a second task before adopting it.

## Confidence and caveats

- The token breakdown comes from one run. Task shape changes it (UI tasks read more Compose files), so the experiment needs at least two tasks before a decision.
- LSP servers for Kotlin Multiplatform may index slowly or miss `expect`/`actual` and generated SQLDelight code. That is a real risk for arm C.
- A tool that is not used saves nothing. A model may ignore MCP tools and keep reading files, so the prompt and tool descriptions matter.
- MCP servers add their own risks: tool poisoning, prompt injection through tool output, excessive agency. Every server here is read-only, local and on an allowlist.

## Used by

- `.claude/skills/agent-loop/SKILL.md` (D149 context rules), via the experiment's outcome.
- Journal D161.
