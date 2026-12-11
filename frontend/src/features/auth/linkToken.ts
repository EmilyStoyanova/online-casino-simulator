import { useCallback, useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { describeAuthFailure, type FormFailure } from './authErrors'

const TOKEN_FRAGMENT = /^#token=([A-Za-z0-9_-]{43})$/

/** The token of an emailed link (`#token=…`, 43 Base64url characters), or `null`. */
export function parseLinkToken(hash: string): string | null {
  return TOKEN_FRAGMENT.exec(hash)?.[1] ?? null
}

/**
 * Reads the token from the URL fragment once and removes the fragment from the address right away
 * (history entry replaced), so it does not stay in the address bar, the history entry or a shared
 * screenshot. The fragment is never sent to a server. The token is kept in memory only and sent solely
 * in request bodies: the read-only check when the page opens, and the confirmation the user starts.
 */
export function useLinkToken(): string | null {
  const location = useLocation()
  const navigate = useNavigate()
  const [token] = useState(() => parseLinkToken(location.hash))

  useEffect(() => {
    if (location.hash !== '') {
      navigate({ pathname: location.pathname, search: location.search }, { replace: true })
    }
  }, [location.hash, location.pathname, location.search, navigate])

  return token
}

/** The state of a link token as checked when its page opens. */
export type LinkCheck =
  | { status: 'checking' }
  | { status: 'valid' }
  | { status: 'failed'; failure: FormFailure }

/**
 * Checks the token once when the page opens, so that a used, expired or unknown link is reported at once
 * instead of after the user has filled in the form. The server check is read-only (the link is not used
 * up, nothing is created, no session is started) and only decides what the page shows: the operation the
 * user submits checks everything again, atomically. `check` must be a stable function (module level).
 */
export function useLinkCheck(
  token: string | null,
  check: (token: string) => Promise<void>,
): { linkCheck: LinkCheck; retry: () => void } {
  const [linkCheck, setLinkCheck] = useState<LinkCheck>({ status: 'checking' })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    if (!token) return
    let current = true
    check(token).then(
      () => current && setLinkCheck({ status: 'valid' }),
      (error: unknown) => current && setLinkCheck({ status: 'failed', failure: describeAuthFailure(error, 'link') }),
    )
    return () => {
      current = false
    }
  }, [token, check, attempt])

  const retry = useCallback(() => {
    setLinkCheck({ status: 'checking' })
    setAttempt((previous) => previous + 1)
  }, [])

  return { linkCheck, retry }
}
