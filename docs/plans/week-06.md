# Week 6: Animations and Integration — Status and Remaining Tasks

- **Status (2026-12-03):** reviewed against the code. Part of the original scope was done in Week 5 and
  in the [visual redesign](visual-redesign.md) (R6–R8). The remaining tasks are listed in
  implementation order (§3). **W6-1 (round history backend) is done** (§4).
- **Paused (2026-12-05):** Week 6 is paused for email verification, which took migration **V11**
  ([ADR-0009](../decisions/0009-email-verification.md)). The `user_preferences` migration of W6-4 moves
  to **V14** (V12 is the Educational Academy, V13 the legal acceptance and account deletion).
- **Email verification closed (2026-12-11)** and deployed together with W6-1 (Neon `staging` V11). By
  the owner's decision the next milestone is the educational video module and virtual coin rewards
  (Weeks 7–8, plan pending approval); W6-2 to W6-6 stay open. The postponed-rollout notes below are
  historical: the rollout ran with
  [production-rollout.md](../../infrastructure/production-rollout.md).
- **Deployed state (observed 2026-12-29):** schema V16, API 0.13.0, so V14 and V15 are deployed too. "Not deployed"
  in the records below describes the day each record was written.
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
| 3 | Sound effects that can be switched off; setting in `user_preferences` | **Done (W6-5, §6)** | Off by default; one short Web Audio tone when a result is shown, the same for wins and losses (V15) |
| 4 | Game history | **Partial** | Backend done: `GET /api/v1/games/roulette/history` (W6-1, §4). The screen (W6-2) is not started |
| 5 | Statistics panel | **Not started** | Builds on the W6-1 data |
| 6 | Adapt the interface for mobile devices | **Done** | A check on a physical phone is deferred (emulation only) |
| 7 | Reduced-motion setting; stored in `user_preferences` | **Done (W6-4, §5)** | System / On / Off on the profile page, stored per user (V14); `usePrefersReducedMotion` and the global CSS rule follow it |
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
- **Tasks 3 and 5 (not started), task 4 before W6-1:**
  - `backend/src/main` and `frontend/src` contained no history endpoint, no `user_preferences`, no sound and no statistics.
  - Migrations stopped at V9 (V10 is W6-1's index).
  - [`database.md`](../database.md) lists `user_preferences` as planned for Week 6.

## 3. Remaining tasks, in implementation order

| Id | Task | Scope | Depends on |
|---|---|---|---|
| ~~W6-1~~ | Round history: backend (**done**, §4) | Design-first `GET /api/v1/games/roulette/history`: the signed-in player's own rounds, in keyset pages like `GET /api/v1/wallet/transactions`. A V10 index for the query (foreseen in [Week 4 §5.3](week-04.md)). Contract, integration and ArchUnit tests | — |
| W6-2 | Round history: UI | The player's rounds (number, colour, bets, staked, returned, net) in English and Bulgarian; accessible; no "play again" prompts | W6-1 |
| W6-3 | Statistics panel | Server-side totals for the player: rounds, staked, returned, net, and the observed return next to the theoretical 97.30 %. Educational; no streak or near-miss hints. Does not duplicate the Week 9 dashboard | W6-1 |
| ~~W6-4~~ | `user_preferences` and the in-app reduced-motion setting (**done**, §5) | Table (V14; V11 is email verification, V12 the Academy, V13 the legal acceptance), read and update of the signed-in user's preferences, a System / On / Off setting used by `usePrefersReducedMotion` | — |
| ~~W6-5~~ | Sound effects (**done**, §6) | Off by default; the same weight for wins and losses; Web Audio API (no audio files, no dependency); stored in `user_preferences`; no CSP change | W6-4 |
| W6-6 | Complete game scenarios and Week 6 verification | Playwright for history, statistics and preferences; all checks; documentation | W6-1 to W6-5 |

**Next task:** W6-2 (the round history screen), then W6-3. Each starts with a short technical plan.

**Migrations:** V10 (on `main`), V11 (email verification), V12 (Academy), V13 (legal acceptance) and V14 (`user_preferences`) join the postponed
cloud rollout. Precondition P3 of [`roulette-rollout.md`](../../infrastructure/roulette-rollout.md)
(exactly V8 and V9) must be updated before that rollout runs.

## 6. W6-5 record: sound effects (2026-12-14)

Not deployed; V15 is applied only to Testcontainers databases.

| Layer | Change |
|---|---|
| Database | `V15__add_sound_preference.sql`: `user_preferences.sound_enabled BOOLEAN NOT NULL DEFAULT FALSE` (existing rows and users without a row: off) |
| API (0.12.0) | `UserPreferences.soundEnabled` (required in `PUT`, which replaces all preferences); no new operation |
| Frontend | `resultSound.ts`: one 0.25 s, quiet 660 Hz sine tone through a gain envelope (Web Audio API, no file, no dependency, no CSP change; nothing without Web Audio). `useResultSound` plays it once for each newly shown roulette result, whether won or lost, only when switched on. "Sound effects" checkbox in the profile's Display card (EN/BG) |

Tests: `UserPreferencesIT` (sound default, stored, required), `MigrationCompatibilityIT` (V15 step), contract
tests; Vitest (the checkbox saves both settings, one sound per new result for wins and losses, silent by
default, the tone and its envelope, no Web Audio).

## 5. W6-4 record: user preferences (2026-12-13)

Not deployed; V14 is applied only to Testcontainers databases.

| Layer | Change |
|---|---|
| Database | `V14__create_user_preferences.sql`: `user_preferences` (`user_id` PK, FK → `users` `ON DELETE CASCADE`, `reduced_motion` `SYSTEM`/`ON`/`OFF`, default `SYSTEM`, `updated_at`). A row is created at the first change; no row means the defaults |
| API (0.11.0) | `GET /api/v1/users/me/preferences` → `UserPreferences` (`{reducedMotion}`); `PUT` (CSRF) replaces it. Every signed-in user, also before the legal acceptance (`/users/me/**`) |
| Backend | `UserPreferencesRepository` (one atomic upsert), `UserPreferencesService`, `UserProfileController`; the account deletion also deletes the row |
| Frontend | `PreferencesProvider` loads the setting once per signed-in user (`SYSTEM` for visitors and after sign-out); `usePrefersReducedMotion`: `ON`/`OFF` win, `SYSTEM` follows the operating system; `<html data-reduced-motion>` extends the global CSS rule; "Display → Reduce motion" on the profile page saves at once (EN/BG) |

Tests: `UserPreferencesIT` (defaults, stored value, own row only, validation, CSRF, administrators and players
before the legal acceptance), contract runtime checks, `MigrationCompatibilityIT` (V14 step), the deletion
test, Vitest (profile setting, failed save, the four SYSTEM/ON/OFF cases of the hook). W6-5 (sound) adds its
column to the same table.

## 4. W6-1 record: round history backend (2026-12-03)

Approved technical plan, implemented directly on `main`, design first. Not deployed; V10 is applied only
to local and Testcontainers databases.

**API** (contract 0.6.0, [api.md](../api.md#roulette-history-get-apiv1gamesroulettehistory)):
`GET /api/v1/games/roulette/history?limit=1–100 (default 20)&cursor=…` → `RouletteRoundPage`
(`items`: `RouletteSpinResult`, newest first; `nextCursor`, `null` on the last page). Players only
(`401` anonymous, `403` administrator); the player comes from the session alone.

**Implementation:**

| Layer | Change |
|---|---|
| Contract | `openapi.yaml` 0.6.0: `listRouletteRounds`, `RouletteRoundPage` |
| Database | `V10__index_roulette_rounds_history.sql`: `ix_roulette_rounds_user_id_stake_transaction_id (user_id, stake_transaction_id DESC)` ([database.md](../database.md#round-history-index-v10)) |
| Repository | `RouletteRoundRepository`: two keyset queries ordered by `stake_transaction_id`; `@BatchSize(100)` on `RouletteRound.bets` |
| Service | `RouletteService.listRounds` (read-only transaction, no wallet call); `RoundCursor` (same format and errors as the wallet's cursor); model `RoundHistoryPage` |
| Controller and DTO | `RouletteController` `GET /history`; `RouletteRoundPage` |
| Read-only scripts | `verify-migrations.sql` recognises V10; `verify-roulette.sql` valid at V9 and V10 (comments only) |

**Clarifications checked:**

- **Historical values, not the current balance:** each item is mapped from the stored round exactly like
  the spin result. `RouletteHistoryIT` plays three rounds (balances 1330, 1280, 1445) and finds each
  item's `balance` equal to its round's, while the current balance is 1445.
- **Cursor = position:** `RoundCursor` accepts any well-formed value; it is not signed or tied to a
  player. Tested: another player's cursor and a hand-built `v1:<Long.MAX_VALUE>` page only through the
  caller's own rounds.
- **Malformed cursors like the wallet:** `RoundCursorTest` uses the same 17 malformed values as
  `TransactionCursorTest`. `RouletteHistoryIT` sends 4 malformed cursors and 3 bad limits to both
  endpoints and finds the same status, `title`, `code`, `detail` and `errors`.
- **No N+1, measured:** Hibernate statistics (`getPrepareStatementCount`) in `RoundHistoryQueryIT`: 2
  statements for pages of 1, 20 and 100 rounds and for a following page, 1 for an empty history. The SQL
  log showed the two statements: the rounds query, and `select … from roulette_bets … where round_id = any (?)
  order by id`.
- **V10 with EXPLAIN, nothing forced:** see [database.md](../database.md#round-history-index-v10). With 200
  players × 100 interleaved rounds (20,030 rounds), the first page, a following page and a player with
  only old rounds use `Index Scan using ix_roulette_rounds_user_id_stake_transaction_id` (no sort, no
  filter); the bets of a page use `uq_roulette_bets_selection`. A diagnostic run (not kept as a test)
  showed that with only 20 players whose rounds are dense among the newest, the planner prefers a cheap
  backward scan of `uq_roulette_rounds_stake_entry` with a filter (11 buffers); 1,000 players × 20 rounds
  use V10 through a bitmap scan and a sort of the player's 20 rows.
- **Semantic, not byte-for-byte, equality:** `RouletteHistoryIT` compares the field names and every field
  by value (UUID, numbers, `Instant`, the bets array).
- **Unchanged:** security rules, the wallet, the spin, idempotency (a replay adds no round). The guard tests
  that list game handlers and repository methods were updated to include the two read-only additions.

**Verification (2026-12-03, before the commit):**

| Check | Result |
|---|---|
| `./mvnw -o verify` | **BUILD SUCCESS**: 490 unit and slice tests (2 skipped by design), 308 integration tests (PostgreSQL 17 and 18 via Testcontainers), all JaCoCo checks met; `game.service` and `game.model` 100 % lines and branches |
| New tests | `RoundCursorTest` 4, `RouletteServiceTest` +6 (14), `RouletteHistoryControllerTest` 9, `RouletteHistoryIT` 6, `RoundHistoryQueryIT` 3, `MigrationCompatibilityIT` V10 test and V10 step of the read-only check (22 per PostgreSQL version), `OpenApiContractTest` +3 (40), `OpenApiContractIT` history check (16) |
| Contract and architecture | `OpenApiContractTest`, `OpenApiContractIT` (implementation = contract), `AccessRulesContractIT`, `ArchitectureRulesTest`, `ModuleArchitectureTest`: green |
| Frontend (compatibility) | `npm run lint`, `typecheck`, `test` (**726/726**, 57 files), `build`: green; no frontend file changed |
| Local Docker PostgreSQL | The W6-1 jar on port 8092: Flyway applied V10 in 58 ms; `schemaVersion` 10; anonymous history `401 AUTHENTICATION_REQUIRED`; the index is present. The local database is small (5 rounds, 1 player), so the plan check relies on the Testcontainers data |
| Cloud | Nothing: no Neon, Render or Vercel action |

The first full run had 5 failures in 4 existing tests that pin the schema version or list the game
handlers, repository methods and migrations (`CasinoSimulatorApplicationIT`, `RouletteSpinIT`,
`RouletteRoundRepositoryIT`, `ProductionArtifactIT`). Each was updated for V10 and the two read-only
additions; the second run passed. A first draft of the plan test, which expected V10 for 20 players with
1,000 rounds each, failed because the planner rightly chose another index for that shape; the test now uses
representative data and asserts nothing the planner may legitimately choose otherwise.

**Limitations:**
- No screen yet (W6-2); no statistics (W6-3).
- Not deployed; V10 joins the postponed cloud rollout (P3 of `roulette-rollout.md` to be updated first).
- The plan check covers PostgreSQL 17 with synthetic data; plans depend on real data shapes and statistics.
- The cursor is unsigned by design (a position, as in the wallet history).
