import { useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { Button, ErrorAlert, Field, Input } from '../components/ui'
import { useAuth } from '../context/AuthContext'
import AuthShell, { DEMO_ENABLED } from './AuthShell'

export default function RegisterPage() {
  const { user, register } = useAuth()
  const navigate = useNavigate()
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)

  if (user) return <Navigate to="/dashboard" replace />

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await register({ fullName: fullName.trim(), email: email.trim(), password })
      navigate('/dashboard', { replace: true })
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  function fillDemo() {
    setFullName('Demo Traveller')
    setEmail(`demo.${Date.now()}@example.test`)
    setPassword('DemoPass#2026')
  }

  return (
    <AuthShell title="Create your account" subtitle="Turn a travel intention into a plan you can track.">
      <form onSubmit={submit} className="space-y-4">
        <Field label="Full name">
          <Input autoComplete="name" required maxLength={150} value={fullName} onChange={(e) => setFullName(e.target.value)} />
        </Field>
        <Field label="Email">
          <Input type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        <Field label="Password" hint="8 to 72 characters.">
          <Input type="password" autoComplete="new-password" required minLength={8} maxLength={72} value={password} onChange={(e) => setPassword(e.target.value)} />
        </Field>
        <ErrorAlert error={error} />
        <Button type="submit" className="w-full" disabled={busy}>
          {busy ? 'Creating account...' : 'Create account'}
        </Button>
        {DEMO_ENABLED && (
          <Button variant="secondary" className="w-full" disabled={busy} onClick={fillDemo}>
            Fill with demo details
          </Button>
        )}
      </form>
      <p className="mt-4 text-center text-sm text-slate-500">
        Already registered?{' '}
        <Link className="font-medium text-sky-700 hover:underline" to="/login">
          Sign in
        </Link>
      </p>
    </AuthShell>
  )
}
