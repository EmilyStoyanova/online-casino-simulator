/**
 * <b>Casino games</b> module.
 *
 * <p>Server-authoritative game engines; European roulette is implemented (Week 4,
 * {@code docs/plans/week-04.md}) and blackjack ({@code docs/plans/blackjack.md}). Outcomes are generated on the server with a cryptographically secure
 * RNG, and stakes and payouts are settled through the wallet module in the same database transaction
 * as the round. Virtual coins only.
 *
 * <ul>
 *   <li>{@code model}: the rules of each game and their domain types (plain Java, ArchUnit R17).</li>
 *   <li>{@code service}: {@code RouletteService}, which plays one round per request (validation, wallet
 *       lock, idempotent lookup, stake, draw, settlement, payout and the stored round), and the
 *       {@code SecureRandom} wheel; {@code BlackjackService}, whose rounds last several requests, and the
 *       {@code SecureRandom} card shuffler.</li>
 *   <li>{@code entity}, {@code repository}: the append-only roulette rounds and bets of Flyway V9, and the
 *       blackjack rounds of V17, which change only by one appended action.</li>
 *   <li>{@code dto}, {@code controller}: {@code POST /api/v1/games/roulette/spins} (players only, CSRF token
 *       and {@code Idempotency-Key} required) and {@code /api/v1/games/blackjack/**}.</li>
 * </ul>
 */
package com.casino.game;
