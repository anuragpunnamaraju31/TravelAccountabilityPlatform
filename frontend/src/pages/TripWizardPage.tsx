import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { aiApi } from '../api/aiApi'
import { budgetApi } from '../api/budgetApi'
import { ApiError, toApiError } from '../api/client'
import { tripApi } from '../api/tripApi'
import {
  ACCOMMODATION_TIERS, BUDGET_CATEGORIES, BUDGET_TIERS, TRAVEL_MODES,
  type AccommodationTier, type BudgetTier, type CreateTripRequest, type DestinationRecommendation,
  type EstimateResponse, type RecommendationResult, type TravelMode,
} from '../api/types'
import DestinationImage from '../components/DestinationImage'
import DestinationMap, { type MapMarker } from '../components/DestinationMap'
import { DESTINATIONS, type CatalogDestination } from '../data/destinations'
import { Alert, Badge, Bar, Button, Card, ErrorAlert, Field, Input, PageHeader, Select, Spinner, Textarea, cx } from '../components/ui'
import { formatMoney, humanize, percent } from '../lib/format'

type Path = 'A' | 'B'

interface FormState {
  title: string
  destinationName: string
  destinationCountry: string
  startDate: string
  endDate: string
  travelerCount: string
  travelMode: TravelMode
  accommodationTier: AccommodationTier
  budgetTier: BudgetTier
  totalBudgetCap: string
  currencyCode: string
  generateBudget: boolean
  reservePercent: string
  destinationLat: string
  destinationLng: string
}

const INITIAL: FormState = {
  title: '', destinationName: '', destinationCountry: '', startDate: '', endDate: '', travelerCount: '2',
  travelMode: 'FLIGHT', accommodationTier: 'STANDARD', budgetTier: 'RECOMMENDED', totalBudgetCap: '',
  currencyCode: 'INR', generateBudget: true, reservePercent: '0.10', destinationLat: '', destinationLng: '',
}

// ------------------------------------------------------------------ recommendations (Path B)

function RecommendationCard({ rec, onSelect }: { rec: DestinationRecommendation; onSelect: () => void }) {
  return (
    <Card className="flex flex-col overflow-hidden">
      <DestinationImage src={rec.imageUrl} name={rec.name} subtitle={rec.state} className="-mx-4 -mt-4 mb-3 h-36 w-[calc(100%+2rem)] sm:-mx-5 sm:-mt-5 sm:w-[calc(100%+2.5rem)]" />
      <div className="flex items-start justify-between gap-2">
        <div>
          <p className="text-xs font-medium text-sky-700">#{rec.rank}</p>
          <h3 className="text-lg font-semibold text-slate-900">{rec.name}</h3>
          <p className="text-sm text-slate-500">{rec.state}, {rec.country}</p>
          <p className="text-xs text-slate-400">{humanize(rec.budgetTier)} budget · {rec.idealDurationDays[0]}-{rec.idealDurationDays[1]} days · via {rec.nearestHub}</p>
        </div>
        <Badge tone="blue" title="Sum of the factor contributions below">{rec.score.toFixed(1)} / 100</Badge>
      </div>
      <p className="mt-2 text-sm text-slate-600">{rec.explanation}</p>
      <ul className="mt-3 space-y-2" aria-label={`Score breakdown for ${rec.name}`}>
        {rec.factors.map((f) => (
          <li key={f.name} title={f.detail}>
            <div className="flex justify-between text-xs text-slate-600">
              <span>{humanize(f.name)}{!f.applied && ' (not specified)'}</span>
              <span>{f.applied ? `${percent(f.score)} x ${percent(f.weight)} = ${f.contribution.toFixed(1)} pts` : '-'}</span>
            </div>
            <Bar value={f.score} tone={f.applied ? 'blue' : 'amber'} label={f.name} />
            {f.applied && <p className="mt-0.5 text-[11px] text-slate-400">{f.detail}</p>}
          </li>
        ))}
      </ul>
      {rec.highlights.length > 0 && <p className="mt-3 text-xs text-slate-500">Highlights: {rec.highlights.join(', ')}</p>}
      {rec.visaAndPrepNotes && <p className="mt-1 text-xs text-slate-400">{rec.visaAndPrepNotes}</p>}
      <Button className="mt-4" onClick={onSelect}>Use this destination</Button>
    </Card>
  )
}

