# Research Notes

Structured technical and regulatory research supporting architectural decisions (`docs/adr/`) and specification updates (`docs/spec.md`).

## Convention

- **One file per research:** `NNNN-topic.md` (zero-padded sequential ID, lowercase kebab-case topic).
- **Required sections:**
  - `## Question` — the specific question or trade-off investigated.
  - `## Date` — ISO date (`YYYY-MM-DD`) when the research was conducted.
  - `## Sources` — links to primary documentation, regulations, or reports.
  - `## Findings` — concise comparison, evidence, and recommendation.
  - `## Confidence and caveats` — uncertainties, assumptions, expiration risks, or legal/technical follow-ups.
  - `## Used by` — links to ADRs or spec sections that rely on this research.

## Index

- [0001-storage-sqldelight.md](0001-storage-sqldelight.md) *(legacy ID: R5)* — Room KMP vs. SQLDelight 2.x for local persistence.
- [0002-store-editions-mdr.md](0002-store-editions-mdr.md) *(legacy ID: R6)* — Store edition boundaries under EU MDR and App Store / Google Play policies.
