import { api, call } from './client'
import type { Feedback, FeedbackRequest } from './types'

export const feedbackApi = {
  get: (tripId: number) => call<Feedback>(api.get(`/api/v1/trips/${tripId}/feedback`)),
  submit: (tripId: number, body: FeedbackRequest) => call<Feedback>(api.post(`/api/v1/trips/${tripId}/feedback`, body)),
}
