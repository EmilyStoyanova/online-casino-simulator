# ADR-0010: Multi-step game rounds with stored inputs and step-based concurrency control

- **Status:** Accepted (2026-12-29).
- **Date:** 2026-12-29
- **Extends:** [ADR-0003](0003-server-authoritative-game-logic.md), point 5 (idempotency keys)
- **Details:** [Blackjack plan](../plans/blackjack.md)

## Context

A roulette round is one request: it is stored once and never changes. A Blackjack round takes several requests, so:

- its state must survive refreshes, sign-outs and restarts;
- the server holds secrets (the hole card and the rest of the shoe) while the player decides;
- coins can be debited twice in one round (Double Down);
- the same player can act from several tabs, repeat a request or lose an answer.

## Decision

1. **Store the inputs, calculate the rest.** A round row holds the shoe, shuffled once at the start, and the
   player's actions in order. Hands, totals and allowed actions are calculated from them by a pure class. The
   outcome, payout and ledger entries are stored at settlement.
2. **Two stored states:** `PLAYER_TURN` and the final `SETTLED`. The dealer plays inside the transaction of the
   player's last action.
3. **One transaction per request, wallet lock first.** The lock serializes all balance-changing requests of one
   player, in the same order as roulette. The state, the ledger entries and the balance commit together or not at all.
4. **`(roundId, step)` is the idempotency key of an action.** `step` is the number of actions the client has seen.
   The same action at an already played step changes nothing and returns the current round. A different action
   there is `409 CONCURRENT_MODIFICATION`.
5. **Starting a round uses the `Idempotency-Key` header**, as a spin does, because no round id exists yet.
6. **At most one open round per player**, enforced by a partial unique index, without expiry.
7. **Every round can be read again** by its owner, open or settled, by its id.
8. **The shoe never leaves the server**, and the hole card only after settlement.

## Would `step` plus an `Idempotency-Key` be stronger?

| Situation | Key only | `step` only (chosen) | Both |
|---|---|---|---|
| Automatic or manual retry after a lost answer | One action | One action | One action |
| Double click that sends two requests with new keys | **Two actions** | One action | One action |
| Two tabs, same action on the same hand | **Two actions** | One action; both see the result | One action; the second tab gets `409` |
| Two tabs, different actions on the same hand | **Both are played** | First is played, second `409` | First is played, second `409` |
| Late duplicate that arrives after later actions | One action | No effect | No effect |
| Telling a retry from a second identical intent | Yes | No | Yes |

A key alone is not enough. Adding it to `step` gives no further protection against an extra card, debit or payout.
Its only gain is the last row: the server could tell a retry from a second tab that asked for the same thing.
Both want the same card for the same hand, so the same answer is correct. The cost would be a stored key per action,
a second table or column, and key handling in the client.

**Decision: `step` only.** Reconsider if one action gets a parameter, such as an insurance amount, or if a round can
have several hands (Split). The parameter or hand must then be stored and compared as well.

## Alternatives rejected

| Alternative | Reason |
|---|---|
| State in the HTTP session or in memory | Lost at sign-out or restart, and outside the wallet transaction |
| Tables for hands, cards and actions | More writes, and stored hands could contradict the shoe |
| Drawing each card only when needed | Equally fair, but the round could not be reproduced from a shoe fixed before the player acts |
| JPA `@Version` instead of the wallet lock | The wallet must be locked for the debit and payout anyway; two mechanisms would add a second failure mode |
| Automatic loss or stand after a timeout | Needs a scheduler and takes coins without a decision by the player |

## Consequences

- ✅ Duplicate, late and conflicting requests cannot draw a card, debit or pay twice; the database rejects such
  writes even without the application's lock.
- ✅ A settled round can be recalculated from its row, for tests and audits.
- ⚠️ Stored rounds depend on the rules in the code. A rule change must add a rules version column first.
- ⚠️ An abandoned round keeps its stake debited until the player returns.
- ⚠️ Someone with direct database access can read an open shoe, as with all other game data.
