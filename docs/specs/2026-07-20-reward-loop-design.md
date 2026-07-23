# Reward Loop — Design Spec

**Date:** 2026-07-20
**Target:** Vocab Quest delight / acquisition iteration
**User:** Kids and teen ESL learners; siblings sharing one device
**Approach:** Economy-first (Stars + Chests + Flair + Boosts)

## Overview

A single **Reward Loop** that makes the app feel more delightful and rewarding across
three moments:

1. **During play** — Star drips, light combo feedback, optional boost use
2. **After play** — session Star payout + chance at a Session Chest
3. **Between sessions** — Daily Chest waiting on Home

Kids earn **Stars** steadily from play and open **chests** for spikes of surprise.
They spend Stars on **profile flair** (avatar frames + titles) and keep a small
**boost inventory** (XP Boost, Hint Token, Streak Shield).

**Hard rule:** Boosts never change SM-2 intervals, due dates, or review grades. They
only affect XP, in-session UI help, and calendar-streak protection.

**No new dependencies.** Offline-first. Everything scoped by `userId`.

**Out of v1:** real money, ads, Word Isles map decor, full app themes, boosts that
auto-grade or skip scheduling, gacha pity UI beyond simple loot tables.

---

## 1. Product loop

### Stars

Steady currency. Sources (exact amounts are domain constants):

- Small grant per correct / graded answer
- Session completion bonus
- Optional bonuses from daily quests / Word Isles (reuse existing completion hooks)

Stars never buy “mark word known.”

### Boosts (inventory)

| Boost | Behavior |
|-------|----------|
| **XP Boost** | Armed at session start if the learner opts in (or auto if only one packed rule — prefer explicit arm). Multiplies XP for that session via existing `Xp` path. Cleared at session end. |
| **Hint Token** | One reveal in adaptive practice where the mode supports it. Answer is still graded normally. Consumed on use. |
| **Streak Shield** | If the calendar streak would break on a missed day, consume one shield and preserve the streak. Does not change word grades. |

### Flair (cosmetics)

- **Avatar frames** — border around the profile avatar
- **Titles** — short label under the name (e.g. “Word Scout”, “Isle Hopper”)

Owned forever once unlocked; equip one frame + one title at a time.

### Chests

- **Daily Chest** — claimable once per user per local day on Home (“something waiting”)
- **Session Chest** — chance after a real completed session; durable claim key so crash/retry cannot double-grant

Loot tables favor Stars and common boosts; flair drops are uncommon so the shop stays useful.

### Shop / Closet

One Profile entry into a Rewards screen: balance, buy frames/titles/boost packs, equip flair.
Family Progress shows each learner’s equipped frame + title (read-only).

---

## 2. Architecture & layering

Respects `ui → domain → data`.

### Domain (pure Kotlin, no Android imports)

- `domain/reward/RewardEconomy.kt` — Star grants, chest loot tables, shop prices
- `domain/reward/BoostRules.kt` — legal effects of each boost (XP factor, hint once, shield consume)
- Catalog enums: `BoostType`, `FlairFrame`, `FlairTitle` (stable keys + display metadata)

All XP math still flows through `domain/Sm2.kt` / `Xp` (e.g. apply multiplier only when producing XP amounts). No hand-rolled due-date or grade math in UI or repositories.

### Data

New Room entities (explicit schema migration required):

| Entity | Role |
|--------|------|
| `StarBalanceEntity` | `userId`, `balance` |
| `StarLedgerEntity` | Append-only earn/spend rows (`source`, `delta`, `createdAt`, optional `receiptKey`) |
| `BoostInventoryEntity` | Counts per `BoostType` per user |
| `OwnedFlairEntity` | Owned frame/title keys per user |
| `EquippedFlairEntity` | Equipped frame + title per user |
| `ChestClaimEntity` | Daily day-key and session-chest receipts for idempotent grants |

`RewardRepository` owns grant/spend Stars, open chests, inventory, equip flair. Shop purchase is a **single Room transaction**: check balance → debit → grant item.

### Hook points (do not rewrite SM-2)

- Practice / `ReviewRepository` path — grant Stars; apply XP Boost when computing XP; consume Hint Token on use
- Streak touch path — if missed day and shield count > 0, preserve streak and decrement shield
- Home / session-complete ViewModels — daily + session chest eligibility and open flow
- Backup JSON — include new tables; restore remains full-replace

### Multi-user

Every query and claim is keyed by `userId` from `SessionManager.currentUserId`. Profile switch never shows another learner’s Stars, chest, or flair.

---

## 3. UI & navigation

### Entry points

- **Profile** — “Rewards” → Shop/Closet
- **Home** — Daily Chest card when unclaimed; equipped frame on avatar chip
- **Practice / Review** — session-start XP Boost affordance; Hint when token available and mode supports it; light Star / combo feedback on correct
- **Session done** — Stars earned + Open chest if eligible
- **Family Progress** — equipped frame + title per kid (no shop)

### Navigation

- Add destination(s) only in `Routes.kt` / `NavGraph.kt` for Rewards (shop/closet)
- Chests are overlays/dialogs on Home and session-complete — not separate graph destinations

### State

- `RewardViewModel` for shop/closet
- Home / practice ViewModels expose thin reward slices via `RewardRepository` (balance, chest available, active boost flags)
- One-shot events for chest open and flair unlock (reuse `ConfettiOverlay` patterns)

### UX constraints

- Child-friendly targets; `widthIn(max = 720.dp)` for shop content
- Locked flair: grey + Star price; no dark-pattern timers beyond “comes back tomorrow”
- Boost cards copy the hard rule: does not change how words are scheduled

---

## 4. Edge cases

- **Double open** — daily chest: day-key receipt; session chest: durable session completion key (same settlement idea as quests). Crash mid-animation still grants once.
- **Spend races** — transactional purchase only
- **Boost lifetime** — XP Boost = next armed session; Hint = per use; Streak Shield = inventory until a miss-day consumes it
- **Empty day** — Daily Chest still allowed with no reviews; Session Chest requires a real completed session
- **Destructive risk** — ship a real Room migration for the new tables; do not rely on destructive fallback for this feature

---

## 5. v1 balance knobs

Tunable constants live in `RewardEconomy` (domain), not in screens:

- Small Stars per correct; session bonus; quest/isles bonus hooks
- Daily chest: mostly Stars, uncommon boost, rare common frame
- Session chest: rarer; prefer Stars/boost over flair
- Shop: frames/titles cost more than a casual day of play; boost packs cost a meaningful chunk

Exact numbers are implementation details; keep them in one place for tuning.

---

## 6. Testing

- **Unit:** `RewardEconomy` loot/pricing; `BoostRules` (XP-only effect, hint does not change grade mapping, shield consume on miss-day)
- **Unit:** `RewardRepository` grant/spend/equip + idempotent chest claims
- **ViewModel:** Home daily chest visibility; session-complete chest event
- **Instrumentation:** Room migration for new entities; Profile → Rewards buy/equip; Family Progress shows equipped title

**Success check:** A learner earns Stars in a session, opens a Daily Chest, buys/equips a frame, and uses one boost — with **no** change to SM-2 due dates for the same answers.

---

## 7. Non-goals (ponytail ceilings)

- // ponytail: full app themes and Word Isles decor — upgrade path after flair catalog proves sticky
- // ponytail: richer pity / collection binder UI — start with simple loot tables + owned list
- // ponytail: mode-weighted XP already deferred elsewhere; XP Boost is a flat session multiplier only
- // ponytail: Star ledger UI (“history”) — ledger exists for integrity; screen is optional later
