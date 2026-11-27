import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ProtectedRoute from './ProtectedRoute'

const auth = vi.hoisted(() => ({ value: { user: null as unknown, initializing: false } }))
vi.mock('../context/AuthContext', () => ({ useAuth: () => auth.value }))

function renderAt(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/login" element={<p>login screen</p>} />
        <Route element={<ProtectedRoute />}>
          <Route path="/trips/1" element={<p>private trip</p>} />
        </Route>
      </Routes>
    </MemoryRouter>,
  )
}

describe('ProtectedRoute', () => {
  beforeEach(() => {
    auth.value = { user: null, initializing: false }
  })

  it('redirects anonymous visitors to the login page', () => {
    renderAt('/trips/1')
    expect(screen.getByText('login screen')).toBeInTheDocument()
    expect(screen.queryByText('private trip')).not.toBeInTheDocument()
  })

  it('shows a loading state while a stored session is being verified', () => {
    auth.value = { user: null, initializing: true }
    renderAt('/trips/1')
    expect(screen.getByRole('status')).toHaveTextContent(/restoring/i)
    expect(screen.queryByText('login screen')).not.toBeInTheDocument()
  })

  it('renders the private page for a signed-in user', () => {
    auth.value = { user: { id: 1 }, initializing: false }
    renderAt('/trips/1')
    expect(screen.getByText('private trip')).toBeInTheDocument()
  })
})
