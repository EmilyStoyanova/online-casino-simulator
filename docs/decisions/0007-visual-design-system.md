# ADR-0007: Visual design system

- **Status:** Proposed (2026-11-26). The visual direction, the roadmap R0–R8 and the decisions below
  were approved by the owner on 2026-11-26; the ADR becomes Accepted when R1 is reviewed.
- **Date:** 2026-11-26
- **Details:** [`docs/plans/visual-redesign.md`](../plans/visual-redesign.md)

## Context

The frontend (React 19, TypeScript, Vite 8, Tailwind CSS 4, Phaser 4) has a plain dark-grey look. The
owner wants a colourful, premium and calm interface: dark navy and purple gradients, thin gold accents,
large rounded game cards with their own colours, original illustrations, and a clearly visible
virtual-coin balance. The reference is the owner's lobby screenshot (described in the plan, §2).

How the frontend is styled today:
- Tailwind utility classes with **raw palette names** (`zinc`, `emerald`, `amber`, `rose`) in about
  40 source files. There are no design tokens. Shared class strings exist only for buttons and cards
  (`buttonStyles.ts`, `cardStyles.ts`).
- The Phaser wheel keeps its own copy of the colours as numbers (`games/roulette/wheelConfig.ts`).
- Contrast is guarded by one regression test (`textContrast.test.ts`, no mid-grey text classes) and by
  Lighthouse audits.

Constraints that stay in force:
- Vercel CSP: `style-src 'self'; font-src 'self'; img-src 'self' data:`.
- English and Bulgarian.
- WCAG 2.2 AA.
- Reduced motion.
- The server-authoritative model (ADR-0003): visuals never decide or suggest an outcome.
- The educational, non-manipulative purpose.

## Decision

1. **One source of truth for design tokens: `frontend/src/theme/tokens.css`.**
   - **What it holds:** one Tailwind `@theme static` block with the colours, the font stack, spacing,
     radii, shadows and motion.
   - **Colour format:** a 6-digit hex value, or `var(--color-…)` naming another colour token, which is
     how semantic roles point at the palette.
   - **Tailwind:** reads the block directly, so utilities such as `bg-surface`, `text-gold` and
     `rounded-card` are generated from it.
   - **TypeScript:** reads the same file as text (`tokens.css?raw`) through a small pure parser,
     `parseThemeColors()` in `theme/themeColors.ts`, with a typed list of token names. It resolves
     references and throws if a token is missing, has another format or refers to itself.
   - **Who uses the parsed values:** the tests and, from R6, Phaser.
   - **No duplication:** no value is written twice and nothing is generated at build time.
2. **Palette.**

   | Token | Hex |
   |---|---|
   | `navy-950` | `#12162E` |
   | `royal` | `#4D2B73` |
   | `felt` | `#155448` |
   | `bronze` | `#75491F` |
   | `gold` | `#E5B85C` |
   | `cream` | `#FFF0CE` |

   Semantic tokens (surfaces, text, lines, focus) are defined from these values in the same file.
   **The roulette colours stay as they are:** `pocket-red`, `pocket-black` and `pocket-green` get the
   wheel's current values, and the betting board keeps its current classes until R6.
3. **Contrast is computed, not estimated.** `theme/contrast.ts` implements the WCAG 2.x relative
   luminance and contrast ratio. A test checks every declared text and background pair:
   - 4.5:1 for normal text;
   - 3:1 for large text, borders and focus indicators.

   Gradients are checked against both end colours. Lighthouse and axe remain the second check.
4. **Typography: Manrope Variable**, self-hosted.
   - Licence: SIL OFL 1.1.
   - Source: `@fontsource-variable/manrope` 5.3.0. Two WOFF2 files are copied into the repository with
     their licence: `latin` 24.8 KB and `cyrillic` 14.5 KB. It is **not** an npm dependency.
   - Loading: `font-display: swap` and `unicode-range`. The system font stack stays as the fallback.
   - Adopted only after its performance impact is measured (plan §6).
5. **Motion:**
   - Native CSS transitions only, on `transform` and `opacity`.
   - No continuous decorative animation and no idle motion.
   - The reduced-motion rule and `usePrefersReducedMotion` stay.
   - Phaser remains the only animation engine, for game visuals only. *Amended 2026-11-26:* ADR-0008
     proposes replacing it with imperative Three.js, conditional on a prototype; one engine at a time.
     *Amended 2026-11-30:* Three.js is the only graphics engine; Phaser was removed (ADR-0008, R6d).
   - Motion and Rive are not used.
6. **Illustrations:**
   - Original SVGs as small React components.
   - Presentation attributes only (no `<style>`, which the CSP would block).
   - `aria-hidden`.
   - No raster images unless there is a measured need.
7. **Lobby preview cards** (non-interactive: no link, no route, no button, no focus stop, no hover
   effect; the status is text):

   | Card | English | Bulgarian |
   |---|---|---|
   | Blackjack | "Planned after MVP" | „Планирано след MVP“ |
   | Learn | "Coming soon" | „Очаквайте скоро“ |

8. **Balance:** an original SVG coin icon, followed by the existing `Coins` text. Formatting and plurals
   are unchanged: the word "coins" / „монети“ stays, and there is no currency symbol.
9. **Branding and responsible design:**
   - The name "Online Casino Simulator" and the "virtual coins only" badge stay.
   - Gold is an accent, not a reward signal.
   - Wins and losses keep the same weight.
   - No urgency, no celebration effects and no "play again" prompts.

## Consequences

- ✅ One place to change a colour. Tailwind classes, Phaser and the contrast tests cannot drift apart.
- ✅ No new runtime dependency. The font is two static files (about 39 KB together, cached).
- ✅ Contrast regressions fail a unit test before they reach Lighthouse.
- ⚠️ `tokens.css` must stay simple: colours as hex values or `var(--color-…)` references, so that the
  parser stays trivial. Colour functions would need a parser change. Shadows mix their colours with
  `color-mix()` from the colour tokens instead of repeating values.
- ⚠️ Vitest replaces CSS imports with empty strings, so `vite.config.ts` lets exactly this one file
  through (`test.css.include`) for the `?raw` import of the tests.
- ⚠️ The raw `?raw` text of `tokens.css` (well under 2 KB) ends up in the JavaScript that reads it. Only
  Phaser and the tests read it.
- ⚠️ About 40 files move from raw palette classes to semantic tokens step by step (R2–R6). Until then
  both styles coexist.
- ⚠️ Gold on bronze is 4.16:1, below AA, so text on bronze and felt uses `cream` (6.82:1 and 7.77:1).
  The contrast test records this.
