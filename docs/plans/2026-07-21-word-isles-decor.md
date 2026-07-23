# Word Isles Decor + Light Themes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stylized Word Isles map with lighting landmarks, plus per-user Sunrise/Lagoon/Ember themes that tint Word Isles and light chrome (Home header + nav selection).

**Architecture:** Pure `AppThemeCatalog` unlock rules; Room v7 `user_theme_prefs`; `ThemeRepository`; Compose map + `AppThemePalette` via CompositionLocal; Profile equip UI; backup snapshot v7.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room, JUnit, Compose UI Test.

## Global Constraints

- No new dependencies; offline-first
- Multi-user: scope by `userId`
- Themes/landmarks never alter SM-2 grades, due dates, trail selection, or XP
- EN + zh-CN string resources; tests use `R.string` / contentDescription
- Verify: `./gradlew :app:assembleDebug :app:test`

## File map

| Area | Touch |
|------|--------|
| Domain | `domain/theme/AppTheme.kt` + `AppThemeTest.kt` |
| Room | `UserThemePrefsEntity`, DAO, `VocabDatabase` v7 + `MIGRATION_6_7`, schema `7.json` |
| Data | `ThemeRepository`, backup Snapshot v7, `AppModule` |
| UI theme | `AppThemePalette`, CompositionLocal, wire in `AppRoot` |
| Map | `WordIslesScreen` map redesign |
| Chrome | `AdaptiveScaffold` selected colors; Home header accent |
| Profile | theme chips + ViewModel equip |
| Tests | domain, repo/VM, migration, backup, Compose smoke |

---

### Task 1: Domain theme catalog

**Files:**
- Create: `app/src/main/java/com/vocablearn/domain/theme/AppTheme.kt`
- Create: `app/src/test/java/com/vocablearn/domain/theme/AppThemeTest.kt`

- [ ] **Step 1:** Add `AppThemeId` + `AppThemeCatalog` (`SUNRISE` always; `LAGOON` ≥3; `EMBER` ≥6; `fromKey` → SUNRISE fallback)
- [ ] **Step 2:** Unit tests for unlock, available list, fromKey
- [ ] **Step 3:** `./gradlew :app:testDebugUnitTest --tests com.vocablearn.domain.theme.AppThemeTest`

### Task 2: Room v7 theme prefs

**Files:**
- Modify: `Entities` / new entity file, `Daos.kt`, `VocabDatabase.kt`, `AppModule.kt`
- Create: schema `app/schemas/.../7.json` (via assemble)
- Modify: `VocabDatabaseMigrationTest.kt`

- [ ] **Step 1:** `UserThemePrefsEntity(userId, themeKey)` table `user_theme_prefs`
- [ ] **Step 2:** DAO get/upsert/deleteAll; wire into `VocabDatabase` version 7 + `MIGRATION_6_7`
- [ ] **Step 3:** Migration test 6→7 creates empty table
- [ ] **Step 4:** Provide DAO in `AppModule`

### Task 3: ThemeRepository + backup v7

**Files:**
- Create: `ThemeRepository.kt`
- Modify: `BackupRepository.kt`, `BackupDao` / export snapshot, androidTest backup if any

- [ ] **Step 1:** `observeEquipped` / `equip` (reject locked using `totalStars`); clamp unknown/locked → sunrise
- [ ] **Step 2:** Snapshot `version = 7`, `userThemePrefs` list; validate; ignore pre-v7
- [ ] **Step 3:** Unit/instrumentation coverage for equip reject + backup round-trip

### Task 4: Palette + CompositionLocal + chrome

**Files:**
- Create/modify: `ui/theme/AppThemePalette.kt`, `Theme.kt`
- Modify: `AppRoot.kt` / `RootViewModel`, `AdaptiveScaffold.kt`, Home header

- [ ] **Step 1:** Palettes for sunrise/lagoon/ember
- [ ] **Step 2:** `LocalAppThemePalette`; AppRoot observes equipped theme for active user
- [ ] **Step 3:** Nav selected indicator + Home header use `accent`

### Task 5: Word Isles stylized map

**Files:**
- Modify: `WordIslesScreen.kt` (replace card list map)
- Optionally extract `WordIslesMapView.kt`

- [ ] **Step 1:** Gradient sea/sky, path, 3 island nodes, landmark glyphs lit/ghosted via `restoredLandmarks`
- [ ] **Step 2:** Keep resume/abandon; start trail on tap; a11y CDs via strings
- [ ] **Step 3:** Update Compose test if selectors break

### Task 6: Profile theme picker + i18n

**Files:**
- Modify: `ProfileScreen.kt`, `ProfileViewModel.kt`, `LocalizedLabels.kt`, `strings.xml`, `values-zh-rCN/strings.xml`, `FakeAppContext`

- [ ] **Step 1:** Strings for theme names + unlock hints
- [ ] **Step 2:** Profile chips; equip unlocked only; observe total Word Isles stars
- [ ] **Step 3:** Unit test equip / locked

### Task 7: Verify + docs

- [ ] `./gradlew :app:assembleDebug :app:test`
- [ ] Update `AGENTS.md` Known Simplifications if needed (ponytail: illustrated art)
- [ ] Commit series on feature branch

---

## Spec coverage check

| Spec item | Task |
|-----------|------|
| Stylized map + landmarks | 5 |
| Theme catalog unlock 0/3/6 | 1 |
| Per-user Room prefs + clamp | 2–3 |
| Backup v7 | 3 |
| Chrome tint Home + nav | 4 |
| Profile picker | 6 |
| Tests + verify | 1,3,5,6,7 |
| No SM-2 changes | all |
