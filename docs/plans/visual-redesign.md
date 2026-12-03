# Visual Redesign Plan (R0–R8)

- **Status:** R0 (this plan and [ADR-0007](../decisions/0007-visual-design-system.md)) and R1 (design
  tokens, §8) implemented on 2026-11-26 and awaiting review; neither is committed yet. Visual direction,
  roadmap and decisions approved by the owner on 2026-11-26.
- **Stage:** 3: Casino user interface (Weeks 5–6). The redesign comes before the Week 6 animation
  refinement, so that the wheel, sound and the reduced-motion setting are built once, in the new style.
- **Branch:** `feature/visual-redesign`, created from `feature/bulgarian-language`. It is stacked on the
  unmerged Week 5 and localization branches until those are merged with merge commits (§1).
- **Unchanged:**
  - backend, REST contract (`openapi.yaml`), database, Docker;
  - authentication, wallet and spin logic;
  - English and Bulgarian texts (new keys only);
  - ARIA, keyboard operation, reduced motion;
  - all existing tests.

## 1. Prerequisites

| Item | Status (2026-11-26) |
|---|---|
| Week 5 automated gates | Met: CI green on pull request #11 (`5380681`); W5-10 local verification (week-05 §16.7–16.9) |
| Week 5 screen-reader test (AC-W5-08.3) | **Deferred by the owner, not performed, not passed** (week-05 §16.9) |
| Week 5 documentation of the deferral | Committed and pushed to the Week 5 branch (`50e9ed7`); merged into this branch (`71e4acf`) |
| Localization automated checks (`330901f`) | Lint, typecheck, build: green. Vitest: 588 tests in 49 files, green in 3 of 4 runs; the first run reported one failed test, not identified (its output was not kept). Playwright: 16/16 including `bg-language.spec.ts`. Lighthouse Accessibility: 100 in Bulgarian on `/`, `/login`, lobby, `/roulette`, `/wallet` (mobile). No new dependency; no backend, contract, CI, infrastructure or `vercel.json` change; `localStorage` holds only `casino.locale` |
| Localization: CI | **Not run**: no pull request yet |
| Localization: screen reader | **Deferred, not performed** |
| Localization: layout at 320–1440 px in Bulgarian | **Not performed**: moved to R8 |
| Vercel: automatic production deployments off before any merge | **Pending** (owner action in the Vercel dashboard). *Update 2026-12-03: done by the owner before the merges below* |
| Merges of #11 and the localization branch | **Pending** (owner approval; merge commits, not squash). *Update 2026-12-03: done with merge commits: #11 and #12 on 2026-12-01, this branch as #13 on 2026-12-03* |

## 2. Visual reference and direction

**Reference.** The owner's lobby screenshot (shared on 2026-11-26, not stored in the repository):
- a dark navy page with a soft purple glow at the top;
- a small upper-case wordmark at the top left and a gold-outlined balance pill at the top right;
- a centred gold page title with a muted subtitle;
- three large game cards (about 1:0.6, `rounded-2xl`), each with a thin gold border, its own diagonal
  gradient, a centred illustration and a bold label below it:
  - roulette: purple, with a wheel;
  - blackjack: emerald, with two playing cards;
  - learn: bronze to wine, with a framed play symbol and a small spark.

**Kept from today, not taken from the screenshot:**
- the name "Online Casino Simulator" (not "Virtual Arcade");
- the "virtual coins only" badge;
- the EN/BG switcher and the account menu;
- the main navigation;
- the honest status lines.

The hint text under the cards in the screenshot is a mock-up artefact and is not built.

## 3. Design tokens (R1)

**Source of truth:** `frontend/src/theme/tokens.css` (ADR-0007, decision 1). Hex values only.

| Group | Tokens | Values / use |
|---|---|---|
| Base palette | `navy-950`, `royal`, `felt`, `bronze`, `gold`, `cream` | `#12162E`, `#4D2B73`, `#155448`, `#75491F`, `#E5B85C`, `#FFF0CE` |
| Derived shades | `navy-900`, `navy-800`, `navy-700`, `royal-900`, `felt-900`, `wine-900`, `glow`, `lavender` | `#191E3B`, `#222A4D`, `#2F3863`, `#2A1A45`, `#0C332D`, `#3F1B2A`, `#34235A`, `#C8BFE2`: raised surfaces, borders, the dark ends of the card gradients, the top glow, muted text |
| Semantic | `surface`, `surface-raised`, `ink`, `ink-muted`, `line`, `line-accent`, `focus`, `action` | Page, panels, text, borders, gold outline and focus ring, primary action |
| Roulette (preserved) | `pocket-red`, `pocket-black`, `pocket-green` | `#BE123C`, `#18181B`, `#047857`: the wheel's current values (`wheelConfig.ts`) |
| Fonts | `font-sans` | `"Manrope Variable"`, then today's system stack |

**Gradients (CSS only):**
- **Page:** a radial `royal` glow at the top centre, fading into `navy-950`. It is drawn on a fixed
  pseudo-element; `background-attachment: fixed` is not used.
- **Cards:** diagonal, from the theme colour to its dark shade:
  - roulette: `royal` → `royal-900`;
  - blackjack: `felt` → `felt-900`;
  - learn: `bronze` → `wine-900`.

**Contrast pairs** (tested in R1; every pair against both ends of a gradient):

| Text / element | Background | Minimum |
|---|---|---|
| `ink` (cream), `ink-muted` | `navy-950`, `surface`, `surface-raised` | 4.5:1 |
| `gold` (title, labels) | `navy-950`, `royal`, `royal-900` | 4.5:1 |
| `cream` (card labels) | `royal`, `felt`, `bronze` and their dark ends | 4.5:1 |
| `line-accent`, `focus` (gold) | every surface above | 3:1 |
| white numerals | `pocket-red`, `pocket-black`, `pocket-green` | 4.5:1 |

## 4. Roadmap and acceptance criteria

| Task | Scope | Acceptance |
|---|---|---|
| **R0** | ADR-0007; this plan | Reviewed and approved by the owner |
| **R1** | `theme/tokens.css` (`@theme`), imported by `index.css`; `theme/themeColors.ts` (`parseThemeColors`, typed names); `theme/contrast.ts`; page background gradient; base text colour; Manrope `@font-face` (two WOFF2 files and `OFL.txt` under `src/assets/fonts/manrope/`, after approval to add them) | Lint, typecheck, all tests and the build green. Parser tests (valid file, missing name, non-hex value). Contrast tests for every pair of §3. No component restyled yet. Font files and their licence present; CSP-compatible (same origin). Bundle delta reported against §6 |
| R2 | Primitives: buttons, panels (`cardStyles`), `focusRing`, `Pill`, `PageHeader`, form fields | Semantic tokens only; focus visible (3:1); tests green |
| R3 | App shell: header with wordmark, badge, EN/BG, coin and balance pill, account menu; `MainNav`; footer | Name unchanged; accessible name of the balance unchanged ("Balance 1,000 coins"); no horizontal scroll at 320 px |
| R4 | SVG illustrations; `GameCard`; lobby with Roulette (active) and the Learn and Blackjack preview cards; wallet access kept | Preview cards are not focusable and have no link or route; new EN/BG keys; card text contrast tested |
| R5 | Auth pages, welcome page, profile, wallet and history | Visual only; tests green |
| R6b | Scene-based roulette (§11), **with the current Phaser wheel**: Betting scene, Confirmation dialog, Spin scene, Result scene, Unresolved state; the Rules & Odds dialog; text reduction (§11.3) in EN and BG | Idempotency, retry, unresolved recovery, wallet and server results unchanged; tests changed only where the DOM changed; focus and live regions per scene; pending requests and errors visible to sighted users; no horizontal overflow at 320 px in EN and BG |
| R6e | Table, chips and slip in the design tokens; focus on pockets with a gold ring plus a dark inner ring (gold alone on the green pocket is below 3:1) | Pocket colours identical; contrast tested; keyboard operation unchanged |
| R6a | Three.js prototype in its own branch, never next to Phaser in a user session ([ADR-0008](../decisions/0008-threejs-roulette-renderer.md)) | ADR-0008 adoption criteria measured and recorded; **owner go/no-go** |
| R6c | (only after "go") `createWheel3D` behind the `WheelGame` interface: procedural wheel and ball, deterministic landing on the server's number, reduced motion, prefetch on "Review bets", rendering on demand, full disposal | The ball rests in the pocket of all 37 numbers (unit test); spin, resize, hidden tab, leaving during a spin and StrictMode remount checked; 0 rAF calls while idle |
| R6d | (only after R6c is approved) Remove Phaser (dependency, files, tests); SVG fallback without WebGL | One engine in the bundle; fallback shown without WebGL; `architecture.md` §4.6 and README updated |
| R6f | Verification: W5 and BG Playwright scenarios, EN/BG layouts, CSP on a production build, measurements against §6 | Recorded in this plan |
| R7 | Route-level code splitting; bundle budget; detailed Lighthouse runs (the player pages of §6) | Targets of §6 met or deviations recorded |
| R8 | Verification: Lighthouse EN/BG, layout at 320–1440 px in EN and BG, keyboard, reduced motion, CSP on a production build; documentation | Recorded; NVDA stays deferred unless the owner schedules it |

Each task ends with a review and, only after approval, a commit. Nothing is pushed, merged or deployed
without explicit approval.

## 5. Constraints for every task

- No new runtime dependency.
- No new testing infrastructure: existing Vitest, Testing Library and Playwright only.
- Static Tailwind class names (Tailwind scans literal strings).
- No inline `<style>` and no external resources (CSP).
- Animations only on `transform` and `opacity`.
- No continuous decorative animation; reduced motion respected.
- Gold never marks a win more strongly than a loss.
- Visuals never imply an outcome before the server's result.

## 6. Performance baseline (2026-11-26) and targets

**Build** (`npm run build` at `330901f`, the content `main` will have after both merges):

| Asset | Size | gzip |
|---|---|---|
| `index.html` | 0.56 kB | 0.34 kB |
| CSS | 41.96 kB | 7.87 kB |
| Main JavaScript chunk (all pages) | 427.68 kB | 126.47 kB |
| Phaser chunk (lazy, `/roulette` only) | 1,371.67 kB | 358.89 kB |

**Lighthouse 13.5.0** (Chrome 157 DevTools; production build via `vite preview`; local backend;
simulated Moto G Power and Slow 4G on mobile):