// ------------------------------------------------------------------ budget preview

function BudgetPreview({ result, error, selected, onSelect }: { result?: EstimateResponse; error?: ApiError; selected: BudgetTier; onSelect: (t: BudgetTier) => void }) {
  if (error) return <ErrorAlert error={error} />
  if (!result) return <p className="text-sm text-slate-400">Enter dates, travellers, travel mode and accommodation to see a four-tier estimate.</p>
  const { estimate, highestAffordableTier } = result
  const breakdown = estimate.tiers[selected]
  return (
    <div>
      <div className="grid grid-cols-2 gap-2 lg:grid-cols-4">
        {BUDGET_TIERS.map((tier) => (
          <button
            key={tier}
            type="button"
            aria-pressed={tier === selected}
            onClick={() => onSelect(tier)}
            className={cx('rounded-lg border p-3 text-left transition', tier === selected ? 'border-sky-500 bg-sky-50 ring-1 ring-sky-500' : 'border-slate-200 bg-white hover:border-slate-300')}
          >
            <p className="text-xs font-medium text-slate-500">{humanize(tier)}</p>
            <p className="text-base font-semibold text-slate-900">{formatMoney(estimate.tiers[tier].total, estimate.currencyCode)}</p>
            {tier === highestAffordableTier && <Badge tone="green">Highest within your cap</Badge>}
          </button>
        ))}
      </div>
      <dl className="mt-3 grid grid-cols-2 gap-x-4 gap-y-1 text-sm sm:grid-cols-3">
        {BUDGET_CATEGORIES.map((c) => (
          <div key={c} className="flex justify-between border-b border-slate-100 py-1">
            <dt className="text-slate-500">{humanize(c)}</dt>
            <dd className="font-medium text-slate-800">{formatMoney(breakdown.byCategory[c], estimate.currencyCode)}</dd>
          </div>
        ))}
      </dl>
      <p className="mt-2 text-xs text-slate-400">Estimates come from the server's INR planning rate card (rounded assumptions, not live prices).</p>
      {highestAffordableTier === null && <Alert tone="amber">Your cap is below even the Minimum estimate.</Alert>}
    </div>
  )
}

// ------------------------------------------------------------------ page

