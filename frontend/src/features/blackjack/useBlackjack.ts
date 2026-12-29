import { useCallback, useEffect, useRef, useState } from 'react'
import { msg, type Message } from '../../i18n/translate'
import { ApiError } from '../../services/apiClient'
import {
  getActiveBlackjackRound,
  getBlackjackRound,
  playBlackjackAction,
  startBlackjackRound,
} from '../../services/blackjackApi'
import { newIdempotencyKey } from '../../services/idempotency'
import type { BlackjackAction, BlackjackRound } from '../../types/blackjack'
import { useWallet } from '../wallet/useWallet'

/** A start whose answer was lost. It is only sent again by the player, with the same key and bet. */
interface PendingStart {
  readonly key: string
  readonly bet: number
}

export interface BlackjackState {
  /** `failed`: the open round could not be read, so nothing may be started yet. */
  readonly status: 'loading' | 'ready' | 'failed' | 'unavailable'
  /** The open round, or the last settled one of this visit. */
  readonly round: BlackjackRound | null
  readonly busy: boolean
  readonly message: Message | null
  readonly pendingStart: PendingStart | null
  /** An action got no answer and the round could not be read since: only "Check the round" is offered. */
  readonly unconfirmed: boolean
}

export interface Blackjack {
  readonly state: BlackjackState
  readonly start: (bet: number) => void
  readonly retryStart: () => void
  readonly act: (action: BlackjackAction) => void
  /** Reads the round again after a failed read. */
  readonly reload: () => void
}

const INITIAL: BlackjackState = {
  status: 'loading',
  round: null,
  busy: false,
  message: null,
  pendingStart: null,
  unconfirmed: false,
}

/** The server may have processed the request: no answer, a gateway, a `5xx` or anything unexpected. */
function isUncertain(error: unknown): boolean {
  return !(error instanceof ApiError) || error.isUnavailable || error.status >= 500
}

function rejectionMessage(error: ApiError): Message {
  switch (error.code) {
    case 'INSUFFICIENT_FUNDS':
      return msg('blackjack.error.insufficientFunds')
    case 'BALANCE_LIMIT_EXCEEDED':
      return msg('blackjack.error.balanceLimit')
    case 'SESSION_EXPIRED':
    case 'AUTHENTICATION_REQUIRED':
      return msg('session.ended')
    case 'CSRF_TOKEN_INVALID':
      return msg('error.csrf')
    default:
      return msg('error.malformed')
  }
}

/**
 * The blackjack round of the signed-in player (`docs/plans/blackjack.md` §4.3, §6). The server owns the round;
 * this hook shows its latest answer and sends one request at a time.
 *
 * - On load the open round is read, so a reload or another device continues it.
 * - Nothing is ever repeated automatically. A start without an answer keeps its key for "Try again"; after an
 *   action without an answer, or one that no longer fits, the round is read and shown.
 * - Every confirmed answer updates the shared wallet, also when the page was left meanwhile.
 */
export function useBlackjack(): Blackjack {
  const [state, setState] = useState<BlackjackState>(INITIAL)
  const { applyConfirmedBalance, refresh } = useWallet()
  const mounted = useRef(false)
  const inFlight = useRef(false)

  const update = useCallback((next: Partial<BlackjackState>) => {
    if (mounted.current) setState((previous) => ({ ...previous, ...next }))
  }, [])

  /** Reads the open round; a `404` means that this server does not have the game. */
  const loadActive = useCallback(
    async (message: Message | null, signal?: AbortSignal) => {
      try {
        const { round } = await getActiveBlackjackRound({ signal })
        update({ status: 'ready', round, busy: false, message: round === null ? null : message, unconfirmed: false })
      } catch (error) {
        if (signal?.aborted) return
        const unavailable = error instanceof ApiError && error.status === 404
        update({ status: unavailable ? 'unavailable' : 'failed', busy: false })
      }
    },
    [update],
  )

  useEffect(() => {
    mounted.current = true
    const controller = new AbortController()
    void loadActive(null, controller.signal)
    return () => {
      mounted.current = false
      controller.abort()
    }
  }, [loadActive])

  /** One request at a time, whatever is clicked meanwhile. */
  const exclusively = useCallback(
    (request: () => Promise<void>) => {
      if (inFlight.current) return
      inFlight.current = true
      update({ busy: true, message: null })
      void request().finally(() => {
        inFlight.current = false
      })
    },
    [update],
  )

  const show = useCallback(
    (round: BlackjackRound, message: Message | null = null) => {
      update({ status: 'ready', round, busy: false, message, pendingStart: null, unconfirmed: false })
    },
    [update],
  )

  const sendStart = useCallback(
    (attempt: PendingStart) =>
      exclusively(async () => {
        let round: BlackjackRound
        try {
          round = await startBlackjackRound(attempt.bet, attempt.key)
        } catch (error) {
          if (isUncertain(error)) {
            update({ busy: false, pendingStart: attempt, message: msg('blackjack.error.startUncertain') })
            return
          }
          const rejection = error as ApiError
          update({ pendingStart: null })
          if (rejection.status === 404) {
            update({ status: 'unavailable', busy: false })
          } else if (rejection.code === 'BLACKJACK_ROUND_ACTIVE') {
            await loadActive(msg('blackjack.error.roundActive'))
          } else {
            refresh()
            update({ busy: false, message: rejectionMessage(rejection) })
          }
          return
        }
        applyConfirmedBalance(round.balance)
        show(round)
      }),
    [applyConfirmedBalance, exclusively, loadActive, refresh, show, update],
  )

  /** Shows the server's current state of the round after an action that was not confirmed. */
  const readRound = useCallback(
    async (known: BlackjackRound, changed: Message, unchanged: Message) => {
      try {
        const round = await getBlackjackRound(known.roundId)
        refresh()
        show(round, round.step === known.step ? unchanged : changed)
      } catch {
        update({ busy: false, unconfirmed: true, message: msg('blackjack.error.actionUncertain') })
      }
    },
    [refresh, show, update],
  )

  const { round, pendingStart } = state

  const start = (bet: number) => {
    if (pendingStart === null) sendStart({ key: newIdempotencyKey(), bet })
  }

  const retryStart = () => {
    if (pendingStart !== null) sendStart(pendingStart)
  }

  const act = (action: BlackjackAction) => {
    if (round === null) return
    exclusively(async () => {
      let next: BlackjackRound
      try {
        next = await playBlackjackAction(round.roundId, action, round.step)
      } catch (error) {
        if (isUncertain(error)) {
          await readRound(round, msg('blackjack.error.actionPlayed'), msg('blackjack.error.actionNotPlayed'))
          return
        }
        const rejection = error as ApiError
        if (rejection.code === 'CONCURRENT_MODIFICATION' || rejection.code === 'BLACKJACK_ACTION_NOT_ALLOWED') {
          await readRound(round, msg('blackjack.error.movedOn'), msg('blackjack.error.actionNotPlayed'))
        } else {
          refresh()
          update({ busy: false, message: rejectionMessage(rejection) })
        }
        return
      }
      applyConfirmedBalance(next.balance)
      show(next)
    })
  }

  const reload = () =>
    exclusively(async () => {
      if (state.unconfirmed && round !== null) {
        await readRound(round, msg('blackjack.error.actionPlayed'), msg('blackjack.error.actionNotPlayed'))
      } else {
        await loadActive(null)
      }
    })

  return { state, start, retryStart, act, reload }
}