| Page | Runs | Performance | LCP | TBT | CLS | Accessibility | Best practices |
|---|---|---|---|---|---|---|---|
| `/` visitor, mobile | 3 | 100 / 99 / 90 (median **99**) | 1.0–1.1 s | 50–390 ms | 0–0.059 | 100 | 96¹ |
| `/login`, mobile | 3 | 95 / 99 / 100 (median **99**) | 1.1–1.2 s | 90–260 ms | 0.001 | 100 | 96¹ |
| `/` visitor, desktop | 1 | 100 | 0.3 s | 0 ms | 0.039 | 100 | 96¹ |
| `/login`, desktop | 1 | 100 | 0.3 s | 10 ms | 0.001 | 100 | 96¹ |
| Lobby, `/roulette`, `/wallet` (player) | — | **Unavailable**² | — | — | — | 100 (EN mobile and desktop; BG mobile) | 100 |

¹ The only failing audit is `errors-in-console`: the expected `401` of `GET /api/v1/users/me` for a
visitor (session check, by design). The `bf-cache` notes come from the test browser's command line
and are not about the application.

² The player-page performance runs did not produce reliable results:
- one run per page, with the score not captured;
- CLS varied between 0.003 and 0.89 for the same page;
- the repeated runs stopped without a report.

They are **unavailable, not passed**, and are moved to R7–R8. Single-run indications only, not a
baseline: TBT on `/roulette` mobile was 1.1–1.5 s (Phaser start-up), and CLS on the lobby and
`/roulette` was high in some runs.

**Phaser idle rendering** (production build, Chrome 157, 10 s windows):

| State | rAF calls/s | Main-thread task time |
|---|---|---|
| Lobby, idle | 0 | ≈ 0 % |
| `/roulette`, wheel standing still (before and after a spin) | **60** | **≈ 11–14 %** of one core |
| `/wallet` after leaving `/roulette` (3 instrumented runs) | 0 (canvas removed) | ≈ 0 % |

Open observation for R6: in 3 of 7 earlier runs, without URL logging, rAF calls from the Phaser chunk
were counted on `/wallet`. This was not reproduced once URL and canvas logging were added. It is
recorded as unexplained, not as a defect.

**Targets** (measured in R7–R8 against this baseline):
- **Lighthouse mobile:** Performance ≥ 90 on every page; Accessibility 100; Best practices ≥ 96 (100
  where no `401` is expected).
- **Web vitals:** LCP ≤ 2.5 s; CLS ≤ 0.1 (aim ≤ 0.05); TBT ≤ 200 ms outside `/roulette`.
- **Bundle:**
  - main JavaScript (gzip): no more than +5 kB from the redesign, before the code splitting of R7;
  - CSS (gzip): no more than +10 kB;
  - fonts: 39.3 kB in total.
- **Phaser:** after R6, 0 rAF calls while the wheel stands still, if the lifecycle change is approved.

## 7. Risks

| Risk | Mitigation |
|---|---|
| A long-lived stacked branch conflicts with Week 5 and localization changes | Merge #11 and the localization branch first (merge commits); keep R tasks small |
| Contrast regressions with the new palette | Computed contrast test (R1); Lighthouse in R8 |
| Longer Bulgarian texts break the new cards | R4 acceptance at 320 px in Bulgarian; R8 record |
| The font causes layout shift or slows the first paint | `font-display: swap`; system fallback; measured in R7–R8, removable without other changes |
| A premium look drifts towards engagement tricks | §5 constraints; review of every task against ADR-0007 decision 9 |
| Player-page performance is unknown | R7–R8 measurement before the release |

## 8. Implemented in R1 (2026-11-26, awaiting review)

**Files**

| File | Content |
|---|---|
| `frontend/src/theme/tokens.css` (new) | The `@theme static` block: palette, derived shades, semantic roles, roulette colours, `--font-sans`, spacing (`gutter`, `card`, `section`), radii (`control`, `panel`, `card`), shadows (`panel`, `card`, `gold`), motion (`ease-out-soft`, default transition 180 ms, a one-shot `animate-fade-in`) |
| `frontend/src/theme/fonts.css` (new) | `@font-face` for Manrope Variable 200–800: Latin and Cyrillic subsets, `font-display: swap`, `unicode-range` |
| `frontend/src/assets/fonts/manrope/` (new) | `manrope-latin-wght-normal.woff2` (24,836 B), `manrope-cyrillic-wght-normal.woff2` (14,500 B), `OFL.txt`; from `@fontsource-variable/manrope` 5.3.0 |
| `frontend/src/theme/themeColors.ts` (new) | `THEME_COLOR_NAMES`, `ThemeColorName`, `parseThemeColors()`, `hexToNumber()` |
| `frontend/src/theme/contrast.ts` (new) | `relativeLuminance()`, `contrastRatio()`, `AA_TEXT`, `AA_NON_TEXT` |
| `frontend/src/theme/themeColors.test.ts`, `contrast.test.ts` (new) | 49 tests: parser (references, comments, missing, wrong format, circular, duplicate); the token list matches the file both ways; the approved palette; the roulette colours equal `WHEEL_COLORS`; the WCAG reference values; every pair of §3 |
| `frontend/src/index.css` | Imports the tokens and fonts; page background and text colour from the tokens; the fixed glow layer; `bg-theme-roulette`, `bg-theme-blackjack` and `bg-theme-learn` utilities; the reduced-motion rule unchanged |
| `frontend/src/components/layout/AppLayout.tsx` | The root no longer paints its own `bg-zinc-950`, so the page background shows; text colour `text-ink` |
| `frontend/vite.config.ts` | `test.css.include` for `tokens.css` only, because Vitest empties CSS imports, `?raw` included |

**Contrast (computed):**
- ink on surface 15.77; ink on glow 12.13;
- ink-muted on surface 10.18;
- gold on surface 9.61; gold on royal 5.94;
- ink on royal 9.75, on felt 7.77, on bronze 6.82;
- focus on royal 5.94;
- action label on gold 9.61;
- white on pocket green 5.48;
- gold on bronze **4.16** (not used for text); gold on felt 4.74.

**Verification:**
- lint, typecheck and build green;
- Vitest **637 tests in 51 files** green;
- the existing Playwright "375 px" scenario green: no horizontal overflow with Manrope.

**Build against the baseline (§6):**

| Asset | Baseline (gzip) | R1 (gzip) | Change |
|---|---|---|---|
| CSS | 41.96 kB (7.87 kB) | 44.55 kB (8.73 kB) | +0.86 kB gzip |
| Main JavaScript | 427.68 kB (126.47 kB) | 427.67 kB (126.47 kB) | none |
| Phaser chunk | unchanged | unchanged | none |
| Fonts | none | 24.83 kB + 14.50 kB WOFF2 | separate, cached files |

**Not changed in R1 (as recorded at the time):**
- components other than the layout root;
- the roulette board and wheel colours;
- texts and keys;
- the backend.

Buttons, panels and the header still use their old classes until R2–R3.

## 9. Implemented in R2 (2026-11-26, awaiting review)

**Shared primitives** (`frontend/src/components/`):

| File | Change |
|---|---|
| `focusRing.ts` (new) | `focusRing` (keyboard, `:focus-visible`) and `programmaticFocusRing` (elements focused by code): a 2 px gold outline with a 2 px offset |
| `statusTones.ts` (new) | Success (emerald), warning (amber), danger (rose), info (sky): the existing hues in one place, usable by bordered boxes and ringed pills |
| `Pill.tsx` (new) | A non-interactive label; tones `neutral`, `accent` (gold) and the status tones |
| `buttonStyles.ts` | Primary: gold with a navy label, gold shadow, lighter gold on hover. Secondary: gold outline on navy. Tertiary (`ghostButton`): text only. Shared shape: `rounded-control`, a 1 px press, disabled and `aria-disabled` dimmed and not-allowed, `aria-busy` progress cursor, `focusRing`. New compact variants with `touchTarget` built in |
| `cardStyles.ts` | `card`: raised navy, a faint gold edge, `rounded-card`, `p-card`, `shadow-card`; new `cardDivider` |
| `form/TextField.tsx`, `PasswordField.tsx`, `CheckboxField.tsx`, `FormAlert.tsx` | Inset navy fields with a border of at least 3:1 (`line-strong`), gold on focus, rose when invalid; labels in `ink`, hints in `ink-muted`; a gold checkbox accent; alerts from `statusTones` |
| `layout/PageHeader.tsx`, `layout/AuthCard.tsx`, `DetailRow.tsx` | Gold page and card titles, muted descriptions, token text colours; `AuthCard` reuses `card` |

**Tokens added** (`tokens.css`, contrast-tested):
- `gold-soft` → `action-hover`;
- `slate-line` → `line-strong`.

**Reuse and de-duplication:**
- The duplicated emerald focus classes are replaced by `focusRing` in:
  - the forms and the shared buttons;
  - the brand link and the skip link (now gold);
  - `LanguageSwitcher` and `MainNav` (focus only);
  - `BalanceBadge` (focus only);
  - the wallet history rows.
- `SystemStatusCard` and `AccountPanel` use `card` and `cardDivider`.
- `SystemStatusCard` drops its private copy of `DetailRow`.
- The "virtual coins only" badge, the lobby progress note and the status badges use `Pill`.

**Defect fixed.** `UserMenu`, `BalanceCard` and `TransactionHistory` appended a local
`compact = 'px-3 py-1.5'` to buttons that already had `px-4 py-2.5`. Tailwind emits `px-4` and `py-2.5`
later in the stylesheet, so the compact size never applied. They now use the compact variants.

**Left for later tasks, unchanged:**
- the roulette components, including their focus rings: gold on the green pocket is below 3:1, so R6
  needs its own solution;
- header layout and colours, the user menu avatar, the language buttons' pressed state (R3);
- the lobby and welcome content (R4);
- the remaining page-level `zinc`, `emerald` and `rose` text classes (R5).

**Verification:**
- lint, typecheck and build: green;
- Vitest: **641 tests in 51 files**, green (4 new contrast cases);
- Playwright: whole suite **16/16** (6.1 min);
- visitor pages `/`, `/login`, `/register` in EN and BG at 1280 and 375 px: no horizontal overflow
  (screenshots reviewed, with the validation errors and the keyboard focus visible).

**Build against R1:**

