# Local Family P2P and Personalized Races

**Date:** 2026-07-23  
**Status:** Implemented (ponytail crypto + settings mirror); physical two-device smoke still pending.

## Goal

Foreground same-LAN family discovery, explicit pairing, full two-way learner sync, and host-led 2–4 player races with personalized questions per active learner.

## Locked product decisions

1. Trusted-family **full two-way sync** *and* personalized local races.
2. Persistent family group, multi-master merge with stable IDs (not one-way replace).
3. Discovery only while the app is foregrounded; debounced unpaired-device prompts.
4. Host picks only Easy / Medium / Hard / Super Hard (format + timer). Each device freezes its own best-match vocabulary — difficulty does **not** pick a shared word set.
5. Speed affects **race points only**; SM-2 / XP / stars / quests / streaks use normal learning rewards.
6. Transport: NSD/DNS-SD + sockets. Crypto ponytail: software EC identity wrapped by Keystore AES, ECDH → AES-GCM session keys (not full mutual-TLS X.509).

## Architecture

- `domain/race/` — levels, scoring, personalized selection, phases
- `domain/sync/` — Lamport / LWW / event-union merge
- `data/p2p/` — discovery, transport, pairing, peer + race coordinators
- `data/p2p/sync/` — SyncEngine, EventProjector, event payloads
- Room 8 — sync IDs, learner events/settings, tombstones, race summaries, family members, device meta
- UI — Family Play hub (+ Home launch card, Profile family devices)

## Ponytails / follow-ups

- Settings: DataStore remains UI source of truth; Room gets LWW mirror for sync.
- SyncEngine owner/deck remapping and reconnect/session-key hardening.
- Instrumentation: Compose Family Play flows; backup v8 round-trip coverage.
- Physical two-device smoke on one Wi-Fi — see checklist in
  [`docs/agents/build-and-test.md#p2p-soft-launch-smoke`](../agents/build-and-test.md#p2p-soft-launch-smoke).
  **Status:** checklist written; physical run deferred to a human with two real devices (no
  emulator pair available in this environment). Code review of `RaceScoring` / `RaceCoordinator`
  / `EventProjector` found no obvious blocker: race points are scored separately from
  `Sm2`/`Xp` and never feed grading.
- When targeting API 37: `ACCESS_LOCAL_NETWORK` gate.
