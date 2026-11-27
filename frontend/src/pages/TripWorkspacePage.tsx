import { useCallback, useMemo, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { toApiError, type ApiError } from '../api/client'
import { tripApi } from '../api/tripApi'
import type { Trip, TripStatus } from '../api/types'
import { TripStatusBadge } from '../components/badges'
import DestinationImage from '../components/DestinationImage'
import DestinationMap, { type MapMarker } from '../components/DestinationMap'
import { Alert, Badge, Button, Card, ErrorAlert, PageHeader, Select, Spinner, Tabs } from '../components/ui'
import { findDestination } from '../data/destinations'
import { useResource } from '../hooks/useResource'
import { formatDate, formatMoney, humanize } from '../lib/format'
import AccountabilityTab from './workspace/AccountabilityTab'
import BudgetTab from './workspace/BudgetTab'
import KnowledgeTab from './workspace/KnowledgeTab'
import TasksTab from './workspace/TasksTab'

const TABS = [
  { id: 'accountability', label: 'Accountability & Readiness' },
  { id: 'tasks', label: 'Task Plan' },
  { id: 'budget', label: 'Budget' },
  { id: 'knowledge', label: 'Knowledge & Alerts' },
] as const
type TabId = (typeof TABS)[number]['id']

const STATUSES: TripStatus[] = ['PLANNING', 'PREPARING', 'READY', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED']
const STARTABLE: TripStatus[] = ['PLANNING', 'PREPARING', 'READY']

/** Where the trip is: the saved pin, or the curated destination it matches, with regional context. */
function PlacePanel({ trip }: { trip: Trip }) {
  const place = findDestination(trip.destinationName)
  const lat = trip.destinationLat ?? place?.latitude ?? null
  const lng = trip.destinationLng ?? place?.longitude ?? null
  const markers = useMemo<MapMarker[]>(
    () => (lat !== null && lng !== null
      ? [{ id: 'trip', lat, lng, title: trip.destinationName, details: [place?.state ?? trip.destinationCountry ?? '', place ? `${humanize(place.budgetTier)} budget` : '', place ? `Ideal ${place.idealDays[0]}-${place.idealDays[1]} days` : ''].filter(Boolean) }]
      : []),
    [lat, lng, trip.destinationName, trip.destinationCountry, place],
  )
  return (
    <Card title="Destination" className="mb-5">
      <div className="grid gap-4 md:grid-cols-5">
        <div className="md:col-span-3">
          <DestinationMap markers={markers} className="h-56" ariaLabel={`Map showing ${trip.destinationName}`} />
          <p className="mt-1 text-xs text-slate-400">
            {markers.length === 0 ? 'No location saved for this trip yet; showing India.' : 'Map data © OpenStreetMap contributors.'}
          </p>
        </div>
        <dl className="space-y-2 text-sm md:col-span-2">
          <div><dt className="text-xs text-slate-400">Place</dt><dd className="font-medium text-slate-900">{trip.destinationName}{place ? `, ${place.state}` : trip.destinationCountry ? `, ${trip.destinationCountry}` : ''}</dd></div>
          {place && <div><dt className="text-xs text-slate-400">Getting there</dt><dd className="text-slate-700">{place.nearestHub}</dd></div>}
          {place && <div><dt className="text-xs text-slate-400">About</dt><dd className="text-slate-700">{place.tagline}</dd></div>}
        </dl>
      </div>
    </Card>
  )
}

function GateBlockers({ error, onOpenTasks }: { error: ApiError; onOpenTasks: () => void }) {
  const blockers = error.gateBlockers
  return (
    <div className="mb-4">
      <Alert tone="amber" title="Departure gate: the trip cannot start yet">
        <p>{error.message}</p>
        <ul className="mt-2 list-disc space-y-0.5 pl-5">
          {blockers.map((b) => (
            <li key={b.taskId}>
              <strong>{b.title}</strong> <Badge tone={b.reason === 'OVERDUE' ? 'red' : 'amber'}>{b.reason === 'UNVERIFIED' ? 'NEEDS PROOF' : b.reason}</Badge>
            </li>
          ))}
        </ul>
        <Button className="mt-3" size="sm" variant="secondary" onClick={onOpenTasks}>Open Task Plan</Button>
      </Alert>
    </div>
  )
}

export default function TripWorkspacePage() {
  const { tripId: raw } = useParams()
  const tripId = Number(raw)
  const [params, setParams] = useSearchParams()
  const active: TabId = TABS.some((t) => t.id === params.get('tab')) ? (params.get('tab') as TabId) : 'accountability'
  const load = useCallback(() => tripApi.get(tripId), [tripId])
  const trip = useResource(load)
  const [statusError, setStatusError] = useState<unknown>(null)
  const [gate, setGate] = useState<ApiError | null>(null)
  const [starting, setStarting] = useState(false)

  if (!Number.isInteger(tripId)) return <Alert>Invalid trip id.</Alert>
  if (trip.loading && !trip.data) return <Spinner label="Loading trip..." />
  if (!trip.data) {
    return (
      <>
        <ErrorAlert error={trip.error} />
        <Link to="/dashboard" className="mt-3 inline-block text-sm font-medium text-sky-700 hover:underline">Back to trips</Link>
      </>
    )
  }
  const t = trip.data
  const place = findDestination(t.destinationName)

  async function changeStatus(status: TripStatus) {
    setStatusError(null)
    setGate(null)
    setStarting(status === 'IN_PROGRESS')
    try {
      await tripApi.updateStatus(tripId, status)
      trip.reload()
    } catch (err) {
      const apiError = toApiError(err)
      if (apiError.code === 'DEPARTURE_GATE_BLOCKED') setGate(apiError)
      else setStatusError(err)
    } finally {
      setStarting(false)
    }
  }

  return (
    <>
      <DestinationImage src={place?.imageUrl} name={t.destinationName} subtitle={place?.state} className="mb-4 h-40 w-full rounded-2xl sm:h-48" />
      <PageHeader
        title={
          <span className="flex flex-wrap items-center gap-2">
            {t.title} <TripStatusBadge status={t.status} />
          </span>
        }
        subtitle={`${t.destinationName}${t.destinationCountry ? `, ${t.destinationCountry}` : ''} · ${formatDate(t.startDate)} - ${formatDate(t.endDate)} · ${t.travelerCount} traveller(s) · ${humanize(t.travelMode)} · cap ${formatMoney(t.totalBudgetCap, t.currencyCode)}`}
        actions={
          <div className="flex flex-wrap items-center gap-3">
            {STARTABLE.includes(t.status) && (
              <Button onClick={() => void changeStatus('IN_PROGRESS')} disabled={starting}>{starting ? 'Checking...' : 'Start Trip'}</Button>
            )}
            <label className="flex items-center gap-2 text-sm text-slate-600">
              Trip status
              <Select className="w-auto" value={t.status} onChange={(e) => void changeStatus(e.target.value as TripStatus)}>
                {STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
              </Select>
            </label>
          </div>
        }
      />
      {t.status === 'IN_PROGRESS' && (
        <div role="status" className="mb-4 rounded-2xl border border-emerald-300 bg-gradient-to-r from-emerald-50 to-teal-50 px-4 py-3 text-emerald-900">
          <p className="text-lg font-semibold">Trip Active — Bon Voyage!</p>
          <p className="text-sm">Every mandatory task is completed and verified. Keep your booking references handy and travel safe.</p>
        </div>
      )}
      {gate && <GateBlockers error={gate} onOpenTasks={() => { setGate(null); setParams({ tab: 'tasks' }) }} />}
      <ErrorAlert error={statusError} />
      <PlacePanel trip={t} />
      <Tabs tabs={[...TABS]} active={active} onChange={(id) => setParams({ tab: id })} />
      {active === 'accountability' && <AccountabilityTab tripId={tripId} currency={t.currencyCode} />}
      {active === 'tasks' && <TasksTab tripId={tripId} currency={t.currencyCode} />}
      {active === 'budget' && <BudgetTab trip={t} />}
      {active === 'knowledge' && <KnowledgeTab trip={t} />}
    </>
  )
}
