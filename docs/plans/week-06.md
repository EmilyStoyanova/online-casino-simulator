# Week 6: Animations and Integration — Status and Remaining Tasks

- **Status (2026-12-03):** reviewed against the code. Part of the original scope was done in Week 5 and
  in the [visual redesign](visual-redesign.md) (R6–R8). The remaining tasks are listed in
  implementation order (§3).
- **Source:** implementation plan v1.1, §4 "Седмица 6: Анимации и интеграция"
  ([HTML source](../sources/OnlineCasinoSimulator_ImplementationPlan_v1.1.html)).
- **Expected result (unchanged):** an interactive roulette with realistic rules, virtual currency and
  visual animations.
- **Work mode:** directly on `main` ([README → Development workflow](../../README.md#development-workflow)).
  Each remaining task starts with a short technical plan for the owner's approval.
- **Cloud:** the rollout is postponed
  ([infrastructure/README.md](../../infrastructure/README.md#postponed-cloud-rollout-2026-12-03)). New
  migrations run only on the local Docker PostgreSQL and in Testcontainers.

## 1. Task status

| # | Task (plan v1.1) | Status | Note |
|---|---|---|---|
| 1 | Integrate Phaser for the visual animations | **Done, technology replaced** | Phaser was removed. The wheel is a procedural Three.js renderer with an SVG fallback ([ADR-0008](../decisions/0008-threejs-roulette-renderer.md)). Phaser itself is **obsolete** as a requirement |
| 2 | Synchronize the wheel animation with the server's result | **Done** | The wheel only renders the number the server drew |
| 3 | Sound effects that can be switched off; setting in `user_preferences` | **Not started** | No sound and no `user_preferences` table |
| 4 | Game history | **Not started** | No `GET /api/v1/games/roulette/history`. Only the wallet transaction history exists (Week 5, Q1) |
| 5 | Statistics panel | **Not started** | Depends on task 4 |
| 6 | Adapt the interface for mobile devices | **Done** | A check on a physical phone is deferred (emulation only) |
| 7 | Reduced-motion setting; stored in `user_preferences` | **Partial** | The operating system's `prefers-reduced-motion` is respected everywhere. The in-app setting and its storage are missing |
| 8 | Test the complete game scenarios | **Partial** | The roulette scenarios are covered. Scenarios for tasks 3, 4, 5 and 7 can only follow those tasks |
| — | Staging check and deployment of Weeks 4–6 | **Blocked by the postponed cloud rollout only** | Not a numbered Week 6 task |

No numbered Week 6 task is blocked by the cloud rollout.

## 2. Evidence

- **Task 1:**
  - Code: [`createWheel3D.ts`](../../frontend/src/games/roulette3d/createWheel3D.ts), [`createWheelSvg.ts`](../../frontend/src/games/roulette3d/createWheelSvg.ts) and [`wheelLoader.ts`](../../frontend/src/features/roulette/wheelLoader.ts).
  - Records: ADR-0008 accepted; [visual redesign §18–19](visual-redesign.md#19-implemented-in-r6d-and-r6f-phaser-removed-final-roulette-verification-2026-11-30-approved-commit-263615d) (R6c `ca931f3`, R6d `263615d`: Phaser removed from the dependencies and the build).
  - Tests: `createWheel3D.lifecycle.test.ts`, `createWheel3D.fallback.test.ts`, `createWheelSvg.test.ts`, `wheelLoader.test.ts`.
- **Task 2:**
  - [`RouletteWheel.tsx`](../../frontend/src/features/roulette/RouletteWheel.tsx) `spinTo(winningNumber)` runs only after the server's `200`.
  - [`wheel3dMotion.test.ts`](../../frontend/src/games/roulette3d/wheel3dMotion.test.ts): the ball rests in the server's pocket for all 37 numbers; no random source; nothing reveals the result before the end.
  - `RoulettePage.spin.test.tsx`.
  - Playwright [`w5-roulette.spec.ts`](../../frontend/e2e/w5-roulette.spec.ts) (the result after the wheel, checked against the database) and `bg-language.spec.ts`.
- **Task 6:**
  - [Visual redesign §20, R8](visual-redesign.md#r8-final-verification-of-the-whole-app): every page in English and Bulgarian at 320, 375, 768, 1024 and 1440 px; no horizontal overflow; 0 CSP violations.
  - 44 px touch targets (Week 5).
  - Spin at 56–57 fps in phone emulation with 4× CPU throttling.
- **Task 7 (partial):**
  - [`usePrefersReducedMotion.ts`](../../frontend/src/features/roulette/usePrefersReducedMotion.ts) follows the operating system only; its comment names the in-app setting as Week 6.
  - `wheel3dMotion.test.ts`: "reduced motion: the final pose at once".
  - R6f/R8: the result 113–447 ms after the answer, 2 frames.
- **Task 8 (partial):** Playwright 16/16 (W2-16, administrator bootstrap, two W5 roulette scenarios, Bulgarian) and Vitest 726/726 ([visual redesign §20](visual-redesign.md#automated-checks-final-working-tree-before-the-commit)).
- **Tasks 3, 4 and 5 (not started):**
  - `backend/src/main` and `frontend/src` contain no history endpoint, no `user_preferences`, no sound and no statistics.
  - Migrations stop at V9.
  - [`database.md`](../database.md) lists `user_preferences` as planned for Week 6.

## 3. Remaining tasks, in implementation order

| Id | Task | Scope | Depends on |
|---|---|---|---|
| **W6-1** | Round history: backend | Design-first `GET /api/v1/games/roulette/history`: the signed-in player's own rounds, in keyset pages like `GET /api/v1/wallet/transactions`. A V10 index for the query (foreseen in [Week 4 §5.3](week-04.md)). Contract, integration and ArchUnit tests | — |
| W6-2 | Round history: UI | The player's rounds (number, colour, bets, staked, returned, net) in English and Bulgarian; accessible; no "play again" prompts | W6-1 |
| W6-3 | Statistics panel | Server-side totals for the player: rounds, staked, returned, net, and the observed return next to the theoretical 97.30 %. Educational; no streak or near-miss hints. Does not duplicate the Week 9 dashboard | W6-1 |
| W6-4 | `user_preferences` and the in-app reduced-motion setting | Table (V11), read and update of the signed-in user's preferences, a System / On / Off setting used by `usePrefersReducedMotion` | — |
| W6-5 | Sound effects | Off by default; the same weight for wins and losses; Web Audio API (no audio files, no dependency); stored in `user_preferences`; no CSP change | W6-4 |
| W6-6 | Complete game scenarios and Week 6 verification | Playwright for history, statistics and preferences; all checks; documentation | W6-1 to W6-5 |

**Next task:** W6-1. It is in the plan's API table for Week 6, it unblocks W6-2 and W6-3, it needs no
cloud access, and it follows the tested wallet pagination.

**Migrations:** V10 and V11 join the postponed cloud rollout. Precondition P3 of
[`roulette-rollout.md`](../../infrastructure/roulette-rollout.md) (exactly V8 and V9) must be updated before
that rollout runs.
