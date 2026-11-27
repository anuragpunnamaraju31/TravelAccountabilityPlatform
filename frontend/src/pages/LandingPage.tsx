import { useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import DestinationImage from '../components/DestinationImage'
import { Badge, cx } from '../components/ui'
import { useAuth } from '../context/AuthContext'
import { DESTINATIONS } from '../data/destinations'
import { humanize } from '../lib/format'
import { buttonLinkClass } from './linkStyles'

const SHOWCASE_IDS = ['jaipur', 'munnar', 'leh_ladakh', 'goa', 'varanasi', 'alleppey']

const STEPS = [
  {
    id: 'map',
    title: 'Map the dependencies',
    text: 'Every trip is a chain of tasks: ID and permits, then tickets, then stays, then insurance. We create a starter timeline for you and link the tasks so nothing is booked before what it depends on.',
    nodes: ['ID & permits', 'Train / flight', 'Stay', 'Insurance'],
    flags: [false, false, false, false],
  },
  {
    id: 'detect',
    title: 'Detect hidden blockers',
    text: 'A deadline can look fine while its prerequisite chain no longer fits before departure. The readiness engine works backwards from your lead times and flags the tasks that cannot make it, long before they become overdue.',
    nodes: ['ID & permits', 'Train / flight', 'Stay', 'Insurance'],
    flags: [true, true, false, false],
  },
  {
    id: 'recover',
    title: 'Recover and verify',
    text: 'You get concrete options (expedite, reschedule, drop an optional task) that are checked against your emergency reserve. You confirm each one. Starting the trip needs every mandatory task completed with proof such as a PNR or booking id.',
    nodes: ['ID & permits', 'Train / flight', 'Stay', 'Insurance'],
    flags: [false, false, false, false],
  },
] as const

export default function LandingPage() {
  const { user, initializing } = useAuth()
  const [step, setStep] = useState<(typeof STEPS)[number]['id']>('map')
  if (!initializing && user) return <Navigate to="/dashboard" replace />
  const active = STEPS.find((s) => s.id === step) ?? STEPS[0]
  const showcase = SHOWCASE_IDS.map((id) => DESTINATIONS.find((d) => d.id === id)).filter((d) => d !== undefined)
  const hero = DESTINATIONS.find((d) => d.id === 'udaipur')

  return (
    <div className="min-h-screen bg-stone-50 text-slate-900">
      <header className="mx-auto flex max-w-6xl items-center justify-between px-4 py-4">
        <Link to="/" className="flex items-center gap-2 font-bold">
          <span aria-hidden className="grid h-8 w-8 place-items-center rounded-lg bg-orange-600 text-white">T</span>
          Travel Accountability
        </Link>
        <nav className="flex items-center gap-2" aria-label="Account">
          <Link to="/login" className="rounded-md px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-white">Sign In</Link>
          <Link to="/register" className={buttonLinkClass}>Get Started</Link>
        </nav>
      </header>

      <section className="mx-auto grid max-w-6xl items-center gap-8 px-4 pb-14 pt-6 lg:grid-cols-2">
        <div>
          <p className="mb-3 inline-block rounded-full bg-orange-100 px-3 py-1 text-xs font-semibold uppercase tracking-wide text-orange-800">Made for travel in India</p>
          <h1 className="font-serif text-4xl font-bold leading-tight sm:text-5xl">Turn Travel Intentions into Verified Departures</h1>
          <p className="mt-4 max-w-xl text-lg text-slate-600">
            From a daydream about Munnar or Ladakh to a plan you can trust: a dependency-aware checklist, a rupee budget, early warnings when a
            booking chain will not fit, and proof that the important steps are really done before you leave.
          </p>
          <div className="mt-6 flex flex-wrap gap-3">
            <Link to="/register" className={cx(buttonLinkClass, 'px-5 py-2.5 text-base')}>Get Started</Link>
            <Link to="/login" className="inline-flex items-center rounded-lg border border-slate-300 bg-white px-5 py-2.5 text-base font-medium text-slate-800 hover:bg-slate-50">Sign In</Link>
          </div>
          <p className="mt-3 text-xs text-slate-500">Budget estimates are planning assumptions in INR, not live prices.</p>
        </div>
        <div className="overflow-hidden rounded-3xl shadow-xl ring-1 ring-black/5">
          <DestinationImage src={hero?.imageUrl} name={hero?.name ?? 'Udaipur'} subtitle={hero?.state} className="h-72 w-full sm:h-96" />
        </div>
      </section>

      <section className="border-y border-stone-200 bg-white" aria-labelledby="how">
        <div className="mx-auto max-w-6xl px-4 py-12">
          <h2 id="how" className="text-2xl font-bold">How dependency-aware readiness works</h2>
          <p className="mt-1 text-sm text-slate-500">Dependency-aware Trip Readiness and Recovery (DTRR) is a research approach this project is evaluating; it is not an established standard.</p>
          <div role="tablist" aria-label="DTRR steps" className="mt-5 grid gap-2 sm:grid-cols-3">
            {STEPS.map((s, i) => (
              <button
                key={s.id}
                role="tab"
                type="button"
                aria-selected={s.id === step}
                onClick={() => setStep(s.id)}
                className={cx('rounded-xl border p-4 text-left transition', s.id === step ? 'border-orange-500 bg-orange-50 ring-1 ring-orange-500' : 'border-slate-200 hover:border-slate-300')}
              >
                <span className="text-xs font-semibold text-orange-700">Step {i + 1}</span>
                <span className="block font-semibold">{s.title}</span>
              </button>
            ))}
          </div>
          <div role="tabpanel" className="mt-4 rounded-2xl border border-slate-200 bg-stone-50 p-5">
            <p className="max-w-3xl text-slate-700">{active.text}</p>
            <ol className="mt-4 flex flex-wrap items-center gap-2" aria-label="Example task chain">
              {active.nodes.map((n, i) => (
                <li key={n} className="flex items-center gap-2">
                  <span className={cx('rounded-lg border px-3 py-1.5 text-sm font-medium', active.flags[i] ? 'border-red-300 bg-red-50 text-red-800' : 'border-slate-300 bg-white')}>
                    {n}
                    {active.flags[i] && <span className="ml-2 text-xs font-semibold">cannot fit</span>}
                  </span>
                  {i < active.nodes.length - 1 && <span aria-hidden className="text-slate-400">→</span>}
                </li>
              ))}
            </ol>
          </div>
        </div>
      </section>

      <section className="mx-auto max-w-6xl px-4 py-12" aria-labelledby="places">
        <h2 id="places" className="text-2xl font-bold">Start with an Indian destination</h2>
        <p className="mt-1 text-sm text-slate-500">Eighteen curated places across the country. Describe what you want and get three explained suggestions.</p>
        <ul className="mt-6 grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {showcase.map((d) => (
            <li key={d.id} className="overflow-hidden rounded-2xl border border-stone-200 bg-white shadow-sm">
              <DestinationImage src={d.imageUrl} name={d.name} subtitle={d.state} className="h-44 w-full" />
              <div className="p-4">
                <div className="flex items-center justify-between gap-2">
                  <h3 className="font-semibold">{d.name}</h3>
                  <Badge tone="slate">{d.idealDays[0]}-{d.idealDays[1]} days</Badge>
                </div>
                <p className="text-xs text-slate-500">{d.state} · {humanize(d.budgetTier)} budget</p>
                <p className="mt-2 text-sm text-slate-600">{d.tagline}</p>
              </div>
            </li>
          ))}
        </ul>
        <div className="mt-8 text-center">
          <Link to="/register" className={cx(buttonLinkClass, 'px-6 py-2.5 text-base')}>Plan my first trip</Link>
        </div>
      </section>

      <footer className="border-t border-stone-200 bg-white py-6 text-center text-xs text-slate-500">
        Photos from Wikimedia Commons (licences vary per file) · Maps © OpenStreetMap contributors · Estimates are not live prices.
      </footer>
    </div>
  )
}