export default function TripWizardPage() {
  const navigate = useNavigate()
  const [path, setPath] = useState<Path>('A')
  const [form, setForm] = useState<FormState>(INITIAL)
  const [intent, setIntent] = useState('')
  const [recs, setRecs] = useState<RecommendationResult | null>(null)
  const [recBusy, setRecBusy] = useState(false)
  const [recError, setRecError] = useState<unknown>(null)
  const [chosen, setChosen] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [submitError, setSubmitError] = useState<unknown>(null)
  const [preview, setPreview] = useState<{ key: string; result?: EstimateResponse; error?: ApiError } | null>(null)

  const coordsValid = form.destinationLat !== '' && form.destinationLng !== '' && Number.isFinite(Number(form.destinationLat)) && Number.isFinite(Number(form.destinationLng))
  const recMarkers = useMemo<MapMarker[]>(
    () => (recs?.recommendations ?? []).map((r) => ({
      id: r.destinationId, lat: r.latitude, lng: r.longitude, title: `#${r.rank} ${r.name}`,
      details: [r.state, `${humanize(r.budgetTier)} budget`, `Ideal ${r.idealDurationDays[0]}-${r.idealDurationDays[1]} days`],
    })),
    [recs],
  )
  const pinMarkers = useMemo<MapMarker[]>(
    () => (coordsValid ? [{ id: 'pin', lat: Number(form.destinationLat), lng: Number(form.destinationLng), title: form.destinationName || 'Chosen location' }] : []),
    [coordsValid, form.destinationLat, form.destinationLng, form.destinationName],
  )
  const set = <K extends keyof FormState>(key: K, value: FormState[K]) => setForm((f) => ({ ...f, [key]: value }))

  // ---- live budget preview (computed by Spring Boot, debounced)
  const previewReq = useMemo(() => {
    const travelers = Number(form.travelerCount)
    if (!form.startDate || !form.endDate || !Number.isInteger(travelers) || travelers < 1) return null
    const cap = form.totalBudgetCap.trim() === '' ? undefined : Number(form.totalBudgetCap)
    return {
      startDate: form.startDate, endDate: form.endDate, travelerCount: travelers, travelMode: form.travelMode,
      accommodationTier: form.accommodationTier,
      currencyCode: /^[A-Za-z]{3}$/.test(form.currencyCode) ? form.currencyCode : undefined,
      totalBudgetCap: cap !== undefined && Number.isFinite(cap) && cap >= 0 ? cap : undefined,
      reservePercent: Number(form.reservePercent),
    }
  }, [form.startDate, form.endDate, form.travelerCount, form.travelMode, form.accommodationTier, form.currencyCode, form.totalBudgetCap, form.reservePercent])
  const previewKey = previewReq ? JSON.stringify(previewReq) : null

  useEffect(() => {
    if (!previewReq || !previewKey) return
    let cancelled = false
    const timer = setTimeout(() => {
      budgetApi.preview(previewReq).then(
        (result) => !cancelled && setPreview({ key: previewKey, result }),
        (err: unknown) => !cancelled && setPreview({ key: previewKey, error: toApiError(err) }),
      )
    }, 400)
    return () => {
      cancelled = true
      clearTimeout(timer)
    }
  }, [previewReq, previewKey])
  const currentPreview = preview && preview.key === previewKey ? preview : null

  // ---- Path B
  async function recommend(e: FormEvent) {
    e.preventDefault()
    setRecBusy(true)
    setRecError(null)
    setRecs(null)
    try {
      setRecs(await aiApi.recommendDestinations(intent.trim()))
    } catch (err) {
      setRecError(err)
    } finally {
      setRecBusy(false)
    }
  }

  function choose(rec: DestinationRecommendation) {
    setChosen(rec.destinationId)
    const ctx = recs?.context
    setForm((f) => ({
      ...f,
      destinationName: rec.name,
      destinationCountry: rec.country,
      destinationLat: String(rec.latitude),
      destinationLng: String(rec.longitude),
      title: f.title || `Trip to ${rec.name}`,
      travelerCount: ctx?.travelers ? String(ctx.travelers) : f.travelerCount,
      budgetTier: ctx?.budgetTier ?? f.budgetTier,
    }))
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setSubmitting(true)
    setSubmitError(null)
    const cap = form.totalBudgetCap.trim()
    const body: CreateTripRequest = {
      title: form.title.trim(),
      destinationName: form.destinationName.trim(),
      destinationCountry: form.destinationCountry.trim() || undefined,
      startDate: form.startDate,
      endDate: form.endDate,
      travelerCount: Number(form.travelerCount),
      travelMode: form.travelMode,
      accommodationTier: form.accommodationTier,
      budgetTier: form.budgetTier,
      totalBudgetCap: cap === '' ? undefined : Number(cap),
      currencyCode: form.currencyCode.trim() || undefined,
      generateBudget: form.generateBudget,
      reservePercent: Number(form.reservePercent),
      ...(coordsValid ? { destinationLat: Number(form.destinationLat), destinationLng: Number(form.destinationLng) } : {}),
    }
    try {
      const trip = await tripApi.create(body)
      navigate(`/trips/${trip.id}`)
    } catch (err) {
      setSubmitError(err)
      setSubmitting(false)
    }
  }

  const fieldErrors = submitError instanceof ApiError ? submitError.fieldErrors : {}
  const showForm = path === 'A' || chosen !== null

  return (
    <>
      <PageHeader title="Plan a trip" subtitle="Start from a destination you already have in mind, or describe what you want and get ideas." />

      <div role="radiogroup" aria-label="Planning path" className="mb-5 grid gap-3 sm:grid-cols-2">
        {([
          ['A', 'I know my destination', 'Enter the trip details directly.'],
          ['B', 'Recommend a destination', 'Describe your intent in your own words; the AI suggests three options with a transparent score breakdown.'],
        ] as const).map(([id, label, text]) => (
          <button
            key={id}
            type="button"
            role="radio"
            aria-checked={path === id}
            onClick={() => setPath(id)}
            className={cx('rounded-xl border p-4 text-left transition', path === id ? 'border-sky-500 bg-sky-50 ring-1 ring-sky-500' : 'border-slate-200 bg-white hover:border-slate-300')}
          >
            <p className="font-semibold text-slate-900">Path {id}: {label}</p>
            <p className="mt-0.5 text-sm text-slate-500">{text}</p>
          </button>
        ))}
      </div>

      {path === 'B' && (
        <Card title="Describe your trip" className="mb-5">
          <form onSubmit={recommend} className="space-y-3">
            <Textarea
              rows={3}
              required
              minLength={3}
              maxLength={2000}
              value={intent}
              onChange={(e) => setIntent(e.target.value)}
              placeholder="e.g. a peaceful three-day trip with my wife, low budget, somewhere green"
              aria-label="Trip intent"
            />
            <div className="flex items-center gap-3">
              <Button type="submit" disabled={recBusy || intent.trim().length < 3}>{recBusy ? 'Thinking...' : 'Recommend destinations'}</Button>
              {recBusy && <Spinner label="Scoring destinations..." />}
            </div>
            {recError instanceof ApiError && recError.code === 'AI_SERVICE_UNAVAILABLE' ? (
              <Alert tone="amber" title="The recommendation assistant is unavailable right now.">
                You can still plan normally - switch to Path A and enter your destination.
              </Alert>
            ) : (
              <ErrorAlert error={recError} />
            )}
          </form>
          {recs && (
            <div className="mt-5">
              <p className="mb-3 text-sm text-slate-500">
                Understood: {[recs.context.durationDays && `${recs.context.durationDays} days`, recs.context.party, recs.context.budgetTier && humanize(recs.context.budgetTier), ...recs.context.interests].filter(Boolean).join(' · ') || 'no specific preferences'}
                {' '}(from {recs.shortlistSize} shortlisted). Suggestions are advisory - nothing is saved until you create the trip.
              </p>
              {recs.recommendations.length === 0 && <Alert tone="amber">No destinations matched. Try describing more.</Alert>}
              {recs.recommendations.length > 0 && (
                <div className="mb-4">
                  <DestinationMap markers={recMarkers} selectedId={chosen} onSelect={(id) => { const r = recs.recommendations.find((x) => x.destinationId === id); if (r) choose(r) }} ariaLabel="Map of the recommended destinations" />
                  <p className="mt-1 text-xs text-slate-400">Click a pin for details, or choose a card below. Map data © OpenStreetMap contributors.</p>
                </div>
              )}
              <div className="grid gap-4 lg:grid-cols-3">
                {recs.recommendations.map((r) => (
                  <div key={r.destinationId} className={cx('rounded-xl', chosen === r.destinationId && 'ring-2 ring-sky-500')}>
                    <RecommendationCard rec={r} onSelect={() => choose(r)} />
                  </div>
                ))}
              </div>
            </div>
          )}
        </Card>
      )}

      {showForm && (
        <form onSubmit={submit} className="space-y-5">
          {path === 'B' && chosen && <Alert tone="blue">Prefilled from your selected destination. Adjust anything below.</Alert>}
          <Card title="Trip details">
            <div className="mb-3">
              <p className="mb-1 text-xs font-medium text-slate-600">Quick pick (optional)</p>
              <div className="flex flex-wrap gap-1.5">
                {DESTINATIONS.map((d: CatalogDestination) => (
                  <button
                    key={d.id}
                    type="button"
                    onClick={() => setForm((f) => ({ ...f, destinationName: d.name, destinationCountry: 'India', destinationLat: String(d.latitude), destinationLng: String(d.longitude), title: f.title || `Trip to ${d.name}` }))}
                    className={cx('rounded-full px-2.5 py-1 text-xs ring-1 ring-inset', form.destinationName === d.name ? 'bg-sky-600 text-white ring-sky-600' : 'bg-white text-slate-600 ring-slate-300 hover:bg-slate-50')}
                  >
                    {d.name}
                  </button>
                ))}
              </div>
            </div>
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Trip title" error={fieldErrors.title}>
                <Input required maxLength={200} value={form.title} onChange={(e) => set('title', e.target.value)} />
              </Field>
              <Field label="Destination" error={fieldErrors.destinationName}>
                <Input required maxLength={150} value={form.destinationName} onChange={(e) => set('destinationName', e.target.value)} />
              </Field>
              <Field label="Country (optional)" error={fieldErrors.destinationCountry}>
                <Input maxLength={100} value={form.destinationCountry} onChange={(e) => set('destinationCountry', e.target.value)} />
              </Field>
              <Field label="Travellers" error={fieldErrors.travelerCount}>
                <Input type="number" min={1} max={100} required value={form.travelerCount} onChange={(e) => set('travelerCount', e.target.value)} />
              </Field>
              <Field label="Departure date" error={fieldErrors.startDate}>
                <Input type="date" required value={form.startDate} onChange={(e) => set('startDate', e.target.value)} />
              </Field>
              <Field label="Return date" error={fieldErrors.endDate}>
                <Input type="date" required value={form.endDate} onChange={(e) => set('endDate', e.target.value)} />
              </Field>
              <Field label="Main travel mode">
                <Select value={form.travelMode} onChange={(e) => set('travelMode', e.target.value as TravelMode)}>
                  {TRAVEL_MODES.map((m) => <option key={m} value={m}>{humanize(m)}</option>)}
                </Select>
              </Field>
              <Field label="Accommodation">
                <Select value={form.accommodationTier} onChange={(e) => set('accommodationTier', e.target.value as AccommodationTier)}>
                  {ACCOMMODATION_TIERS.map((m) => <option key={m} value={m}>{humanize(m)}</option>)}
                </Select>
              </Field>
            </div>
          </Card>

          <Card title="Location on the map (optional)">
            <DestinationMap
              markers={pinMarkers}
              className="h-64"
              ariaLabel="Pick your destination on the map"
              onPick={(lat, lng) => setForm((f) => ({ ...f, destinationLat: lat.toFixed(5), destinationLng: lng.toFixed(5) }))}
            />
            <p className="mt-1 text-xs text-slate-400">
              {coordsValid ? `Pin at ${Number(form.destinationLat).toFixed(3)}, ${Number(form.destinationLng).toFixed(3)}. ` : ''}Click the map to drop or move the pin. Map data © OpenStreetMap contributors.
            </p>
          </Card>

          <Card title="Budget">
            <div className="mb-4 grid gap-3 sm:grid-cols-3">
              <Field label="Total budget cap (optional)" error={fieldErrors.totalBudgetCap}>
                <Input type="number" min={0} step="0.01" value={form.totalBudgetCap} onChange={(e) => set('totalBudgetCap', e.target.value)} />
              </Field>
              <Field label="Currency" hint="3-letter code" error={fieldErrors.currencyCode}>
                <Input maxLength={3} value={form.currencyCode} onChange={(e) => set('currencyCode', e.target.value.toUpperCase())} />
              </Field>
              <Field label="Emergency reserve">
                <Select value={form.reservePercent} onChange={(e) => set('reservePercent', e.target.value)}>
                  {['0.05', '0.10', '0.15', '0.20'].map((v) => <option key={v} value={v}>{percent(Number(v))} of the estimate</option>)}
                </Select>
              </Field>
            </div>
            {form.currencyCode.toUpperCase() !== 'INR' && (
              <div className="mb-3"><Alert tone="amber">Estimates come from an INR rate card and are not converted to {form.currencyCode.toUpperCase()}.</Alert></div>
            )}
            <p className="mb-2 text-sm font-medium text-slate-700">Choose a budget tier</p>
            <BudgetPreview result={currentPreview?.result} error={currentPreview?.error} selected={form.budgetTier} onSelect={(t) => set('budgetTier', t)} />
            <label className="mt-4 flex items-center gap-2 text-sm text-slate-700">
              <input type="checkbox" checked={form.generateBudget} onChange={(e) => set('generateBudget', e.target.checked)} />
              Create the seven budget categories from the selected tier
            </label>
          </Card>

          <ErrorAlert error={submitError} />
          <Button type="submit" disabled={submitting}>{submitting ? 'Creating trip...' : 'Create trip'}</Button>
        </form>
      )}
    </>
  )
}
