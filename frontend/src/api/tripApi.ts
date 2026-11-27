import { api, call } from './client'
import type { CreateTripRequest, Trip, TripStatus } from './types'

export const tripApi = {
  list: () => call<Trip[]>(api.get('/api/v1/trips')),
  get: (tripId: number) => call<Trip>(api.get(`/api/v1/trips/${tripId}`)),
  create: (body: CreateTripRequest) => call<Trip>(api.post('/api/v1/trips', body)),
  updateStatus: (tripId: number, status: TripStatus) =>
    call<Trip>(api.patch(`/api/v1/trips/${tripId}/status`, { status })),
}
