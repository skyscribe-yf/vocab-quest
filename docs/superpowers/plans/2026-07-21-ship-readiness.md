# Ship Readiness (A4) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Finish ship readiness — i18n gaps, reminder deep-link + notif icon + deterministic WOTD, then Compose regression tests.

**Architecture:** Sequential gates A1 → A3 → A2 per `docs/superpowers/specs/2026-07-21-ship-readiness-design.md`. No new dependencies. UI strings via `R.string`; data layer uses reason codes (not Android) when outcomes reach the UI.

**Tech Stack:** Kotlin, Jetpack Compose, Hilt, Room, WorkManager, JUnit, Compose UI Test.

## Global Constraints

- Offline-first; no new dependencies
- Multi-user: scope by `userId`
- Boosts never alter SM-2
- Tests use `R.string` / contentDescription, not hard-coded English
- Verify: `./gradlew :app:assembleDebug :app:test`

---

## File map

| Phase | Touch |
|-------|--------|
| A1 | `WordRepository` invalid reason codes; ViewModel mappers; strings.xml + zh-CN; FakeAppContext; unit tests; androidTest Profile CD via getString |
| A3 | `MainActivity` + nav open-extra; `ReminderWorker`; drawable notif icon; WOTD helper + DAO/repo; unit tests |
| A2 | androidTest Home/Review/Rewards (+ fix Family/Profile string lookups) |

---

## Task 1: A1 — Localize WordRepository invalid reasons

- [ ] Replace English `Invalid.reason` strings with stable reason codes / enum (no Android imports in data)
- [ ] Map codes → `R.string` in WordDetailViewModel / ScanViewModel (and any other consumer)
- [ ] Add EN + zh-CN string entries; extend FakeAppContext
- [ ] Update unit tests to assert localized English via FakeAppContext
- [ ] Run `./gradlew :app:test` for affected tests
- [ ] Treat remaining DECK_FOCUS `"from "` parse as documented ponytail (deck names are user/content English)

## Task 2: A1 gate — verify i18n WIP

- [ ] `./gradlew :app:assembleDebug :app:test`
- [ ] Fix any failures from existing uncommitted i18n work

## Task 3: A3 — Reminder deep-link to Review

- [ ] Add `EXTRA_OPEN_DESTINATION` on MainActivity (value `"review"`)
- [ ] ReminderWorker sets extra on PendingIntent
- [ ] AppRoot/nav consumes once when signed in
- [ ] Unit or small test for extra constant / parsing

## Task 4: A3 — Notification icon

- [ ] Add monochrome vector `ic_stat_reminder.xml`
- [ ] ReminderWorker uses it instead of mipmap launcher

## Task 5: A3 — Deterministic Word of the Day

- [ ] Pure helper: pick index from `(epochDay, userId, count)`
- [ ] DAO/repo: load visible ids or count + select by day key
- [ ] Unit tests for stability
- [ ] Remove fixed-prime ponytail

## Task 6: A3 gate

- [ ] `./gradlew :app:assembleDebug :app:test`

## Task 7: A2 — Compose regression tests

- [ ] Home: next-step / chest from fake state via string resources
- [ ] Review: empty-queue message via getString
- [ ] Rewards: balance / shop nodes
- [ ] Fix Profile + Family Progress androidTests to use `activity.getString(R.string.…)`
- [ ] Run instrumentation if device available

## Task 8: Final verify

- [ ] `./gradlew :app:assembleDebug :app:test`
- [ ] Summarize remaining manual smoke (zh-CN switch, notif tap)
