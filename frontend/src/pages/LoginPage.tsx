import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { toApiError } from '../api/client'
import { Button, ErrorAlert, Field, Input } from '../components/ui'
import { useAuth } from '../context/AuthContext'
import AuthShell, { DEMO_ENABLED } from './AuthShell'

// Throw-away demo account for local testing only (never a real credential).
const DEMO = { email: 'demo.traveller@example.test', password: 'DemoPass#2026', fullName: 'Demo Traveller' }

export default function LoginPage() {
  const { user, login, register } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from ?? '/dashboard'
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)

  if (user) return <Navigate to={from} replace />

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await login({ email: email.trim(), password })
      navigate(from, { replace: true })
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  /** Signs in with the demo account, creating it the first time. */
  async function demo() {
    setBusy(true)
    setError(null)
    try {
      try {
        await login({ email: DEMO.email, password: DEMO.password })
      } catch (err) {
        if (toApiError(err).code !== 'INVALID_CREDENTIALS') throw err
        await register(DEMO)
      }
      navigate(from, { replace: true })
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthShell title="Welcome back" subtitle="Sign in to continue planning your trips.">
      <form onSubmit={submit} className="space-y-4">
        <Field label="Email">
          <Input type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        <Field label="Password">
          <Input type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
        </Field>
        <ErrorAlert error={error} />
        <Button type="submit" className="w-full" disabled={busy}>
          {busy ? 'Signing in...' : 'Sign in'}
        </Button>
        {DEMO_ENABLED && (
          <Button variant="secondary" className="w-full" disabled={busy} onClick={demo}>
            Quick demo sign-in (test account)
          </Button>
        )}
      </form>
      <p className="mt-4 text-center text-sm text-slate-500">
        New here?{' '}
        <Link className="font-medium text-sky-700 hover:underline" to="/register">
          Create an account
        </Link>
      </p>
    </AuthShell>
  )
}
