import { useCallback, useMemo, useState, type FormEvent } from 'react'
import { accountabilityApi } from '../../api/accountabilityApi'
import { ApiError, toApiError } from '../../api/client'
import { taskApi } from '../../api/taskApi'
import { SETTABLE_TASK_STATUSES, TASK_PRIORITIES, type CreateTaskRequest, type Task, type TaskPriority, type TaskStatus } from '../../api/types'
import { TaskStatusBadge } from '../../components/badges'
import { Alert, Badge, Button, Card, Empty, ErrorAlert, Field, Input, Select, Spinner } from '../../components/ui'
import { useResource } from '../../hooks/useResource'
import { formatDate, formatDateTime, formatMoney, humanize } from '../../lib/format'

const TASK_TYPES = ['DOCUMENT', 'BOOKING', 'HEALTH', 'FINANCE', 'PACKING', 'OTHER']

function AddTaskForm({ tripId, onAdded }: { tripId: number; onAdded: () => void }) {
  const [title, setTitle] = useState('')
  const [taskType, setTaskType] = useState('DOCUMENT')
  const [priority, setPriority] = useState<TaskPriority>('MEDIUM')
  const [deadline, setDeadline] = useState('')
  const [lead, setLead] = useState('1')
  const [cost, setCost] = useState('0')
  const [mandatory, setMandatory] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const fields = error instanceof ApiError ? error.fieldErrors : {}

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    const body: CreateTaskRequest = {
      title: title.trim(), taskType, priority, deadline,
      estimatedLeadDays: Number(lead), estimatedCost: Number(cost), mandatory,
    }
    try {
      await taskApi.create(tripId, body)
      setTitle('')
      onAdded()
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  return (
    <Card title="Add a task">
      <form onSubmit={submit} className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <div className="sm:col-span-2">
          <Field label="Title" error={fields.title}>
            <Input required maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} placeholder="e.g. Apply for visa" />
          </Field>
        </div>
        <Field label="Type">
          <Select value={taskType} onChange={(e) => setTaskType(e.target.value)}>
            {TASK_TYPES.map((t) => <option key={t} value={t}>{humanize(t)}</option>)}
          </Select>
        </Field>
        <Field label="Priority">
          <Select value={priority} onChange={(e) => setPriority(e.target.value as TaskPriority)}>
            {TASK_PRIORITIES.map((p) => <option key={p} value={p}>{humanize(p)}</option>)}
          </Select>
        </Field>
        <Field label="Deadline" error={fields.deadline}>
          <Input type="date" required value={deadline} onChange={(e) => setDeadline(e.target.value)} />
        </Field>
        <Field label="Lead time (days)" hint="Days the task needs once started" error={fields.estimatedLeadDays}>
          <Input type="number" min={0} max={3650} value={lead} onChange={(e) => setLead(e.target.value)} />
        </Field>
        <Field label="Estimated cost" error={fields.estimatedCost}>
          <Input type="number" min={0} step="0.01" value={cost} onChange={(e) => setCost(e.target.value)} />
        </Field>
        <label className="flex items-end gap-2 pb-2 text-sm text-slate-700">
          <input type="checkbox" checked={mandatory} onChange={(e) => setMandatory(e.target.checked)} /> Mandatory
        </label>
        <div className="sm:col-span-2 lg:col-span-4">
          <ErrorAlert error={error} />
          <Button type="submit" className="mt-2" disabled={busy}>{busy ? 'Adding...' : 'Add task'}</Button>
        </div>
      </form>
    </Card>
  )
}