| Asset | R1 | R2 | Change |
|---|---|---|---|
| CSS | 44.55 kB (8.73 kB gzip) | 47.44 kB (9.17 kB gzip) | +0.44 kB gzip |
| Main JavaScript | 427.67 kB (126.47 kB gzip) | 424.12 kB (126.52 kB gzip) | +0.05 kB gzip |
| Phaser chunk, fonts | unchanged | unchanged | none |

## 10. Implemented in R3 (2026-11-26, awaiting review)

**Typography decision (owner, 2026-11-26).** Manrope stays, with standard Cyrillic letterforms in
Bulgarian:
- `index.css` switches off the font's localized Bulgarian forms (`:root:lang(bg) { font-feature-settings: 'locl' 0 }`);
- verified in Chrome 157 at 320–1440 px: the computed value is `"locl" 0` under `lang="bg"` and
  `normal` in English, and the screenshots show standard д, т, и;
- fonts, subsets, licence and CSP are unchanged.

**Application shell:**

| File | Change |
|---|---|
| `components/CoinIcon.tsx` (new) | An original SVG coin: a gold disc, an inner rim, the wordmark's diamond. `aria-hidden`; colours from token classes, no inline styles |
| `components/selectedStyles.ts` (new) | The selected state shared by navigation (`aria-current="page"`) and toggles (`aria-pressed`): gold tint, gold text, thin gold ring |
| `components/layout/AppLayout.tsx` | Header and footer: a `line` border over a light navy band. The wordmark diamond is gold (the name is unchanged, gold on hover). The footer text is `ink-muted` |
| `features/wallet/BalanceBadge.tsx` | A gold-edged pill with the coin, the amount and the word "coins" (`<Coins>`, formatting and plurals unchanged) in gold. "Balance" stays in the accessible name, visually hidden. Loading, failed, refreshing and stale states and the wallet link are unchanged; the retry button is gold |
| `components/layout/LanguageSwitcher.tsx` | Token colours; the selected language is gold (`pressedStyle`); `aria-pressed`, `lang` and the names are unchanged |
| `components/layout/MainNav.tsx` | Token colours; the current page is gold (`currentPageStyle`); routes unchanged |
| `features/auth/UserMenu.tsx` | A gold avatar; "My profile" uses the shared current-page style; the checking indicator is gold |
| `theme/contrast.ts`, `contrast.test.ts` | `blend()` (a translucent tint over a surface) and 7 tests for the tinted states: gold text on gold/15 and gold/10, ink on the hover surface, each over `surface` and `surface-raised` |

**Verification:**
- lint, typecheck and build: green;
- Vitest: **648 tests in 51 files**, green.
  - The first full run had one **timeout** in
    `RoulettePage.spin.test.tsx › "a late answer for Alice after she signed out…"` (5 s limit).
  - Alone, the test takes 1.9 s with R3 and 1.96 s without R3, and the file passed 3/3 alone.
  - The full suite then passed.
  - Recorded as an existing load-dependent flaky test, probably the unidentified failure of the
    localization run (§1). It is not caused by R3.
- Playwright: whole suite **16/16** (6.0 min).
- Isolated real stack, EN and BG at 320, 375, 768 and 1440 px:
  - no horizontal overflow on `/`, `/wallet` and `/profile`;
  - the balance reads "Balance 1,000 coins" / „Баланс 1000 монети";
  - the EN/BG buttons switch `lang` and `aria-pressed` both ways;
  - "My profile" opens `/profile` with `aria-current="page"`;
  - the keyboard focus ring is visible and gold (screenshot). The outline colour fades in with the
    180 ms transition, so a reading taken at once shows the starting colour.

**Build against R2:**

| Asset | R2 | R3 | Change |
|---|---|---|---|
| CSS | 47.44 kB (9.17 kB gzip) | 48.46 kB (9.35 kB gzip) | +0.18 kB gzip |
| Main JavaScript | 424.12 kB (126.52 kB gzip) | 424.64 kB (126.75 kB gzip) | +0.23 kB gzip |
| Phaser chunk, fonts | unchanged | unchanged | none |

## 11. Scene-based roulette and the 3D renderer (approved direction, 2026-11-26)

**Decisions approved by the owner:**
- option C: imperative Three.js with an SVG fallback, conditional on the prototype (ADR-0008);
- no React Three Fiber, no Drei;
- procedural geometry: no Blender, no GLB, no external textures, no physics engine;
- scenes built on the existing `useSpin` phases;
- progressive disclosure: less visible text;
- scenes first with the current Phaser wheel (R6b), then the prototype (R6a) and the integration
  (R6c, R6d).

**Order of the R6 subtasks:** R6b → R6e → R6a → (go) R6c → (approved) R6d → R6f.

### 11.1 Scenes and transitions

| Scene | Phase (`useSpin`) | Content |
|---|---|---|
| Betting scene | `editing` | Table, chips, compact slip, balance, "Review bets", "Rules & Odds". **No wheel** |
| Confirmation dialog | `confirming` | Native `<dialog>`: bets, total stake, "Your stake is debited when you confirm", Confirm / Back. Focus is trapped and returns to "Review bets" |
| Spin scene | `submitting`, `revealing` | The wheel (lazy; Phaser now, Three.js after R6c). While submitting, a visible "Waiting for the server…" status; the ball only after the server's `200` |
| Result scene | `editing` with a result not yet dismissed | The winning number and colour, staked, returned, net, the balance after the round; per-bet details behind a disclosure; "Back to the table" (neutral wording, no "play again") |
| Unresolved state | `unresolved` | Unchanged behaviour: the visible message, "Retry spin" with the same key and body, "Check balance" |

- **Status always visible:** pending requests and errors stay visible to sighted users, not only to
  screen readers.
- **Same weight for every outcome:** wins and losses use the same layout and weight.
- **No pressure:** no automatic replay, no automatic betting, no near-miss effects.
- **Reduced motion:** no scene transitions; a still wheel; the result at once.

### 11.2 Components

| Component | Content |
|---|---|
| `features/roulette/scenes/BettingScene.tsx` | The betting scene |
| `features/roulette/scenes/ConfirmDialog.tsx` | The confirmation dialog |
| `features/roulette/scenes/SpinScene.tsx` | The wheel and the visible waiting status |
| `features/roulette/scenes/ResultScene.tsx` | The result |
| `features/roulette/RulesDialog.tsx` | Everything from `OddsInfo`, the pocket order, how the server decides |
| `RoulettePage.tsx` | Selects the scene; the existing focus-to-heading on each change |

### 11.3 Visible text

| Text | Change |
|---|---|
| `roulette.intro`, `roulette.howTo` | Moved into Rules & Odds. A short Pill stays visible: "Virtual coins · no monetary value" (AC-W5-08.4) |
| `placeBets`, `wheel.heading` | Visually hidden headings |
| `odds.*`, `wheel.note`, `wheel.caption`, the pocket order | In the Rules & Odds dialog |
| House edge | One visible line next to the Rules & Odds button: "House edge 2.70 %" |
| Board notes | Short labels: `35:1`, `2:1`, `1:1` |
| `slip.limits` | In the dialog and in the existing refusal messages |
| `slip.empty` | Shortened |
| `result.played`, per-bet results | Behind "Round details" |

Keys change in English and Bulgarian together; the `Dictionary` type enforces completeness.

## 12. Implemented in R4 (2026-11-26, awaiting visual approval)

**Game lobby, following the reference screenshot:**
- a centred gold title with the virtual-coin sentence;
- three large themed cards: **European roulette** (purple, playable), **Blackjack** (emerald preview,
  "Planned after MVP" / „Планирано след MVP“) and **Learn** (bronze preview, "Coming soon" /
  „Очаквайте скоро“);
- below them the balance card (kept, AC-W5-04.2), the account panel and the platform status.

**Files**

| File | Change |
|---|---|
| `components/illustrations/RouletteArt.tsx`, `CardsArt.tsx`, `LearnArt.tsx` (new) | Original SVG illustrations: a stylised wheel (computed segments in the roulette colours), two playing cards, a lesson screen with a static spark. `aria-hidden`; token colours through classes; no inline styles |
| `components/GameCard.tsx` (new) | Theme gradient, gold edge, illustration, name, status.<br>**With `to`:** the name is a link stretched over the whole card, with a 2 px lift, a brighter edge and a gold glow on hover; the keyboard focus ring is drawn around the card (`has-[a:focus-visible]`).<br>**Without `to`:** a preview with no link, no focus stop and no hover; the illustration is slightly dimmed |
| `components/layout/PageHeader.tsx` | Optional `centered` |
| `pages/HomePage.tsx` | The player lobby as above. The roulette card shows "Virtual coins" (or "Not available on this server yet") and one line, "House edge 1/37 · about 2.70 %". The long card sentences and the wallet card are gone: the wallet is in the header, the navigation and the balance card. The welcome page is unchanged (R5) |
| `i18n/messages/en.ts`, `bg.ts` | New keys: `home.games`, `home.roulette.edge`, `home.blackjack.*`, `home.learn.*`. Removed keys: `home.roulette.action`, `facts`, `unavailable`, `serverDraws`, `home.wallet.*` |
| `pages/HomePage.test.tsx` | Lobby expectations updated: the roulette link is named by the card title; both previews have no link, button or focus stop; one link in the games section; the balance in the header and the card |
| `theme/contrast.test.ts` | Muted text and the gold Pill on both ends of the roulette gradient |

**Verification:**
- lint, typecheck and build: green;
- Vitest: **652 tests in 51 files**, green.
  - The first run had 10 failures in `WalletProvider.test.tsx`: the balance card had been removed from
    the lobby, which AC-W5-04.2 requires.
  - The card was restored; the tests were not changed.
- Playwright: whole suite **16/16** (6.1 min).
- Isolated real stack, EN and BG at 320, 375, 768 and 1440 px:
  - no horizontal overflow;
  - three cards;
  - exactly one focusable element in the games section, the roulette link;
  - hover and focus screenshots reviewed.

**Build against R3:**

| Asset | R3 | R4 | Change |
|---|---|---|---|
| CSS | 48.46 kB (9.35 kB gzip) | 51.99 kB (9.99 kB gzip) | +0.64 kB gzip |
| Main JavaScript | 424.64 kB (126.75 kB gzip) | 426.62 kB (127.58 kB gzip) | +0.83 kB gzip |
| Phaser chunk, fonts | unchanged | unchanged | none |

## 13. Implemented in R5 (2026-11-26, awaiting review)

