# Docs index

Start at root [`AGENTS.md`](../AGENTS.md). This folder holds agent prompts, design specs, and
implementation plans. Prefer this index over directory wandering.

## Agent prompts (`docs/agents/`)

| Doc | When to load |
|-----|----------------|
| [agents/requirements.md](agents/requirements.md) | Product surface, stack, **i18n**, hard invariants |
| [agents/architecture.md](agents/architecture.md) | Packages, DI, navigation, reuse map |
| [agents/build-and-test.md](agents/build-and-test.md) | Gradle verify, unit + androidTest coverage |
| [agents/operating-rules.md](agents/operating-rules.md) | Skill routing + numbered coding rules |
| [agents/ui-design-language.md](agents/ui-design-language.md) | Theme tokens, shape/spacing rhythm, screen craft rules |
| [agents/status.md](agents/status.md) | Known simplifications / ponytails |

## Design specs by topic (`docs/specs/`)

Load the matching **spec** before changing behavior in that area. Plans under `docs/plans/`
are historical task checklists for the same topics.

| Topic | Spec | Plan |
|-------|------|------|
| Daily goal + review reminders | [daily-goal-reminder-design](specs/2026-07-08-daily-goal-reminder-design.md) | [plan](plans/2026-07-08-daily-goal-reminder.md) |
| Daily quests | [daily-quests-design](specs/2026-07-08-daily-quests-design.md) | [plan](plans/2026-07-08-daily-quests.md) |
| Deeper practice modes | [deeper-practice-modes-design](specs/2026-07-08-deeper-practice-modes-design.md) | [plan](plans/2026-07-08-deeper-practice-modes.md) |
| Motivation / content hybrid | [motivation-content-hybrid-design](specs/2026-07-08-motivation-content-hybrid-design.md) | [plan](plans/2026-07-08-motivation-content-hybrid.md) |
| Reward loop (Stars, boosts, chests, flair) | [reward-loop-design](specs/2026-07-20-reward-loop-design.md) | [plan](plans/2026-07-20-reward-loop.md) |
| Word Isles decor + light themes | [word-isles-decor-design](specs/2026-07-21-word-isles-decor-design.md) | [plan](plans/2026-07-21-word-isles-decor.md) |
| Hear-then-spell typed recall | [hear-then-spell-typed-recall-design](specs/2026-07-21-hear-then-spell-typed-recall-design.md) | — |
| Ship readiness (i18n, deep-link, WOTD) | [ship-readiness-design](specs/2026-07-21-ship-readiness-design.md) | [plan](plans/2026-07-21-ship-readiness.md) |
| Local family P2P + personalized races | [local-family-p2p-design](specs/2026-07-23-local-family-p2p-design.md) | — |
| Advanced skills (listening / speak / reading) | [advanced-skills-design](specs/2026-07-23-advanced-skills-reading-speaking-listening-design.md) | [plan](plans/2026-07-23-advanced-skills-reading-speaking-listening.md) |
| English learning production readiness | [production-readiness-design](specs/2026-07-23-english-learning-production-readiness-design.md) | [plan](plans/2026-07-23-english-learning-production-readiness.md) |
| Curriculum study path (units + examples + passages) | [curriculum-study-path-design](specs/2026-08-23-curriculum-study-path-design.md) | [plan](plans/2026-08-23-curriculum-study-path.md) |
| Spell check (scan OCR / unit → typing quiz, wrong words to library) | [spell-check-design](specs/2026-08-30-spell-check-design.md) | — |

## Layout

```
docs/
  README.md          ← this index
  agents/            ← always-on agent prompts (linked from AGENTS.md)
  specs/             ← design specs (intent / constraints)
  plans/             ← implementation checklists (often already shipped)
```
