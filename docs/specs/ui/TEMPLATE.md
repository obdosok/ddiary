# UI Spec NNNN: <Screen or Flow Name>

- **Status:** Draft | Approved (YYYY-MM-DD)
- **Epic:** [EPxx](../../epics.md)
- **Functional spec:** [docs/spec.md](../../spec.md) *(link exact section(s))*
- **Module spec:** `docs/specs/0006-ui-core.md` *(link once created, or app-specific spec)*
- **Edition / Level:** Level A (`store` + `full`) | Level B (`full` only) | Level F (`full` only)

---

## 1. Purpose and Entry Points

- **Purpose:** What user goal this screen or flow completes.
- **Entry points:** Where the user opens this screen from (navigation tab, FAB, deep link, notification, NFC intent, etc.) and required arguments.

## 2. Fields and Validation

| Field | Input Type / Control | Default | Validation & Constraints | Domain Type / Mapping |
| :--- | :--- | :--- | :--- | :--- |
| `<field>` | `<control>` | `<default>` | `<rules, bounds, required/optional>` | `<e.g., GlucoseValue, InsulinUnits, EventTime>` |

- **Derived values:** Any deterministic computed display values (e.g., `kcal = carbs * 4 + protein * 4 + fat * 9`, unit conversion via `DisplayUnit`).
- **Submission rules:** When primary action is enabled/disabled; confirmation or human-in-the-loop constraints.

## 3. States (Empty, Loading, Error, Success)

- **Empty:** What is shown when there is no data yet (copy key, visual cue, primary CTA).
- **Loading:** Initial load and refresh/save progress indicators; interaction locking rules.
- **Error:** Inline validation errors and `DomainError` / IO failure banners, retry actions, and preservation of user input.
- **Success:** Normal populated state, save confirmation / feedback, and reactive updates.

## 4. Dialogs and Modals

- List every confirmation dialog, picker (date/time, site, insulin), bottom sheet, or modal triggered from this screen, including dismiss behavior and destructive-action confirmation. Write `None` if not applicable.

## 5. Navigation

- **Inbound:** Routes/arguments accepted.
- **Outbound:** Destinations triggered by user actions (back, cancel, save, item tap, edit, deep links).
- **State preservation:** Unsaved-changes handling and configuration-change / process-death expectations.

## 6. String Keys for Localization

| String Key | English (`en`) | Russian (`ru`) | Notes / Placeholders |
| :--- | :--- | :--- | :--- |
| `<screen_element_key>` | `<English copy>` | `<Russian copy>` | `<placeholders, plurals, max length>` |

*(All Level A user-facing copy lives in `:ui-core` string resources; Level B/F copy lives in `:app-full` per [ADR 0004](../../adr/0004-shared-level-a-ui-and-localization.md).)*

## 7. Accessibility

- **Content descriptions:** Icon buttons, chart/status markers, and non-text indicators.
- **Touch targets:** Minimum 48 dp interactive targets.
- **Dynamic text & layout:** Behavior under large font scales (`fontScale >= 1.5`) and narrow viewports.
- **Contrast & semantics:** Focus order, headings, error announcements (`liveRegion`), and color-independent status cues (never color alone).

## 8. Edition and Level of Every Element

| UI Element / Slot | Level | Edition | Owner Module | Notes / Safety Constraint |
| :--- | :---: | :---: | :--- | :--- |
| `<element>` | A / B / F | `store + full` / `full` only | `:ui-core` / `:app-full` | `<e.g., Level A slot; never hides B/F at runtime in store>` |
