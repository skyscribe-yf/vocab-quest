# UI design language

Load this before styling any screen. It records the shared decisions made in the
2026-09 "beautify the UI" pass so new work stays consistent instead of re-inventing.

Palette, type scale, shapes, spacing and the readable reward inks live in
`ui/theme/` (`Color.kt`, `Type.kt`, `Tokens.kt`, `Theme.kt`). Never hardcode a hex value in a
screen — if a role is missing, add it to the theme.

## Rules

1. **Use theme roles, not literals.** `MaterialTheme.colorScheme.*`, `MaterialTheme.shapes.*`,
   `Spacing.*`, `Sizes.*`. `RewardPalette` fills stay for surfaces/accents; text and icons on
   top of a surface use `LocalRewardInk.current.forFill(fill)` (keeps gold readable on white).
2. **One corner language.** Hero/section cards: `shapes.extraLarge` (28). Tiles, buttons,
   inputs, nested blocks: `shapes.large` (20) / `shapes.medium` (16). Pills: `RoundedCornerShape(50)`.
3. **Surfaces carry depth, not borders everywhere.** Cards sit on `surfaceContainerLow`;
   nested blocks / progress tracks use `surfaceContainer` / `surfaceContainerHigh` /
   `surfaceContainerHighest`. Tonal tinted cards (`primaryContainer`, `secondaryContainer`,
   `tertiaryContainer`) are for "this is an invitation to act" blocks only — always pair with
   the matching `on*Container` content color.
4. **Spacing rhythm** (`Spacing`): screen padding 20, block gap 12–16, card padding 16–24.
   Group related things tighter than unrelated ones; never stack two gaps of the same size
   across a section boundary.
5. **Typography jobs**: kicker = `labelMedium` UPPERCASE + muted; section title =
   `titleLarge`/`headlineSmall` Bold; body = `bodyMedium`/`bodyLarge`; metadata =
   `labelMedium`/`bodySmall` on `onSurfaceVariant`. One element leads per viewport region.
6. **Actions**: one primary filled `Button` per screen; secondary = `OutlinedButton` /
   `TextButton`. Minimum touch target 48dp (`heightIn(min = ...)`), primary CTAs 52–56dp.
7. **Never fix the height of a text container.** Use `heightIn(min = ...)`; let labels wrap
   (`maxLines = 2` at most) so translated strings and large font scales survive.
8. **Direction-safe**: `start`/`end` padding, no left/right assumptions, icons that mirror use
   `Icons.AutoMirrored.*`.
9. **States**: loading → `LoadingLabel`; empty → `EmptyState`; error → message + retry button.
   Every list/detail screen explains itself when it has no content.
10. **Accessibility**: keep existing `contentDescription`s and test-visible strings intact;
    decorative emoji get `Modifier.clearAndSetSemantics {}`.
11. **i18n**: any new user-visible string goes in **both** `values/strings.xml` and
    `values-zh-rCN/strings.xml`. Domain stays string-resource-free.
12. **Behaviour is frozen.** Styling passes never change SM-2/XP/reward logic, repository calls,
    navigation targets, or state flow — only presentation.

## Shared building blocks (prefer over new ones)

| Need | Use |
|------|-----|
| Section title + optional subtitle/action | `SectionHeader` in `ui/components/CommonComponents.kt` |
| Stat tile | `StatCard` |
| Collapsible home section | `ExpandableSection` |
| Empty / loading | `EmptyState`, `LoadingLabel` (`components/practice/SessionChrome.kt`) |
| Quiz session header / graded card / end card | `SessionProgressHeader`, `SessionResultCard`, `ResultChip`, `SessionDoneCard` |
| XP / streak / goal ring | `XpPill`, `XpBar`, `StreakFlame`, `DailyGoalRing` |
| Word speech | `WordSpeaker` / `WordListener` |
