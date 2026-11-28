# AGENTS.md

**Vocab Quest** — gamified English vocabulary app for kids (Kotlin + Jetpack Compose). Offline,
multi-profile, phones + tablets. Product surface: `README.md`.

## Load before you code

| Aspect | Doc |
|--------|-----|
| **Docs index** (specs + plans by topic) | [docs/README.md](docs/README.md) |
| Requirements, stack, **i18n**, invariants | [docs/agents/requirements.md](docs/agents/requirements.md) |
| Architecture & reuse map | [docs/agents/architecture.md](docs/agents/architecture.md) |
| Build, verify, tests | [docs/agents/build-and-test.md](docs/agents/build-and-test.md) |
| Agent operating rules + skills | [docs/agents/operating-rules.md](docs/agents/operating-rules.md) |
| Status / ponytails | [docs/agents/status.md](docs/agents/status.md) |

Also load the matching skill under `.agents/skills/` (routing table in operating-rules).
For feature work, open the matching **spec** from [docs/README.md](docs/README.md) — do not
browse `docs/` randomly.

## Non-negotiables (summary)

1. **SM-2 / XP** — only via `domain/Sm2.kt`; Isles/themes stay cosmetic.
2. **Rewards** — only via `domain/reward/` + `RewardRepository` / `ThemeRepository`.
3. **Multi-user** — every per-user path scopes by `userId`; no custom-vocab leaks.
4. **Backup** — full-replace only; bump Room + snapshot validators together.
5. **i18n** — EN + zh-CN for all user-visible copy; domain stays string-resource-free.
6. **Verify** — `:app:assembleDebug` + relevant tests before claiming done.
7. **Ponytail** — minimum correct code; mark ceilings with `// ponytail:`.
