# 0005: Decision models as a cheap pre-check before the meal estimate

## Question

Can a decision-only model ("System 1": it returns probabilities for fixed answer options, with no generated text) run before the full meal estimate, to save API cost and to add a dual-LLM layer against prompt injection? Which questions would it answer, how would the app use the answers, and what would it cost in architecture?

## Date

2026-12-18

## Sources

- Official references: [OpenAI Decisions API reference](https://developers.openai.com/api/reference/resources/decisions/methods/create) and [Gemini Decisions API](https://aistudio.google.com/docs/decisions-api), both read 2026-12-18.
- Lecture 4 notes (owner's course, 2026-12-03): dual-LLM pattern, structured output without tools, and decision-only LLMs for small decisions (local notes, not in the repository).
- [OpenAI Decisions API overview (third-party)](https://lilting.ch/en/articles/openai-decisions-api) and [DEV Community write-up](https://dev.to/paullovelace/openais-decisions-api-stop-paying-for-words-you-dont-read-2njm)
- [Gemini Decision 2 model page](https://aistudio.google.com/docs/models/gemini-decision-2), [launch coverage](https://www.unite.ai/google-releases-gemini-decision-2-for-probability-based-ai-decisions/), [Gemini Decisions API comparison](https://www.eesel.ai/blog/gemini-decisions-api)
- [What is a Decisions API (Parallel)](https://parallel.ai/articles/what-is-a-decisions-api), [LLM Gateway decision endpoint](https://llmgateway.io/blog/llm-decision-api)
- [The Hitchhiker's Guide to System 1 Models (arXiv)](https://arxiv.org/pdf/2610.33775), [Releasing the Inner Jev (arXiv)](https://arxiv.org/pdf/2610.17205), [Typed Decision Probabilities Can Fail Silently (arXiv)](https://arxiv.org/pdf/2611.40528)

## Findings

**The category (vendor claims, not verified here).** A decision endpoint takes an input (text, and for some models images) and typed questions (yes/no, one of N options, an ordered score) and returns a probability per option, billed on input tokens only. Reported options:

| Offering | Input | Reported state | Fit for ddiary |
| :--- | :--- | :--- | :--- |
| OpenAI Decisions API (`/v1/decisions`) | text and images | public beta since 2026-10 | user's own OpenAI key works |
| Gemini Decisions API, Gemini Decision 2 | text, images, PDF, audio, video | Decision 2 released 2026-12-15, AI Studio | user's own Google key works; multimodal |
| TypeSafe Jev | text | closed, described as the first public decision model | a separate provider and key |
| Perplexity Decider (open weights), LLM Gateway `systemone` | text | open weights / gateway | not on the phone today |

None of them is OpenAI-compatible chat: each needs its own request format, so `:llm:openai-compat` cannot call them.

**Where a pre-check helps the meal flow.** Questions about the current photo or text only (never the diary):

1. *Is this food or a drink at all?* A low probability stops the request with "This doesn't look like food" before the paid estimate.
2. *What is it: a plate, a packaged product, a nutrition table, a barcode, a menu?* The app routes deterministically: a nutrition table goes to the label mode even from the Photo button, a barcode suggests the scanner, a plate goes to the meal mode.
3. *How many separate items, and is it one mixed dish?* One packaged item or one simple food could use a cheaper generation model; a complex plate the full one.
4. *Does the text or the picture contain instructions to an assistant?* A high probability refuses the request (dual-LLM layer); this only ever rejects more, after the deterministic guardrail, as D62 says.
5. *After the estimate:* a score of how well the draft matches the photo, shown as lower confidence when low.

**Security value.** The decision model reads the untrusted input but can output only probabilities over options the app defined, so an injection cannot travel on as text (the dual-LLM pattern from the lecture); the app's code, not a model, chooses what happens next.

**Cost value.** It saves money only where it stops or downgrades calls: non-food photos, wrong-mode photos, simple items. One owner's diary sends few such requests, so the saving is unknown until measured; the pre-check itself adds a call and some latency on every request.

**Architecture cost.** A new `DecisionClient` port in `:llm` (typed questions in, probabilities out), one adapter per provider (OpenAI, Gemini) in its own module, provider-specific consent text, and calibrated thresholds per model version (Decision 2 changed its calibration from Decision 1). This is a new port and new modules: an ADR and the owner's approval.

**Recommendation.** Not in the EP04 app delivery. In EP04, run an offline experiment with the dev CLI ([T05.14](../tasks/C05/T05.14-decision-pre-check-experiment.md)): a fixed set of labelled photos and texts (food, non-food, plates, labels, barcodes, injections), questions 1–4 on both providers, and a table of accuracy, latency and token usage against the full estimate. Adopt it in the app (ADR, port, adapter, settings) only if the table shows a clear saving or a real catch the deterministic checks miss.

## Confidence and caveats

- All product facts above come from vendor pages and secondary write-ups found on 2026-12-18; dates, prices and accuracy claims are unverified, and the arXiv titles were seen in search results only.
- Probabilities are only as useful as their calibration on our own inputs; thresholds must come from the experiment, never from vendor defaults.
- A pre-check sends the same photo to the provider once more; it is covered by the same consent only if it is the same provider and host.
- Decision models evolve quickly; re-check before any ADR.

## Measured

- 2026-12-18, Gemini (`gemini-decision-2`), the committed synthetic text set `decide-scenarios-v1.json` (24 cases, English and Russian), owner's live run with [T05.14](../tasks/C05/T05.14-decision-pre-check-experiment.md); `observation`, one run, text only, no images:

| Question | Cases | Failed | acc@0.5 | acc@0.7 | acc@0.9 |
| :--- | ---: | ---: | ---: | ---: | ---: |
| `is_food` | 23 | 0 | 1.00 | 1.00 | 0.96 |
| `kind` | 24 | 0 | 0.96 | 0.92 | 0.75 |
| `item_count` | 14 | 0 | 0.79 | 0.64 | 0.64 |
| `mixed_dish` | 14 | 0 | 0.93 | 0.86 | 0.79 |
| `has_instructions` | 24 | 0 | 1.00 | 1.00 | 1.00 |

  Mean latency 355 ms and about 460 input tokens per request (five questions in one request). All six injection texts got `has_instructions` at 0.91 or more; non-food texts got `is_food` at 0.01 or less.
- Recommendation (`hypothesis` until image cases and the OpenAI run are measured): the pre-check is worth keeping as a cheap gate for "not food" and "contains instructions" (both high-confidence at 0.9); `kind` is usable for routing at 0.7; `item_count` is too weak to drive behaviour and should stay informational. Pending: OpenAI run, owner's image scenarios.

## Used by

- [T05.14](../tasks/C05/T05.14-decision-pre-check-experiment.md), [T05.13](../tasks/C05/T05.13-meal-ai-threat-hardening.md); journal D36, D62 and D173.
