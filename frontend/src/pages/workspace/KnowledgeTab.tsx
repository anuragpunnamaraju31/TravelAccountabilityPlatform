import { useCallback, useState, type FormEvent } from 'react'
import { aiApi } from '../../api/aiApi'
import { ApiError } from '../../api/client'
import { feedbackApi } from '../../api/feedbackApi'
import { notificationApi } from '../../api/notificationApi'
import type { AnswerResult, DispatchAlertsResponse, Trip } from '../../api/types'
import { Alert, Badge, Button, Card, Empty, ErrorAlert, Field, Select, Spinner, Textarea } from '../../components/ui'
import { useResource } from '../../hooks/useResource'
import { formatDateTime, humanize } from '../../lib/format'

function AskPanel() {
  const [question, setQuestion] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const [answer, setAnswer] = useState<AnswerResult | null>(null)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    setAnswer(null)
    try {
      setAnswer(await aiApi.ask(question.trim()))
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  const unavailable = error instanceof ApiError && error.code === 'AI_SERVICE_UNAVAILABLE'
  return (
    <Card title="Ask the travel knowledge base">
      <p className="mb-3 text-xs text-slate-500">Answers come only from the curated guides (visas, packing and health, budget buffers, seasons, booking windows, insurance) and destination notes. If they do not cover your question, you will be told so.</p>
      <form onSubmit={submit} className="space-y-3">
        <Textarea rows={2} required minLength={3} maxLength={500} value={question} onChange={(e) => setQuestion(e.target.value)} placeholder="e.g. How early should I start a visa application?" aria-label="Your question" />
        <Button type="submit" disabled={busy || question.trim().length < 3}>{busy ? 'Searching...' : 'Ask'}</Button>
      </form>
      <div className="mt-3 space-y-3">
        {busy && <Spinner label="Searching the knowledge base..." />}
        {unavailable ? <Alert tone="amber" title="The Q&A assistant is unavailable right now.">The rest of the app is unaffected. Try again later.</Alert> : <ErrorAlert error={error} />}
        {answer && answer.refused && (
          <Alert tone="amber" title="Not covered by the knowledge base">
            {answer.answer}
            <p className="mt-1 text-xs">Best match score {answer.topSimilarity.toFixed(2)} was below the threshold, so no answer was generated.</p>
          </Alert>
        )}
        {answer && !answer.refused && (
          <div className="rounded-lg border border-emerald-200 bg-emerald-50/40 p-3">
            <div className="mb-2 flex items-center gap-2"><Badge tone="green">Grounded in sources</Badge><span className="text-xs text-slate-400">{answer.generatedBy}</span></div>
            <p className="whitespace-pre-wrap text-sm text-slate-800">{answer.answer}</p>
            <p className="mt-3 text-xs font-medium text-slate-600">Sources</p>
            <ul className="mt-1 space-y-1.5">
              {answer.sources.map((s) => (
                <li key={s.id} className="rounded border border-slate-200 bg-white p-2 text-xs">
                  <p className="font-medium text-slate-800">{s.title} <span className="font-normal text-slate-400">({s.source}, similarity {s.score.toFixed(2)})</span></p>
                  <p className="text-slate-500">{s.excerpt}</p>
                </li>
              ))}
            </ul>
          </div>
        )}
      </div>
    </Card>
  )
}

function AlertsPanel({ tripId }: { tripId: number }) {
  const loadList = useCallback(() => notificationApi.list(), [])
  const list = useResource(loadList)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const [result, setResult] = useState<DispatchAlertsResponse | null>(null)

  async function dispatch() {
    setBusy(true)
    setError(null)
    try {
      setResult(await notificationApi.dispatchAlerts(tripId))
      list.reload()
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  const mine = list.data?.filter((n) => n.tripId === tripId) ?? []
  return (
    <Card title="Alerts" actions={<Button variant="secondary" size="sm" onClick={() => void dispatch()} disabled={busy}>{busy ? 'Sending...' : 'Send alert summary'}</Button>}>
      <p className="mb-2 text-xs text-slate-500">Sends one e-mail summarising overdue, at-risk, blocked and budget alerts for mandatory tasks. Without SMTP configured on the server it is only recorded as "logged".</p>
      <ErrorAlert error={error} />
      {result && (
        result.alertCount === 0
          ? <Alert tone="green">Nothing needs attention, so no message was sent.</Alert>
          : (
            <Alert tone="blue" title={`${result.alertCount} alert(s) included`}>
              <ul className="list-disc pl-5">{result.alerts.map((a, i) => <li key={i}>{a}</li>)}</ul>
              {result.notification && <p className="mt-1 text-xs">Delivery status: <strong>{result.notification.status}</strong></p>}
            </Alert>
          )
      )}
      <h3 className="mt-4 text-sm font-medium text-slate-700">History for this trip</h3>
      {list.loading && !list.data && <Spinner />}
      {mine.length === 0 ? <Empty>No alerts sent yet.</Empty> : (
        <ul className="mt-1 divide-y divide-slate-100 text-sm">
          {mine.map((n) => (
            <li key={n.id} className="flex flex-wrap items-center justify-between gap-2 py-1.5">
              <span>{n.subject}</span>
              <span className="flex items-center gap-2 text-xs text-slate-500"><Badge tone={n.status === 'SENT' ? 'green' : n.status === 'FAILED' ? 'red' : 'slate'}>{n.status}</Badge>{formatDateTime(n.scheduledFor)}</span>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}

function FeedbackPanel({ trip }: { trip: Trip }) {
  const load = useCallback(() => feedbackApi.get(trip.id), [trip.id])
  const existing = useResource(load)
  const [accuracy, setAccuracy] = useState('4')
  const [usefulness, setUsefulness] = useState('4')
  const [comments, setComments] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const completed = trip.status === 'COMPLETED'

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await feedbackApi.submit(trip.id, { readinessAccuracyRating: Number(accuracy), usefulnessRating: Number(usefulness), comments: comments.trim() || undefined })
      existing.reload()
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  const given = existing.data
  const ratings = ['1', '2', '3', '4', '5']
  return (
    <Card title="Post-trip feedback">
      {existing.loading && !given && !existing.error && <Spinner />}
      {given ? (
        <div className="space-y-1 text-sm">
          <Alert tone="green">Thanks - your feedback was recorded on {formatDateTime(given.createdAt)}.</Alert>
          <p>Readiness accuracy: <strong>{given.readinessAccuracyRating}/5</strong> · Usefulness: <strong>{given.usefulnessRating}/5</strong></p>
          {given.comments && <p className="text-slate-600">"{given.comments}"</p>}
        </div>
      ) : !completed ? (
        <Alert tone="blue">Feedback opens once the trip status is <strong>Completed</strong>. Current status: {humanize(trip.status)}.</Alert>
      ) : (
        <form onSubmit={submit} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="How accurate was the readiness assessment? (1-5)">
              <Select value={accuracy} onChange={(e) => setAccuracy(e.target.value)}>{ratings.map((r) => <option key={r}>{r}</option>)}</Select>
            </Field>
            <Field label="How useful was the platform overall? (1-5)">
              <Select value={usefulness} onChange={(e) => setUsefulness(e.target.value)}>{ratings.map((r) => <option key={r}>{r}</option>)}</Select>
            </Field>
          </div>
          <Field label="Comments (optional)"><Textarea rows={3} maxLength={5000} value={comments} onChange={(e) => setComments(e.target.value)} /></Field>
          <ErrorAlert error={error} />
          <Button type="submit" disabled={busy}>{busy ? 'Submitting...' : 'Submit feedback'}</Button>
        </form>
      )}
    </Card>
  )
}

export default function KnowledgeTab({ trip }: { trip: Trip }) {
  return (
    <div className="space-y-5">
      <AskPanel />
      <AlertsPanel tripId={trip.id} />
      <FeedbackPanel trip={trip} />
    </div>
  )
}
