import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import LandingPage from './LandingPage'

const auth = vi.hoisted(() => ({ value: { user: null as unknown, initializing: false } }))
vi.mock('../context/AuthContext', () => ({ useAuth: () => auth.value }))

function renderLanding() {
  return render(
    <MemoryRouter initialEntries={['/']}>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/dashboard" element={<p>dashboard screen</p>} />
        <Route path="/register" element={<p>register screen</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('LandingPage', () => {
  beforeEach(() => {
    auth.value = { user: null, initializing: false }
  })

  it('shows the hero, Get Started / Sign In calls to action and real destination cards', () => {
    renderLanding()
    expect(screen.getByRole('heading', { level: 1, name: 'Turn Travel Intentions into Verified Departures' })).toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: 'Get Started' })[0]).toHaveAttribute('href', '/register')
    expect(screen.getAllByRole('link', { name: 'Sign In' })[0]).toHaveAttribute('href', '/login')
    const places = within(screen.getByRole('heading', { name: /Start with an Indian destination/ }).closest('section')!)
    expect(places.getAllByRole('listitem')).toHaveLength(6)
    expect(places.getByRole('heading', { name: 'Jaipur' })).toBeInTheDocument()
    expect(places.getAllByRole('img').every((img) => img.getAttribute('src')?.startsWith('https://'))).toBe(true)
  })

  it('walks through the three DTRR steps', async () => {
    const user = userEvent.setup()
    renderLanding()
    expect(screen.getByRole('tab', { name: /Map the dependencies/ })).toHaveAttribute('aria-selected', 'true')
    await user.click(screen.getByRole('tab', { name: /Detect hidden blockers/ }))
    expect(screen.getByRole('tabpanel')).toHaveTextContent(/no longer fits before departure/i)
    expect(within(screen.getByRole('tabpanel')).getAllByText('cannot fit')).toHaveLength(2)
    await user.click(screen.getByRole('tab', { name: /Recover and verify/ }))
    expect(screen.getByRole('tabpanel')).toHaveTextContent(/PNR or booking id/)
    expect(screen.getByText(/not an established standard/)).toBeInTheDocument()
  })

  it('sends signed-in users straight to the dashboard', () => {
    auth.value = { user: { id: 1 }, initializing: false }
    renderLanding()
    expect(screen.getByText('dashboard screen')).toBeInTheDocument()
  })
})
