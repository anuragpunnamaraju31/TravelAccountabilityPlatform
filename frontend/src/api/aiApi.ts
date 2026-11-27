import { api, call } from './client'
import type { AnswerResult, ReadinessExplanation, RecommendationResult } from './types'

// All AI calls go through Spring Boot, which validates them and applies timeouts and fallbacks.
export const aiApi = {
  recommendDestinations: (query: string) =>
    call<RecommendationResult>(api.post('/api/v1/ai/recommend-destinations', { query })),
  ask: (question: string) => call<AnswerResult>(api.post('/api/v1/ai/ask', { question })),
  explainReadiness: (tripId: number) =>
    call<ReadinessExplanation>(api.get(`/api/v1/trips/${tripId}/ai/explain-readiness`)),
}
