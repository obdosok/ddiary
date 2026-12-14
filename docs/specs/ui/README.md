# UI Screen Specifications (`docs/specs/ui/`)

Per-screen UI specifications for `ddiary` live here, one file per screen or user flow.

## Layout & Naming

`docs/specs/ui/NNNN-<screen-or-flow-slug>.md`

Example: `docs/specs/ui/0001-manual-glucose.md`

## Rules

1. **Definition of Ready for UI tasks:** A task that implements a screen or UI flow is `ready` only after its screen spec exists in `docs/specs/ui/` and is **approved by the owner**, and the screen appears in an owner-approved [prototype](prototype/README.md) version ([docs/tasks/README.md](../../tasks/README.md#status--definition-of-ready)). Screen specs follow the [navigation map](navigation-map.md) and the [design system](design-system.md); where the prototype and a screen spec differ, the prototype changes first ([prototype change rules](prototype/README.md)).
2. **Template:** Every screen spec must use [TEMPLATE.md](TEMPLATE.md) and fill all 8 sections:
   1. Purpose and Entry Points
   2. Fields and Validation
   3. States (Empty, Loading, Error, Success)
   4. Dialogs and Modals
   5. Navigation
   6. String Keys for Localization
   7. Accessibility
   8. Edition and Level of Every Element
3. **Single source of truth:** Functional requirements live in [docs/spec.md](../../spec.md) and edition boundaries in [docs/architecture.md](../../architecture.md) / [ADR 0002](../../adr/0002-store-and-full-editions.md) / [ADR 0004](../../adr/0004-shared-level-a-ui-and-localization.md). Screen specs link to them and specify UI structure, states, copy keys, and interactions without contradicting higher-level docs.
4. **No Level B/F leakage into `store`:** Every UI element must declare its edition/level (`Level A` in `store + full`, or `Level B` / `Level F` in `full` only). `:ui-core` contains Level A elements and pure Level A extension slots only.