/** Modal asking for the booking reference / PNR / note that proves a high-priority task is really done. */
function ProofDialog({ tripId, task, message, onClose, onDone }: { tripId: number; task: Task; message: string; onClose: () => void; onDone: () => void }) {
  const [reference, setReference] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await taskApi.update(tripId, task.id, { status: 'COMPLETED', verificationReference: reference.trim() })
      onDone()
    } catch (err) {
      setError(err)
      setBusy(false)
    }
  }

  return (
    <div className="fixed inset-0 z-50 grid place-items-center bg-slate-900/50 p-4">
      <form
        role="dialog"
        aria-modal="true"
        aria-labelledby="proof-title"
        onSubmit={submit}
        className="w-full max-w-md space-y-3 rounded-2xl bg-white p-5 shadow-xl"
      >
        <h2 id="proof-title" className="text-lg font-semibold text-slate-900">Verify “{task.title}”</h2>
        <p className="text-sm text-slate-600">{message}</p>
        <Field label="Booking reference / PNR / verification note">
          <Input autoFocus required maxLength={255} value={reference} onChange={(e) => setReference(e.target.value)} placeholder="e.g. PNR 2412345678" />
        </Field>
        <ErrorAlert error={error} />
        <div className="flex justify-end gap-2">
          <Button type="button" variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button>
          <Button type="submit" disabled={busy || reference.trim() === ''}>{busy ? 'Saving...' : 'Mark completed'}</Button>
        </div>
      </form>
    </div>
  )
}

