# Word Isles Decor + Light Themes — Design Spec

**Date:** 2026-07-21  
**Target:** Vocab Quest map fantasy + light chrome themes  
**User:** Kids and teen ESL learners; siblings sharing one device  
**Approach:** UI-only stylized map + per-user theme catalog unlocked by Word Isles stars  

**No new dependencies.** Offline-first. Multi-user rules unchanged. Themes and landmarks
never alter SM-2 grades, due dates, trail question selection, or XP math.

## Overview

Ship two linked delight surfaces:

1. **Word Isles map decor** — replace the vertical island card list with a stylized Compose
   map (sea/sky gradient, path, three island nodes). Existing
   `WordIsles.restoredLandmarks` drives which landmark glyphs light up.
2. **Light themes** — three palettes; one free default; two unlock from total Word Isles
   stars. Equipped theme tints Word Isles and light chrome (Home header + nav selected
   indicator). Profile owns the picker.

**Hard rules**

- Learning / scheduling logic stays in `domain/Sm2.kt` and practice engine — untouched.
- Landmark restoration remains cosmetic (`WordIsles.restoredLandmarks`).
- Every per-user read/write scopes by `userId`.
- Backup is full-replace; equipped theme must round-trip.
- Strings via `R.string` (EN + zh-CN); tests query string resources / contentDescriptions.
- No new libraries; no bitmap island art in v1 (hooks only for later illustrated assets).

**Out of scope**

- Full app Material theme overhaul / dark-mode pack
- Themes sold in Rewards shop / Star prices
- Bitmap or hand-illustrated island atlas
- Mode-weighted XP, Star ledger UI, exact-alarm reminders
- RTL layout pass beyond not breaking existing layouts

---

## 1. Product behavior

### Map

- Three islands keep domain identity: Definition Dock, Synonym Shore, Listening Lagoon.
- Layout: vertical path on phones; same nodes, wider breathing room on tablets
  (`widthIn(max = 720.dp)`).
- Each island node shows emoji/glyph, name, lock/unlock state, local stars, and up to three
  landmark glyphs (lit when restored, ghosted otherwise).
- Tap available island → start trail (unchanged). Locked islands muted with unlock hint.
- Resume / abandon trail card remains above the map when an active trail exists.
- Question / feedback / results / unavailable / error phases keep current flow; accents
  follow the equipped theme.

### Themes

| Id (stable key) | Display (EN) | Unlock |
|-----------------|--------------|--------|
| `sunrise` | Sunrise | Always (default) |
| `lagoon` | Lagoon | Total Word Isles stars ≥ 3 |
| `ember` | Ember | Total Word Isles stars ≥ 6 |

- Unlock thresholds mirror island pacing (3 / 6 total stars) so the second and third themes
  arrive with Synonym Shore / Listening Lagoon progress — not a second economy.
- Unlock does **not** auto-equip. Learner equips from Profile.
- Switching profiles loads that learner’s equipped theme and map progress.

### Chrome tint

Equipped theme supplies accent tokens used by:

- Word Isles map (sea/sky, path, island fills, accent text)
- Home header / primary accent strip
- Bottom nav / navigation rail **selected** indicator

Everything else stays on the existing Material 3 / `RewardPalette` baseline unless it
already reads those accent tokens.

---

## 2. Architecture

```
ui/ (Compose map, Profile chips, theme token resolution)
  → domain/theme (catalog + unlock rules) + domain/wordisles (unchanged landmarks)
  → data/ (per-user equipped theme persistence + backup)
```

### Domain

New pure Kotlin module surface:

- `domain/theme/AppTheme.kt`
  - `enum class AppThemeId(val key: String)` — `SUNRISE("sunrise")`, `LAGOON("lagoon")`,
    `EMBER("ember")`
  - `object AppThemeCatalog`
    - `fun fromKey(key: String?): AppThemeId` → unknown/null → `SUNRISE`
    - `fun isUnlocked(id: AppThemeId, totalWordIslesStars: Int): Boolean`
    - `fun available(totalWordIslesStars: Int): List<AppThemeId>`
    - Unlock constants: `LAGOON_AT = 3`, `EMBER_AT = 6`

Do **not** store display names in domain for UI — use string resources + `LocalizedLabels`
(or thin `AppThemeId.labelRes()` in `ui/i18n`).

