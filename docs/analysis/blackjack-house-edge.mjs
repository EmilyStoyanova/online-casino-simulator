// House edge of the planned Blackjack rules (docs/plans/blackjack.md §3.3). Documentation tool: not part of
// the application or its build, no dependencies. Method, assumptions and results: blackjack-house-edge.md.
//
//   node docs/analysis/blackjack-house-edge.mjs exact <decks>
//   node docs/analysis/blackjack-house-edge.mjs simulate <decks> <rounds> <seed>
//
// The two modes share no game logic, so one checks the other. Ranks: 1 = ace, 2-9, 10 = ten or face card.

const [mode, decksArg, roundsArg, seedArg] = process.argv.slice(2)
const decks = Number(decksArg)
const percent = (value) => `${(100 * value).toFixed(4)} %`

// ---------------------------------------------------------------- exact: enumerates every hand

function exact() {
  // Unseen cards by rank, and how many there are.
  const cards = [0, ...Array(9).fill(4 * decks), 16 * decks]
  let left = 52 * decks

  /** Calls `visit` with one card of `rank` removed from the unseen cards. */
  const without = (rank, visit) => {
    cards[rank]--
    left--
    const value = visit()
    cards[rank]++
    left++
    return value
  }
  /** Best total of a hand whose aces count 1 in `hard`. */
  const best = (hard, ace) => (ace && hard + 10 <= 21 ? hard + 10 : hard)

  /**
   * Expected result of a player total against the dealer's remaining draws. The dealer has checked for a
   * natural: the hole card is known not to be `excluded`.
   */
  function dealer(player, hard, ace, excluded, hole) {
    const total = best(hard, ace)
    if (!hole && total >= 17) return total > 21 || player > total ? 1 : player === total ? 0 : -1
    const possible = hole ? left - cards[excluded] : left
    let value = 0
    for (let rank = 1; rank <= 10; rank++) {
      if (cards[rank] === 0 || (hole && rank === excluded)) continue
      const chance = cards[rank] / possible
      value += chance * without(rank, () => dealer(player, hard + rank, ace || rank === 1, excluded, false))
    }
    return value
  }

  let expected = 0
  let extraStake = 0
  let probability = 0
  for (let up = 1; up <= 10; up++) {
    const pUp = cards[up] / left
    without(up, () => {
      // Rank of the hole card that would make a natural; 0 (no card) if the dealer cannot have one.
      const excluded = up === 1 ? 10 : up === 10 ? 1 : 0
      const stands = new Map()
      const decisions = new Map()
      const remember = (cache, compute) => {
        const key = cards.join()
        if (!cache.has(key)) cache.set(key, compute())
        return cache.get(key)
      }
      const stand = (hard, ace) => remember(stands, () => dealer(best(hard, ace), up, up === 1, excluded, true))
      /** Chance that the player's next card has this rank, given that the hole card is not `excluded`. */
      const chance = (rank) =>
        rank === excluded
          ? cards[rank] / (left - 1)
          : (cards[rank] * (left - cards[excluded] - 1)) / ((left - cards[excluded]) * (left - 1))
      const draw = (hard, ace, next) => {
        let value = 0
        for (let rank = 1; rank <= 10; rank++) {
          if (cards[rank] === 0) continue
          const p = chance(rank)
          value += hard + rank > 21 ? -p : p * without(rank, () => next(hard + rank, ace || rank === 1))
        }
        return value
      }
      const play = (hard, ace) =>
        best(hard, ace) === 21 ? stand(hard, ace) : remember(decisions, () => Math.max(stand(hard, ace), draw(hard, ace, play)))

      for (let first = 1; first <= 10; first++) {
        const pFirst = cards[first] / left
        without(first, () => {
          for (let second = 1; second <= 10; second++) {
            if (cards[second] === 0) continue
            const weight = pUp * pFirst * (cards[second] / left)
            without(second, () => {
              const natural = excluded === 0 ? 0 : cards[excluded] / left
              const hard = first + second
              const ace = first === 1 || second === 1
              probability += weight
              if (ace && hard === 11) {
                expected += weight * (1 - natural) * 1.5
                return
              }
              const single = Math.max(stand(hard, ace), draw(hard, ace, play))
              const double = 2 * draw(hard, ace, stand)
              expected += weight * (-natural + (1 - natural) * Math.max(single, double))
              if (double > single) extraStake += weight * (1 - natural)
            })
          }
        })
      }
    })
  }
  if (Math.abs(probability - 1) > 1e-9) throw new Error(`Probabilities add up to ${probability}`)
  console.log(`exact, ${decks} deck(s): net result ${percent(expected)} of the initial bet, average stake ${(1 + extraStake).toFixed(4)} bets`)
}

