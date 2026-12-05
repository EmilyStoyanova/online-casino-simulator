import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'

const TOKEN_FRAGMENT = /^#token=([A-Za-z0-9_-]{43})$/

/** The token of an emailed link (`#token=…`, 43 Base64url characters), or `null`. */
export function parseLinkToken(hash: string): string | null {
  return TOKEN_FRAGMENT.exec(hash)?.[1] ?? null
}

/**
 * Reads the token from the URL fragment once and removes the fragment from the address right away
 * (history entry replaced), so it does not stay in the address bar, the history entry or a shared
 * screenshot. The fragment is never sent to a server. The token is kept in memory only and sent solely
 * in the body of the confirmation request, which the user starts explicitly.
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
