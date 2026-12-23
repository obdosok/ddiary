# UI Spec 0003: Manual & Composite Meal Logging (Composer Meal Form)

- **Status:** Approved (2026-12-17)
- **Epic:** [EP02b](../../epics.md#ep02b--manual-meals)
- **Functional spec:** [docs/spec.md 3.2](../../spec.md#32-meals-level-a), [3.6](../../spec.md#36-composer--level-a), [4.3](../../spec.md#43-actions-on-records-level-a-unexplained-rise-edits-are-level-f-full-only)
- **Module spec:** [docs/specs/0006-ui-core.md](../0006-ui-core.md), [docs/specs/0004-diary.md](../0004-diary.md) (`MealEntryService`, `SuggestMealsUseCase`, `FavouritesUseCase`, `RepeatMealUseCase`), [docs/specs/0001-core-domain.md](../0001-core-domain.md#nutrition--composite-meals-comddiarydomainmeal-implemented-in-t016-t0118-t0119)
- **Edition / Level:** Level A (`store` + `full`)
- **Prototype:** [UI prototype v9](prototype/README.md) — the Meal tab of the ＋ sheet and the meal editor; the sheet frame, time chip, Save undo, and discard dialog are in [UI spec 0013](0013-home-and-app-shell.md). Photo, Gallery, Barcode, and "Break down (AI)" in the prototype are EP04 ([section 9](#9-ai-draft-ep04)) and are absent in EP02b, not disabled.

---

## 1. Purpose and Entry Points

- **Purpose:** record what was eaten as one or more components with their amounts and macros, so carbohydrates and `kcal` are known; a known snack is logged in three taps (＋, a favourite, Save). One smart field finds or describes a dish (D174). The form records what the user ate; it never suggests an amount and never labels a food by glucose state (spec 3.6).
- **Entry points:** ＋ (the composer opens on Meal from EP02b; tabs Meal · Insulin · Glucose); a manual meal in History or on Home opens the same form as the editor (T04.24); "Repeat meal" opens a new form prefilled from a saved meal (T04.15). An imported meal opens a read-only view (section 3).

## 2. Fields and Validation

| Field | Control | Default (new record) | Validation and constraints | Domain type / mapping |
| :--- | :--- | :--- | :--- | :--- |
| Repeat | One list of up to 5 rows under the field, shown while the field is idle (section 2a) — also on a form that has components, then at most 3 rows. A row is the search result row: name (up to 2 lines), reason under it, carbs at the end (none when unknown) | Favourites first ("★ " before the name, reason "favourite", newest pin first, at most 2 unless fewer other rows exist); then at most 3 past meals eaten at least twice within 2 hours of the current local time of day over the last 30 days, most often first, ties by most recent (reason "usually at this time · 3 times this month"); then the newest remaining past meals (reason: "today, 08:10", "yesterday, 08:10", "3 days ago"); one row per distinct meal | A row is a ready meal: on an empty form it fills the name, components, and duration, and the factor is ×1; on a form with components it appends the components and keeps the form's name, factor, and duration. In both cases the amounts already include the saved meal's factor (T10.91). A row never changes the form's time. A title-only meal (no components, no carbs) is a row without carbs; a tap fills the field with its title and shows the inline results with "Save without parsing" (D186), never a hidden name. A favourite needs components and carbs | `SuggestQuickMealsUseCase` (T04.37, T04.39) |
| Find or describe a dish | One single-line field at the top of the form (search icon, clear button, placeholder "Find or describe a dish"); while it is focused or has text, the results show under it (section 2a) | — | Up to 3 past meals "Past meals · repeat" ("meal from history · 45 g carbs, everything as last time"), up to 5 foods "Foods · add to meal" (history first, then the library, with the per-unit or per-100 g macros) and the row "New food "<text>"". An empty query shows the newest meals and foods. A meal pick on an empty form fills components (amounts multiplied by the saved factor, T10.91), duration, and name, with the factor at ×1; on a form with components it appends the components (fresh keys, amounts multiplied by the saved factor) and keeps the form's factor, duration, and name. A food pick adds the component and opens its sheet; "New food" adds an empty component named with the query. A pick closes the keyboard, clears the field, and shows the form | `SuggestMealsUseCase.search` (T04.36, T04.22) |
| Components | One-line rows: name; "count × unit (g per unit) · texture · sugars 3 g · source · dish" (the sugars part only when known, the component total in whole grams, [T04.60](../../tasks/C04/T04.60-meal-sugars-show-edit-barcode.md)); carbs on the right (with the factor) | None | At least one on Save, unless the title is non-blank (D182, D186); a tap opens the component sheet (section 2a) | `MealComponent` |
| Component name | Text field (component sheet) | From the pick | Required, not blank | `MealComponent.name` |
| Count | Stepper − value + (component sheet); the value is also typed | From the pick, else 1 (100 for `g`) | Finite, greater than 0; steps 0.5 for a counted unit, 10 for `g` and `ml`; comma or point accepted; not rounded on input | `unitCount` |
| Unit | Row "Unit · slice ›" opening the unit list | From the pick, else `g` | Built-ins (g, ml, piece, slice, portion, cup, bowl, tsp, tbsp in the app language) or a typed unit such as "handful" (trimmed, not blank) | `NaturalUnit` (open) |
| Unit size | Counted units only: a field "Grams in 1 slice" (no size chips, D186) | From the pick, else empty | Optional; finite, greater than 0; a change rescales the per-unit macros relative to the anchor, the grams and macros as last typed (spec 3.2, D119, D185 (PR #189)); a weight typed into blank grams never rescales the macros (D186); the anchor exists only for counted units: none for unit g, and every unit change re-anchors from the converted per-unit values and the new unit's grams (D185) | `gramsPerUnit` |
| Texture | Segmented control liquid / soft / solid; a second tap clears | From the library when known, else none | Optional; none means unknown, never a default | `MealTexture?` |
| Sugars ([T04.60](../../tasks/C04/T04.60-meal-sugars-show-edit-barcode.md)) | Decimal field "Of which sugars" under the three macros, on the same basis as Carbs (per unit or per 100 g) | From the pick (library, barcode, AI draft, favourite, repeat) when known, else empty | Optional; empty means unknown, never a default; finite, 0 or more, not above Carbs on the same basis (else `meal_sugars_invalid`, nothing saved); Carbs 0 allows only empty or 0, both stored as unknown; a Carbs change keeps the typed sugars | `MealComponent.sugarsShare` = sugars ÷ carbs, a food property shown as on a label, never advice |
| Macros | Caption "Nutrition per" and a basis segmented control "slice | 100 g" (D185, PR #189), then three large decimal fields Carbs, Protein, Fat with captions | From the pick; a new component starts empty | Each required, finite, 0 or more (the user may type 0; the app never fills it); per-unit sum not above the grams per unit, per-gram sum not above 1 g for `g`; the per-100 g basis needs grams per unit (always for `g`; otherwise the chip is disabled with "Enter grams in 1 unit to use per 100 g"); a `g` component starts on the per-100 g basis, other units on per 1 unit ([D167](../../journal.md)); blank grams keep the 100 g basis disabled by design | `macrosPerUnit`; per-100 g = per unit ÷ grams per unit × 100 |
| Source and dish | Badge "manual / history / library" and "dish" (read-only) | `manual` for a new component | A typed macro change keeps the source; it is where the values first came from | `macroSource`, `isDish` |
| Favourite star | Row "☆ Add to favourites" / "★ In favourites" (component sheet) | — | Pins or unpins this component (T04.23) | `FavouritesUseCase` |
| Name | Optional; the first row of the Added group (T10.86, section 2a); the placeholder is the automatic name | Empty | Kept verbatim; when blank the saved text is the component names joined by ", " (`mealTextOrAuto`, shared with `FavouritesUseCase`) | `MealRecord.text` |
| Meal details | Row "Meal details" with a summary ("portion ×1.5 · ate over ~30 min · texture on 2 of 3") or "portions, duration, texture · optional" | Collapsed | — | — |
| Portions of the whole meal | Stepper −/+ 0.5 and a slider 0.25–3 in steps of 0.25, label "×1.5" (inside Meal details) | ×1 | Finite, greater than 0; multiplies every component at once; ×2 two same meals, ×0.75 three quarters eaten. Only the user or the editor of a saved meal sets it, never a pick or Repeat (T10.91). While it is not 1 the component sheet's totals line names it | `portionFactor` |
| How long you ate | Chips at once / ~15 min / ~30 min / 45+ min; a second tap clears (inside Meal details) | None | Optional; none means unknown | `MealDuration?` |
| Time | `TimeChip` (UI spec 0013) | Now | Never in the future | `EventTime` |

- **Derived values:** the total card pinned above the form (section 2a) shows the carbs value large ("28 g carbs"), "P 12 · F 9 · 309 kcal" small, and "×1.5 to the whole meal" when the factor is not 1; without a component that has values it shows "Carbs not set" and no macros line. There is no footer summary; the footer holds Save only. Totals and each row's carbs include the factor; `kcal = carbs × 4 + protein × 4 + fat × 9` from `:core:domain`. Grams show whole numbers and per-unit macros up to one decimal; display rounding never goes back into a field or storage.
- **Text when empty:** the form saves a blank name as the component names joined by ", " (T04.36); a meal without text (an older record) shows the same in History and on Home.
- **Submission rules:**
  - Save validates every component first; the first invalid one expands with its inline error and nothing is sent. A manual meal needs at least one component or a non-blank title (D182): with no components and a blank field Save shows "Add at least one component."; with no components and non-blank text Save (new form or editor) saves the title-only meal like "Save without parsing" and keeps the stored time, factor, and duration of an edit (T04.41).
  - One Save tap is one action with one `TraceId`; Save calls `MealEntryService.log` (new) or `edit` (editor) with `SourceId.MANUAL`.
  - While saving, the form and Save are disabled and Save shows "Saving…".

## 2a. Layout (D171)

The meal form follows the design concept the owner approved on 2026-12-18 (grouped sections, iOS-style), replacing the inline component editor. Visual tokens come from the app theme; the numbers below are targets.

- **One label per field.** The caption above the group (or the row label) is the only label; inside a field there is at most a placeholder, shown while it is empty, never a floating label (T04.35).
- **Groups, not outlined fields.** Related rows sit in a rounded group (about 14 dp corners) on a light tint over the sheet background (`surfaceContainer`-level), with a small uppercase caption above it (12 sp, `onSurfaceVariant`): WHAT YOU ATE, COMPONENTS (the Components group shows only with components); the search field has no caption. Rows inside a group are separated by 1 dp hairlines inset from the start; fields have no outline, only the group tint; a focused field gets a 2 dp primary ring.
- **Type tabs and time.** The type tabs are one segmented control: a rounded `surfaceContainerHigh` track, the selected segment filled with `secondaryContainer`, no outline and no check icon, labels on one line (ellipsis only as a last resort), 48 dp touch target, the same `SegmentedControl` as texture, basis and duration (T04.35); the time is one chip "Now, 14:07" with an icon, and −30 / −10 / +10 / +30 are quiet text buttons on the same row.
- **What you ate (T04.37, D178).** One form in three states. Empty: the rounded single-line search field (48 dp, search icon, clear button), then one list "Repeat" (T04.39, D180) of up to 5 rows in the style of the search results: favourites ("★ " before the name, "favourite"), then meals usual at this time (at most 3, at least 2 times in 30 days: "usually at this time · 3 times this month"), then the newest ("today, 08:10", "yesterday, 08:10", then "3 days ago", "2 weeks ago"); carbs at the end. On an empty new form the total card, the "Meal details" row and Save are hidden: they appear with the first component, and an existing meal always shows them (V1″). Typing (V1′): while the field is focused or has text, only the results show under it, so they sit right above the keyboard (T04.30); the list and the rest of the form are hidden. Clear, or the keyboard closing on an empty field, returns to the empty state. With components, the list stays under the field with at most 3 rows (a second item can be added). The summary state (V2) is described below; there, while the field is empty, the list under "Add more" is "Usually together with <added names joined by " and ">" (one line, truncated) of up to 3 rows in the Repeat row style with "together 3 times" and the candidate's carbs (T04.40, D183), and a tap appends the name as a component; with no suggestions the Repeat list (at most 3 rows) shows. EP04 adds Photo / Label / Parse buttons in a row under the field; the layout keeps room for that row.
- **Summary state (T04.38, D182).** With at least one component (new or editing), the V2 form: a total card is pinned above the scrolling form: carbs large ("28 g carbs", or "Carbs not set" while no component has values), kcal small, and the whole-meal factor line when it is not 1. Under it the "Added" group: one row per component, with name (15 sp), a meta line "2 slices · 64 g · library" (12 sp), the carbs ("31 g", or "Carbs not set") and a remove button (✕, content description "Remove <name>"). A tap on a row opens the component sheet; the ✕ removes the component. Below the group: the search field with the placeholder "Add more", "Usually together with …" or, with no suggestions, the Repeat list (at most 3 rows), the collapsed "Meal details" row, and Save. The editor shows the Added group, the field and Meal details but neither Repeat nor Together. While the field is focused or has text only the results show and the card is hidden, as the keyboard hides it.
- **Save without parsing (T04.38, D182).** While the form has no components, the inline results end with the row "Save without parsing" ("carbs unknown, parse later") under "New food". A tap saves a manual meal with the field text as its title, zero components and unknown carbs, and closes the form like a normal save; the row is hidden once the form has a component. Such a meal shows in History as "Carbs not set"; opening it for edit gives the form with no components and its title in the field, with the inline results and "Save without parsing" for a new meal; in the editor the footer Save also works (non-blank text, no components) and uses the field text as the title (D186). The whole-meal favourite chip is hidden for a meal with no components.
- **Component sheet.** A second sheet (or full-height page over the composer) with "‹ Meal" back and "Done": a NAME group (field + source line), a group with Count (stepper − value + on the right), Unit (row with the current unit and a chevron, opening the unit list), and Grams in 1 unit (an inline row value like Unit: label at the start, compact unoutlined number at the end, counted units only; no size chips), a "Nutrition per" caption with the basis segmented control "slice | 100 g" on its right (D185, PR #189), the three values Carbs / Protein / Fat as large numbers in a three-column group with small captions, a line with this component's totals, a TEXTURE segmented control (liquid / soft / solid, a second tap clears), and a group with "☆ Add to favourites" and "Remove from meal" (error colour). "Done" and back keep the edits (validation errors stay visible on the component row); the discard rule of the composer applies to the whole meal, not the sheet.
- **Inline results (T04.36, T04.37).** The results sit under the focused field (Back or the system back with text closes the search and keeps the form unchanged). One lookup, debounced 250 ms (a newer query cancels the older), feeds one group with sections PAST MEALS · REPEAT and FOODS · ADD TO MEAL, the matched part in bold, carbs on the right, and a last row "New food "<text>". All ranking lives in `SuggestMealsUseCase` (D162), never in `:ui-core`; the chip ranking lives in `SuggestQuickMealsUseCase` (`:diary`).
- **Search screen (T10.86, D449; replaces the older layout notes of this section where they differ).** While the field is focused or has text, the sheet shows only the title row, the field pinned under it and the results, which alone scroll; the type tabs, the time chip, the Added group and the footer are hidden, and nothing scrolls by itself. The field stays visible above the keyboard and keeps its focus and cursor when this state starts and ends. While a lookup runs, the previous results stay on the screen with the new text highlighted; they are replaced in one step when the new ones arrive, and the list returns to its top only then. A failed lookup clears them. A failed save shows its message on the search screen too, and photos without text offer "Parse photo" among the results.
- **Results layout (T10.86).** "Parse "<text>" with AI" is a card of its own above the results: `primaryContainer` fill, a sparkle icon, the title, its hint and a chevron. Past meals and foods are two groups, each on its own tint with a caption above it in the primary colour with a small icon (history, food); "New food" and "Save without parsing" form the last group. A past-meal row shows only its name and carbs; "carbs unknown" stays as its subtitle when they are unknown. Captions are written as in the string table, not in capitals.
- **Meal name in sight (T10.86).** The first row of the Added group (and of the editor) is the meal name: a small caption "Name", the name or the automatic name in the muted colour on one line, and a pencil. A tap turns the row into the text field with the keyboard open; Done on the keyboard or a tap elsewhere closes it. An empty field means the automatic name, as before. A meal without components in the editor shows the row too; its title also fills the search field, and the search screen starts only when that field is focused or retyped, so the name row, Save and Delete stay in reach.
- **Meal details window (T10.86).** The row "Meal details" opens a dialog over the form with the portion stepper and slider, the duration control and the texture note, and one button "Done"; back and a tap outside close it too. Changes apply at once, as before, so closing never loses them. The name is not there any more, and the row's summary no longer starts with it. The open dialog survives rotation.
- **Compact form (T10.89, D451; replaces the older layout notes of this section where they differ).** No title row. *Empty new form:* the type tabs with a close button (✕, content description "Cancel") on their right, the search field with the camera and barcode buttons, the time row, then the Repeat list. *With a component or a photo, and in the editor:* no type tabs; the pinned total is the head of the sheet with the ✕ on its right: carbs large, under them protein, fat and kcal, each a number over a small label ("~" before every number of an AI estimate and "carbs · AI estimate" after the carbs, "Carbs not set" as before); then the time row, the Added group, the suggestions, Meal details and the footer. The total stays pinned while the form scrolls and hides while the keyboard is open; the ✕ stays. A title-only meal in the editor, which has no values, shows "Edit" in place of the total.
- **Adding more (T10.89).** The last row of the Added group is "Add more" with a plus, the camera and the barcode button. A tap opens the search screen with the field focused and the keyboard open. The search screen is the field and the results; the field's leading icon there is a back arrow (content description "Back to the meal") that clears the text and returns to the form, as system back does.
- **Macros of a component (T10.89).** The meta line of a component row adds protein and fat in whole grams after the size: "1 slice · 30 g · P 3 · F 1 · AI"; without values it stays as it was.
- **Suggestions under the added food (T10.89, D183).** "Usually together with …" when there are any, otherwise the Repeat list (at most 3 rows), directly under the Added group of a new meal.
- **Name of a picked meal (T10.89).** A name that came from a picked or repeated meal is dropped, back to the automatic name, once none of that meal's components is left in the form. A name the user typed always stays, and so does the saved name in the editor.
- **One form for adding and editing (T10.90, D452).** The editor of a meal is the form of a new meal with components, in the same order: total, time, Added group, suggestions, Meal details. It adds a row of three equal buttons, icon over caption, under Meal details: "Repeat", "On chart" (only where the chart can be opened) and "Favourite" (filled star and "In favourites" when it is one; only for a meal that can be a favourite). Delete is a bin icon button left of Save. The old chips at the top are gone. The editor shows "Usually together with …" as a new meal does, but never the Repeat list.
- **Refine with AI (T10.90, D452).** The last row of the Added group, after "Add more", on a light `primaryContainer` tint: a sparkle icon and "Refine with AI". A tap turns it into the input of section 9 "Refine line" with the focus and the keyboard; it stays open while it has text and while a request runs. It shows in a new meal and in the editor alike whenever AI is wired and at least one component is an AI estimate, also when that component came from a past meal or the food library: the first turn then sends the meal name, its photos and its AI rows, as the editor does. Components from other sources are never sent or changed. When the last AI row is removed the draft is over, and the next AI row starts a new one. The turn limit, "You: …" and Undo stay as they are. The head of an AI draft no longer repeats the meal name, which stands in the name row right above it.
- **Meal details.** One row "Meal details" (shown once the form has a component, T04.37) with a live summary line: "portion ×1.5" ("portion ×1" when the factor is 1), then "ate at once" or "over ~15 min", then the texture count and the sugars count ("sugars on 2 of 3", [T04.60](../../tasks/C04/T04.60-meal-sugars-show-edit-barcode.md)), joined with " · " and a chevron (the one format); a tap opens the Meal details window (T10.86).
- **Title row.** The title and a plain `TextButton` "Cancel" (no outline, same label) on the right.
- **Save.** The footer holds Save (52 dp) only; the totals are the pinned card of the summary state, so there is one place for them. While the keyboard is open the card hides and Save stays (D169). A new form with no component shows neither the card nor Save; an existing meal always shows both.

## 3. States (Empty, Loading, Error, Success)

- **Empty:** a new form shows the search field, the "Repeat" list (when any favourite or meal exists), and no total card, no Meal details row and no Save (section 2a). Without favourites or meals the list is absent.
- **Loading:** favourites, recent meals, and suggestions load from local storage; until they arrive their rows are absent (no spinner); the form stays usable.
- **Error:** inline errors under the field (text plus error colour, announced): "Enter a name.", "Enter a number.", "Enter a value greater than 0.", "Enter a value of 0 or more.", "Carbs, protein and fat can't weigh more than %1$s g." A storage failure shows "Couldn't save. Your entry is still here." above the footer and keeps every value; the service logs `diary.meal_write_failed`, the form logs only an unexpected failure as `ui.meal_save_failed`, never with meal text, names, or grams.
- **Success:** the sheet closes, the "Saved" snackbar with Undo shows (UI spec 0013), and Home, History, and the chart update reactively.
- **Imported meal (read-only):** the editor shows the time, the text, the reported carbs, protein, and fat (or "Carbs not set"), the source ("Companion"), and the actions Repeat, On chart, and Delete (the bin); no fields, no Save, no favourite star.

## 4. Dialogs and Modals

| Dialog | When | Content | Actions |
| :--- | :--- | :--- | :--- |
| Unit list | Tapping the unit chip | The built-in units in the app language, the current one checked, and a field "Your unit" | Picking closes the list; a typed unit applies on "Use"; back keeps the previous unit. Switching between `g` and a counted unit converts the count and macros through the grams per unit when known, else keeps the values and clears grams per unit |
| Delete meal | Delete in the editor | UI spec 0004 (names the record: "Meal, 45 g carbs, 13:45") | UI spec 0004 |
| Discard changes, date and time pickers | — | [UI spec 0013](0013-home-and-app-shell.md) | — |

## 5. Navigation

- **Inbound:** the Meal tab of a new sheet (default); the editor with a meal id; Repeat meal with a source meal id (a new form at the current time).
- **Outbound:** Save closes the sheet; Cancel, back, or swipe closes it after the discard dialog when needed; Delete and Show on chart are specified with History (UI spec 0004).
- **State preservation:** the name, components, expanded row, details, and an open dialog survive rotation; on process death nothing is restored and no partial meal exists.

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:ui-core` | `MealForm` (layout), `MealSearchField` + `MealSearchResults` (inline search), `MealComponentRow` (group row), `MealComponentSheet` (component sheet), `MealMacrosRow` (basis and large fields), `FormGroup`, `SegmentedControl`, `MealUnitDialog`, `MealDetailsSection`, `MealTotalsBar` (the pinned total), `MealAddedSection`, `ComposerHeadContent`, `MealRepeatList`, `MealSuggestionRows`, `MealTogetherList`, `MacroAnchor`, `ImportedMealView`, `MealFormController` + `MealFormUiState`, `MealWiring` in each app |
| tests | controller tests split by concern: components and units, per-100 g and size, totals and factor, suggestions and favourites, save and failure, editor and imported view |

## 6. String Keys for Localization

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `composer_tab_meal` | Meal | Еда | Type tab |
| `meal_repeat_label` | Repeat | Повторить | Group caption (shown in capitals) |
| `meal_repeat_favourite` / `meal_repeat_usual` (plural) | favourite / usually at this time · 3 times this month | избранное / обычно в это время · 3 раза за месяц | Repeat row reason |
| `meal_recent_carbs` | %1$s g | %1$s г | Repeat row trailing |
| `meal_recent_today` / `_yesterday` | today, %1$s / yesterday, %1$s | сегодня, %1$s / вчера, %1$s | Repeat row time; `%1$s` is HH:mm |
| `meal_recent_days_ago` / `_weeks_ago` | %1$d day(s) ago / %1$d week(s) ago | plurals | Repeat row, 2 to 13 days, then whole weeks |
| `meal_search_entry` | Find or describe a dish | Найти или описать блюдо | Search field placeholder |
| `meal_search_meals_caption` | Past meals · repeat | Прошлые приёмы · повторить | Result section |
| `meal_search_foods_caption` | Foods · add to meal | Продукты · добавить в приём | Result section |
| `meal_food_new` | New food "%1$s" | Новый продукт «%1$s» | Search row |
| `meal_name_edit` | Edit the meal name | Изменить название приёма | Name row, content description of the pencil (T10.86) |
| `meal_suggestion_meal_no_carbs` | carbs unknown | углеводы неизвестны | Meal result subtitle when carbs are unknown (title-only meal) |
| `meal_suggestion_history` | Component from history · %1$s | Компонент из истории · %1$s | `%1$s` macros line |
| `meal_suggestion_library` | Food library · %1$s | База продуктов · %1$s | `%1$s` macros line |
| `meal_macros_line_unit` | 1 %1$s (%2$s g): C %3$s · P %4$s · F %5$s | 1 %1$s (%2$s г): У %3$s · Б %4$s · Ж %5$s | Suggestion |
| `meal_macros_line_unit_no_grams` | 1 %1$s: C %2$s · P %3$s · F %4$s | 1 %1$s: У %2$s · Б %3$s · Ж %4$s | Suggestion of a component whose unit has no gram weight |
| `meal_macros_line_100g` | per 100 g: C %1$s · P %2$s · F %3$s | на 100 г: У %1$s · Б %2$s · Ж %3$s | Suggestion |
| `meal_added_label` | Added | Добавлено | Group caption (shown in capitals) |
| `meal_added_remove` | Remove %1$s | Удалить %1$s | Remove button content description |
| `meal_search_add_more` | Add more | Добавить ещё | Last row of the Added group and the search field placeholder with components |
| `meal_search_back` | Back to the meal | Назад к приёму | Search screen, content description of the back arrow (T10.89) |
| `meal_save_unparsed` | Save without parsing | Сохранить без разбора | Result row, no components |
| `meal_save_unparsed_hint` | carbs unknown, parse later | углеводы неизвестны, разобрать позже | Result row subtitle |
| `meal_component_carbs` | C %1$s g | У %1$s г | Row trailing |
| `meal_component_name` | Component name | Название компонента | Field |
| `meal_together_label` | Usually together with %1$s | Обычно вместе с %1$s | Together group caption |
| `meal_together_join` | " and " | " и " | Joins the added names |
| `meal_together_count` (plural) | together %1$d time(s) | вместе %1$d раз | Together row reason |
| `meal_component_remove_description` | Remove %1$s | Убрать: %1$s | Icon button content description |
| `meal_component_less` | %1$s: less | %1$s: меньше | Stepper |
| `meal_component_more` | %1$s: more | %1$s: больше | Stepper |
| `meal_unit_change` | %1$s: unit %2$s, change | %1$s: единица %2$s, изменить | Unit chip |
| `meal_unit_dialog_title` | Unit | Единица | Dialog |
| `meal_unit_custom` | Your unit | Своя единица | Dialog field |
| `meal_unit_use` | Use | Применить | Dialog |
| `meal_unit_g` / `_ml` / `_piece` / `_slice` / `_portion` / `_cup` / `_bowl` / `_tsp` / `_tbsp` | g / ml / piece / slice / portion / cup / bowl / tsp / tbsp | г / мл / шт / ломтик / порция / стакан / тарелка / ч. л. / ст. л. | Built-in units |
| `meal_grams_per_unit` | Grams in 1 %1$s | Граммов в 1 %1$s | Field |
| `meal_texture_liquid` / `_soft` / `_solid` | liquid / soft / solid | жидкая / мягкая / твёрдая | Chips |
| `meal_basis_100g` | 100 g | 100 г | Basis segment |
| `meal_basis_needs_grams` | Enter the grams above to use per 100 g | Укажите граммы выше, чтобы вводить на 100 г | Hint |
| `meal_carbs` / `meal_protein` / `meal_fat` | Carbs, g / Protein, g / Fat, g | Углеводы, г / Белки, г / Жиры, г | Column labels |
| `meal_source_manual` / `_history` / `_library` | manual / history / library | вручную / история / база | Badge |
| `meal_dish` | dish | блюдо | Badge |
| `meal_favourite_add` | ☆ Add to favourites | ☆ В избранное | Chip |
| `meal_favourite_remove` | ★ In favourites | ★ В избранном | Chip |
| `editor_action_repeat` | Repeat | Повторить | Editor action button (T10.90) |
| `editor_action_on_chart` | On chart | На графике | Editor action button, all editors (T10.90) |
| `editor_action_favourite` | Favourite | В избранное | Editor action button, whole meal (T10.90) |
| `editor_action_in_favourites` | In favourites | В избранном | Editor action button, whole meal (T10.90) |
| `meal_sheet_back` | ‹ Meal | ‹ Приём | Component sheet back |
| `meal_sheet_done` | Done | Готово | Component sheet action |
| `meal_what_you_ate_caption` | What you ate | Что вы съели | Group caption |
| `meal_name_caption` | Name | Название | Group caption |
| `meal_count_label` | Count | Количество | Row label |
| `meal_unit_label` | Unit | Единица | Row label |
| `meal_nutrition_caption` | Nutrition per | Пищевая ценность на | Group caption |
| `meal_component_totals` | This component: C %1$s g · P %2$s g · F %3$s g · %4$s kcal | Этот компонент: У %1$s г · Б %2$s г · Ж %3$s г · %4$s ккал | Component totals line |
| `meal_component_totals_factor` | This component with ×%5$s for the whole meal: C %1$s g · P %2$s g · F %3$s g · %4$s kcal | Этот компонент с ×%5$s на весь приём: У %1$s г · Б %2$s г · Ж %3$s г · %4$s ккал | Component sheet, the factor is not 1 (T10.91) |
| `meal_texture_caption` | Texture | Консистенция | Group caption |
| `meal_remove_from_meal` | Remove from meal | Убрать из приёма | Row, error colour |
| `meal_search_clear` | Clear | Очистить | Search clear button content description |
| `meal_details` | Meal details | Подробнее о приёме | Row |
| `meal_portions_label` | Portions of the whole meal: multiplies every component | Порции всего блюда: умножает все компоненты сразу | Section |
| `meal_portions_description` | Portions of the whole meal: ×2 two same meals, ×0.75 three quarters eaten | Порции всего блюда: ×2 — два одинаковых блюда, ×0,75 — съедено три четверти | Slider description |
| `meal_duration_label` | How long you ate | Сколько длился приём | Section |
| `meal_duration_at_once` / `_15` / `_30` / `_45` | at once / ~15 min / ~30 min / 45+ min | сразу / ~15 мин / ~30 мин / 45+ мин | Chips |
| `meal_texture_note` | Texture is set on each component (expand it); the library fills it in. Not set means unknown. | Консистенция — у каждого компонента (раскройте его); из базы подставляется сама. Не указано — значит неизвестно. | Details caption |
| `meal_row_grams` | (%1$s g) | (%1$s г) | Collapsed row meta; `%1$s` grams in 1 unit |
| `meal_row_protein` | P %1$s | Б %1$s | Component row part, whole grams (T10.89) |
| `meal_row_fat` | F %1$s | Ж %1$s | Component row part, whole grams (T10.89) |
| `meal_details_portion` | portion ×%1$s | порция ×%1$s | Details summary |
| `meal_details_duration` | over %1$s | за %1$s | Details summary; `%1$s` a duration chip text |
| `meal_details_duration_at_once` | ate at once | съедено сразу | Details summary |
| `meal_details_texture` | texture on %1$s of %2$s | консистенция у %1$s из %2$s | Details summary; texture count of component count |
| `meal_details_sugars` | sugars on %1$s of %2$s | сахара у %1$s из %2$s | Details summary; components with known sugars of component count (T04.60) |
| `meal_sugars_caption` | Of which sugars | в т.ч. сахара | Field caption in the component sheet (T04.60) |
| `meal_row_sugars` | sugars %1$s g | сахара %1$s г | Component row part; `%1$s` = component total, whole grams (T04.60) |
| `meal_sugars_invalid` | Sugars cannot exceed carbs | Сахаров не может быть больше углеводов | Field error (T04.60) |
| `meal_portions_value` | ×%1$s | ×%1$s | Stepper value |
| `meal_portions_less` | Fewer portions | Меньше порций | Stepper content description |
| `meal_portions_more` | More portions | Больше порций | Stepper content description |
| `meal_totals_factor` | ×%1$s to the whole meal | ×%1$s ко всему блюду | Summary |
| `meal_summary_carbs_total` | %1$s g carbs | %1$s г углеводов | Total card, large |
| `meal_total_protein` | protein | белки | Total, label under its number (T10.89) |
| `meal_total_fat` | fat | жиры | Total, label under its number |
| `meal_total_kcal` | kcal | ккал | Total, label under its number |
| `meal_total_ai_estimate` | carbs · AI estimate | углеводов · оценка ИИ | Total, after the carbs of an AI estimate |
| `meal_error_no_components` | Add at least one component. | Добавьте хотя бы один компонент. | Save error |
| `meal_error_name` | Enter a name. | Введите название. | Inline |
| `meal_error_not_a_number` | Enter a number. | Введите число. | Inline |
| `meal_error_not_positive` | Enter a value greater than 0. | Введите значение больше 0. | Inline |
| `meal_error_negative` | Enter a value of 0 or more. | Введите значение 0 или больше. | Inline |
| `meal_error_over_weight` | Carbs, protein and fat can't weigh more than %1$s g. | Углеводы, белки и жиры не могут весить больше %1$s г. | Inline |
| `meal_save_error` | Couldn't save. Your entry is still here. | Не удалось сохранить. Введённое сохранено в форме. | Banner |
| `meal_saving` | Saving… | Сохранение… | Save button |
| `meal_imported_carbs_not_set` | Carbs not set | Углеводы не указаны | Imported view |
| `meal_imported_macros` | C %1$s g · P %2$s g · F %3$s g | У %1$s г · Б %2$s г · Ж %3$s г | Imported view; an unreported value shows "—" |
| `meal_imported_unreported` | — | — | Imported view: stands for a macro the source did not report |
| `meal_imported_source` | From %1$s | Из %1$s | Imported view; `%1$s` source name |

## 7. Accessibility

- **Content descriptions:** steppers, remove, and the unit chip name their component ("Rye bread: more"); chips announce their selected state; the slider describes ×2 and ×0.75; the summary reads the carbs value, then the macros line; the factor shows under the value.
- **Touch targets:** every chip, stepper button, and collapsed row at least 48 dp (rows 52 dp); Save 56 dp.
- **Dynamic text:** the Repeat rows wrap their name to 2 lines (T04.39); the form scrolls inside the sheet; Save stays visible above the keyboard (the summary hides while it is open, D169); at `fontScale >= 1.5` the macro fields stack under their labels.
- **Semantics:** inline errors are announced (live region); the expanded row is a group with its name as heading; colour is never the only cue (the source and dish badges are text).

## 8. Edition and Level of Every Element

| UI element | Level | Edition | Owner module | Notes |
| :--- | :---: | :---: | :--- | :--- |
| Meal form, components, units, size, texture, macros, totals | A | `store + full` | `:ui-core` | Deterministic `kcal`; no amount suggestion |
| Suggestions, favourites, recent, Repeat | A | `store + full` | `:ui-core` | Never labelled by glucose state (spec 3.6) |
| Meal details (portions, duration) | A | `store + full` | `:ui-core` | Recording only; any model use is Level F |
| "The forecast model may use this" note in Meal details | F | `full` only | `:app-full` | Prototype v7: `full`-only sentence; absent until the Level F model exists |
| Imported meal read-only view | A | `store + full` | `:ui-core` | Never fabricates `0 g` |
| Photo, gallery, barcode, AI break-down | A | `store + full` | `:ui-core` | EP04 (section 9); absent in EP02b |

## 9. AI Draft (EP04)

- **Status:** Draft (2026-12-18), for the owner's approval with the EP04 plan; it extends sections 1–8 of this spec for EP04 ([T04.32](../../tasks/C04/T04.32-ai-draft-in-the-meal-form.md), [T04.33](../../tasks/C04/T04.33-meal-photo-and-label.md)) and replaces the planned UI spec 0007.
- **Concept:** the owner's meal form design canvas: V1 (empty form), V1′ (inline results while typing), V2′ (the builder: "Added" and "Usually together with …", EP02b T04.38 and T04.40), the row "EP04 on the builder V2′" (B1 in flight, B2 AI draft in "Added", B3 after a refinement, B4 parse a saved meal; owner-approved, [D181](../../journal.md)) and artboard 7 (Label sheet); layout tokens as in section 2a.
- **Rules:** human-in-the-loop (spec 7.3): nothing is saved before Save; no dose advice (spec 7.4); `kcal` recomputed from the macros in `:core:domain`; only the current meal's text, photo, and the previous AI draft go to the provider the user consented to; the key stays in Keystore.

| Element | Control | When shown | Behaviour | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Camera and barcode | Camera and barcode buttons next to the meal field in V1 (the empty form) | New form and editor of a manual meal; not on an imported meal | Camera: one tap opens the system camera (a long press, or the screen reader action "Gallery", opens the menu with Camera and Gallery; up to 3 photos, no camera permission); the photo is re-encoded as JPEG with its long edge at most 1568 px and no EXIF, and the temporary file is deleted; an unreadable image shows "Couldn't read this photo." and the form keeps its values; with AI ready a photo with no text goes straight to Parse with AI, otherwise it is only attached. Barcode opens the Label sheet | T04.33, T04.34 |
| Parse with AI | First row of the inline results in V1′ "Parse "<text>" with AI" (✦) | The field has text or a photo; no word-count rule | Sends the field text and the photo in meal mode; the result opens as V2 in place; one component for a single food, several for a meal; a photo-only request also returns the meal name | T04.32 |
| AI gate | "Set up AI" dialog or the consent dialog (UI spec 0005, AI) | First tap while AI is not set up or the provider host has no consent | Open Settings / Cancel; Agree / Not now | T10.39 |
| In flight | The "Added" block shows the photo, "AI is parsing "<text>"", two placeholder rows and "Cancel parsing"; the carbs card shows "—"; Save is disabled (B1) | While a request runs | One request per form; another tap is ignored; Cancel or closing the sheet stops it; the rest of the form stays editable | `MealVisionAnalyzer` |
| AI draft (V2′) | The AI components land in the "Added" block of V2′ (B2), headed "Added · AI draft — check", with the photo thumbnail and the model's confidence at the top of the block (T10.90); each AI row has ✦, its carbs with "~" and ✕, and opens the component sheet; the carbs card shows "~70 g" with "AI estimate"; "Add more" and "Usually together with …" stay; the confidence and assumptions ("assumed ~250 g") on tap of the block head | After a result, until Save or until every AI component is removed | Nothing is saved before Save | `MealAnalysisResult` |
| AI components | Components with an "AI" mark and carbs "~48 g", in the V2 line and in the component sheet | From an AI result | A new AI result replaces the earlier AI components and keeps the others; an edit keeps the mark and the "~" | `macroSource = llm` |
| Refine line | "Not right? For example: …" input, opened by the "Refine with AI" row at the end of the "Added" block (B2, T10.90) | While the draft has AI components and fewer than 3 refinements were sent | Each turn (at most 300 characters) sends the turn and the current draft only (refinement); the rows update in place, the changed rows are highlighted and the carbs card shows the previous value ("was ~70"); the last turn shows as "You: "<turn>"" with "Undo", which goes back one draft version (B3); after 3 refinements the line is gone and rows are edited by hand; a re-send with the same photo and an edited name is a refinement turn; a "Send" text button at the end of the input sends the turn like the keyboard's Send key and is enabled only while the turn may go out ([T04.45](../../tasks/C04/T04.45-meal-form-acceptance-polish.md)). The editor of a saved meal with AI components shows the same line under its rows: the turn sends the meal name, its photos and its AI rows as the draft; the form keeps the "Added" caption until the first turn returns, then behaves as B3; the 3-turn count starts again each time the editor opens and "Undo" can go back to the saved rows (T04.45) | T04.32, T04.45 |
| Label sheet | Bottom sheet "Label": "Scan barcode" (Open Food Facts) and "Photo of the nutrition table" (the LLM reads it); a not-found, incomplete or offline lookup shows the note with the photo row | Barcode button, where a row can work | The scan row is absent without Play services; the photo row is absent where the camera or AI is not wired; the first scan says once that the barcode goes to Open Food Facts (the flag is kept in the private `ddiary_hints` preferences); only the barcode value goes to Open Food Facts and only the label photo goes to the model; the photo goes through the AI gate like Parse, is not stored with the meal, and a cancel or a closed form drops a late result | T04.34 |
| Label component | Component with a "label" mark and plain carbs; Save reads "Checked, save" (D193) | From a label photo | One `g` component per 100 g as printed; the count is the printed serving or package weight, else 100 | `macroSource = label` |
| Barcode component | Component with a "barcode" mark and plain carbs | From a found product | One `g` component per 100 g, count the package serving when known, else 100 (D192); opens in the component sheet for the weight eaten | `macroSource = barcode` |
| Summary and Save | Carbs "~70 g" with "AI estimate · ~610 kcal"; Save "Checked, save" | While any AI or label-photo component is in the meal (D193) | Same save path as a manual meal; the cached request is marked saved; a saved AI meal shows in the Repeat list like any meal (no separate last-draft chip, D180, D181) | `MealEntryService` |
| Photos | A strip of up to 3 thumbnails at the head of the "Added" block, each with "Remove photo", and "Add photo n/3" (n is the number the next photo gets) while fewer than 3 ([D187](../../journal.md)); the thumbnails show also when the form has no components yet, with "Parse the photo with AI" under them while nothing is typed | After a photo is taken or picked | Kept with the meal on Save in capture order, the first is the cover in History and the editor shows all; an edit that does not touch the photos keeps them, a changed list replaces them and an empty list clears them; all go in the next AI request, also a refinement; no photo is added or removed while a request runs; Repeat never copies them | T03.19, T04.33 |
| Parse a saved meal | "Parse "<title>" with AI" (✦) under the title of a meal saved without a parse (B4: title and optional photo, zero components, carbs "?" with "Carbs not set"; EP02b T04.38 "Save without parsing") | Such a meal, AI ready | Same gates; the editor puts the title in the field (D186), so the row is the one inline Parse row of V1′ (never a second parse row beside it) and it sends the field text as edited with all photos; the result turns the form into B2; the title (as edited), the meal time and the photos stay; Save updates the same meal (`edit`) and marks the request saved for its id | T04.33 |

- **T04.32 (text only):** the Parse row subtitle (`ai_parse_hint`, with the photo count from T04.33); the "Set up AI" dialog's Cancel is the shared `common_cancel`; Open Settings opens the AI settings behind the sheet and a form with changes stays behind the discard dialog; Save is disabled while a request runs; a refinement keeps the rows that came back unchanged, highlights the others and keeps its place; the sent-turn count is not refunded by Undo; a text over 500 characters is refused before any call with the "Couldn't estimate" banner.
- **Errors** (banner under the meal field; every value stays; no network, a timeout, 408 and 5xx show the connection message, 401 and 403 the key message, 404 the model message, 402 and 429 the limit message, everything else the "Couldn't estimate" message, D214): "No connection to %1$s. Try again or enter the meal yourself."; "%1$s refused the key. Check it in Settings."; "%1$s doesn't know the model “%2$s”. Check the model name in Settings."; "%1$s is limiting requests or the account is out of credit. Try again later or check your account."; "Couldn't estimate this meal. Enter it yourself or add details." (refusal, validation, or dosing-advice rejection); "Couldn't read this photo."
- **Accessibility:** the camera and barcode buttons have 48 dp touch targets and are named "Photograph the meal" and "Read nutrition label"; a highlighted refine change is announced; the in-flight state is announced; the "~" is read as "about"; the badge is text, never colour only.
- **Edition:** Level A, `store + full`, `:ui-core`; no element changes by glucose state.

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `ai_photo` | Photo | Фото | Camera menu |
| `ai_label` | Label | Этикетка | Barcode button and Label sheet title |
| `ai_parse` | Parse "%1$s" with AI | Разобрать «%1$s» с ИИ | First inline result row (V1′) |
| `ai_photo_camera` / `ai_photo_gallery` | Camera / Gallery | Камера / Галерея | Photo menu |
| `ai_parsing` | AI is parsing "%1$s" | ИИ разбирает «%1$s» | In flight, head of the "Added" block |
| `ai_parse_cancel` | Cancel parsing | Отменить разбор | In flight |
| `ai_added_draft` | Added · AI draft — check | Добавлено · черновик ИИ — проверьте | Head of the "Added" block |
| `ai_confidence_high` / `_medium` / `_low` | Confidence: high / medium / low | Уверенность: высокая / средняя / низкая | V2 detail |
| `ai_refine_open` | Refine with AI | Уточнить с ИИ | Row that opens the refine line (T10.90) |
| `ai_refine_hint` | Not right? For example: "smaller portion, juice without sugar" | Не так? Например: «порция меньше, сок без сахара» | Refine line |
| `ai_refine_undo` | Undo | Отменить | Refine line |
| `ai_refine_send` | Send | Отправить | Refine line button (T04.45) |
| `ai_refine_you` | You: "%1$s" | Вы: «%1$s» | Last refinement turn |
| `ai_summary_was` | was ~%1$s | было ~%1$s | Carbs card after a refinement |
| `ai_quick_camera` | Photograph the meal | Сфотографировать еду | Camera button content description |
| `ai_badge` | AI | ИИ | Row badge |
| `meal_source_label` | label | этикетка | Row badge |
| `ai_estimate_carbs` | ~%1$s g | ~%1$s г | Row and summary |
| `ai_save_checked` | Checked, save | Проверил, сохранить | Save button |
| `ai_remove_photo` | Remove photo | Убрать фото | Photo |
| `ai_error_offline` | No connection to %1$s. Try again or enter the meal yourself. | Нет связи с %1$s. Повторите или введите вручную. | `%1$s` provider |
| `ai_error_key` | %1$s refused the key. Check it in Settings. | %1$s не принял ключ. Проверьте его в настройках. | `%1$s` provider |
| `ai_error_model` | %1$s doesn't know the model “%2$s”. Check the model name in Settings. | %1$s не знает модель «%2$s». Проверьте название модели в настройках. | `%1$s` provider, `%2$s` model (T04.43) |
| `ai_error_limit` | %1$s is limiting requests or the account is out of credit. Try again later or check your account. | %1$s ограничивает запросы или на счёте нет средств. Повторите позже или проверьте аккаунт. | `%1$s` provider (T04.43) |
| `ai_error_failed` | Couldn't estimate this meal. Enter it yourself or add details. | Не удалось оценить. Введите вручную или уточните описание. | — |
| `ai_error_photo` | Couldn't read this photo. | Не удалось прочитать фото. | — |
| `ai_add_photo` | Add photo %1$d/%2$d | Добавить фото %1$d/%2$d | Photos strip; `%1$d` the next photo's number, `%2$d` the limit 3 |
| `ai_photo_thumb` / `ai_photo_cover` | Meal photo %1$d / Meal photo | Фото еды %1$d / Фото еды | Thumbnail descriptions (form / History row) |
| `ai_parsing_photo` | AI is parsing the photo | ИИ разбирает фото | In flight with no text |
| `ai_parse_photo` | Parse the photo with AI | Разобрать фото с ИИ | Row under photos with nothing typed |
| `ai_parse_hint` (text only) | a draft, nothing is saved without you | черновик, без вас не сохранится | Subtitle without photos; the variant with photos is the plural `ai_parse_hint_photos` ("text and %1$d photo · …"), and `ai_parse_photo_hint` ("%1$d photo · …") is the photo row's subtitle |
| `ai_setup_title` | Set up AI | Настройте ИИ | Gate dialog |
| `ai_setup_body` | Choose a provider and add your own key in Settings to estimate meals. | Выберите провайдера и добавьте свой ключ в настройках, чтобы оценивать еду. | Gate dialog |
| `ai_setup_open` | Open Settings | Открыть настройки | Gate dialog |
| `ai_label_sheet_title` | Label | Этикетка | Label sheet |
| `ai_label_scan` | Scan barcode | Сканировать штрихкод | Label sheet row |
| `ai_label_scan_hint` | Name and macros per 100 g from Open Food Facts | Название и БЖУ на 100 г из Open Food Facts | Row subtitle |
| `ai_label_photo` | Photo of the nutrition table | Сфотографировать таблицу | Label sheet row |
| `ai_label_photo_hint` | AI reads the values per 100 g — check them | ИИ прочитает значения на 100 г — проверьте их | Row subtitle |
| `ai_barcode_note` | The barcode is sent to Open Food Facts to find the product. | Штрихкод отправляется в Open Food Facts, чтобы найти продукт. | Shown once |
| `ai_barcode_not_found` | Barcode %1$s not found in Open Food Facts. Take a photo of the nutrition table or enter it yourself. | Штрихкод %1$s не найден в Open Food Facts. Сфотографируйте таблицу пищевой ценности или введите вручную. | `%1$s` barcode |
| `meal_source_barcode` | barcode | штрихкод | Row badge |
| `ai_cd_label` | Read nutrition label | Прочитать этикетку | Content descriptions |
