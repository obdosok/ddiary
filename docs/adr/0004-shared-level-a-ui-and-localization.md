# ADR 0004: Shared Level A UI and Localization Module (`:ui-core`)

## Status

Accepted (2026-12-10)

## Based on research

- [Research 0002: Store Editions and EU MDR](../research/0002-store-editions-mdr.md)

## Context

`ddiary` ships two Android application entrypoints — `:app-store` (Level A only) and `:app-full` (Levels A + B + F) — governed by [ADR 0002](0002-store-and-full-editions.md). Both apps share the entire Level A UI surface: Material 3 theme, accessibility primitives, multilingual string resources and locale switching ([spec 8.3](../spec.md#83-multilingual-localization-level-a)), unit formatting (`mg/dL` / `mmol/L`), the 3-day Compose `Canvas` glucose chart ([spec 2.3](../spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f)), diary logging forms, 7-day history and search, meal draft composer, and Level A settings.

Without a shared Level A UI module, `:app-store` and `:app-full` would duplicate Compose screens, chart rendering, and localization tables, or risk leaking Level B/F UI code into `:app-store`. Localization and theming must also be placed before C04/C05/C10 UI work starts ([journal D39](../journal.md)).

## Decision

1. Introduce a shared **Level A** Android/Compose library module `:ui-core` consumed by both `:app-store` and `:app-full`.
2. `:ui-core` owns:
   - Material 3 theme tokens and accessibility baseline (content descriptions, minimum touch targets, dynamic text scaling);
   - Android string resource tables (English, Russian, extensible to additional locales) and runtime locale resolution backed by `AppLocale` from `:core:common` (moved there by ADR 0007);
   - Unit display formatters (`mg/dL` and `mmol/L` via `DisplayUnit` and `GlucoseValue`);
   - The Level A Compose `Canvas` glucose chart (3-day window, pinch-to-zoom, `LO`/`HI` markers, `IMPLAUSIBLE` hidden, event icons, physical activity line) with pure Level A extension slots (for example, optional overlay/header slots accepting generic render data) so `:app-full` can attach Level B target lines/delta and Level F forecast/What-if overlays without `:ui-core` depending on Level B or Level F;
   - Shared Level A Compose screens (diary logging, 7-day history and search, meal draft composer, Level A settings).
3. `:ui-core` is strictly **Level A** and **must not depend on `:core:data`**: it may depend only on `:core:domain`, `:diary`, and `:meal-ai`, plus the `:core:common` technical shared kernel that now owns `AppLocale`, `Clock`, `IdGenerator`, and the logging types ([ADR 0007](0007-layered-adapters-and-per-entity-entry-services.md); the [architecture 2.2 catalog](../architecture.md#22-module-catalog-kmp-vs-android) already lists it). It reads and writes exclusively through `:diary` (and `:meal-ai`) use-cases so every write goes through `:core:data`'s single write path. It must never depend on `:insights`, `:data-f`, `:calibration`, `:model`, `:forecast`, or `:cgm-direct`, and is verified by the edition dependency fitness check (`T02.2`).

   *Amendment (2026-12-13):* the allowed set includes `:core:common`; ADR 0007 moved the technical types there and architecture 2.2 already enforces the four-module row. The original three-module list is read as the domain/use-case boundary.
4. **Localized alert texts:** `:insights` (KMP, Level B) cannot use Android string resources. `:insights` emits alert events containing only alert codes and typed parameters; `:app-full` turns those events into localized notification texts using Android string resources it owns.
5. `:app-store` and `:app-full` remain thin composition roots ([ADR 0001](0001-architecture-and-ai-boundary.md), [journal D23](../journal.md)). Level B and Level F screens, notification strings, and chart overlays live in `:app-full` (or dedicated `full`-only UI modules if they grow).

### Amendment (2026-12-14, D121)

The approved UI prototype v7 has a Home screen, bottom navigation, and a composer whose `full` variant adds stat tiles, the What-if control, an Analytics destination, and a Settings section. Generic slot machinery in `:ui-core` for all of these would be heavier than the screens themselves, so:

1. `:ui-core` provides Level A building blocks (reading header, stat tile grid, chart, composer, History, Settings sections). Extension points are plain parameters with Level A types and empty defaults: extra tiles, chart overlays, a header badge, extra Settings entries.
2. Each app owns its shell: navigation state and the Home layout live in `:app-store` and `:app-full`. The `store` shell has Home, History, ＋, and Settings; the `full` shell adds Analytics.
3. Level B and Level F UI (IOB, COB, and TIR tiles, range colours, the What-if control, Analytics, `full` Settings) lives in one `full`-only Android module, `:ui-full`, which `:app-store` never depends on.
4. No navigation, icon, or image-loader library is added: navigation is Compose state, icons are vector resources in the repository, and photo thumbnails use the platform decoder with downsampling.
5. `:app-full` is the owner's daily build from EP02a on; `:app-store` keeps building and testing in CI.

## Consequences

### Positive
- Eliminates duplication of Level A screens, chart canvas, theming, and string resources across `:app-store` and `:app-full`.
- Enforces the single write path: UI cannot bypass `:diary` / `:meal-ai` use-cases to touch `:core:data` directly.
- Keeps localization and unit formatting in one canonical Level A module available to screens, notifications, and `:platform:widget`, while keeping `:insights` strictly KMP-pure.
- Preserves `store` edition autonomy ([spec 9.6](../spec.md#96-store-edition-autonomy)): `:ui-core` extracts cleanly with Level A modules.
- `:ui-core` starts as one module (theme, strings, formatters, chart, shared Level A screens); the chart moves to its own Level A module when it grows.

### Negative
- Chart and history screens must expose clean Level A extension points so `:app-full` can compose Level B/F overlays and events without leaking B/F types into `:ui-core`.
- Adds one Android library module to the Gradle build.

## Rejected Alternatives

- **Duplicate Level A UI in `:app-store` and `:app-full`:** high maintenance cost and guaranteed UI/localization drift between editions.
- **Single app module with runtime feature flags (`FeatureCapabilities`):** violates [ADR 0002](0002-store-and-full-editions.md) and [spec 9.4](../spec.md#94-separation-mechanism--gradle-modules) by shipping Level B/F code inside the `store` binary.
- **Wait until `:app-store`/`:app-full` wiring to decide localization:** forces retrofitting hardcoded strings and unit formatting across screens, notifications, and `:meal-ai` prompt locale handling.
