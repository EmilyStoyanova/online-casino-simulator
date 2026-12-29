# Blackjack: analysis and implementation plan

- **Status:** decisions approved by the owner on 2026-12-29. Phase 1 (documentation) is approved
  ([record](#10-phase-1-record-2026-12-29)). Implemented on the branch `feature/blackjack`
  ([record](#11-implementation-record-2026-12-29)); not merged or deployed.
- **Goal:** a second server-authoritative game, virtual coins only, on the existing architecture.
- **Scope change:** the implementation plan v1.1 and [user-scenarios.md](../user-scenarios.md) list other casino
  games as post-MVP. The owner moved Blackjack forward on 2026-12-29. W6-2 (roulette history screen), W6-3
  (statistics) and W6-6 of [Week 6](week-06.md) stay open.
- **Cloud:** nothing here touches Neon, Render or Vercel.

## 1. Approved decisions (2026-12-29)

| # | Decision | Approved | Why, and the alternative |
|---|---|---|---|
| D1 | Decks | **6 decks, newly shuffled for every round** | The usual shoe size. Counting cards across rounds is impossible. One deck would lower the calculated house edge (§3.3) |
| D2 | Bets | **10–500 coins, multiples of 10** | 3:2 is always a whole number (10 → 15), so there is no rounding rule. After Double Down a round costs at most 1,000 coins, the current maximum of one roulette bet. The chips 10, 100 and 500 already exist |
| D3 | Idempotency of actions | **`step` in the body instead of an `Idempotency-Key`** | `(roundId, step)` identifies an action. A retry, a double click or a second tab can never draw two cards; a new random key per click would not stop that. Combining both was evaluated and adds no protection ([ADR-0010](../decisions/0010-multi-step-game-rounds.md)). Starting a round keeps the `Idempotency-Key` header, like roulette |
| D4 | Abandoned rounds | **Stay open without a time limit; one open round per player** | The stake is already debited and the player finds the round again after a refresh, a new sign-in or a restart. No scheduler and no automatic loss |
| D5 | Legal texts | **Add Blackjack data to the Privacy Policy and raise its version** | The policy lists roulette rounds explicitly. Raising the version makes every player accept again. The alternative is to update the text without a new version |

## 2. Repository analysis

### 2.1 What exists

| Area | Finding |
|---|---|
| Backend | Java 21, Spring Boot 4.1, modular monolith; the module `game` holds roulette. ArchUnit rules enforce module and layer boundaries (R1–R17) |
| Roulette | `RouletteService.spin`: one transaction that locks the wallet, looks up the request, debits, draws, credits and stores the round. Rounds are append-only, because a spin is final at once |
| Wallet | `WalletService.lockWallet`, `debit`, `credit`; append-only ledger; unique operation key per wallet; 5 s lock timeout (`503`) |
| Security | Server-side sessions, CSRF token, `/api/v1/games/**` only for `PLAYER`, legal acceptance checked for player features |
| Contract | `openapi.yaml` 0.13.0, written first; contract tests compare it with the running application, and a frontend test compares the mirrored constants |
| Database | Flyway V1–V16; the next free version is **V17** |
| Frontend | React 19, Tailwind 4 tokens, typed EN/BG messages, lazy player pages. The lobby already has a Blackjack **preview card** (`CardsArt`, `bg-theme-blackjack`) |
| CI | Backend `./mvnw verify` (Testcontainers) and frontend lint, type check, Vitest, build. **Playwright is not part of CI** and runs locally |

### 2.2 Reused without duplication

- **Backend:** `WalletService`, `IdempotencyKeyReusedException`, `RoundCursor`, `StrictJson`,
  `CanonicalUuidParameters`, `ApiException`/`ProblemCode`, the injected `Clock`, the existing security rule.
- **Tests:** `Concurrency`, `WalletTestData`, `TestDatabase`, `ReadOnlyScripts`, `TestAccounts`, the contract
  harness, the Playwright stack.
- **Frontend:** `BalanceCard`, `useWallet`, `GameCard`, `CardsArt`, `ChipGraphic`, `ModalDialog`, `PageHeader`,
  `Pill`, button, card and focus styles, `newIdempotencyKey`, `useResultSound`, `usePrefersReducedMotion`.

### 2.3 What roulette does not solve

1. **A round has several requests.** Its state must be stored between them, so the row changes until it is settled.
2. **The server holds secrets** while the player decides: the hole card and the rest of the shoe.
3. **A second debit in the same round** (Double Down).

### 2.4 Schema versions

| Where | Version | Source |
|---|---|---|
| `main` (`e81bcfa`) | V16, API 0.13.0 | repository |
| Public deployment (Render, Neon `staging`) | V16, API 0.13.0 | public read-only requests, 2026-12-29 |
| Local Docker database | V11 | read-only query, 2026-12-29 |

The next migration is **V17**. The documentation named V11 as the deployed version; this is corrected.

## 3. Game rules

### 3.1 Rules of the first release

| Rule | Value |
|---|---|
| Players | One player against an automated dealer |
| Card values | 2–10 at face value; J, Q, K = 10; ace = 11, or 1 when 11 would bust the hand |
| Deal | Player, dealer (face up), player, dealer (face down) |
| Naturals | Checked right after the deal. Player only: 3:2. Both: push. Dealer only: loss. The round then ends without any action, so nobody can double against a dealer natural |
| Hit | One card. More than 21 is a bust. Exactly 21 stands automatically |
| Stand | The dealer plays |
| Double Down | Only as the first action; the added stake equals the bet; exactly one card, then the dealer plays |
| Dealer | Draws to 16, stands on every 17 including soft 17. Draws no card after a player bust |

### 3.2 Outcomes and payouts

`payout` is the total returned, including the stake, as in roulette.

| Outcome | Payout | Bet 10 | Bet 10, doubled |
|---|---|---|---|
| `BLACKJACK` | bet × 5 / 2 | 25 | not possible |
| `WIN` | total stake × 2 | 20 | 40 |
| `PUSH` | total stake | 10 | 20 |
| `LOSS`, `BUST` | 0 | 0 | 0 |

### 3.3 House edge (calculated, confirmed with the game engine)

Calculated for exactly these rules (no split) with optimal play for the cards in the player's own round. Method,
assumptions, script and a simulation as a cross-check:
[blackjack-house-edge.md](../analysis/blackjack-house-edge.md).

| Decks | Average net result per initial bet | Average total stake per initial bet |
|---|---|---|
| 1 | −0.33 % | 1.107 |
| 2 | −0.73 % | 1.100 |
| **6** | **−0.97 %** | **1.096** |
| 8 | −1.00 % | 1.096 |

The real engine gave −0.99 % (standard error 0.04 %) over 8 million rounds, so the interface shows "about 1 % **with
optimal play**; other decisions cost more".

### 3.4 Deferred

Split, Insurance, Surrender, Double Down after more than two cards, strategy hints, card sounds, statistics,
configurable limits, play limits and breaks (planned for all games together, as for roulette).

## 4. Architecture

### 4.1 State machine

```
              (no round)
                  │ start: debit, shuffle, deal
        ┌─────────┴──────────┐
   T2 natural           T1 no natural
        │                    ▼
        │              PLAYER_TURN ◄─┐
        │                │   │       │ T3 HIT, below 21
        │                │   └───────┘
        │  T4–T8         │
        ▼                ▼
             SETTLED (final)
```

| # | From | Trigger and condition | To | Possible outcomes | Ledger entries |
|---|---|---|---|---|---|
| T1 | no open round | Start; nobody has a natural | `PLAYER_TURN` | none yet | stake |
| T2 | no open round | Start; player or dealer has a natural | `SETTLED` | `BLACKJACK`, `PUSH`, `LOSS` | stake, payout if positive |
| T3 | `PLAYER_TURN` | `HIT`, total below 21 | `PLAYER_TURN` | none yet | none |
| T4 | `PLAYER_TURN` | `HIT`, total exactly 21; dealer plays | `SETTLED` | `WIN`, `PUSH` | payout |
| T5 | `PLAYER_TURN` | `HIT`, total above 21 | `SETTLED` | `BUST` | none |
| T6 | `PLAYER_TURN` | `STAND`; dealer plays | `SETTLED` | `WIN`, `PUSH`, `LOSS` | payout if positive |
| T7 | `PLAYER_TURN`, step 0 | `DOUBLE_DOWN`, total up to 21; dealer plays | `SETTLED` | `WIN`, `PUSH`, `LOSS` | second stake, payout if positive |
| T8 | `PLAYER_TURN`, step 0 | `DOUBLE_DOWN`, total above 21 | `SETTLED` | `BUST` | second stake |

**Permitted actions:** in `PLAYER_TURN` at step 0 `HIT`, `STAND`, `DOUBLE_DOWN`; at later steps `HIT`, `STAND`; in
`SETTLED` none. There is no other transition: no cancel, no expiry, no way out of `SETTLED`.

**Invariants**

| # | Always true | Enforced by |
|---|---|---|
| I1 | A player has at most one open round | Partial unique index; check under the wallet lock |
| I2 | Shoe, bet, player and request of a round never change | Trigger |
| I3 | Every change of a round adds exactly one action | Trigger |
| I4 | A settled round never changes; no round is deleted | Trigger |
| I5 | The total stake is the bet, or twice the bet after Double Down | `CHECK` |
| I6 | The payout follows from outcome and stake (§3.2) | `CHECK` |
| I7 | A round has one stake entry, one more only after Double Down, and one payout entry only for a positive payout | `CHECK`, unique entry ids, ledger keys |
| I8 | Those entries belong to the player's wallet with matching type, amount and reference | Service; `verify-blackjack.sql` |
| I9 | The stored outcome equals the one calculated from shoe and actions | Service; recalculated in the integrity test |
| I10 | A response for an open round contains no hole card and no shoe | Separate DTOs; test on the raw JSON |

### 4.2 Stored state

A round is fully determined by its shoe and the player's actions. Only these inputs are stored:

- `shoe`: the shuffled 312 cards, fixed at the start;
- `actions`: one letter per action, for example `HHS`. Its length is the current `step`.

The hands, totals and allowed actions are calculated by the pure class `BlackjackRound` in `game.model`. The
outcome, payout and ledger entry ids are stored when the round is settled.

| Alternative | Why not |
|---|---|
| Separate tables for hands, cards and actions | More tables and writes, and stored hands could contradict the shoe |
| State in the HTTP session or in memory | Lost with the session or a restart, and not in the wallet transaction |
| Drawing each card when needed | Equally fair, but the result could not be reproduced from a shoe fixed before the player acts |

Trade-off: a later rule change would alter how old rounds are calculated, so it must add a rules version column.
ADR-0010 records this.

### 4.3 Transactions, concurrency and retries

**Boundaries.** Every `POST` is one database transaction. It locks the player's wallet **first**, then reads the
round. All balance-changing requests of one player therefore run one after the other, in the same lock order as
roulette, and always see the latest committed state. Round, ledger and balance commit together; any error rolls
all of them back. Reads take no lock.

**Start** (first match wins)

| # | Situation, after the wallet lock | Answer |
|---|---|---|
| 1 | The key belongs to an earlier round, same bet | `200` with that round in its current state; nothing changes, also if another round is open now |
| 2 | The key belongs to an earlier round, other bet | `409 IDEMPOTENCY_KEY_REUSED` |
| 3 | Another round is open | `409 BLACKJACK_ROUND_ACTIVE`; the key is not used up |
| 4 | Not enough coins | `409 INSUFFICIENT_FUNDS`; the key is not used up |
| 5 | Otherwise | T1 or T2 |

**Action** (first match wins; *n* is the number of stored actions)

| # | Situation, after the wallet lock | Answer |
|---|---|---|
| 1 | No such round for this player | `404 NOT_FOUND` |
| 2 | `step` < *n*, the same action is stored at that step | `200` with the current round; nothing changes |
| 3 | `step` < *n*, another action is stored there | `409 CONCURRENT_MODIFICATION` |
| 4 | `step` > *n* | `409 CONCURRENT_MODIFICATION` |
| 5 | `step` = *n*, the round is settled, or Double Down after step 0 | `409 BLACKJACK_ACTION_NOT_ALLOWED` |
| 6 | Double Down without enough coins | `409 INSUFFICIENT_FUNDS`; the round stays open |
| 7 | Otherwise | One of T3–T8 |

**What happens in practice**

| Situation | Result |
|---|---|
| Double click or automatic retry | Both requests carry the same `step`: one card; both answers show it |
| Two tabs, both Hit on the same hand | One card; both tabs show the same round |
| Two tabs, Hit and Stand on the same hand | The first is played. The second gets `409`, reads the round by its id and shows it; nothing is repeated automatically |
| Late duplicate after further actions | No effect; the current round is returned |
| Two starts with different keys | One round; the other gets `409 BLACKJACK_ROUND_ACTIVE` and loads the open round |
| Answer to an action lost | Repeat the same action and step, or read the round by its id. Both return a settled round too |
| Answer to a start lost, page still open | Repeat with the same key |
| Answer to a start lost, page reloaded | The open round is loaded. If a natural settled it at once, it is the newest entry of the history |
| Reload before the server has finished the start | The page may first show no round. The next start then gets `409 BLACKJACK_ROUND_ACTIVE` and loads it |
| Session ended (`401`) | This request changed nothing. After signing in the player continues the open round |
| `503` (wallet busy) | Nothing changed; the same request can be repeated |
| `500` or no answer | Unknown result; the client reads the round before it offers anything else |

**Protection in depth against duplicate cards, debits and payouts:** the wallet lock and `step`; the trigger, which
refuses a second identical write; the ledger keys `blackjack-round:<id>:stake`, `:double` and `:payout`, unique per
wallet; unique ledger entry ids in the round.

### 4.4 Hidden cards

- During `PLAYER_TURN` the response contains the dealer's first card, its value and `holeCardHidden: true`.
- The shoe and the hole card never appear in a DTO, log, exception or `toString`. The shoe is never sent, also not
  after the round.
- A round of another player and an unknown round give the same `404`.
- Someone with direct database access can read an open shoe. This is accepted, as for all other game data.

### 4.5 Edge cases

| Case | Behaviour |
|---|---|
| Not enough coins for Double Down | `409 INSUFFICIENT_FUNDS`; the round stays open; Hit and Stand still work |
| Roulette during an open round | Allowed; both games use the same wallet lock |
| Free balance restore during an open round | Allowed. The wallet cannot ask the game module (dependency cycle, R2). The effect is limited to one restore a day |
| Account deleted with an open round | The round stays open and the coins stay debited, like the rest of the retained history |
| Payout above the balance limit (2^53 − 1) | `409 BALANCE_LIMIT_EXCEEDED`; everything rolls back and the round stays open |
| Older backend build after Blackjack was played | It cannot read the new ledger types in the wallet history. The rollout notes must say so |

### 4.6 Database: `V17__create_blackjack_rounds.sql`

- Ledger types `BLACKJACK_STAKE` (debit, also for Double Down) and `BLACKJACK_PAYOUT` (credit), added to the two
  existing constraints as in V8, V12 and V16. No row changes.
- Table `blackjack_rounds`:

| Column | Notes |
|---|---|
| `id`, `user_id`, `request_id` | Unique `(user_id, request_id)`; user `ON DELETE RESTRICT` |
| `status` | `PLAYER_TURN` or `SETTLED` |
| `bet`, `total_stake`, `total_payout`, `balance_after` | `BIGINT`; the payout is `NULL` while the round is open |
| `shoe`, `actions` | 624 characters; pattern `^(H*S?\|D)$` |
| `outcome` | `NULL` while the round is open |
| `stake_`, `double_`, `payout_transaction_id` | Foreign keys to the ledger, each unique |
| `created_at`, `settled_at` | |

- **Checks:** I5–I7; positive even bet; outcome, payout and `settled_at` are set exactly when the round is settled;
  `BLACKJACK` only without actions.
- **One open round per player (I1):**

  ```sql
  CREATE UNIQUE INDEX uq_blackjack_rounds_open
      ON blackjack_rounds (user_id) WHERE status = 'PLAYER_TURN';
  ```

  Settled rounds are not in the index, so a player can have any number of them. A second concurrent insert waits
  for the first transaction and then fails, even without the wallet lock.
- **History index** `(user_id, stake_transaction_id DESC)`, as in V10.
- **Trigger:** I2–I4.
- PostgreSQL limits a repetition count in a pattern to 255, so the shoe is checked by its length (624) and by a
  pattern for valid cards. That each card occurs six times is checked by the application.
- The limits 10–500 and the step of 10 stay in the API, so changing them needs no migration.

## 5. REST API (contract 0.14.0)

All operations need a `PLAYER` session. `POST` also needs the CSRF token. Responses are `no-store`.

| Operation | Request | `200` response |
|---|---|---|
| `POST /api/v1/games/blackjack/rounds` | `Idempotency-Key`; `{"bet": 50}` | `BlackjackRound`, possibly already settled |
| `GET /api/v1/games/blackjack/rounds/active` | none | `{"round": BlackjackRound or null}` |
| `GET /api/v1/games/blackjack/rounds/{roundId}` | none | `BlackjackRound`, open or settled; only the player's own |
| `POST /api/v1/games/blackjack/rounds/{roundId}/actions` | `{"action": "HIT", "step": 0}` | `BlackjackRound` |
| `GET /api/v1/games/blackjack/history` | `limit` 1–100 (20), `cursor` | `BlackjackRoundPage`: settled rounds, newest first |

"No open round" is a normal answer with `null`, because the frontend reads `404` as "this server does not have
the game".

```json
{
  "roundId": "6f1c2a0e-8b3d-4c55-9a7e-2f0d5b1e9c41",
  "status": "PLAYER_TURN",
  "step": 1,
  "bet": 50,
  "totalStake": 50,
  "playerHand": { "cards": [{ "rank": "ACE", "suit": "SPADES" }, { "rank": "FIVE", "suit": "HEARTS" }, { "rank": "TWO", "suit": "CLUBS" }], "total": 18, "soft": true },
  "dealerHand": { "cards": [{ "rank": "TEN", "suit": "DIAMONDS" }], "total": 10, "soft": false },
  "holeCardHidden": true,
  "allowedActions": ["HIT", "STAND"],
  "outcome": null,
  "totalPayout": null,
  "balance": 950,
  "createdAt": "2026-12-29T10:15:30.123456Z",
  "settledAt": null
}
```

- `balance` is the balance after the round's latest ledger entry. It is not the live balance; the client then
  reads the wallet, as after a spin.
- `allowedActions` follows the rules only. The balance for Double Down is checked when it is requested.
- Repeating a start with the same key and bet returns the **current** state of that round. Roulette returns its
  original result, which is the same thing there because a spin never changes.

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Bet outside 10–500 or not a multiple of 10; negative `step`; bad `limit` or `cursor` |
| 400 | `MALFORMED_REQUEST` | Missing or invalid key or round id; unknown action; `10.0`, `"10"` |
| 401, 403 | existing codes | No session; administrator; CSRF; legal documents not accepted |
| 404 | `NOT_FOUND` | Unknown round, or a round of another player |
| 409 | `BLACKJACK_ROUND_ACTIVE` (**new**) | Start while another round is open |
| 409 | `BLACKJACK_ACTION_NOT_ALLOWED` (**new**) | New action on a settled round; Double Down after the first action |
| 409 | `CONCURRENT_MODIFICATION` | `step` does not match |
| 409 | `INSUFFICIENT_FUNDS`, `IDEMPOTENCY_KEY_REUSED`, `BALANCE_LIMIT_EXCEEDED` | As for roulette |
| 503 | `SERVICE_UNAVAILABLE` | Wallet lock timeout; safe to repeat |

## 6. Frontend

- **Page `/blackjack`:** title, "about 1 % house edge with optimal play" and a rules dialog; the table (felt from
  the existing tokens, dealer on top, player below); balance and controls beside it; the player's settled rounds
  below.
- **Cards:** original inline SVG in one component, with large corner indices. No image files, no new
  dependency, no Three.js.
- **Betting:** chips 10, 100 and 500 add to the bet; "Clear"; "Deal" starts the round.
- **Actions:** Hit, Stand and Double Down as normal buttons, shown from `allowedActions` and locked while a
  request runs. Double Down shows its extra cost.
- **Result:** text, stake, payout and net result with the same visual weight for wins and losses, as in roulette.
  No "play again" prompt; the player returns to betting.
- **Lost answers:** the page reads the open round again, which shows the true state. An unconfirmed start offers
  "Try again" with the same key. Nothing is sent automatically. No browser storage is needed: after a
  reload the server shows the open round or the history (§4.3).
- **Animation:** CSS transform and opacity for dealing and turning the hole card. The global reduced-motion rule
  shortens durations but **not delays**, so delays between cards must be left out when motion is reduced.
- **Sound:** the existing result tone through `useResultSound`, off by default.
- **Accessibility:** cards have text names, totals are visible text, changes are announced once in a status region,
  and focus moves to the result.
- **Navigation:** five items do not fit in one row at 320 px in Bulgarian. Below `sm` the menu becomes three
  columns in two rows, and the space reserved while the session loads must match.

## 7. Testing strategy

| Level | Coverage |
|---|---|
| Rules (unit) | Hand values with several aces, soft and hard 17, naturals, every outcome and payout, allowed actions, invalid shoe |
| Shuffling | 312 cards with every card six times, `SecureRandom` only (ArchUnit R16), opt-in statistics and house-edge tests |
| Service (unit) | Order of steps, replay, wrong `step`, Double Down without coins, natural at the start |
| Controller, contract | Validation, strict JSON, error codes, implementation equals `openapi.yaml`, access rules |
| PostgreSQL (Testcontainers) | V16 → V17 with existing data, checks, trigger, one open round, history order; an open round continues in a new application context |
| Hidden cards | Raw JSON of every open state has no hole card and no shoe |
| Ledger | Seeded sequence of rounds, retries and failures, checked after each step with a new read-only `verify-blackjack.sql` |
| Retries | Every row of the three tables in §4.3, including late duplicates and reading a settled round after a lost answer |
| Concurrency | Parallel starts with the same and with different keys; parallel identical and different actions; parallel Double Down; Blackjack and roulette on one wallet |
| Security | Anonymous, administrator, no CSRF token, another player's round |
| Frontend (Vitest) | Cards, betting limits, actions, lost answers, resume, errors, reduced motion, sound, both languages |
| End to end (Playwright) | Full round checked against the database; reload during a round; lost answer; Bulgarian at 320 px. The cards are really random, so every test also accepts an immediate natural |
| Regression | All existing roulette, wallet and academy tests. Only the lists that name all migrations, handlers and ledger types are extended |

## 8. Phases

Each phase ends with green checks and a report. Commits are local and only after approval; pushing needs its own
approval. Backend commands run in `backend/`, frontend commands in `frontend/`. In Git Bash:

```bash
export JAVA_HOME="$HOME/.jdks/jdk-21.0.12.1+1"
```

### Phase 1: requirements and architecture (complexity: small) — done

- **Tasks:** approve D1–D5; separate and correct the pending documentation changes; write ADR-0010; update
  `user-scenarios.md`; make the house edge reproducible; test the database design.
- **Accepted when:** the decisions are recorded and the two groups of changes can be committed separately.
- **Files:** new `docs/decisions/0010-multi-step-game-rounds.md`, `docs/analysis/blackjack-house-edge.md` and `.mjs`; changed `docs/decisions/README.md`,
  `docs/user-scenarios.md`, this plan.
- **Technical decision:** one ADR for stored multi-step rounds and `step`; roulette's design stays as it is.
- **Depends on:** the owner's answers. **Risk:** scope growth; §3.4 is the limit.
- **Verify:** `git status`, `git diff --check`

### Phase 2: contract and database (complexity: medium)

- **Tasks:** `openapi.yaml` 0.14.0; V17; ledger types in the three wallet enums and the two mappings; frontend label
  and mirrored constants for the new types; read-only scripts.
- **Accepted when:** V16 → V17 keeps all rows; every check and trigger has a test that violates it; the
  contract is valid.
- **Files:** new `V17__create_blackjack_rounds.sql`, `infrastructure/neon/verify-blackjack.sql`; changed
  `openapi.yaml`, `WalletTransactionType`, `TransactionType`, `WalletEntryType`, `WalletService`, `ProblemCode`,
  `verify-migrations.sql`, `verify-roulette.sql` (comment), `TestDatabase`, the tests that name V16,
  `types/wallet.ts`, `types/problem.ts`, `walletFormat.ts`, EN/BG messages.
- **Technical decision:** one migration for types and table, as in V12.
- **Depends on:** phase 1. **Risks:** the contract tests compare both directions, so the tests for
  implemented operations pass only after phase 4 and **phases 2–4 are pushed together**; a `CHECK` passes on
  `NULL`, so every branch tests `IS NOT NULL` first.
- **Verify:** `./mvnw verify -Dtest=OpenApiContractTest,WalletModelTest -Dit.test='Migration*IT' -Djacoco.haltOnFailure=false`

### Phase 3: game engine (complexity: medium)

- **Tasks:** cards, hands, rules and the round state machine as plain Java; the shuffler; unit, statistics and
  house-edge tests.
- **Accepted when:** every rule in §3 has a test; `game.model` has no Spring or JPA import (R17); the
  house-edge test with the real engine agrees with §3.3, or the figure is corrected.
- **Files:** new in `game/model`: `Card`, `CardRank`, `CardSuit`, `BlackjackHand`, `BlackjackAction`,
  `BlackjackOutcome`, `BlackjackRound`; in `game/service`: `CardShuffler`, `SecureRandomCardShuffler`; tests.
- **Technical decision:** an immutable class calculated from shoe and actions; the shuffler is an interface, so
  tests use a fixed shoe without any production switch.
- **Depends on:** D1, D2. **Risk:** mistakes with aces; covered by table tests.
- **Verify:** `./mvnw test -Dtest='Blackjack*Test,*CardShuffler*Test,ModuleArchitectureTest'`

### Phase 4: backend services and wallet (complexity: high)

- **Tasks:** entity, repository, service, DTOs, controller, exceptions, history; integration, concurrency and
  ledger tests.
- **Accepted when:** all of §4.3–4.5 is tested on PostgreSQL; `verify-blackjack.sql` reports no violations after
  every concurrency test; the contract tests pass; `game.service` meets the existing coverage limits (80 % lines,
  70 % branches).
- **Files:** new `BlackjackRoundEntity`, `BlackjackRoundRepository`, `BlackjackService`, `BlackjackController`, five
  DTOs, `game/exception` with three exceptions, tests; changed `game/package-info.java` and the tests that list
  handlers and UUID parameters.
- **Technical decision:** a separate service next to `RouletteService`, without a shared "game framework". Two games
  share the wallet and the cursor, not the flow.
- **Depends on:** phases 2 and 3. **Risks:** a leaked hole card; races between tabs; a double payout.
- **Verify:** `./mvnw verify`

### Phase 5: frontend (complexity: high)

- **Tasks:** API client and types; state hook; table, cards, controls, result, rules and history; route,
  navigation and lobby card; EN/BG; legal text (D5).
- **Accepted when:** a round works with keyboard only; a reload continues it; reduced motion and sound settings are
  respected; no horizontal scrolling from 320 px; colour pairs pass the contrast test; no new dependency.
- **Files:** new `pages/BlackjackPage.tsx`, `features/blackjack/*`, `services/blackjackApi.ts`,
  `types/blackjack.ts` with tests; changed `App.tsx`, `playerPages.ts`, `MainNav.tsx`, `HomePage.tsx`,
  messages, `types/contract.test.ts`, `privacyPolicy.ts`, `application.yml` (privacy version).
- **Technical decision:** no refactoring of `useSpin`; its stored retry record is specific to roulette.
- **Depends on:** the phase 4 API. **Risks:** the taller mobile menu can shift the page while loading; delays
  with reduced motion.
- **Verify:** `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`

### Phase 6: end-to-end tests and integration (complexity: medium)

- **Tasks:** `e2e/blackjack.spec.ts`; the full existing suite; code and security review of the changes.
- **Accepted when:** all backend, frontend and Playwright tests pass; review findings are fixed or recorded.
- **Files:** new `frontend/e2e/blackjack.spec.ts`; changed e2e tests only where the lobby or menu changed.
- **Technical decision:** real random cards instead of a test switch in production code.
- **Depends on:** phases 4 and 5. **Risks:** tests that assume a certain hand; Playwright is not in CI, so its local
  result must be recorded.
- **Verify:** `./mvnw -DskipTests package`, then `npm run test:e2e`

### Phase 7: documentation and final verification (complexity: small)

- **Tasks:** update the documents; record the test results in this plan; add rollout notes without running them.
- **Accepted when:** the documents match the code, all checks passed on the final tree, and nothing is pushed or
  deployed.
- **Files:** changed `README.md`, `docs/api.md`, `docs/architecture.md`, `docs/database.md`,
  `docs/user-scenarios.md`, `infrastructure/README.md`, this plan.
- **Technical decision:** results are recorded here, with no separate report.
- **Depends on:** phase 6. **Risk:** documentation that claims more than was tested; only observed results are
  recorded.
- **Verify:** `./mvnw verify`; `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`; `git diff --check`

## 9. Main risks

| Risk | Protection |
|---|---|
| Hole card or shoe reaches the browser | Separate DTOs, no `toString` with cards, a test on the raw JSON |
| Double debit or payout | §4.3, concurrency tests, `verify-blackjack.sql` |
| Roulette or wallet regression | No change to `RouletteService`; the wallet only gets new types; full test suites |
| V17 reaches the cloud by accident: the deployed schema is already at V16, so any deployment of `main` with V17 applies it | Before a push, the owner confirms that Render Auto-Deploy is off; the rollout needs its own approval |
| Growing scope | §3.4 lists what is deferred |

## 10. Phase 1 record (2026-12-29)

- **Decisions:** D1–D5 approved. `step` plus `Idempotency-Key` was evaluated and not adopted
  ([ADR-0010](../decisions/0010-multi-step-game-rounds.md)). Added because of the review: reading a round by its id.
- **House edge:** script, method and results are in the repository; not verified with the engine.
- **Database design:** a draft of V17 was applied after the real V1–V16 on throwaway PostgreSQL 17.11 and 18.6
  containers, with the same result on both:
  - 19 single statements behaved as intended: 12 were refused by the expected constraint or trigger, 7 accepted;
  - two concurrent inserts of an open round without the wallet lock left **one** open round; the second failed on
    `uq_blackjack_rounds_open`;
  - two concurrent writes of the same Hit without the wallet lock stored **one** action; the trigger refused the
    second.

  This tested the design only. The draft is not in the repository; Phase 2 writes the migration and permanent tests
  for each of these cases.
- **Not done:** no application code, no test suite run, no commit, no change to any deployed system.

## 11. Implementation record (2026-12-29)

- **Result:** phases 2–7 are implemented as planned, on isolated test databases only.
- **Backend:** `./mvnw -o verify`: 594 unit tests (3 opt-in statistics tests skipped) and 407 integration tests
  passed; the coverage limits are met.
- **Frontend:** 800 tests, typecheck, lint and build passed.
- **Browser:** all 27 Playwright scenarios passed, 4 of them for Blackjack.
- **House edge with the engine:** −0.99 % (§3.3).
- **Not done:** a manual screen-reader test; a run of `verify-blackjack.sql` against Neon; any rollout.
- **Accepted limitations:**
  - an open round never expires and stays in the database when its account is deleted;
  - the free balance restore can be used while a round is open;
  - someone with database access can read the cards of an open round;
  - a build before V17 cannot show the wallet history of a player with Blackjack entries.
- **Before the rollout:** Render Auto-Deploy must be off before V17 reaches `main`. Existing players must accept the
  new Privacy Policy before they can play again.