**Lobby refinement**
- **Cards:** every card's text block has the same height, so names and statuses line up across a row.
- **Illustrations:** lightweight SVG depth: gradients for the metal rim, bowl, hub, card faces and lesson
  screen, a sheen on the wheel and a soft ground shadow. Gradient colours come from token classes
  (`[stop-color:var(--color-…)]`); ids are unique per copy (`useSvgIds`). No raster images, no inline
  styles.
- **Panels:**
  - the platform status is a collapsed "Diagnostics" section for players. It stays on `/`
    (AC-W5-03.4) and stays mounted, so the status is still loaded once and the roulette availability
    check still works;
  - visitors see the status as before;
  - the balance card and the account panel stay visible: see the requirement conflicts below.

**Pages and states:**
- **Welcome:** three small illustrations; the accent is gold instead of emerald.
- **Sign-in and registration:** gold text links (`linkStyles.textLink`); the virtual-coin notice and the
  "registration closed" box use the shared status tones.
- **Profile:** gold page title (`PageHeader`); token colours for details, dividers and the saved-interest
  pills; interest options with a gold selected state.
- **Wallet:**
  - the balance card shows the coin and the amount in gold;
  - the history drops its intro sentence `history.intro`: the caption "Wallet entries, newest first"
    remains for screen readers, and the status line remains visible;
  - token colours everywhere.
- **Notices:** "Sign in required", "For players only" and 404 use token colours; 404 has a large gold
  number.
- **Loading and error states:** gold pulse dots, navy skeletons, token text. Error, warning and success
  colours unchanged.
- **Kept on purpose:** credit and debit amounts stay emerald and rose (meaningful).

**Focus.** The focus ring now appears **at once**: `focusRing`, `programmaticFocusRing` and the game card
leave the outline out of the transition. Measured in Chrome 157: the outline colour read immediately
after Tab is gold (`rgb(229, 184, 92)`).

**Requirement conflicts (not implemented; amendments proposed for the owner)**

| Wish | Conflicting requirement | Smallest proposed amendment |
|---|---|---|
| Remove "Your balance" from the lobby | **AC-W5-04.2**: "the header badge, lobby and roulette page show the same balance". **AC-W5-04.5**: card retries. `WalletProvider.test.tsx` checks the lobby card. | The header balance (on every player page, the lobby included) together with the balance card on `/wallet` and `/roulette` satisfies AC-W5-04.2 and 04.5. Move the card checks of `WalletProvider.test.tsx` from `/` to `/wallet`, with the same assertions |
| Move account details out of the lobby | **W2-16** browser scenarios 2 and 6 (`w2-16-acceptance.spec.ts`) expect the "Your account" panel with the new name and the email on `/` after signing in. `HomePage.test.tsx` checks it too | Check the name and the email in the header and in "Account details" on `/profile`, which already exists and is already checked in scenario 2. Keep the signed-out account panel for visitors on `/` |

**Verification:**
- lint, typecheck and build: green;
- Vitest: **652 tests in 51 files**, green;
  - `HomePage.test.tsx` opens "Diagnostics" before checking the status;
  - new: `aria-expanded`, and the status is requested once while still collapsed;
- Playwright: whole suite **16/16** (6.4 min);
- isolated real stack, EN and BG at 1440 and 375 px:
  - pages `/`, `/login`, `/register`, lobby, `/profile`, `/wallet`;
  - no horizontal overflow;
  - **no Phaser chunk requested** on any of them;
  - the focus ring is gold at once.

**Build against R4:**

| Asset | R4 | R5 | Change |
|---|---|---|---|
| CSS | 51.99 kB (9.99 kB gzip) | 52.78 kB (10.20 kB gzip) | +0.21 kB gzip |
| Main JavaScript | 426.62 kB (127.58 kB gzip) | 430.86 kB (128.44 kB gzip) | +0.86 kB gzip |
| Phaser chunk, fonts | unchanged | unchanged | none |

## 14. Lobby simplification (2026-11-26)

The owner approved both amendments of §13:

| Requirement | Amendment |
|---|---|
| **AC-W5-04.2** | The header badge shows the balance on every player page, the lobby included. The balance card is shown on the wallet and roulette pages, not in the lobby (week-05 revision 21) |
| **AC-W5-04.5** | The balance card and its retry are checked on the wallet page (week-05 revision 21) |
| **W2-16 scenarios 2 and 6** | Account information is checked in the header and in "Account details" on `/profile`; the lobby has no account panel for a signed-in player (week-02, W2-16 table) |

**Implemented:**
- the player lobby shows the games and the collapsed "Diagnostics" section only;
- the balance card and the authenticated account panel are not rendered there;
- visitors keep the signed-out account panel and the platform status;
- an administrator keeps the welcome page with the account panel.

**Tests adjusted:** the same assertions now run where the information lives.
- the lobby card checks of `WalletProvider.test.tsx` and `LanguageSwitching.test.tsx` run on `/wallet`;
- `HomePage.test.tsx` checks that the lobby has no balance card and no account panel;
- `w2-16-acceptance.spec.ts` scenarios 2 and 6 check `/profile` and the header.
- The W2-16 administrator check (`w2-16-admin-bootstrap.spec.ts`) checks a new player's role in "Account details" on `/profile`. The administrator's own checks stay on the welcome page's account panel.
- The Week 2 unit tests that read a signed-in player from the lobby panel read the header instead (`AuthProvider`, `LoginForm`, `RequireAuth`, `ProfileForm`). `RegisterForm` checks the name, email, role and both dates in "Account details" on `/profile`. The visitor and "could not be checked" states still use the panel, which is still shown to them.

**Verification:**
- lint, typecheck and build: green;
- Vitest: **652 tests in 51 files**, green;
- Playwright: **16/16** (5.9 min).
  - The first run failed the administrator check: its player-role step still read the lobby panel.
  - That step was moved to `/profile`, and the whole suite then passed.

## 15. Implemented in R6b: scene-based roulette (2026-11-27, approved 2026-11-30, commit `cad6fb0`)

**Scenes** (`features/roulette/scene.ts`, from the existing `useSpin` phases; no new state library):

| Scene | Phases | Main stage | Side column |
|---|---|---|---|
| Betting | `editing`, `confirming`, `unresolved` | Chips and the table (no wheel) | Balance card and bet slip |
| Confirmation | `confirming` | Native modal `<dialog>` inside the slip | — |
| Spin | `submitting` (also a retry), `revealing` | The Phaser wheel and a visible status: "Waiting for the server…", then "The wheel is turning…" | Balance card; the slip shows the bets in play with an inert "Waiting for the server…" |
| Result | `editing` with a result not yet dismissed | The result and a neutral "Back to the table" | Balance card and the empty slip |

The unresolved state is unchanged: the table is locked with its reason, and the slip offers "Retry spin" (same key and body) and "Check balance".

**Behaviour:**
- **Wheel:** mounted only in the spin scene. Its chunk is preloaded on "Review bets" (`wheelLoader.ts`); `RouletteWheel.spinTo` waits while the wheel loads (bounded by the existing `REVEAL_LIMIT_MS`) and still rejects once the wheel is gone or cannot be shown.
- **Confirmation dialog:**
  - modal in the browser (`showModal`); Escape is "Back to bets";
  - the focus starts at its title and returns to "Review bets";
  - a second click during the request sends nothing (unchanged guard).
- **Focus:** the wheel's heading when the spin scene opens; the result heading when the result appears (unchanged); the table heading after "Back to the table".
- **"Odds and rules" dialog** (`OddsInfo.tsx`, with `ModalDialog.tsx` and `PocketList.tsx`) contains:
  - how to play;
  - the five bet types with cover, chance, odds and return;
  - zero, the house edge, independence;
  - limits;
  - who decides the result;
  - the pocket order.
- **Still visible on the page:** the virtual-coin disclosure (short intro, AC-W5-08.4), the house edge (`Pill`) and the header badge.
- **Result:**
  - always visible: the winning number in its pocket colour (tokens), the totals, the net result and the balance after the round;
  - behind "Round details": every bet and the round line;
  - wins and losses keep one layout (test unchanged).
- **Removed from the page:**
  - the table's how-to paragraph, the wheel's visible caption and the note under the wheel (all now in the dialog; the caption stays for screen readers);
  - the slip's limits line (in the dialog and the existing refusal messages).
- **Not changed:** `useSpin`, idempotency, retry, pending-spin storage, wallet, API, backend.

**Tests:** behaviour assertions unchanged; queries follow the new structure.
- **Wheel turns:** checked over every wheel the page created (`wheelTurns()`), e.g. exactly `[17]`.
- **Tests that configure the wheel:** the spin answer is held until the spin scene's wheel exists.
- **Second rounds:** start with "Back to the table".
- **Rules text:** read inside the dialog.
- **Wheel lifecycle:** the test now checks that no wheel exists before a confirmed spin, also after leaving and returning. Teardown while leaving is covered by the spin tests.
- **New:** `scene.test.ts` (every phase); Escape in the confirmation dialog; the spin scene while waiting (focus, visible status, no table, no dialog); the "Odds and rules" dialog (open from the keyboard, title focused, Escape and "Close" return the focus; limits, result, pocket order).

**Verification:**
- lint, typecheck and build: green;
- Vitest: **657 tests in 52 files**, green;
- Playwright: whole suite **16/16** (5.9 min). An earlier full run timed out in W2-16 scenario 5 (backend restart under 77 % CPU load; the test took 4 min instead of 25 s). It passed alone (35 s) and in the next full run; R6b does not touch it.
- Real Chrome, isolated stack, EN and BG at 1440 and 375 px:
  - no canvas before the confirmation and none in the result;
  - the confirmation dialog is `:modal`; a real Escape returns the focus to "Review bets";
  - the rules dialog returns the focus to its button and opens at its title;
  - pending, result, unresolved and retry all reached;
  - no horizontal overflow in any scene.

**Build against the lobby simplification (R5 + §14):**

| Asset | Before | R6b | Change |
|---|---|---|---|
| CSS | 10.20 kB gzip | 10.41 kB gzip | +0.21 kB |
| Main JavaScript | 128.44 kB gzip | 129.29 kB gzip | +0.85 kB |
| Phaser chunk | 358.89 kB gzip | 358.89 kB gzip | unchanged; now loaded on "Review bets" instead of on page load |

## 16. Implemented in R6e: table, chips and slip in the design tokens (2026-11-30, approved, commit `0c23360`)