export default function TasksTab({ tripId, currency }: { tripId: number; currency: string }) {
  const loadTasks = useCallback(() => taskApi.list(tripId), [tripId])
  const loadReadiness = useCallback(() => accountabilityApi.readiness(tripId), [tripId])
  const tasks = useResource(loadTasks)
  const readiness = useResource(loadReadiness)
  const [actionError, setActionError] = useState<unknown>(null)
  const [prereq, setPrereq] = useState('')
  const [dependent, setDependent] = useState('')
  const [depError, setDepError] = useState<unknown>(null)
  const [proof, setProof] = useState<{ task: Task; message: string } | null>(null)

  const list = tasks.data
  const byId = useMemo(() => new Map((list?.tasks ?? []).map((t) => [t.id, t])), [list])
  const critical = useMemo(() => new Set(readiness.data?.report.criticalIncompleteTasks.map((a) => a.taskId) ?? []), [readiness.data])
  const ordered = useMemo(() => {
    const position = new Map((list?.executionOrder ?? []).map((id, i) => [id, i]))
    return [...(list?.tasks ?? [])].sort((a, b) => (position.get(a.id) ?? 0) - (position.get(b.id) ?? 0))
  }, [list])
  const title = (id: number) => byId.get(id)?.title ?? `#${id}`

  const refresh = useCallback(() => {
    tasks.reload()
    readiness.reload()
  }, [tasks, readiness])

  async function run(action: () => Promise<unknown>) {
    setActionError(null)
    try {
      await action()
      refresh()
    } catch (err) {
      setActionError(err)
    }
  }

  /** Asks the server to complete; if it wants proof, prompts for it (the rule itself lives in Spring Boot). */
  async function changeStatus(t: Task, status: TaskStatus) {
    setActionError(null)
    try {
      await taskApi.update(tripId, t.id, { status })
      refresh()
    } catch (err) {
      const apiError = toApiError(err)
      if (apiError.code === 'VERIFICATION_REFERENCE_REQUIRED') setProof({ task: t, message: apiError.message })
      else setActionError(err)
    }
  }

  async function addDependency(e: FormEvent) {
    e.preventDefault()
    setDepError(null)
    try {
      await taskApi.addDependency(tripId, Number(prereq), Number(dependent))
      setPrereq('')
      setDependent('')
      refresh()
    } catch (err) {
      setDepError(err)
    }
  }

  if (tasks.loading && !list) return <Spinner label="Loading tasks..." />
  if (!list) return <ErrorAlert error={tasks.error} />

  const cyclePath = depError instanceof ApiError ? depError.cycle : null

  return (
    <div className="space-y-5">
      <Card title={`Tasks in execution order (${ordered.length})`}>
        <ErrorAlert error={actionError ?? tasks.error} />
        {ordered.length === 0 ? (
          <Empty>No tasks yet. Add the first one below - passport, visa and bookings are good starting points.</Empty>
        ) : (
          <ol className="space-y-2">
            {ordered.map((t: Task, index) => (
              <li key={t.id} className="rounded-lg border border-slate-200 p-3">
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div className="min-w-0">
                    <p className="font-medium text-slate-900">
                      <span className="mr-2 text-xs text-slate-400">{index + 1}.</span>
                      {t.title}
                      {!t.mandatory && <span className="ml-2 text-xs text-slate-400">(optional)</span>}
                    </p>
                    <div className="mt-1 flex flex-wrap items-center gap-1">
                      <TaskStatusBadge status={t.effectiveStatus} />
                      {t.effectiveStatus !== t.status && <Badge tone="slate" title="Status you set">set: {humanize(t.status)}</Badge>}
                      {t.verificationReference && (
                        <Badge tone="green" title={t.verifiedAt ? `Verified ${formatDateTime(t.verifiedAt)}` : 'Verified'}>Verified (Ref: {t.verificationReference})</Badge>
                      )}
                      {critical.has(t.id) && <Badge tone="red" title="Flagged by the readiness engine">CRITICAL</Badge>}
                      {(t.priority === 'CRITICAL' || t.priority === 'HIGH') && <Badge tone="violet">{humanize(t.priority)} priority</Badge>}
                      <Badge tone="slate">{humanize(t.taskType)}</Badge>
                    </div>
                    <p className="mt-1 text-xs text-slate-500">
                      Start by {formatDate(t.effectiveStartDeadline)} · deadline {formatDate(t.deadline)} · lead {t.estimatedLeadDays}d · cost {formatMoney(t.estimatedCost, currency)}
                    </p>
                    {t.blockingPrerequisiteIds.length > 0 && (
                      <p className="mt-1 text-xs text-amber-700">Waiting for: {t.blockingPrerequisiteIds.map(title).join(', ')}</p>
                    )}
                  </div>
                  <div className="flex items-center gap-2">
                    <Select
                      aria-label={`Status of ${t.title}`}
                      className="w-auto py-1 text-xs"
                      value={SETTABLE_TASK_STATUSES.includes(t.status) ? t.status : 'PENDING'}
                      onChange={(e) => void changeStatus(t, e.target.value as TaskStatus)}
                    >
                      {SETTABLE_TASK_STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
                    </Select>
                    <Button variant="ghost" size="sm" aria-label={`Delete ${t.title}`} onClick={() => void run(() => taskApi.remove(tripId, t.id))}>Delete</Button>
                  </div>
                </div>
              </li>
            ))}
          </ol>
        )}
      </Card>

      <Card title="Dependencies">
        <p className="mb-3 text-xs text-slate-500">"A must finish before B". The server rejects any link that would create a cycle.</p>
        <form onSubmit={addDependency} className="flex flex-wrap items-end gap-3">
          <Field label="Prerequisite (first)">
            <Select required value={prereq} onChange={(e) => setPrereq(e.target.value)}>
              <option value="">Select task...</option>
              {ordered.map((t) => <option key={t.id} value={t.id}>{t.title}</option>)}
            </Select>
          </Field>
          <Field label="Dependent (after)">
            <Select required value={dependent} onChange={(e) => setDependent(e.target.value)}>
              <option value="">Select task...</option>
              {ordered.map((t) => <option key={t.id} value={t.id}>{t.title}</option>)}
            </Select>
          </Field>
          <Button type="submit" disabled={!prereq || !dependent}>Add dependency</Button>
        </form>
        {cyclePath ? (
          <div className="mt-3">
            <Alert tone="red" title="Rejected: this would create a dependency cycle">
              <p className="font-mono text-xs">{cyclePath.map(title).join('  ->  ')}</p>
            </Alert>
          </div>
        ) : (
          <div className="mt-3"><ErrorAlert error={depError} /></div>
        )}
        {list.dependencies.length > 0 && (
          <ul className="mt-3 divide-y divide-slate-100 text-sm">
            {list.dependencies.map((d) => (
              <li key={d.id} className="flex items-center justify-between py-1.5">
                <span>{title(d.prerequisiteTaskId)} <span className="text-slate-400">-&gt;</span> {title(d.dependentTaskId)}</span>
                <Button variant="ghost" size="sm" onClick={() => void run(() => taskApi.removeDependency(tripId, d.id))}>Remove</Button>
              </li>
            ))}
          </ul>
        )}
      </Card>

      <AddTaskForm tripId={tripId} onAdded={refresh} />
      {proof && (
        <ProofDialog
          tripId={tripId}
          task={proof.task}
          message={proof.message}
          onClose={() => setProof(null)}
          onDone={() => {
            setProof(null)
            refresh()
          }}
        />
      )}
    </div>
  )
}
