import type { ReadinessBand, TaskStatus, TripStatus } from '../api/types'
import { humanize } from '../lib/format'
import { Badge } from './ui'

export function TripStatusBadge({ status }: { status: TripStatus }) {
  const tone = { PLANNING: 'blue', PREPARING: 'violet', READY: 'green', IN_PROGRESS: 'green', COMPLETED: 'slate', CANCELLED: 'red' } as const
  return <Badge tone={tone[status]}>{humanize(status)}</Badge>
}

export function TaskStatusBadge({ status }: { status: TaskStatus }) {
  const tone = { PENDING: 'slate', IN_PROGRESS: 'blue', COMPLETED: 'green', OVERDUE: 'red', SKIPPED: 'slate', BLOCKED: 'amber' } as const
  return <Badge tone={tone[status]}>{status === 'OVERDUE' || status === 'BLOCKED' ? status : humanize(status)}</Badge>
}

export function BandBadge({ band }: { band: ReadinessBand }) {
  const tone = { ON_TRACK: 'green', AT_RISK: 'amber', OFF_TRACK: 'red' } as const
  return <Badge tone={tone[band]}>{humanize(band)}</Badge>
}
