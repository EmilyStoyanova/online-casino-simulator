# Blackjack house edge: calculation

- **Status (2026-12-29):** calculated, reproducible and confirmed with the real game engine (below). The interface
  shows "about 1 % with optimal play".
- **Script:** [`blackjack-house-edge.mjs`](blackjack-house-edge.mjs), plain Node.js without dependencies. It is not
  part of the application.

## What is calculated

The average net result of one round, as a percentage of the **initial** bet. Double Down raises the average amount
staked, so the loss per coin staked is lower.

Rules: those of [plan §3.1](../plans/blackjack.md#31-rules-of-the-first-release). The dealer stands on every 17 and
checks for a natural before the player acts; a natural pays 3:2; Double Down is allowed on any first two cards;
there is no split, insurance or surrender.

## Assumptions

1. The shoe is complete and uniformly shuffled before every round.
2. The player always chooses the action with the best average result for the exact cards in their hand and the
   dealer's face-up card. Real players lose more.
3. The player uses no other information. Earlier rounds give none, because of assumption 1.

## Methods

| Mode | Method |
|---|---|
| `exact` | Enumerates every starting hand, every draw and every dealer hand with the probabilities of the remaining cards. No random numbers. The hole card counts as "known not to complete a natural" once the player acts |
| `simulate` | Plays random rounds with a fixed table of decisions (by total and dealer card, written for several decks). Repeatable through its seed |

The two modes share no game logic. A fixed table can never beat the optimum on average, so a simulation should be
equal to the exact result or slightly worse, apart from random error.

## Results (Node.js, 2026-12-29)

| Decks | Exact net result | Average stake, in bets |
|---|---|---|
| 1 | −0.3335 % | 1.1071 |
| 2 | −0.7299 % | 1.0999 |
| **6** | **−0.9714 %** | **1.0957** |
| 8 | −1.0009 % | 1.0958 |

| Simulation, 60 million rounds each | Net result | Standard error |
|---|---|---|
| 6 decks, seed 1 | −0.9653 % | 0.0144 % |
| 6 decks, seed 2 | −0.9404 % | 0.0144 % |
| 6 decks, seed 3 | −0.9771 % | 0.0144 % |
| **6 decks, the three together** | **−0.9609 %** | **0.0083 %** |
| 1 deck, seed 4 | −0.3806 % | 0.0144 % |

For 6 decks the simulation differs from the exact result by 0.0105 percentage points, or 1.3 standard errors: the
two agree. For one deck the fixed table is worse than the optimum, as expected for a table written for more decks.

## Check with the game engine

`BlackjackHouseEdgeTest` plays 8 million rounds with the production class `BlackjackRound` and a fixed table of
decisions. It shuffles with a fast generator and fixed seeds, so the result is repeatable; the production shuffler has
its own test (`SecureRandomCardShufflerTest`). Result on 2026-12-29: **−0.9929 %**, standard error
0.0393 %, average stake 1.0953 bets. The difference from the exact result is 0.0215 percentage points, or 0.5
standard errors: the engine agrees with the calculation.

## Limits

- The same author wrote both modes, so a shared misreading of the rules would not show up here.
- The engine check plays by total only, so it can be slightly worse than optimal play.

## Reproduce

```bash
node docs/analysis/blackjack-house-edge.mjs exact 6
node docs/analysis/blackjack-house-edge.mjs simulate 6 60000000 1
# in backend/: the real engine
./mvnw test -Dtest=BlackjackHouseEdgeTest -Dhouse-edge=true
```

Each Node.js command finished in less than 30 seconds.
