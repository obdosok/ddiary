# 0004: On-device semantic search over meals and foods

## Question

Can ddiary find past meals, components and library foods by meaning rather than by letters? Examples:

- the Russian query "mushroom soup" should find the Russian "soup with mushrooms" and the Polish "zupa grzybowa";
- the Russian query "lunch" should find a meal whose source description mentions "zupa borowikowa".

The search must work across Russian, Polish and English, keep the diary on the phone, and fit the existing lexical search (D157).

## Date

2026-12-17

## Sources

- EmbeddingGemma announcement (308M parameters, more than 100 languages, built for on-device use): <https://developers.googleblog.com/en/introducing-embeddinggemma/>
- EmbeddingGemma model overview: <https://ai.google.dev/gemma/docs/embeddinggemma>
- MediaPipe Text Embedder for Android (`tasks-text`, Universal Sentence Encoder or EmbeddingGemma): <https://developers.google.com/edge/mediapipe/solutions/text/text_embedder/android>
- LiteRT-LM embedding models: <https://developers.google.com/edge/litert-lm/embedding_models>
- multilingual-e5-small model card (about 118M parameters, 384 dimensions, MIT licence, "query:" and "passage:" prefixes): <https://huggingface.co/intfloat/multilingual-e5-small>
- Universal Sentence Encoder for MediaPipe (dual encoder trained on QA pairs; the card advises other models for multilingual retrieval): <https://huggingface.co/litert-community/MediaPipe-TextEmbedder-Universal-Sentence-Encoder>

## Findings

### Shape of the feature

This is semantic retrieval: each meal, component and library food gets an embedding vector, and the search ranks records by vector similarity to the query's vector.

No text generation is needed for search itself. Generation enters only if EP04's meal AI later receives retrieved past meals as context for a draft. That is a separate decision (see "Confidence and caveats").

### Privacy: on-device only

- The index covers the whole meal history, which is diary data. Sending it to a cloud embedding API would export the diary, against local-first storage and the spirit of spec 7.4.
- The model runs on the phone, offline. No embedding request leaves the device.
- The model file is untrusted binary input. It is pinned by checksum and loaded only from the app's own storage (`docs/security/threat-model.md`, supply chain).

### Model candidates

| Model | Size | Languages | Runtime on Android | Verdict |
| :--- | :--- | :--- | :--- | :--- |
| EmbeddingGemma | 308M parameters, quantized for on-device use; Matryoshka dimensions (768 down to 128) | 100+ | MediaPipe Text Embedder (`tasks-text`) or LiteRT-LM | First choice: multilingual, supported in Google's on-device stack |
| multilingual-e5-small | ~118M parameters, 384 dimensions; reported ONNX int8 export about 113 MB | ~100 | ONNX Runtime for Android, plus a tokenizer | Fallback: smaller, MIT licence, needs ONNX Runtime and query and passage prefixes |
| Universal Sentence Encoder (MediaPipe) | Small | English-focused | MediaPipe | Rejected: weak on ru and pl |

The final choice comes from measurement (see "Experiment"), not from leaderboard ranks.

### Storage and search

- Vectors live in SQLite next to their records: a `meal_embedding` table with the record kind and id, the model id, the dimension, a BLOB vector, and a hash of the embedded text.
  - A changed text or model id marks the row stale.
  - It is re-embedded in the background.
- A brute-force cosine scan over a few thousand 256–384-dimension vectors takes milliseconds on a phone, so no vector database or `sqlite-vec` is needed at this scale.
- Search is hybrid:
  1. The lexical search of D157 (exact key matches) runs first.
  2. The semantic search runs alongside it.
  3. The two lists are fused, for example by reciprocal rank fusion.
  4. A small reranker orders the fused list, boosting exact name matches, recent and frequent meals, and favourites.
- Lexical search stays the fallback while the model is not installed, so `store` and older phones keep working.

### What gets embedded

- Meal text, component names, and library food names in every language the user typed.
- For "lunch" to reach "zupa borowikowa", the companion's analysis text must be stored.
  - Today ddiary neither stores nor parses it (D147), and D154 is only an idea.
  - Storing that text only for the search index, without extracting any number from it, keeps D147's rule.
  - It is a data-model change, and the owner decides it.

### Architecture sketch

- A pure port in `:diary` (for example `MealSemanticSearch`, with `TextEmbedder` behind it), with a deterministic fake embedder for tests.
- The Android adapter lives in an Android module with the chosen runtime. The model is delivered with `full` or downloaded on first use, so `store`'s APK does not grow by 100+ MB.
- Indexing runs as a bounded background job after saves and imports.
- Each piece needs the owner's approval:

| Item | Why it needs approval |
| :--- | :--- |
| Module placement | Architecture change, possibly an ADR |
| MediaPipe or ONNX Runtime, plus a model file | New dependency group (D132) |
| `store` or `full` | Edition question; search over one's own records is not glucose interpretation, so Level A is possible |
| Analysis text | Storing the companion's analysis text |

### Experiment before adoption

1. Build an evaluation set of 60–100 synthetic queries in ru, pl and en, each with the meals it should find:
   - synonyms;
   - translations;
   - "lunch" or "breakfast" against meal content;
   - misspellings.

   No real diary data goes into the repository.
2. Run both candidate models offline on the JVM (ONNX or the LiteRT tooling) against lexical search alone. Measure:
   - recall@5;
   - MRR;
   - embedding time per item on a mid-range phone;
   - model size on disk;
   - RAM.
3. Adopt only if the hybrid beats lexical search alone on recall@5 by a clear margin with under 50 ms per query on the phone.

### Fit with course homework 6 (RAG)

| Homework item | Where it lands |
| :--- | :--- |
| Clean search port | `MealSemanticSearch` port with the adapter behind it |
| Indexing and chunking pipeline | Background embedding job; chunks are records (meal, component, food), with text-hash staleness |
| Search with a reranker | Hybrid fusion plus the reranker above |
| LLM system prompt with XML-tagged context and an "I don't know" answer | Only if EP04 adopts retrieved meals as draft context (separate decision) |
| Tests with mocked models | Fake embedder with fixed vectors; serious reranker tests (different scores, only relevant results returned) |
| Readiness checklist | The experiment's criteria |

## Confidence and caveats

- **Model figures.** Sizes and language coverage come from vendor pages and model cards. On-phone latency and RAM are not measured yet, and the experiment must measure them.
- **Size of the index.** Short food names are hard for embeddings: "soup" alone is close to every soup. The reranker and lexical search must carry exact intent.
- **Retrieval for EP04.** Passing retrieved past meals into an LLM prompt sends diary content to a provider. That needs its own owner decision under spec 7.4 and the threat model. It is out of scope here.
- **Licence.** The EmbeddingGemma licence (Gemma terms) must be checked before shipping. multilingual-e5-small is MIT.

## Used by

- Journal D162.
- A later meal-search item after EP02b, alongside EP04 (Meal AI).
