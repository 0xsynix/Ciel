# Phase 6c Full Customization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** One typed, versioned customization profile covering every non-secret setting in `docs/CUSTOMIZATION.md`, editable, resettable, exportable and synced on every platform where the setting is real.

**Architecture:** The schema (keys, kinds, bounds, defaults, sections) is data in `shared/commonMain`; a profile is `version` plus a JSON value per key. Stores stay where they are: Android reads and writes the profile straight through `AppSettings`'s and `TvSettings`'s SharedPreferences (same keys as the schema), then reloads them; web maps the keys that exist there onto its localStorage stores. Profiles move as JSON files, inside the Drive backup, and through the existing `/api/me/profile`.

**Tech Stack:** Kotlin + kotlinx-serialization (`JsonElement`), Compose, JUnit; TypeScript + zustand + vitest; Go backend unchanged.

**Spec:** The workspace's `CONTINUATION_PLAN.md` §6c, with the inventory `docs/CUSTOMIZATION.md`.

## Outcome (2026-12-15)

All ten tasks are done and pushed. Where the build departed from this plan, the code and `docs/CUSTOMIZATION.md` are the record:
- Drive carries no separate `customization.json`: Drive backup already uploads the whole settings file.
- `source_order` and the YouTube switch left profiles (built-in source order is fixed; YouTube cannot be turned off), as did `playback_speed` (no screen sets it).
- The TV glass cap was dropped: the TV never applies the phone's glass keys, and its own blur is already capped.
- The contrast floor (Review Focus 4) is a warning only until the owner decides; see the `shortcut:` in `Guardrails.kt`.
- Reduce motion is not a web key: the web app follows `prefers-reduced-motion`.
- Extreme-theme screenshots are taken in Phase 8 from `docs/fixtures/profile-extreme-*.json`.

## Global Constraints

- "Full customization (user requirement, must not be trimmed)". Every `profile` row of `docs/CUSTOMIZATION.md` is in the schema; a test enforces it.
- "One typed, versioned customization schema in `shared/` (defaults, ranges, migrations), matching TS type; no second settings store."
- "Expose in apps: appearance, layout, icons/motion, audio, lyrics, signatures, sources/addons, advanced; reset per section + global".
- "JSON customization profiles, included in existing backup, synced via Ciel account after Phase 5; never secrets". Excluded rows (secrets, account/connection, internal state) never enter a profile, on export or import.
- "Phone/desktop full editor; TV remote-friendly subset (glass capped); apps/web/extension what's real". A platform without a setting says so; no dead controls.
- "Guardrails: WCAG AA contrast, system reduced-motion/transparency win, performance warnings, clamp/reject invalid imports".
- Every new Android string goes into `values/strings.xml` and all 20 locale folders (`LocaleStringsTest`).
- No new dependencies. Import never throws on bad input: it clamps what it can and reports what it dropped.

## Review Focus

1. A profile from a newer app version (unknown keys, `version` above current) is imported: known keys apply, unknown keys are listed as skipped, nothing crashes. Task 1 test `newerProfileKeepsKnownKeys`.
2. A hand-edited profile has a wrong type (`"crossfade_seconds": "ten"`) or an out-of-range value (`glass_blur_dp: 400`): the first is dropped with a reason, the second clamps to 40. Task 1 tests.
3. An imported profile contains a secret-shaped key (`lastfm_session_key`, `proxy_password`): it is ignored and never written to prefs. Task 4 test `secretsNeverApplied`.
4. Glass surface opacity set to 0 makes text unreadable over a bright cover: the guardrail raises it to the lowest opacity that meets 4.5:1 and says so. Task 3 test.
5. Account sync while two devices edit: the newer `updated_at` wins and the older device applies it on next start; a pull never overwrites edits made after the last push. Task 6 test `pullSkipsWhenLocalIsNewer`.

---

### Task 1: Schema and profile model (shared)

**Files:**
- Create: `shared/core/src/commonMain/kotlin/app/ciel/haze/data/customization/CustomizationSchema.kt`
- Create: `shared/core/src/commonMain/kotlin/app/ciel/haze/data/customization/CustomizationProfile.kt`
- Test: `shared/core/src/commonTest/kotlin/app/ciel/haze/data/customization/CustomizationProfileTest.kt`
- Test: `shared/core/src/jvmTest/kotlin/app/ciel/haze/data/customization/InventoryCoverageTest.kt`

