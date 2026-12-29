# User scenarios

Primary user flows of the MVP. They drive acceptance criteria and, from Week 11, the end-to-end
test suite. Actors: **Player** (adult user, role `PLAYER`), **Administrator** (role `ADMIN`).

## Player

### S1 — Create an account and receive starting coins
1. The player registers with email, display name and password and confirms they are an adult.
2. The system stores a securely hashed password and creates a wallet with the starting balance.
3. The player is signed in and sees the virtual balance.

**Acceptance:** the starting balance is credited exactly once and appears in the transaction history.

### S2 — Choose educational interests
1. The player opens the profile and selects interests (e.g. probability, finance, history).
2. The learning library prioritises modules matching those interests.

### S3 — Play European roulette
1. The player places one or more virtual-coin bets (straight number, red/black, even/odd,
   low/high, dozens) and confirms.
2. The backend checks balance, bet limits and play limits, draws one of 37 outcomes (0–36) with a
   cryptographically secure RNG, calculates payouts and settles the wallet atomically.
3. The frontend animates the wheel to the **server-provided** number and shows the win/loss.

**Acceptance:** retrying the same request (same idempotency key) never settles a round twice;
a balance never becomes negative.

**Status (2026-12-29).** Implemented and deployed: the engine, the wallet settlement, the roulette page with the 3D
wheel, and the round history API. A spin whose answer is lost stays "not confirmed" until the player retries it
with the same key. Not built yet: the round history screen (W6-2), statistics (S4), and play limits and other
responsible-play controls (S6).

### S3b — Play Blackjack
Implemented on the branch `feature/blackjack` (API 0.14.0, V17); moved forward from "post-MVP" by the owner on
2026-12-29 ([plan](plans/blackjack.md)).

1. The player chooses a bet of 10–500 virtual coins in multiples of 10 and starts a round.
2. The backend debits the bet, shuffles six decks and deals. The player sees both own cards and one dealer card. If
   someone has a natural Blackjack, the round is settled at once.
3. The player hits, stands or, as the first action, doubles down. The backend accepts only allowed actions.
4. The backend plays the dealer's hand, settles the wallet and shows the outcome, all cards and the payout.

**Leaving and returning:** an open round has no time limit. After a refresh, a new sign-in or a backend restart the
player continues it with the same cards. A player has at most one open round.

**Lost answer:** repeating the request never draws another card, debits again or pays twice. The player can always
see the open round or the settled result.

**Two tabs:** the first action on a hand counts. The same action from the second tab shows the same result; a
different one is refused, and the tab shows the current round.

**Acceptance:** the interface shows a hidden dealer card only as hidden, and no response contains it before the
round is settled; the ledger entries of every round match its stake and payout.

### S4 — Review history and statistics
The player views round history, wallet transactions, total rounds, net virtual result, time played
and the house edge of each bet type. Figures match the recorded transactions.

### S5 — Learn and earn virtual coins
1. The player studies an educational module and submits the quiz.
2. The backend validates the answers; a passing, first-time, within-daily-limit attempt grants a reward.

**Acceptance:** rewards are never duplicated and never depend on watching third-party (e.g. YouTube)
videos. A separate free balance-restore option exists that requires no learning activity.

### S6 — Set limits, take a break, self-exclude
1. The player sets a session duration limit, takes a break or self-excludes for a period.
2. While active, the backend rejects new game actions, regardless of the client.

### S7 — Leave and return
The player logs out and later logs back in; profile, balance and history are unchanged.

## Administrator

### S8 — Manage content and rules
The administrator manages learning modules and quizzes, configures rewards, daily limits and play
limits, reviews platform statistics and audit events. All admin endpoints require the `ADMIN` role.

## Explicitly out of scope
Real-money transactions or purchases of virtual coins, cash-convertible rewards or crypto,
multiplayer, live dealers, casino games other than roulette and Blackjack (post-MVP), leaderboards or competitive
mechanics that encourage excessive play, native mobile apps.
