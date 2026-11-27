import { api, call } from './client'
import type { ApplyRecoveryRequest, ApplyRecoveryResponse, ReadinessResponse, RecoveryResponse } from './types'

const base = (tripId: number) => `/api/v1/trips/${tripId}/accountability`

export const accountabilityApi = {
  readiness: (tripId: number) => call<ReadinessResponse>(api.get(`${base(tripId)}/readiness`)),
  recovery: (tripId: number) => call<RecoveryResponse>(api.get(`${base(tripId)}/recovery`)),
  /** Applies one suggested action. The server re-checks feasibility and requires `confirmed: true`. */
  applyRecovery: (tripId: number, body: ApplyRecoveryRequest) =>
    call<ApplyRecoveryResponse>(api.post(`${base(tripId)}/recovery/apply`, body)),
}