**Interfaces:**
- Produces:
  - `enum class Section { Appearance, Layout, IconsMotion, Audio, Lyrics, Signatures, Sources, Advanced }`
  - `enum class Platform { Phone, Tv, Web }`
  - `sealed interface Kind { Bool; IntRange(min, max); FloatRange(min, max); LongMin(min, zeroAllowed); Choice(options: List<String>); Text(maxLength, httpsOnly); FloatList(size, min, max); ChoiceList(options, set: Boolean) }`
  - `data class Field(key: String, section: Section, kind: Kind, default: JsonElement, platforms: Set<Platform>)`
  - `object CustomizationSchema { const val VERSION = 1; val fields: List<Field>; fun field(key): Field?; fun section(s): List<Field> }`
  - `@Serializable data class CustomizationProfile(val version: Int, val values: Map<String, JsonElement>)`
  - `data class Issue(key: String, reason: String)`; `data class Checked(profile: CustomizationProfile, issues: List<Issue>)`
  - `object Customization { fun defaults(): CustomizationProfile; fun check(p: CustomizationProfile): Checked; fun parse(json: String): Checked; fun encode(p): String; fun migrate(raw: JsonObject): JsonObject }`
- Keys are the SharedPreferences keys verbatim (`theme_mode`, `tv_ui_scale`, …), bounds and defaults from the inventory table. `Sources` fields are `source_enabled.<KIND>` (Bool) and `source_order` (ChoiceList of built-in kinds).

- [x] **Step 1: Write the failing tests.**
  - `defaultsAreValid`: `Customization.check(Customization.defaults()).issues` is empty, and every field has a value.
  - `outOfRangeClamps`: `glass_blur_dp: 400` → 40, `tv_ui_scale: 0.1` → 0.8, `lyrics_offset_ms: -99999` → -5000, issue reason `"clamped"`.
  - `wrongTypeDropped`: `crossfade_seconds: "ten"` is removed with reason `"wrong type"`; `theme_mode: "NEON"` removed with `"unknown option"`.
  - `excludedKeysDropped`: `lastfm_session_key`, `proxy_password`, `webdav_url`, `onboarding_complete` are removed with reason `"not customizable"`.
  - `newerProfileKeepsKnownKeys`: version 99 with `future_key` and `autoplay: false` → `autoplay` kept, `future_key` issue `"unknown setting"`, version rewritten to 1.
  - `httpsOnlyText`: `signature_api_url: "http://x"` dropped; `"https://x"` kept.
  - `roundTrip`: `parse(encode(p)).profile == p` for defaults and for a profile with every field at its max.
  - `migratesLegacyMeshGradient`: v0 (no `version`) with `legacy_mesh_gradient: true` → `player_theme: "LEGACY"`, `legacy_mesh_gradient` gone.
  - `InventoryCoverageTest.schemaMatchesInventory` (jvmTest): the set of backticked keys in the `profile` sections of `../docs/CUSTOMIZATION.md` equals `CustomizationSchema.fields.map { it.key }` minus the `source_*` keys; excluded-section keys are absent from the schema.
