import { api, call } from './client'
import type { BudgetCategory, BudgetItem, BudgetPreviewRequest, BudgetSummary, EstimateResponse } from './types'

export const budgetApi = {
  /** Four-tier estimate before a trip exists (computed by Spring Boot; nothing is stored). */
  preview: (body: BudgetPreviewRequest) => call<EstimateResponse>(api.post('/api/v1/budget/preview', body)),
  estimate: (tripId: number) => call<EstimateResponse>(api.post(`/api/v1/trips/${tripId}/budget/estimate`, {})),
  summary: (tripId: number) => call<BudgetSummary>(api.get(`/api/v1/trips/${tripId}/budget`)),
  addItem: (tripId: number, body: { category: BudgetCategory; plannedAmount: number; actualAmount?: number; notes?: string }) =>
    call<BudgetItem>(api.post(`/api/v1/trips/${tripId}/budget/items`, body)),
  updateItem: (tripId: number, itemId: number, body: { plannedAmount?: number; actualAmount?: number; notes?: string }) =>
    call<BudgetItem>(api.patch(`/api/v1/trips/${tripId}/budget/items/${itemId}`, body)),
}