`WordIsles` island unlock / `restoredLandmarks` / `starsEarned` remain the source of truth
for map progress. Themes only **read** total stars.

### Persistence

Room **v7** migration. Prefer a dedicated one-row-per-user table (clearer than stuffing
into reward flair, since themes are not owned shop items):

```text
user_theme_prefs (
  userId INTEGER PRIMARY KEY,
  themeKey TEXT NOT NULL,   -- AppThemeId.key
  FOREIGN KEY(userId) → users(id) ON DELETE CASCADE
)
```

- Missing row → treat as `sunrise` (lazy create on first equip or on read).
- `equipTheme(userId, themeId)` rejects locked themes (returns false / no-op).
- On load: if stored key is unknown **or** currently locked for that user’s total stars →
  clamp to `SUNRISE` (and optionally rewrite prefs so backup stays clean).

**Repository:** small API on an existing user/session-adjacent repo or a thin
`ThemeRepository` — `observeEquipped(userId)`, `equip(userId, AppThemeId)`, resolve with
`IslandProgress` total stars for unlock checks. Do not cache active `userId` in a singleton.

### Backup

- Bump snapshot version **6 → 7**.
- Include `userThemePrefs` list in snapshot; validate userId FK + known/clampable keys.
- Pre-v7 backups: empty prefs → all learners default `sunrise`.
- Restore: wipe order includes new table; re-insert keeping user ids.

### UI theme tokens

In `ui/theme/`:

- `AppThemePalette` (or extension on `RewardPalette`) mapping each `AppThemeId` → colors:
  `accent`, `mapSkyTop`, `mapSeaBottom`, `islandFill`, `path`, `landmarkLit`,
  `landmarkGhost`.
- Composables take palette from state (or `CompositionLocal` scoped under signed-in shell)
  so Profile equip updates Home + Word Isles without process restart.

Map composable: `WordIslesMapView` — custom Compose layout/Canvas-friendly Column/Box
scene, **not** a third-party map library. Island art slot: stable content slots / painter
hooks so future vector assets can replace emoji without API churn (`// ponytail:` richer art).

---

## 3. Screens & copy

| Surface | Change |
|---------|--------|
| Word Isles map | Stylized map; resume card above; same start/resume/abandon |
| Word Isles trail/results | Accent tint only |
| Home | Header / primary accent uses equipped theme |
| AdaptiveScaffold nav | Selected indicator uses accent |
| Profile | Theme section with 3 chips; locked chips show unlock hint |

**i18n:** theme names + unlock strings in `values/strings.xml` and `values-zh-rCN/`.
Decorative emoji/glyphs may stay literals.

**A11y:** island nodes keep start/locked contentDescriptions; landmark row exposes restored
count via `stateDescription`; theme chips expose locked vs equip vs equipped.

---

## 4. Testing

| Layer | Coverage |
|-------|----------|
| Domain | Unlock thresholds; `fromKey` fallback; available list order |
| Repository / VM | Equip rejects locked; clamp on load; per-user isolation |
| Backup | v7 round-trip equipped theme; v6 restore → sunrise |
| Compose | Map shows three islands; Profile locked chip not equippable; optional Home accent smoke via fake state |
| Regression | Existing Word Isles trail / star math tests still green |

Verify: `./gradlew :app:assembleDebug :app:test`  
Run `androidTest` when emulator/device available.

---

## 5. Success criteria

1. Word Isles reads as a map place, not a plain card list.
2. Landmarks visibly light as island stars grow (existing thresholds).
3. Sunrise always available; Lagoon at ≥3 total stars; Ember at ≥6.
4. Equipping a theme retints Word Isles + Home header + nav selection for that user only.
5. Backup/restore preserves equipped theme (v7).
6. No SM-2 / XP / trail grading changes; assembleDebug + unit tests green.

---

## 6. Explicit non-goals (ponytails)

- // ponytail: illustrated vector island atlas — map uses Compose shapes + emoji/glyph slots
- // ponytail: full app skins / dark packs — only light chrome accents listed above
- // ponytail: Star-priced themes in Rewards — unlock is Word Isles stars only
- // ponytail: auto-equip on unlock — Profile remains the picker
