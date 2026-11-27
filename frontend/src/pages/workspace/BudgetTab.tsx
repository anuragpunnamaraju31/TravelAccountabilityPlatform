import { useCallback, useState, type FormEvent } from 'react'
import { budgetApi } from '../../api/budgetApi'
import { BUDGET_CATEGORIES, BUDGET_TIERS, type BudgetCategory, type BudgetItem, type Trip } from '../../api/types'
import { Alert, Badge, Bar, Button, Card, ErrorAlert, Field, Input, Select, Spinner } from '../../components/ui'
import { useResource } from '../../hooks/useResource'
import { formatMoney, humanize } from '../../lib/format'

/** One editable budget line. Amounts are sent to the server as typed; nothing is computed here. */
function ItemRow({ tripId, item, currency, onSaved }: { tripId: number; item: BudgetItem; currency: string; onSaved: () => void }) {
  const [planned, setPlanned] = useState(String(item.plannedAmount))
  const [actual, setActual] = useState(String(item.actualAmount))
  const [notes, setNotes] = useState(item.notes ?? '')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const dirty = Number(planned) !== item.plannedAmount || Number(actual) !== item.actualAmount || notes !== (item.notes ?? '')

  async function save() {
    setBusy(true)
    setError(null)
    try {
      await budgetApi.updateItem(tripId, item.id, { plannedAmount: Number(planned), actualAmount: Number(actual), notes })
      onSaved()
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  const spentShare = item.plannedAmount > 0 ? item.actualAmount / item.plannedAmount : item.actualAmount > 0 ? 1 : 0
  return (
    <div className="rounded-lg border border-slate-200 p-3">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <p className="font-medium text-slate-900">{humanize(item.category)}</p>
        <p className="text-xs text-slate-500">{formatMoney(item.actualAmount, currency)} of {formatMoney(item.plannedAmount, currency)}</p>
      </div>
      <Bar value={spentShare} tone={spentShare > 1 ? 'red' : spentShare > 0.85 ? 'amber' : 'blue'} label={`${item.category} spent versus planned`} />
      <div className="mt-3 grid gap-2 sm:grid-cols-4">
        <Field label="Planned"><Input type="number" min={0} step="0.01" value={planned} onChange={(e) => setPlanned(e.target.value)} /></Field>
        <Field label="Actual spent"><Input type="number" min={0} step="0.01" value={actual} onChange={(e) => setActual(e.target.value)} /></Field>
        <div className="sm:col-span-2"><Field label="Notes"><Input maxLength={255} value={notes} onChange={(e) => setNotes(e.target.value)} /></Field></div>
      </div>
      <div className="mt-2 flex items-center gap-3">
        <Button size="sm" disabled={!dirty || busy} onClick={() => void save()}>{busy ? 'Saving...' : 'Save'}</Button>
        <ErrorAlert error={error} />
      </div>
    </div>
  )
}

function AddItemForm({ tripId, onAdded }: { tripId: number; onAdded: () => void }) {
  const [category, setCategory] = useState<BudgetCategory>('FOOD')
  const [planned, setPlanned] = useState('')
  const [actual, setActual] = useState('')
  const [notes, setNotes] = useState('')
  const [error, setError] = useState<unknown>(null)
  const [busy, setBusy] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await budgetApi.addItem(tripId, { category, plannedAmount: Number(planned), actualAmount: actual === '' ? undefined : Number(actual), notes: notes || undefined })
      setPlanned('')
      setActual('')
      setNotes('')
      onAdded()
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  return (
    <Card title="Add an expense or budget line">
      <form onSubmit={submit} className="grid gap-3 sm:grid-cols-5">
        <Field label="Category">
          <Select value={category} onChange={(e) => setCategory(e.target.value as BudgetCategory)}>
            {BUDGET_CATEGORIES.map((c) => <option key={c} value={c}>{humanize(c)}</option>)}
          </Select>
        </Field>
        <Field label="Planned"><Input type="number" min={0} step="0.01" required value={planned} onChange={(e) => setPlanned(e.target.value)} /></Field>
        <Field label="Actual (optional)"><Input type="number" min={0} step="0.01" value={actual} onChange={(e) => setActual(e.target.value)} /></Field>
        <Field label="Notes"><Input maxLength={255} value={notes} onChange={(e) => setNotes(e.target.value)} /></Field>
        <div className="flex items-end"><Button type="submit" disabled={busy}>{busy ? 'Adding...' : 'Add'}</Button></div>
      </form>
      <div className="mt-2"><ErrorAlert error={error} /></div>
    </Card>
  )
}

export default function BudgetTab({ trip }: { trip: Trip }) {
  const loadSummary = useCallback(() => budgetApi.summary(trip.id), [trip.id])
  const loadEstimate = useCallback(() => budgetApi.estimate(trip.id), [trip.id])
  const summary = useResource(loadSummary)
  const estimate = useResource(loadEstimate)

  if (summary.loading && !summary.data) return <Spinner label="Loading budget..." />
  const s = summary.data
  if (!s) return <ErrorAlert error={summary.error} />
  const cur = s.currencyCode
  const reserveShare = s.reservePlanned > 0 ? s.reserveRemaining / s.reservePlanned : 0

  return (
    <div className="space-y-5">
      <Card title="Overview">
        <dl className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
          {[
            ['Budget cap', formatMoney(s.totalBudgetCap, cur)],
            ['Planned', formatMoney(s.totalPlanned, cur)],
            ['Spent', formatMoney(s.totalActual, cur)],
            ['Cap remaining', formatMoney(s.remainingCap, cur)],
          ].map(([label, value]) => (
            <div key={label}>
              <dt className="text-xs text-slate-400">{label}</dt>
              <dd className="text-lg font-semibold text-slate-900">{value}</dd>
            </div>
          ))}
        </dl>
        {s.plannedExceedsCap && <div className="mt-3"><Alert tone="amber" title="Planned spending exceeds your cap">Reduce a category or raise the cap.</Alert></div>}
        <div className="mt-4">
          <div className="mb-1 flex justify-between text-xs text-slate-500">
            <span>Emergency reserve remaining</span>
            <span>{formatMoney(s.reserveRemaining, cur)} of {formatMoney(s.reservePlanned, cur)} planned</span>
          </div>
          <Bar value={reserveShare} tone={reserveShare < 0.25 ? 'red' : reserveShare < 0.6 ? 'amber' : 'green'} label="Emergency reserve remaining" />
          <p className="mt-1 text-xs text-slate-400">Recovery actions that expedite tasks draw from this reserve.</p>
        </div>
      </Card>

      <ErrorAlert error={summary.error} />
      <div>
        <h2 className="mb-2 text-base font-semibold text-slate-900">Planned vs. actual by category</h2>
        <div className="grid gap-3 lg:grid-cols-2">
          {BUDGET_CATEGORIES.map((category) => {
            const items = s.items.filter((i) => i.category === category)
            if (items.length === 0) {
              return (
                <div key={category} className="rounded-lg border border-dashed border-slate-300 p-3 text-sm text-slate-500">
                  <p className="font-medium text-slate-700">{humanize(category)}</p>
                  No line yet - add one below.
                </div>
              )
            }
            return items.map((item) => <ItemRow key={item.id} tripId={trip.id} item={item} currency={cur} onSaved={summary.reload} />)
          })}
        </div>
      </div>

      <AddItemForm tripId={trip.id} onAdded={summary.reload} />

      <Card title="Tier estimates for this trip" actions={<Badge tone="slate">Your tier: {humanize(trip.budgetTier)}</Badge>}>
        {estimate.loading && !estimate.data && <Spinner />}
        <ErrorAlert error={estimate.error} />
        {estimate.data && (
          <div className="grid grid-cols-2 gap-2 lg:grid-cols-4">
            {BUDGET_TIERS.map((tier) => (
              <div key={tier} className="rounded-lg border border-slate-200 p-3">
                <p className="text-xs text-slate-500">{humanize(tier)}</p>
                <p className="font-semibold text-slate-900">{formatMoney(estimate.data!.estimate.tiers[tier].total, estimate.data!.estimate.currencyCode)}</p>
                {tier === estimate.data!.highestAffordableTier && <Badge tone="green">Highest within cap</Badge>}
              </div>
            ))}
          </div>
        )}
        <p className="mt-2 text-xs text-slate-400">Computed by the server from a placeholder rate card (notional currency).</p>
      </Card>
    </div>
  )
}
