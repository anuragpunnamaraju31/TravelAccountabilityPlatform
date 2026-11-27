import { api, call } from './client'
import type { DispatchAlertsResponse, NotificationItem } from './types'

export const notificationApi = {
  list: () => call<NotificationItem[]>(api.get('/api/v1/notifications')),
  dispatchAlerts: (tripId: number) =>
    call<DispatchAlertsResponse>(api.post(`/api/v1/trips/${tripId}/notifications/dispatch-alerts`)),
}
