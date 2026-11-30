import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { OddsInfo } from './OddsInfo'

const panel = () => screen.getByRole('dialog', { name: 'Odds and rules' })

/** Opens the dialog (R6b: progressive disclosure behind a button on the table). */
async function open() {
  render(<OddsInfo />)
  await userEvent.setup().click(screen.getByRole('button', { name: 'Odds and rules' }))
}

describe('AC-W5-08.5: Odds and rules', () => {
  it('is a button that opens a native modal dialog, reached with Tab; Escape and "Close" close it and return the focus', async () => {
    render(<OddsInfo />)
    const user = userEvent.setup()
    const button = screen.getByRole('button', { name: 'Odds and rules' })
    expect(button).toHaveAttribute('aria-haspopup', 'dialog')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await user.tab()
    expect(button).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(panel().tagName).toBe('DIALOG')
    expect(panel()).toHaveAttribute('open')
    // It starts at its title (not at 'Close', the last control).
    expect(screen.getByRole('heading', { name: 'Odds and rules' })).toHaveFocus()

    // Escape fires the dialog's "cancel" event (jsdom does not dispatch it for a key press).
    panel().dispatchEvent(new Event('cancel', { cancelable: true }))
    expect(await screen.findByRole('button', { name: 'Odds and rules' })).toHaveFocus()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await user.click(button)
    await user.click(within(panel()).getByRole('button', { name: 'Close' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(button).toHaveFocus()
  })

  it('also explains the limits, who decides the result and the pocket order', async () => {
    await open()
    expect(screen.getByRole('heading', { name: 'Limits' }).nextElementSibling).toHaveTextContent('Up to 10 different bets per spin')
    expect(screen.getByRole('heading', { name: 'Who decides the result' }).nextElementSibling).toHaveTextContent(/never decides a result/)
    expect(within(screen.getByRole('list', { name: 'Pockets clockwise from zero' })).getAllByRole('listitem')).toHaveLength(37)
  })

  it('lists the five categories with what they cover, the chance of a win, the odds and what a win returns', async () => {
    await open()
    const types = within(screen.getByRole('list', { name: 'Bet types' })).getAllByRole('listitem')

    expect(types.map((item) => within(item).getByRole('heading').textContent)).toEqual([
      'Straight bet',
      'Red or black',
      'Even or odd',
      'Low or high',
      'Dozen',
    ])
    expect(types[0]).toHaveTextContent('CoversOne number, 0 to 36Chance of a win1 in 37 (about 2.70 %)Odds35 to 1A win returns36 × the stake (stake included)')
    expect(types[1]).toHaveTextContent('Chance of a win18 in 37 (about 48.65 %)Odds1 to 1A win returns2 × the stake')
    expect(types[4]).toHaveTextContent('Covers1–12, 13–24 or 25–36Chance of a win12 in 37 (about 32.43 %)Odds2 to 1A win returns3 × the stake')
    expect(panel()).not.toHaveTextContent(/column|split|street|corner/i)
  })

  it('explains zero, the house edge of 1/37 and that spins are independent', async () => {
    await open()
    expect(screen.getByRole('heading', { name: 'Zero' }).nextElementSibling).toHaveTextContent(/wins only a straight bet on 0/)
    expect(screen.getByRole('heading', { name: 'House edge' }).nextElementSibling).toHaveTextContent(
      'Every bet has the same house edge of 1/37, about 2.70 %: on average, 36/37 of all stakes (about 97.30 %) comes back.',
    )
    expect(panel()).toHaveTextContent('Every spin is independent: earlier numbers do not make any number more or less likely.')
    expect(panel()).toHaveTextContent('the server computes every result and payout')
  })
})
