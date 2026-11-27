import { useCallback } from 'react'
import { Link } from 'react-router-dom'
import { budgetApi } from '../api/budgetApi'
import { tripApi } from '../api/tripApi'
import type { Trip } from '../api/types'
import { TripStatusBadge } from '../components/badges'
import DestinationImage from '../components/DestinationImage'
import { Empty, ErrorAlert, PageHeader, Spinner } from '../components/ui'
import { findDestination } from '../data/destinations'
import { formatDate, formatMoney, humanize } from '../lib/format'
import { useResource } from '../hooks/useResource'
import { buttonLinkClass } from './linkStyles'

function TripCard({ trip }: { trip: Trip }) {
  const loadBudget = useCallback(() => budgetApi.summary(trip.id), [trip.id])
  const budget = useResource(loadBudget)
  const place = findDestination(trip.destinationName)
  return (
    <Link to={`/trips/${trip.id}`} className="block rounded-xl focus:outline-none focus-visible:ring-2 focus-visible:ring-sky-500">
      <div className="h-full overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm transition hover:border-sky-300 hover:shadow-md">
        <DestinationImage src={place?.imageUrl} name={trip.destinationName} subtitle={place?.state} className="h-32 w-full" />
        <div className="p-4">
        <div className="flex items-start justify-between gap-2">
          <div>
            <h3 className="font-semibold text-slate-900">{trip.title}</h3>
            <p className="text-sm text-slate-500">
              {trip.destinationName}
              {trip.destinationCountry ? `, ${trip.destinationCountry}` : ''}
            </p>
          </div>
          <TripStatusBadge status={trip.status} />
        </div>
        <p className="mt-2 text-sm text-slate-600">
          {formatDate(trip.startDate)} - {formatDate(trip.endDate)} · {trip.travelerCount} traveller(s) · {humanize(trip.travelMode)}
        </p>
        <dl className="mt-3 grid grid-cols-3 gap-2 border-t border-slate-100 pt-3 text-xs">
          <div>
            <dt className="text-slate-400">Cap</dt>
            <dd className="font-medium text-slate-800">{formatMoney(trip.totalBudgetCap, trip.currencyCode)}</dd>
          </div>
          <div>
            <dt className="text-slate-400">Planned</dt>
            <dd className="font-medium text-slate-800">{budget.data ? formatMoney(budget.data.totalPlanned, trip.currencyCode) : '...'}</dd>
          </div>
          <div>
            <dt className="text-slate-400">Spent</dt>
            <dd className="font-medium text-slate-800">{budget.data ? formatMoney(budget.data.totalActual, trip.currencyCode) : '...'}</dd>
          </div>
        </dl>
        </div>
      </div>
    </Link>
  )
}

export default function DashboardPage() {
  const load = useCallback(() => tripApi.list(), [])
  const trips = useResource(load)
  return (
    <>
      <PageHeader
        title="Your trips"
        subtitle="Open a trip to see readiness, blockers and recovery options."
        actions={
          <Link to="/trips/new" className={buttonLinkClass}>
            Plan New Trip
          </Link>
        }
      />
      {trips.loading && <Spinner label="Loading trips..." />}
      <ErrorAlert error={trips.error} />
      {trips.data && trips.data.length === 0 && (
        <Empty>
          No trips yet. <Link className="font-medium text-sky-700 hover:underline" to="/trips/new">Plan your first trip</Link> - you can start from a destination or from a description of what you want.
        </Empty>
      )}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {trips.data?.map((t) => <TripCard key={t.id} trip={t} />)}
      </div>
    </>
  )
}