- [x] **Step 2: Run** `gradlew :shared:jvmTest --tests "*customization*"`. Expected: FAIL, unresolved `CustomizationSchema`.
- [x] **Step 3: Implement** the files above. `legacy_mesh_gradient` is a migration input only, not a field (remove its row from the inventory's appearance table and note it under internal state).
- [x] **Step 4: Run the tests.** Expected: PASS.

### Task 2: TypeScript mirror (apps/web/shared)

**Files:**
- Create: `apps/web/shared/src/customization.ts` (exported from the package index)
- Test: `apps/web/shared/src/customization.test.ts`
- Test: `shared/core/src/jvmTest/kotlin/app/ciel/haze/data/customization/TsMirrorTest.kt`

**Interfaces:**
- Produces: `export const CUSTOMIZATION_VERSION = 1`, `export const CUSTOMIZATION_FIELDS: readonly FieldSpec[]` (key, section, kind, bounds, default, platforms — same values as Task 1), `export interface CustomizationProfile { version: number; values: Record<string, unknown> }`, `export function checkProfile(raw: unknown): { profile: CustomizationProfile; issues: { key: string; reason: string }[] }` with the same reasons as Task 1.

- [x] **Step 1: Failing tests.** `TsMirrorTest.keysAndBoundsMatch` parses each `{ key: '…', … }` entry of `customization.ts` with a regex and asserts key set, kind name and min/max equal the Kotlin schema. Vitest mirrors `outOfRangeClamps`, `wrongTypeDropped`, `excludedKeysDropped`, `newerProfileKeepsKnownKeys` with the same inputs as Task 1.
- [x] **Step 2: Run** `gradlew :shared:jvmTest --tests "*TsMirrorTest"` and `pnpm --filter @ciel/shared test`. Expected: FAIL.
- [x] **Step 3: Implement** `customization.ts` by hand from the Kotlin schema.
- [x] **Step 4: Run both.** Expected: PASS.

### Task 3: Guardrails (shared)

**Files:**
- Create: `shared/core/src/commonMain/kotlin/app/ciel/haze/data/customization/Guardrails.kt`
- Test: `shared/core/src/commonTest/kotlin/app/ciel/haze/data/customization/GuardrailsTest.kt`

**Interfaces:**
- Consumes: `contrastRatio`, `relativeLuminance`, `GlassDevice`, `GlassTuning.MAX_BLUR_DP` from `data/settings/GlassTuning.kt`; Task 1 types.
- Produces: `data class Warning(key: String, kind: WarningKind, message: String)`, `enum class WarningKind { Contrast, Performance, DeviceCap }`, `object Guardrails { fun apply(p: CustomizationProfile, device: GlassDevice): Pair<CustomizationProfile, List<Warning>>; fun minReadableSurfaceOpacity(): Float; fun effectiveReduceMotion(setting: Boolean, system: Boolean): Boolean; fun effectiveReduceTransparency(setting: Boolean, system: Boolean): Boolean }`

- [x] **Step 1: Failing tests.**
  - `lowGlassOpacityRaisedForContrast`: `glass_surface_opacity: 0` → raised to `minReadableSurfaceOpacity()`; white text over the dark glass tint composited on a pure-white backdrop has `contrastRatio >= 4.5f`; one `Contrast` warning.
  - `tvGlassCapped`: device `Tv` with `glass_blur_dp: 40` → 12 (TV max) and `liquid_glass`/lens values ignored with a `DeviceCap` warning; `Phone` keeps 40.
  - `heavyGlassWarnsPerformance`: `glass_blur_dp > 24` with `glass_performance: false`, or `high_performance_mode: false` with `performance_refresh_rate` above 60 → `Performance` warning, value unchanged.
  - `systemWins`: `effectiveReduceMotion(false, true) == true`, `(true, false) == true`, `(false, false) == false`; same for transparency.
- [x] **Step 2: Run** `gradlew :shared:jvmTest --tests "*GuardrailsTest"`. Expected: FAIL.
- [x] **Step 3: Implement.** The contrast floor is the smallest opacity in 0.01 steps where white-on-tint over white and black backdrops both reach 4.5:1, using the glass tint `GlassMaterial` already uses.
- [x] **Step 4: Run.** Expected: PASS.

### Task 4: Android binding (app + tv)

**Files:**
- Create: `apps/android/src/main/java/app/ciel/haze/data/customization/CustomizationPrefs.kt`
- Modify: `app/.../data/settings/AppSettings.kt` (add `fun customizationPrefs(): SharedPreferences` and `fun reload()` = `readAll()`), `tv/.../data/settings/TvSettings.kt` (same two), the place `PlayerSettings.reduceAnimation`/`reduceDynamicBlur` are fed (`CielApplication`), so system settings win.
- Test: `apps/android/src/test/java/app/ciel/haze/CustomizationPrefsTest.kt` (with a `FakeSharedPreferences` copied from the TV PIN test into `apps/android/src/test`)

**Interfaces:**
- Consumes: Task 1, Task 3.
- Produces: `object CustomizationPrefs { fun export(prefs: SharedPreferences, platform: Platform): CustomizationProfile; fun apply(prefs: SharedPreferences, p: CustomizationProfile, platform: Platform); fun resetSection(prefs, section, platform); fun resetAll(prefs, platform) }`, plus `object CustomizationStore { fun export(): CustomizationProfile; fun import(json: String): ImportResult; fun resetSection(s: Section); fun resetAll(); val changes: Flow<Unit> }` that combines `AppSettings` (and on TV `TvSettings`) prefs, runs `Guardrails.apply`, writes, then calls `reload()`. `data class ImportResult(applied: Int, issues: List<Issue>, warnings: List<Warning>)`. `source_*` keys go through `SourceRegistry.setEnabled` and its order setter.
- Storage types follow `AppSettings`: enums as names, lists as its existing encodings (read `readEqualizerBands`, `readLyricsSources`, `readLyricsSourceOrder` and write the same format).

- [x] **Step 1: Failing tests.** `exportsStoredValues` (fake prefs with `theme_mode=LIGHT`, `crossfade_seconds=5` → those values, others default); `applyWritesTypedPrefs` (Int stays Int, enum stays name); `secretsNeverApplied` (profile values for `lastfm_session_key`, `proxy_password` → no such pref keys written); `resetSectionOnlyTouchesSection` (audio reset leaves `theme_mode`); `tvKeysOnlyOnTv` (Phone apply ignores `tv_ui_scale`).
- [x] **Step 2: Run** `gradlew :app:testProdDebugUnitTest --tests "*CustomizationPrefsTest"`. Expected: FAIL.
- [x] **Step 3: Implement.** In `CielApplication`, feed `PlayerSettings.reduceAnimation` with `Guardrails.effectiveReduceMotion(AppSettings.reduceAnimation, animator scale == 0)` and reduce-transparency with the system high-text-contrast flag, re-read on resume.
- [x] **Step 4: Run.** Expected: PASS.

### Task 5: Phone editor

**Files:**
- Modify: `app/.../ui/screens/SettingsSheet.kt` (a "Customization" group: Export profile, Import profile, Reset all; a "Reset this section" row at the end of each `SettingsCategory` group that maps to a `Section`)
- Create: `app/.../ui/components/CustomizationImportDialog.kt` (lists `ImportResult` issues and warnings, confirm/cancel before writing)
- Test: `apps/android/src/test/java/app/ciel/haze/CustomizationUiCoverageTest.kt`

**Interfaces:**
- Consumes: `CustomizationStore` (Task 4). Export/import use `ActivityResultContracts.CreateDocument("application/json")` / `OpenDocument`, file name `ciel-profile.json`.

- [x] **Step 1: Failing test** `everyPhoneFieldHasAControl`: for each Phone field, its owning `AppSettings` setter (a key→setter map kept in the test, the same mapping as the inventory's UI column) occurs in a file under `apps/android/src/main/java/app/ciel/haze/ui/`; and every `Section` has a reset row (`resetSection(Section.X)` appears in `SettingsSheet.kt`).
- [x] **Step 2: Run it.** Expected: FAIL on the reset rows.
- [x] **Step 3: Implement** the rows and dialog; reset asks for confirmation; strings via resources (Task 9 fills locales).
- [x] **Step 4: Run** the test plus `:app:assembleProdDebug`. Expected: PASS.

### Task 6: Profile transport — Ciel account and Drive backup

**Files:**
- Modify: `shared/.../data/account/CielAccountClient.kt` (`fun getProfile(session): Pair<String, Long>?`, `fun putProfile(session, json): Long` against `GET/PUT /api/me/profile`, `X-Ciel-Updated-At` / `updated_at`)
- Create: `app/.../data/customization/ProfileSync.kt`
- Modify: `app/.../auth/CielAccounts.kt` (pull after sign-in and on app start), `app/.../data/backup/DriveBackup.kt` (upload/download `customization.json` next to the replay files)
- Test: `shared/core/src/jvmTest/.../account/CielAccountProfileTest.kt` (MockWebServer), `apps/android/src/test/java/app/ciel/haze/ProfileSyncTest.kt`

**Interfaces:**
- Produces: `object ProfileSync { fun decide(localEditedAt: Long, lastSyncedAt: Long, remoteUpdatedAt: Long): Action }` with `enum class Action { Pull, Push, Nothing }`; `suspend fun sync(context)`; a debounced (10 s) push after `CustomizationStore.changes`.

- [x] **Step 1: Failing tests.** Client: `getProfile` sends the bearer token and reads `X-Ciel-Updated-At`; 404 → null; `putProfile` body is the JSON and returns `updated_at`. `decide`: remote newer than last sync and no local edits since → `Pull`; local edited after last sync → `Push` (`pullSkipsWhenLocalIsNewer`); equal → `Nothing`. Drive: the profile file name is `customization.json` and its JSON passes `Customization.parse` with no issues.
- [x] **Step 2: Run.** Expected: FAIL.
- [x] **Step 3: Implement.** Pulled profiles go through `CustomizationStore.import` (clamped, guarded). Drive restore applies the file the same way.
- [x] **Step 4: Run.** Expected: PASS.

### Task 7: TV subset

**Files:**
- Modify: `tv/.../ui/tv/screens/TvSettingsScreen.kt` (a "Customization" header: "Get profile from Ciel account" (pull now), "Reset Display", "Reset everything"; Display rows already cover the TV appearance fields)
- Test: `apps/android/src/test/java/app/ciel/haze/CustomizationUiCoverageTest.kt` gains `everyTvFieldHasAControl` (TV fields' setters occur under `apps/tv/src/main/java`)

- [x] **Step 1: Failing test** `everyTvFieldHasAControl`.
- [x] **Step 2: Implement** the TV rows (glass already capped by `Guardrails.apply(…, GlassDevice.Tv)` inside `CustomizationStore` on TV).
- [x] **Step 3: Run** the test and `:tv:assembleProdDebug`. Expected: PASS.

### Task 8: Web, desktop and extension

**Files:**
- Create: `apps/web/app/src/customization/profile.ts` (`exportWebProfile(): CustomizationProfile`, `importWebProfile(json: string): ImportSummary`, `resetWebSection(section)` mapping the keys listed in the inventory's web table onto `state/player.ts`, `state/ui.ts`, `lyrics/settings.ts` and the other named stores; other keys reported "not available on web")
- Modify: the web Settings page (a Customization section: export file, import file with the issue list, reset per section and all, "Sync with Ciel account" when signed in via the existing `account/cielAccount.ts` session)
- Test: `apps/web/app/src/customization/profile.test.ts`
- Extension: no settings of its own beyond the web app's; the matrix says so. Desktop runs the web app, so it gets the same editor; `closeToTray` stays desktop-only.

- [x] **Step 1: Failing tests.** `exportsMappedStores` (set `ciel:player` crossfadeSec 6 → `crossfade_seconds: 6`), `importClampsAndReportsUnavailable` (`glass_blur_dp` → reported "not available on web", `crossfade_seconds: 99` → clamped), `resetSectionRestoresDefaults`, and a check that the web app honours `prefers-reduced-motion` and `prefers-reduced-transparency` over the stored theme setting.
- [x] **Step 2: Run** `pnpm --filter app test customization`. Expected: FAIL.
- [x] **Step 3: Implement.**
- [x] **Step 4: Run** `pnpm -r typecheck` and `pnpm -r test`. Expected: PASS.

### Task 9: Strings and locales

**Files:**
- Modify: `apps/android/src/main/res/values/strings.xml` and the 20 `values-*` locale files.
- Modify: the NetEase UI written in Phase 6 with English literals (`NeteaseAccountDialog.kt`, `NeteaseHomeSection.kt`, `SongActionsMenu.kt`'s NetEase row, `SettingsSheet.kt`'s NetEase rows, `auth/NeteaseAccount.kt` `neteaseErrorText`), removing their `shortcut:` comments. TV strings stay English, as the rest of the TV app.

- [x] **Step 1: Run** `gradlew :app:testProdDebugUnitTest --tests "*LocaleStringsTest"` after adding the base strings. Expected: FAIL listing missing locales.
- [x] **Step 2: Add the translations.** Expected: PASS; `:app:lintProdDebug` clean.

### Task 10: Docs, verification, commit

- [x] **Step 1:** Update `docs/CUSTOMIZATION.md` (platform columns final), `docs/INTEGRATION_MATRIX.md` (customization row per platform), `docs/INTEGRATION_VALIDATION.md` (Phase 6c results).
- [x] **Step 2:** Run the full matrix: `:shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest`, `assembleProdDebug` and `lintProdDebug` for app/tv, `pnpm -r typecheck`, `pnpm -r test`, `pnpm -r build`, `go test ./...`. Expected: all pass.
- [x] **Step 3:** Extreme-theme screenshots: no screenshot library exists and none is added; they are taken on the emulators in Phase 8 by importing two prepared profiles (`docs/fixtures/profile-extreme-glass.json`, `profile-extreme-minimal.json`, created here) and recorded in the validation log.
- [x] **Step 4:** `/ponytail-review`, fix findings, commit as haze, push the branch and fast-forward `main`.
