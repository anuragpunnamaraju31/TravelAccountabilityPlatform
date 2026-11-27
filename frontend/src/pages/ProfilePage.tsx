import { useState, type FormEvent } from 'react'
import { authApi } from '../api/authApi'
import { Alert, Button, Card, ErrorAlert, Field, Input, PageHeader, Select } from '../components/ui'
import { useAuth } from '../context/AuthContext'
import { humanize } from '../lib/format'

// Keys match what the AI service reads from the stored preferences JSON.
const INTERESTS = ['beaches', 'food', 'nightlife', 'relaxation', 'heritage', 'culture', 'adventure', 'nature', 'hill-station', 'spiritual', 'wellness', 'photography', 'shopping', 'wildlife', 'backpacker']
const BUDGETS = ['', 'MINIMUM', 'RECOMMENDED', 'COMFORTABLE', 'PREMIUM']
const PARTIES = ['', 'solo', 'couple', 'family', 'friends']
const ENERGY = ['', 'low', 'medium', 'high']
const SEASONS = ['', 'winter', 'spring', 'summer', 'monsoon', 'autumn']

function str(v: unknown): string {
  return typeof v === 'string' ? v : ''
}

export default function ProfilePage() {
  const { user, setUser } = useAuth()
  const prefs = user?.travelPreferences ?? {}
  const [fullName, setFullName] = useState(user?.fullName ?? '')
  const [interests, setInterests] = useState<string[]>(Array.isArray(prefs.interests) ? prefs.interests.filter((x): x is string => typeof x === 'string') : [])
  const [budgetTier, setBudgetTier] = useState(str(prefs.budget_tier))
  const [party, setParty] = useState(str(prefs.party))
  const [energy, setEnergy] = useState(str(prefs.energy_level))
  const [season, setSeason] = useState(str(prefs.season))
  const [busy, setBusy] = useState(false)
  const [saved, setSaved] = useState(false)
  const [error, setError] = useState<unknown>(null)

  function toggle(interest: string) {
    setInterests((cur) => (cur.includes(interest) ? cur.filter((i) => i !== interest) : [...cur, interest]))
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    setSaved(false)
    // Keep any preference keys this form does not manage.
    const next: Record<string, unknown> = { ...prefs }
    const set = (key: string, value: string) => {
      if (value) next[key] = value
      else delete next[key]
    }
    next.interests = interests
    set('budget_tier', budgetTier)
    set('party', party)
    set('energy_level', energy)
    set('season', season)
    try {
      setUser(await authApi.updateMe({ fullName: fullName.trim(), travelPreferences: next }))
      setSaved(true)
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <PageHeader title="Profile" subtitle="Your preferences are used to personalise destination recommendations." />
      <form onSubmit={submit} className="max-w-2xl space-y-4">
        <Card title="About you">
          <div className="space-y-3">
            <Field label="Email">
              <Input value={user?.email ?? ''} disabled readOnly />
            </Field>
            <Field label="Full name">
              <Input required maxLength={150} value={fullName} onChange={(e) => setFullName(e.target.value)} />
            </Field>
          </div>
        </Card>
        <Card title="Travel preferences">
          <fieldset className="mb-4">
            <legend className="mb-1 text-xs font-medium text-slate-600">Interests</legend>
            <div className="flex flex-wrap gap-2">
              {INTERESTS.map((i) => (
                <label key={i} className={`cursor-pointer rounded-full px-3 py-1 text-xs ring-1 ring-inset ${interests.includes(i) ? 'bg-sky-600 text-white ring-sky-600' : 'bg-white text-slate-600 ring-slate-300 hover:bg-slate-50'}`}>
                  <input type="checkbox" className="sr-only" checked={interests.includes(i)} onChange={() => toggle(i)} />
                  {humanize(i)}
                </label>
              ))}
            </div>
          </fieldset>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Usual budget level">
              <Select value={budgetTier} onChange={(e) => setBudgetTier(e.target.value)}>
                {BUDGETS.map((b) => <option key={b} value={b}>{b ? humanize(b) : 'No preference'}</option>)}
              </Select>
            </Field>
            <Field label="Travelling as">
              <Select value={party} onChange={(e) => setParty(e.target.value)}>
                {PARTIES.map((p) => <option key={p} value={p}>{p ? humanize(p) : 'No preference'}</option>)}
              </Select>
            </Field>
            <Field label="Pace / energy">
              <Select value={energy} onChange={(e) => setEnergy(e.target.value)}>
                {ENERGY.map((p) => <option key={p} value={p}>{p ? humanize(p) : 'No preference'}</option>)}
              </Select>
            </Field>
            <Field label="Preferred season">
              <Select value={season} onChange={(e) => setSeason(e.target.value)}>
                {SEASONS.map((p) => <option key={p} value={p}>{p ? humanize(p) : 'No preference'}</option>)}
              </Select>
            </Field>
          </div>
        </Card>
        <ErrorAlert error={error} />
        {saved && <Alert tone="green">Profile saved.</Alert>}
        <Button type="submit" disabled={busy}>{busy ? 'Saving...' : 'Save profile'}</Button>
      </form>
    </>
  )
}