**Scene refinements (owner's review of R6b):**
- **Result scene:** shows no bet slip. After a settled round the slip is empty and its "Review bets" would be inert; the side column keeps the balance card. Back at the table, the slip is empty (Q7: no repeat bet).
- **Mobile summary bar:** shown only in the betting scene. In the spin scene it covered the wheel; the wheel's visible status ("Waiting for the server…", then "The wheel is turning…") and the slip's bets in play stay. In the unresolved state (a betting scene) it still shows "Spin not confirmed".

**Table** (`RouletteBoard.tsx`):
- **Felt panel:** a felt gradient (`felt` → `felt-900`) with a gold edge; the groups are separated by fine gold rules. Each group name is in gold, with its odds in cream.
- **Number cells:** the wheel's pocket tokens (`pocket-red`, `pocket-black`, `pocket-green`) with white numerals, so the table and the wheel share one source.
- **Dozens and outside bets:** printed felt boxes with a gold hairline.
- **Placed amount:** a gold chip-coloured marker.
- **Hover:** a gold inner ring; the background, and so the text contrast, does not change.
- **Keyboard focus:** the gold `focus` outline, 2 px outside the cell, plus a dark (`navy-950`) inner ring, because gold alone is 2.96:1 on the green pocket. The gaps are 6 px, so the outline lies only on the felt (4.74:1 and 7.43:1).
- **Locked table:** cells stay `aria-disabled` with the visible reason, and get no hover ring.
- **Unchanged:** the structure (zero, twelve columns of three, dozens, outside bets), the DOM order, the names and the keyboard operation.

**Chips** (`ChipSelector.tsx`, new `ChipGraphic.tsx`):
- **Graphic:** an original flat SVG chip (disc, eight edge marks, fine inner ring), coloured by six new tokens `chip-1` … `chip-500` (ivory, blue, purple, bronze, gold, wine). The numeral is always shown.
- **Selected chip:** lifted, with a gold ring.
- **Focus:** a separate gold outline further out (offset 6 px).
- **Accessibility:** the native radio group and its names are unchanged.

**Slip, confirmation, unresolved, summary bar:**
- the Tailwind zinc and emerald colours are replaced by semantic tokens (`ink`, `ink-muted`, `line`, `gold`, `statusTones`);
- the slip is more compact: no totals while it is empty, tighter rows, and a 36 px remove button from `md` (44 px below);
- the total stake is shown in gold.

**Contrast tests added** (`theme/contrast.test.ts`):
- **Focus:** the gold outline on both felt tones; gold on the green pocket stays below 3:1, which is why the dark inner ring exists (tested); the dark ring on green, and gold against it.
- **Table text:** cream text on the felt boxes, also with the hover tint; the gold group names on the felt; navy on the gold amount marker.
- **Chips:** every chip numeral on its chip; the selected ring on the panel.

**Not changed:**
- `useSpin`, idempotency, retry, pending-spin storage, wallet, API and backend;
- the Phaser wheel's own colours (it is replaced in R6c, or recoloured from the tokens if R6a is a "no-go").

**Verification:**
- lint, typecheck and build: green;
- Vitest: **673 tests in 52 files**, green on the rerun. The first full run had 10 tests time out at 5 s under external machine load (45 % CPU); among them were unrelated files (registration, profile, wallet). All 10 passed when rerun alone and in the next full run.
- Real Chrome, isolated stack, EN and BG at 1440, 375 and 320 px:
  - every scene reached;
  - no horizontal overflow;
  - keyboard focus on the zero cell is `:focus-visible`;
  - no summary bar in the spin scene;
  - no slip in the result scene.
- Playwright: the roulette and Bulgarian scenarios (`w5-roulette.spec.ts`, `bg-language.spec.ts`) **3/3** against the real backend.

**Build** (R6b `cad6fb0` → R6e, Vite's gzip figures):

| Asset | R6b | R6e | Change |
|---|---|---|---|
| CSS | 10.41 kB gzip | 10.09 kB gzip | −0.32 kB (zinc, emerald and other palette utilities removed) |
| Main JavaScript | 129.29 kB gzip | 129.61 kB gzip | +0.32 kB (the chip graphic and the new class strings) |
| Phaser chunk | 358.89 kB gzip | 358.89 kB gzip | unchanged |

## 17. R6a: Three.js prototype (2026-11-30, branch `prototype/r6a-threejs`; approved with a conditional "go" on 2026-11-30, ADR-0008 amended)

**Dependencies** (versions checked against npm on 2026-11-30):
- `three` 0.187.0 (latest, MIT, no dependencies): runtime;
- `@types/three` 0.187.0: development only.
  - It pulls in type-only packages: `@dimforge/rapier3d-compat`, `meshoptimizer`, `fflate`, `@tweenjs/tween.js`, `@types/webxr`, `@types/stats.js`.
  - None is imported or bundled.
- `npm audit --omit=dev`: 0 vulnerabilities.

**Renderer switch:** build time.
- `VITE_WHEEL_RENDERER=three` builds the 3D wheel; anything else keeps Phaser (`wheelLoader.ts`).
- Each build contains only one engine chunk (checked in the build output), so Phaser and Three.js are never loaded in one session.

**Implementation** (`games/roulette3d/`):
- `createWheel3D.ts`: imperative Three.js behind `WheelGame` (`ready`, `spinTo`, `setReducedMotion`, `destroy`).
  - **Geometry (procedural):** a lathe-turned bowl with the ball track, a gold rim and deflectors; 37 recessed pockets merged into one mesh per colour; gold frets; the number ring as one canvas texture in the wheel order (numerals in Manrope); a lacquered cone; a gold turret; the ball.
  - **Colours:** from `tokens.css`.
  - **Lighting:** hemisphere, a cream key light and a lavender rim light.
  - **Reflections:** a procedural 6 × 64 px cube map used directly by Phong materials. There is no PMREM pass: its shaders compiled synchronously and blocked the page for 1.4–1.6 s on a cold start (measured with `RoomEnvironment` and with a panorama).
  - **Shaders:** compiled with `compileAsync` before the first frame.
  - **Rendering:** on demand, frames only during a spin; paused while the document is hidden, then resumed where it stopped.
  - **Pixel ratio:** limited to a 900 px wide drawing buffer and a ratio of 2. ADR-0008's 1.25 cap on phones blurred the numerals.
  - **Cleanup:** `destroy` releases geometries, materials, textures, the observer, the listener, the renderer and its WebGL context.
- `wheel3dMotion.ts`: pure motion.
  - The rotor turns forward; the ball runs against it from the same launch angle for every number, then drops and rests in the server's pocket at the front.
  - One duration for every outcome, equal to the Phaser spin (4.5 s), so `REVEAL_LIMIT_MS` still covers it.
  - No random source, no bounce across pockets.
- `createWheelSvg.ts`: a still SVG wheel without WebGL (token classes, `transform` attributes, no inline style).
- `webglSupport.ts`: checks WebGL before any chunk is requested, and releases its test context.
- `RouletteWheel.tsx`: a 5:4 stage with a soft glow for the 3D wheel; otherwise unchanged.

**Tests:**
- `wheel3dMotion.test.ts`: all 37 numbers from five start angles; same launch point and duration for every number; no change of pocket after the drop; no `Math.random`; reduced motion; RangeError.
- `createWheelSvg.test.ts`.
- `wheelLoader.test.ts`: Phaser by default.

**Measured** (real Chrome, Intel Iris Plus via ANGLE/D3D11, isolated stack, production builds under the Vercel CSP):

| | Three.js | Phaser |
|---|---|---|
| Wheel chunk (gzip) | **140.44 kB** | 358.89 kB |
| Requested on lobby, wallet, profile, roulette load | none | none |
| First frame, cold browser (desktop) | 336 ms; longest task 118 ms | not instrumented |
| First frame, phone emulation with 4× CPU throttle | 972 ms; longest task 256 ms | not instrumented |
| rAF calls while idle (2 s) | **0** | 121 (desktop), 91 (phone) |
| rAF calls for two resizes | 0 (desktop; stage size unchanged), 2 (phone) | 73, 53 |
| Spin, desktop | 59.9 fps, p95 16.8 ms, 0 frames > 50 ms | 59.9 fps, p95 16.8 ms, 0 |
| Spin, phone with 4× CPU throttle | 53.3 fps, p95 33.4 ms, 4 frames > 50 ms | 47.2 fps, p95 49.9 ms, 7 |
| After mount/unmount cycles | 10 cycles: 0 canvases, **0 live WebGL contexts** of 11, 0 extra visibility listeners | 3 cycles: 0 canvases, 4 live contexts of 4 |
| JS heap after the cycles | 15.9 MB | 22.7 MB |
| CSP violations | 0 | 0 |

- **Reduced motion:** the result 113 ms after the answer, 2 frames.
- **Hidden document:** simulated, because headless Chrome keeps a background tab visible. 0 frames while hidden; the spin resumed and ended 2 s later, as expected.
- **Without WebGL** (`--disable-webgl`): the SVG fallback; only its 0.97 kB chunk is requested; no CSP violation.
- **Variance:** an earlier full run under heavier machine load gave the phone emulation 34 fps (Three.js) and 13.7 fps (Phaser), with the first version of the renderer.
- **Not measured:**
  - real phones;
  - GPU throttling: Chrome throttles the CPU only, so the phone figures are an emulation;
  - a StrictMode remount in a real browser (production builds mount once; the fake-wheel unit tests cover StrictMode).

**Verification:**
- lint, typecheck: green;
- Vitest: **723 tests in 55 files**, green;
- default and prototype builds: green;
- Playwright `w5-roulette` and `bg-language`: 3/3 with Phaser and 3/3 with `VITE_WHEEL_RENDERER=three`.

## 18. Implemented in R6c: Three.js as the default renderer (2026-11-30, approved, commit `ca931f3`)

**Git:**
- R6a committed on `prototype/r6a-threejs` (`3413a45`);
- merged into `feature/visual-redesign` with a merge commit (`d5bb4d5`);
- R6c is uncommitted on `feature/visual-redesign`.

**Default renderer:**
- **Default:** Three.js (`wheelLoader.ts`); `VITE_WHEEL_RENDERER=phaser` builds the Phaser wheel, kept until R6d.
- **One engine per build** (checked in the build output):
  - the default build has `createWheel3D` (140.72 kB gzip, with the SVG wheel in its own 0.96 kB chunk) and no Phaser;
  - the Phaser build has only `createWheelGame` (358.89 kB).

**SVG fallback** (`createWheel3D.ts`): the exported `createWheelGame` wraps the Three.js wheel.
- **The renderer cannot start** (no context, a failing constructor, a failure while building the scene): the SVG wheel at once, and whatever the 3D wheel had created is released.
- **`webglcontextlost` while waiting:** the SVG wheel in its neutral position.
- **`webglcontextlost` during a spin:** the 3D spin ends and the SVG wheel shows the server's number before `spinTo` resolves.
- **No requests:** the wheel never sends one, so a fallback cannot repeat a bet or touch the wallet.

**Tests:**
- `createWheel3D.fallback.test.ts` (real module, `WebGLRenderer` replaced): a failing constructor, and a renderer released after a failure while building the scene.
- `wheelLoader.test.ts`: Three.js by default, SVG without WebGL, never Phaser.
- **Test setup:** the fake wheel replaces `createWheel3D` (and still the Phaser module); `hasWebGL` is controlled by `fakeWheel.webglSupported`.

**Real Chrome** (isolated stack, production build under the Vercel CSP unless noted):

| Check | Result |
|---|---|
| Context lost while waiting (`WEBGL_lose_context`) | SVG wheel; 1 spin request; the SVG shows the server's number; header balance = "balance after this round"; 0 canvases and 0 live contexts afterwards; 0 CSP violations |
| Context lost during a spin | Same: 1 request, the server's number on the SVG, balances consistent, nothing left behind |
| Renderer initialisation failure (renderer's WebGL context refused) | SVG wheel; 1 request; the server's number; 0 canvases |
| StrictMode (Vite development server, without the CSP, which blocks the dev server's inline preamble) | 3 rounds: one canvas and one live context during each spin, 0 of both after each round, no extra visibility listener; 3 requests with 3 distinct keys |
| Resize, reduced motion, hidden document (simulated), 10 mount/unmount cycles, no WebGL | As in R6a (table below) |
| All scenes, EN and BG, 1440 / 375 / 320 px | Betting, rules, confirmation, spin, result, unresolved and retry reached; no horizontal overflow |

**Performance** (same machine and method as R6a):

| | Three.js (default) | Phaser (`VITE_WHEEL_RENDERER=phaser`) |
|---|---|---|
| First frame, desktop / phone 4× CPU | 456 ms / 623 ms; longest task 144 / 154 ms | not instrumented |
| rAF while idle (2 s), desktop / phone | **0 / 0** | 120 / 118 |
| Spin, desktop | 59.9 fps, p95 17.1 ms, 0 frames > 50 ms | 59.9 fps, p95 16.8 ms, 0 |
| Spin, phone 4× CPU | 59.3 fps, p95 16.8 ms, 0 | 56.7 fps, p95 33.2 ms, 0 |
| After the cycles | 10 cycles: 0 canvases, 0 live contexts of 11, heap 14.4 MB | 3 cycles: 4 live contexts of 4, heap 22.7 MB |
| Reduced motion | result 108 ms after the answer, 2 frames | — |
| Hidden document (simulated) | 0 frames while hidden; the spin resumed (ended 2 s later) | — |
| Without WebGL | SVG wheel; only its chunk requested; 0 CSP violations | — |

**Pending:**
- a physical phone test (not performed);
- R6d (removing Phaser), after approval;
- NVDA stays deferred.

## 19. Implemented in R6d and R6f: Phaser removed, final roulette verification (2026-11-30, approved, commit `263615d`)

### R6d: Phaser removed

- **Dependencies:** `npm uninstall phaser` removed `phaser` 4.2.1 and `eventemitter3` 5.0.4 from the lockfile.
  - Runtime dependencies are now `react`, `react-dom`, `react-router` and `three`.
  - `npm audit --omit=dev`: 0 vulnerabilities.
- **Removed:**
  - `games/roulette/RouletteScene.ts`, `createWheelGame.ts` and `createWheelGame.test.ts` (13 Phaser-specific tests: game configuration and the handlers Phaser left on `document` and `window`);
  - `WHEEL_COLORS` and `WHEEL_RADII` (`wheelConfig.ts`);
  - `hexToNumber` and its test (`themeColors.ts`);
  - the `VITE_WHEEL_RENDERER` switch (`wheelLoader.ts`, `vite-env.d.ts`);
  - the Phaser mock in the test setup.
- **Kept:**
  - the shared geometry (`wheelConfig.ts`: pocket order, angles, `restingRotation`, `spinTargetRotation`, `SPIN_DURATION_MS`);
  - `canvasSupport.ts`;
  - the `WheelGame` interface, moved to `games/roulette/wheelGame.ts`.
- **Loader:** the Three.js chunk with WebGL, only the SVG chunk without it.
- **Coverage kept:**
  - The pocket colours are now asserted against their original values.
  - The behaviour the Phaser tests covered for the wheel is tested on the real Three.js wheel in `createWheel3D.lifecycle.test.ts` (8 tests; only the WebGL renderer, the 2D context and `ResizeObserver` are replaced): one frame when drawn and none while idle; validation before drawing; a spin waiting for a destroyed wheel; a single, complete release; frames only during a spin; reduced motion at once and during a spin; context loss while waiting and during a spin.
- **No Phaser left:**
  - no import, configuration or dependency in the frontend;
  - the production build contains no "phaser" string;
  - Vitest 713 tests (727 − 13 Phaser tests − 1 `hexToNumber` test) plus the 8 lifecycle tests = **721**.
- **Documentation:**
  - ADR-0008 accepted (final);
  - ADR-0007 decision 5 amended;
  - `architecture.md` (diagram, source tree, §4.6 rewritten for the Three.js wheel);
  - README (feature list, technology table, manual check);
  - `user-scenarios.md`.
  - Historical records (week plans, progress notes) are unchanged.

### R6f: final roulette verification

| Area | How | Result |
|---|---|---|
| Lint, typecheck, production build | npm scripts | green |
| Unit and component tests | Vitest | **721 tests in 56 files**, green |
| Acceptance | Playwright, whole suite | **16/16** (W2-16, admin bootstrap, W5 roulette, Bulgarian) |
| Betting, confirmation dialog, spin, result, unresolved and retry | Playwright W5 + Bulgarian; real Chrome scene check EN/BG at 1440, 375 and 320 px | all reached; one request per round; the same key and body on "Retry spin"; no horizontal overflow; no slip in the result, no summary bar in the spin scene |
| All 37 numbers | `wheel3dMotion.test.ts` (five start angles each) | the ball rests in the server's pocket for every number |
| SVG fallback, context loss | real Chrome (production build, CSP) | while waiting and during a spin, and on a renderer that cannot start: the SVG wheel shows the server's number; 1 request each; header balance = balance after the round; 0 canvases and 0 live contexts afterwards |
| StrictMode | Vite development server | 3 rounds: one canvas and one live context during each spin, none after; 3 requests with 3 distinct keys |
| Reduced motion | real Chrome | result 113 ms after the answer, 2 frames |
| Resource disposal | real Chrome, 10 mount/unmount cycles | 0 canvases, 0 live WebGL contexts of 11, no extra visibility listener, heap 14.6 MB (desktop) / 19.7 MB (phone emulation) |
| Idle rendering | real Chrome | 0 `requestAnimationFrame` calls per 2 s while the wheel stands still, also after the result |
| Spin smoothness | real Chrome | desktop 59.9 fps, p95 16.9 ms; phone emulation (4× CPU) 57.0 fps, p95 17.0 ms, 2 frames > 50 ms |
| First frame | real Chrome | 290 ms desktop, 855 ms phone emulation; longest task 94 / 287 ms |
| Not loaded elsewhere | network log | no wheel chunk on the lobby, wallet, profile or on opening the roulette page; requested on "Review bets" |
| Keyboard, visible focus | scene check, W2-16 scenario 6 | dialogs open at their title, Escape returns the focus; focus on the table is `:focus-visible` with the gold outline |
| CSP | Vercel CSP injected on production builds | 0 violations (3D, SVG fallback, context loss) |

**Bundle** (Vite gzip figures):

| Asset | Phaser baseline (R6e, `0c23360`) | R6c (`ca931f3`) | R6d |
|---|---|---|---|
| Main JavaScript | 129.61 kB | 129.66 kB | 129.66 kB (434.93 kB raw) |
| CSS | 10.09 kB | 10.31 kB | 10.29 kB |
| Wheel | Phaser 358.89 kB | Three.js 140.72 kB + SVG 0.96 kB | Three.js 140.72 kB (558.66 kB raw) + SVG 0.96 kB |
| Wheel download on the roulette page | 358.89 kB | 141.68 kB | **141.68 kB (−60.5 %)** |

**Deferred and not performed:**
- manual NVDA testing (deferred by the owner);
- a physical phone (pending: the phone figures above are Chrome emulation with CPU throttling only);
- a real hidden tab (headless Chrome keeps background tabs visible; the hidden state was simulated).

## 20. Implemented in R7 and R8: performance and final verification (2026-11-30 to 2026-12-01, approved with corrections)

The owner approved R7/R8 on 2026-12-01 with three corrections, all implemented below:
- the lobby layout shift, fixed with option B;
- a favicon;
- the `react-router` patch, in a separate commit.

No new dependency; no backend, contract, database, CI, `vercel.json` or test-infrastructure change; no test
weakened and no timeout raised.

### R7: route-level code splitting

- **Lazy pages:** `ProfilePage`, `RoulettePage` and `WalletPage` are `React.lazy` chunks (`routes/playerPages.ts`).
  - The public pages, the layout and the providers stay in the main chunk.
  - The Three.js wheel stays a separate chunk loaded at "Review bets". Its behaviour is unchanged: frames on demand, 0 idle frames, SVG fallback, reduced motion, context loss, disposal.
- **Loading state:** `components/PageLoading` (a polite status line of screen height) inside `<Suspense>` in the
  layout, so the header and footer stay while a chunk loads.
- **No waterfall:**
  - `main.tsx` calls `preloadRoute(location.pathname)` before the first render, so the page chunk downloads together with the main chunk and the session check.
  - After a sign-in, `PreloadPlayerPages` loads the other page chunks when the browser is idle.
- **Tests:** `routes/playerPages.test.ts`, 2 tests: only the requested page is preloaded; each page is loaded once.

### Layout stability (R7, and the owner's option B)

- **On a page load, `/` is neutral until the session is known.** While `GET /api/v1/users/me` is pending, `HomePage` shows only `PageLoading`.
  - It shows neither the welcome page, which a returning player used to see first, nor the lobby.
  - The welcome page follows a confirmed visitor, an administrator, or a failed check (`unknown`, with its message and "Try again").
  - The lobby follows a confirmed player.
  - The first check is recognized by `features/auth/useInitialSessionCheck`, which keeps a component-local state only. The same session request is used; no request is added.
- **"Try again" after a failed check keeps the welcome page.** Its account panel shows "Checking your sign-in status…", as before.
- **The navigation row is kept during that first check.**
  - On `/`, `/profile`, `/roulette` and `/wallet`, `MainNav` keeps its place with an empty row of the same height (no links, `aria-hidden`). It closes for a visitor or an administrator.
  - The account menu has a row of fixed height below `sm`, and the session-check card of `RequireAuth` is screen-high.
- **The welcome version of `/` is at least screen-high,** so the footer stays below the fold when the kept row closes for a visitor.
  - Without this, the footer moved into view in the same frame as the page, and a desktop visitor's CLS was 0.17.
  - The cost: on desktop the welcome page's footer is below the fold. The virtual-currency notices in the header and the introduction stay in view.
- **No browser storage.** Nothing about the session is stored (AC-W5-10.4 / A2). A hint in storage was tried in R7 and reverted for this reason.
- **Tests:**
  - `AuthProvider`: `/` shows only a loading status during the check, then the welcome page; "Try again" keeps the welcome page.
  - `MainNav`: no link during the check; no navigation for an administrator on the profile.
  - The existing tests of `/` now wait for the end of the session check (`findBy…`); no assertion was removed.

**Layout shift on a reload.** Measured in real Chrome on the final build and an isolated stack, with a real sign-in for the player;
`PerformanceObserver('layout-shift')`, summed. "Slow": the session check held 1.5 s. "Failed": answered 500.

| Page and case | Before R7 (R6d build, Lighthouse, one run) | R7 before option B (real Chrome) | **Final**, 412 × 823 | **Final**, 1350 × 940 |
|---|---|---|---|---|
| `/` player | 0.884 mobile, 0.21–0.25 desktop | 0.79 / 0.00–0.21 | **0.000** | **0.026** |
| `/` player, slow check | — | 0.156 / 0.206 | 0.006 | 0.026 |
| `/` session check failed | — | 0.000 / 0.019 | 0.000 | 0.045 |
| `/` visitor | 0.019 (Lighthouse) | 0.000 / 0.019 | 0.046 | 0.043 |
| `/` visitor, slow check | — | 0.000 / 0.019 | 0.046 | 0.043 |
| `/login` visitor | 0.001 (Lighthouse) | 0.000 / 0.001 | 0.000 | 0.001 |
| `/roulette` | 0.884 mobile | 0.006 / 0.025 | 0.006 | 0.000 |
| `/wallet` | 0.216 mobile | 0.007 / 0.025 | 0.007 | 0.024 |
| `/profile` | not measured | 0.006 / 0.053 | 0.005 | 0.053 |

- Every case is at or below 0.053, within the target of ≤ 0.1.
- A visitor's `/` rose from 0.000–0.019 to 0.043–0.046: the closing navigation row moves the page up by 48 px.
- Each load sent exactly one `GET /api/v1/users/me`.

### Favicon

`public/favicon.svg` (239 bytes): an original mark in the design tokens, a gold diamond (the wordmark's ◆) on a navy rounded square.
- It is linked from `index.html` and served from the same origin, so it is allowed by `img-src 'self'`.
- It was checked at 16, 32 and 64 px on light and dark backgrounds.
- The `404` for `/favicon.ico` is gone from the console.

**Bundle** (Vite gzip figures; final build):

| Asset | Original baseline (§6, `330901f`) | R6d (`263615d`) | R7/R8 final |
|---|---|---|---|
| Main JavaScript (all public pages) | 126.47 kB | 129.66 kB | **113.66 kB** (372.28 kB raw; −12.3 % vs R6d, −10.1 % vs baseline) |
| `RoulettePage` chunk | (in main) | (in main) | 13.42 kB |
| `ProfilePage` chunk | (in main) | (in main) | 3.57 kB |
| `WalletPage` chunk | (in main) | (in main) | 2.73 kB |
| `BalanceCard` chunk (shared by roulette and wallet) | (in main) | (in main) | 0.89 kB |
| CSS | 7.87 kB | 10.29 kB | 10.34 kB (+2.47 kB vs baseline; target ≤ +10 kB) |
| Wheel | Phaser 358.89 kB | Three.js 140.72 kB + SVG 0.96 kB | Three.js 140.72 kB (558.66 kB raw) + SVG 0.97 kB |
| Fonts | — | 39.3 kB | 39.3 kB (unchanged) |

- **Download for `/roulette` up to a spin:**
  - final: 113.66 + 13.42 + 0.89 + 140.72 = 268.7 kB;
  - Phaser baseline: 126.47 + 358.89 = 485.4 kB;
  - a reduction of 44.6 %.
- **Vite warning "chunks larger than 500 kB" (accepted by the owner):** it applies only to `createWheel3D` (558.66 kB raw: the Three.js core and the wheel).
  - The chunk is not split artificially, and `chunkSizeWarningLimit` is not raised.
  - It is loaded only at "Review bets", on a page that already has its code, and is cached as an immutable hashed asset.

### Lighthouse CLI 13.5.0 (headless Chrome, simulated throttling on mobile, one run per page)

| Page | Device | Performance | FCP | LCP | TBT | CLS | Accessibility | Best practices |
|---|---|---|---|---|---|---|---|---|
| `/` visitor, final | mobile | 98 | 1.6 s | 1.9 s | 140 ms | 0 | 100 | 96¹ |
| `/` visitor, final | desktop | 99 | 0.4 s | 0.4 s | 90 ms | 0 | 100 | 96¹ |
| `/login`, final | mobile | 99 | 1.6 s | 1.9 s | 30 ms | 0 | 100 | 96¹ |
| `/login`, final | desktop | 100 | 0.4 s | 0.4 s | 0 ms | 0.001 | 100 | 96¹ |
| `/` visitor, R7 before option B | mobile | 95, 99, 97, 96 | 1.6 s | 1.9 s | 180 ms | 0.019 | 100 | 96 |
| Lobby, `/roulette`, `/wallet`, `/profile` | both | **Unavailable**² | | | | | 100 (all 8 runs) | 96 |

¹ The only failing audit is `errors-in-console`, for the visitor's expected `401` of `GET /api/v1/users/me`.

**Option B did not slow the welcome page measurably.** FCP and LCP are unchanged (1.6 s and 1.9 s on mobile).

The LCP of 1.9 s (baseline 1.0–1.1 s) comes from the method:
- the baseline used DevTools Lighthouse, these runs use the headless CLI;
- the main chunk is smaller than the baseline's.

² The session cookie can only be given to the CLI with `--extra-headers`. These runs did not match a real browser:
- the wallet requests were answered `401`;
- the CLS on `/wallet` desktop was 0.29, against 0.025 with a real sign-in, where no response was ≥ 400.

The player-page performance figures are therefore recorded as **unavailable, not passed** (accepted by the owner). The real-Chrome measurements stand in for them.

**`label-content-name-mismatch` (`/roulette`).** The dozen and low/high cells show a range such as "1–12", and
their accessible name says "1st dozen, 1 to 12. …".
- The visible label ("1st dozen", "Low") starts every name. `rouletteTable.test.ts` checks this for speech input (WCAG 2.5.3).
- The spoken form of the range is deliberate. Not changed.

### R8: final verification of the whole app

| Area | How | Result |
|---|---|---|
| Every page in EN and BG at 320, 375, 768, 1024 and 1440 px | real Chrome, production build, production CSP injected, isolated stack: welcome, sign-in, registration (with its validation errors), not found, lobby, profile, wallet, roulette | no horizontal overflow, 0 CSP violations, no page errors, no console errors apart from the visitor's `401`, `lang` = selected language |
| Roulette scenes | scene check EN/BG at 1440, 375 and 320 px | betting, rules dialog, confirmation dialog (modal, Escape returns the focus), spin, result, unresolved and retry; no overflow; no canvas before "Review bets" or after the result |
| Three.js wheel | real Chrome, 10 mount/unmount cycles | 0 rAF while idle and after the result; 0 canvases and 0 live WebGL contexts afterwards; heap 14.5 MB; desktop 59.9 fps (p95 16.9 ms), first frame 320 ms; phone emulation (4× CPU) 56.2 fps (p95 33.2 ms, 3 frames > 50 ms), first frame 1.16 s³ |
| SVG fallback, context loss, StrictMode | real Chrome and the development server | context lost while waiting and during a spin, a renderer that cannot start, no WebGL: the SVG wheel shows the server's number, 1 request per round, header balance = balance after the round, 0 CSP violations; StrictMode: 3 rounds, 3 distinct keys, nothing left |
| Reduced motion | real Chrome | result 447 ms after the answer, 2 frames |
| Keyboard | real Chrome, visitor and player, 1440 and 375 px | order: skip link, name, EN, BG, (balance), account, Lobby, Roulette, Wallet, game card, Diagnostics; the skip link focuses `main`; every stop has a visible focus indicator (the game card draws its 2 px gold outline on the card through `:has(a:focus-visible)`, checked in Chrome) |
| Error, loading and empty states | real Chrome, EN and BG at 375 px | session check failed (500), status service unreachable, session check pending, wallet read failed, history read failed, a new player's wallet: each with its message and action, no overflow |
| Session check: normal, slow, failed | real Chrome, player and visitor, 412 and 1350 px | one session request per load; the welcome page never shown to a returning player; the failure message and "Try again" on `/` |
| Contrast | `theme/contrast.test.ts` (Vitest); Lighthouse | every pair of §3 tested; Accessibility 100 in every run |
| Fixes made in R8 | | below `sm` the header's language and account group is a full-width row (its right edge moved between 257, 329 and 359 px with the session state); the reserved navigation row on `/profile` and `/` |

³ The wheel code is the same as in R6f, which measured 855 ms, 57.0 fps and p95 17.0 ms. The difference is run-to-run variance on a
loaded machine; R7/R8 change no wheel file.

### Automated checks (final working tree, before the commit)

| Check | Result |
|---|---|
| Lint, typecheck, production build | green |
| Vitest | **726 tests in 57 files, green** (122 s, machine load 40 %) |
| Playwright, whole suite | **16/16** (6.2 min), first run after the corrections |
| `npm audit --omit=dev` | 1 high: `react-router` 8.5.0, addressed by the following commit (`fix(deps)`, below) |

**Earlier failures, kept and not counted as resolved:**
- **Playwright, 2026-12-01 at 11:43 (R8, before the corrections): 13/16.**
  - In `w2-16-admin-bootstrap`, the profile showed "Sign-in status unavailable" after the test's last backend restart (11:47:42).
  - The two W5 tests that followed got `ERR_CONNECTION_REFUSED` from the Vite server on port 5174.
  - The e2e backend log shows one request after that start, then nothing: no error and no shutdown. Both processes ended without a trace.
  - The output, traces and log excerpt are kept with the R8 records.
  - It did not recur in the next two full runs (16/16 each). The cause is **unexplained**.
- **Vitest during R7.**
  - One full run had 5 tests over the 5 s limit (148 s, load 36 %). The four files passed alone.
  - A verbose re-run of those files reported one test at 545,801 ms.
  - **Explained:** the Windows System log (Power-Troubleshooter) records a sleep from 19:06:20 to 19:15:26 on 2026-11-30, which is 546 s, during that run.
  - No test or timeout was changed.

### Security patch: `react-router` 8.5.0 → 8.5.3 (separate commit, approved by the owner)

- **Advisories** (from `npm audit --json`; both for `>=8.0.0 <8.5.1`, both fixed from 8.5.1):

  | Advisory | Title | CWE | CVSS |
  |---|---|---|---|
  | GHSA-2rq8-3rm6-2w8f | Unauthenticated denial of service via unbounded route-manifest path expansion during SSR document rendering | CWE-400, CWE-407 | 7.5 |
  | GHSA-qhgm-jj2j-75wj | Prototype Pollution via vendored turbo-stream deserializer | CWE-1321 | 7.4 |

  The app uses declarative routing in a browser-only SPA (`BrowserRouter`): no server rendering and no
  framework-mode data decoding. The update removes the advisories regardless.
- **Change:**
  - `npm install react-router@8.5.3`, with no `npm audit fix`;
  - `package.json` `^8.5.0` → `^8.5.3`;
  - the lockfile changes only the `react-router` entry (version, URL, integrity).
  - The dependencies (`cookie-es` ^3.1.1, `@remix-run/route-pattern` ^0.22.1) and peer ranges (React ≥ 19.2.7; React 19.3.1 is installed) are the same as in 8.5.0.
- **Verified with 8.5.3:**
  - lint, typecheck and the build;
  - Vitest **726/726**;
  - Playwright **16/16**;
  - every page in EN and BG at 320–1440 px in real Chrome under the production CSP: routes, guards, lazy pages, navigation, keyboard, error states. No overflow, no CSP violation, no unexpected console error.
- **`npm audit --omit=dev`: 0 vulnerabilities.**
- **The full `npm audit` (development tools only) still reports 10.** These are not production dependencies and are outside this patch:
  - 1 critical: `cross-spawn` 7.0.0–7.0.6, GHSA-ghv9-86vm-4v8m, command injection on Windows when spawning batch files;
  - 9 moderate: `minimatch` (GHSA-g3hv-75wg-m249) and the `eslint` / `typescript-eslint` chain.

  The lockfile has these versions unchanged from before the patch. They were addressed by a separate development-tooling update ([below](#security-update-development-tooling-eslint-typescript-eslint-cross-spawn-minimatch)).
- **Failures during the patch verification, kept and not counted as resolved:**
  - **Vitest, 13:28 (26 of 726 failed, 24 of them `Test timed out in 5000ms`).**
    - **Explained:** the System log records a sleep from 13:28:20 to 13:32:20 ("System Idle", woken by the power button) during that run.
    - The next run kept the system awake for its duration only (`SetThreadExecutionState`; no power setting changed) and passed 726/726.
  - **Playwright, 13:36 (13/16).**
    - The test worker of "Scenario 5 — backend unavailable" exited with code 3221226505 (`0xC0000409`) after the test had stopped the e2e backend.
    - Its `finally` never restarted the backend, so both "Scenario 6" tests got `ECONNREFUSED :8091`. "Scenario 7" restarted the backend, and the rest passed.
    - The next run passed 16/16.
  - **Real-Chrome page check, 13:51.**
    - At 1024 px the browser got `ERR_CONNECTION_REFUSED` from the isolated `vite preview` server; the backend log simply stops receiving requests.
    - The re-run passed.
  - **Pattern:**
    - In this failure, in the 11:43 Playwright failure above (the Vite server on 5174) and in the worker crash, a Node.js 24.15.0 process on this machine ended without a trace.
    - No `hs_err` file was written, and there was no `node.exe` event in the Application log. No sleep was recorded at 11:43–11:48 or at 13:36–13:43.
    - Not reproducible on demand. The cause is **unexplained**.
    - It concerns the local test runner and servers, not the application in the browser (react-router runs in the page). It should be watched when Playwright moves to CI (Week 11).

### Security update: development tooling (eslint, typescript-eslint, cross-spawn, minimatch)

Separate commit, approved by the owner (2026-12-01). Development dependencies only: nothing in the
production bundle changes.

- **Advisories** (from `npm audit --json` and the GitHub Advisory Database):

  | Advisory | Package (installed) | Severity | Fixed in | Path |
  |---|---|---|---|---|
  | GHSA-ghv9-86vm-4v8m (CVE-2026-137199, CWE-78): command injection on Windows when spawning batch files | `cross-spawn` 7.0.6 | critical, CVSS 4.0 9.2 | 7.1.0 | `eslint` → `cross-spawn` |
  | GHSA-g3hv-75wg-m249 (CVE-2026-118764, CWE-405): denial of service via glob-pattern amplification | `minimatch` 10.2.6 | moderate, CVSS 4.0 6.9 | 11.0.1 | `eslint`, `@eslint/config-array`, `@typescript-eslint/typescript-estree` |

  - The other 8 audit findings were the `eslint` / `typescript-eslint` packages that depend on that `minimatch`.
  - The cross-spawn 7.1.0 and 7.1.1 release notes also name GHSA-m6qr-m48x-3xhh and GHSA-w3gc-668g-rf8f, which were not yet in the GitHub Advisory Database. 7.1.2 contains both fixes.
- **Exposure:**
  - `cross-spawn` is used only by ESLint, for `--init`, `--mcp`, `--inspect-config` and `--env-info`, with fixed arguments; `npm run lint` does not spawn anything.
  - `minimatch` only receives the patterns of our own ESLint configuration.
  - Neither was reachable with untrusted input here.
- **Change** (minor and patch updates within the existing major versions; no `npm audit fix`, no unrelated upgrade, no new direct dependency):
  - `package.json`:
    - `eslint` `^10.13.0` → `^10.15.0`;
    - `typescript-eslint` `^8.72.1` → `^8.73.0`.

    These are the first releases that depend on `minimatch` `^11`.
  - Lockfile, 18 entries, all `dev`:
    - `eslint` 10.15.0;
    - `typescript-eslint` and its `@typescript-eslint/*` packages 8.73.0;
    - `@eslint/config-array` 0.23.6;
    - `minimatch` 10.2.6 → 11.0.9;
    - `brace-expansion` 5.0.13;
    - a nested `semver` 7.8.6;
    - `cross-spawn` 7.0.6 → 7.1.2, within ESLint's `^7.0.6`, with no `package.json` change;
    - one new transitive package, `@isaacs/nonrecursive-glob-match` 1.1.0 (a `minimatch` 11 dependency, by the same author).
  - The ESLint packages were resolved with `--before=2026-11-17`, so only releases at least two weeks old were taken.
  - `cross-spawn` 7.1.2 (2026-11-29) is newer, because the fix itself was first released on 2026-11-28.
- **Audit after the change:** `npm audit` **0 vulnerabilities**; `npm audit --omit=dev` **0 vulnerabilities**.
- **Verified:**
  - **Lint:** green, 199 files, 0 errors and 0 warnings. A probe with an unused variable and `any` was still reported, so the rules are active.
  - **Typecheck:** green.
  - **`eslint --env-info`:** works. It spawns `npm.cmd` through `cross-spawn` 7.1.2 on Windows.
  - **Vitest:** **726/726** in 57 files.
  - **Build:** green. The main chunk is byte-identical (`index-Dba9qg5_.js`, 113.96 kB gzip), because development tools do not enter the bundle.
- **Not rerun:** Playwright and the real-Chrome page check were **not** rerun after this change. Only development tooling changed, and the production bundle is identical. The last Playwright result (16/16) is for commit `bf83d28`.

### Limitations, deferred and unavailable (accepted by the owner)

- **Vite chunk warning for the lazy Three.js chunk.** Accepted and documented above.
- **Unavailable:**
  - Lighthouse performance of the player pages (see ²);
  - Lighthouse in Bulgarian: the CLI cannot choose the language without scripting the browser. Bulgarian layouts are covered above and by `bg-language.spec.ts`, and Accessibility 100 in Bulgarian was recorded in §1.
- **Deferred, not performed:**
  - the manual NVDA test;
  - a physical phone (all phone figures are Chrome emulation);
  - a real hidden tab (simulated).
- **Visible trade-offs:**
  - On desktop the welcome page's footer is below the fold.
  - A visitor's `/` has a CLS of about 0.045 from the closing navigation row.

### Production deployment requirements

1. **Vercel:** automatic production deployments switched off (Settings → Git → Ignored Build Step) before any merge
   into `main`. This is still pending (§1). *Update 2026-12-03: done by the owner before the merges; the
   cloud rollout is postponed ([infrastructure/README.md](../../infrastructure/README.md#postponed-cloud-rollout-2026-12-03)).*
2. **Merges:** with merge commits, in the order recorded in the integration readiness review: Week 5, the localization branch, then
   `feature/visual-redesign`. CI must be green on each. CI runs no Playwright, so the local runs are the record.
3. **Backend:** staging still runs the Week 3 build.
   - Roulette needs the approval-gated Week 4 rollout (V8, V9; [`roulette-rollout.md`](../../infrastructure/roulette-rollout.md)).
   - Until then the page reports roulette as unavailable, and the wallet keeps working.
4. **`vercel.json` needs no change:**
   - its CSP allowed every check above (0 violations; Three.js uses no `eval`, workers or `blob:`; the favicon is same-origin);
   - the lazy chunks are hashed files under `/assets/`, covered by the immutable cache rule.
5. **Environment:** no environment variable is needed; `VITE_API_BASE_URL` stays unset.
6. **Before public access:** the NVDA test and a physical phone.