// ---------------------------------------------------------------- simulate: plays rounds with a fixed strategy table

function simulate(rounds, seed) {
  // xoshiro128**, seeded, so a run can be repeated. For this analysis only; the game uses SecureRandom.
  const state = [seed, 0x9e3779b9, 0x243f6a88, 0xb7e15162].map((value) => value >>> 0)
  const rotate = (value, bits) => ((value << bits) | (value >>> (32 - bits))) >>> 0
  const random = () => {
    const result = Math.imul(rotate(Math.imul(state[1], 5) >>> 0, 7), 9) >>> 0
    const shifted = (state[1] << 9) >>> 0
    state[2] ^= state[0]
    state[3] ^= state[1]
    state[1] ^= state[2]
    state[0] ^= state[3]
    state[2] ^= shifted
    state[3] = rotate(state[3], 11)
    return result / 4294967296
  }
  for (let i = 0; i < 20; i++) random()

  const shoe = Uint8Array.from({ length: 52 * decks }, (_, i) => Math.min((i % 13) + 1, 10))
  let dealt = 0
  // A partial Fisher-Yates shuffle: each dealt card is uniform among the cards not dealt in this round.
  const deal = () => {
    const pick = dealt + Math.floor(random() * (shoe.length - dealt))
    const card = shoe[pick]
    shoe[pick] = shoe[dealt]
    shoe[dealt++] = card
    return card
  }
  const between = (value, low, high) => value >= low && value <= high
  /** Fixed table by total and dealer card (soft 17 stand, no split). `up` = 11 for an ace. */
  const decide = (total, soft, up, first) => {
    if (soft) {
      if (first && ((total <= 14 && total >= 13 && between(up, 5, 6)) || (between(total, 15, 16) && between(up, 4, 6)) || (between(total, 17, 18) && between(up, 3, 6)))) return 'D'
      return total >= 19 || (total === 18 && up <= 8) ? 'S' : 'H'
    }
    if (first && ((total === 11 && up <= 10) || (total === 10 && up <= 9) || (total === 9 && between(up, 3, 6)))) return 'D'
    if (total >= 17) return 'S'
    return (total >= 13 && up <= 6) || (total === 12 && between(up, 4, 6)) ? 'S' : 'H'
  }

  let sum = 0
  let squares = 0
  let stakes = 0
  for (let round = 0; round < rounds; round++) {
    dealt = 0
    const p1 = deal()
    const up = deal()
    const p2 = deal()
    const hole = deal()
    let sumPlayer = p1 + p2
    let acePlayer = p1 === 1 || p2 === 1
    let sumDealer = up + hole
    let aceDealer = up === 1 || hole === 1
    const playerNatural = acePlayer && sumPlayer === 11
    const dealerNatural = aceDealer && sumDealer === 11
    let stake = 1
    let net
    if (playerNatural || dealerNatural) {
      net = playerNatural && dealerNatural ? 0 : playerNatural ? 1.5 : -1
    } else {
      for (let first = true; ; first = false) {
        const soft = acePlayer && sumPlayer <= 11
        const total = soft ? sumPlayer + 10 : sumPlayer
        if (total >= 21) break
        const action = decide(total, soft, up === 1 ? 11 : up, first)
        if (action === 'S') break
        const card = deal()
        sumPlayer += card
        acePlayer ||= card === 1
        if (action === 'D') {
          stake = 2
          break
        }
      }
      const player = acePlayer && sumPlayer <= 11 ? sumPlayer + 10 : sumPlayer
      if (player > 21) {
        net = -stake
      } else {
        let bank = aceDealer && sumDealer <= 11 ? sumDealer + 10 : sumDealer
        while (bank < 17) {
          const card = deal()
          sumDealer += card
          aceDealer ||= card === 1
          bank = aceDealer && sumDealer <= 11 ? sumDealer + 10 : sumDealer
        }
        net = bank > 21 || player > bank ? stake : player === bank ? 0 : -stake
      }
    }
    sum += net
    squares += net * net
    stakes += stake
  }
  const mean = sum / rounds
  const error = Math.sqrt((squares / rounds - mean * mean) / rounds)
  console.log(
    `simulated, ${decks} deck(s), ${rounds} rounds, seed ${seed}: net result ${percent(mean)} of the initial bet ` +
      `(standard error ${percent(error)}), average stake ${(stakes / rounds).toFixed(4)} bets`,
  )
}

if (!Number.isInteger(decks) || decks < 1) throw new Error('Usage: exact <decks> | simulate <decks> <rounds> <seed>')
if (mode === 'exact') exact()
else if (mode === 'simulate') simulate(Number(roundsArg), Number(seedArg))
else throw new Error(`Unknown mode: ${mode}`)
