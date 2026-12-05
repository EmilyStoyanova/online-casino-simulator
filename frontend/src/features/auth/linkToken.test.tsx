import { render, screen } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router'
import { describe, expect, it } from 'vitest'
import { parseLinkToken, useLinkToken } from './linkToken'

const TOKEN = 'Abc_-123456789012345678901234567890123456789'.slice(0, 43)

function Probe() {
  const token = useLinkToken()
  const location = useLocation()
  return (
    <p>
      token={token ?? 'none'} path={location.pathname} hash={location.hash || '(none)'}
    </p>
  )
}

describe('link tokens', () => {
  it('accepts exactly a 43-character Base64url token fragment', () => {
    expect(TOKEN).toHaveLength(43)
    expect(parseLinkToken(`#token=${TOKEN}`)).toBe(TOKEN)
    for (const hash of ['', '#token=', `#token=${TOKEN}x`, `#token=${TOKEN.slice(1)}`, `#t=${TOKEN}`, `#token=${TOKEN.slice(1)}+`]) {
      expect(parseLinkToken(hash)).toBeNull()
    }
  })

  it('keeps the token in memory and removes the fragment from the address at once', () => {
    render(
      <MemoryRouter initialEntries={[`/complete-registration#token=${TOKEN}`]}>
        <Probe />
      </MemoryRouter>,
    )

    expect(screen.getByText(`token=${TOKEN} path=/complete-registration hash=(none)`)).toBeInTheDocument()
  })
})
