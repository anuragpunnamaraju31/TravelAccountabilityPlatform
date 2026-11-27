import { api, call } from './client'
import type { CreateTaskRequest, Task, TaskDependency, TaskList, UpdateTaskRequest } from './types'

const base = (tripId: number) => `/api/v1/trips/${tripId}/tasks`

export const taskApi = {
  list: (tripId: number) => call<TaskList>(api.get(base(tripId))),
  create: (tripId: number, body: CreateTaskRequest) => call<Task>(api.post(base(tripId), body)),
  update: (tripId: number, taskId: number, body: UpdateTaskRequest) =>
    call<Task>(api.patch(`${base(tripId)}/${taskId}`, body)),
  remove: (tripId: number, taskId: number) => call<void>(api.delete(`${base(tripId)}/${taskId}`)),
  addDependency: (tripId: number, prerequisiteTaskId: number, dependentTaskId: number) =>
    call<TaskDependency>(api.post(`${base(tripId)}/dependencies`, { prerequisiteTaskId, dependentTaskId })),
  removeDependency: (tripId: number, dependencyId: number) =>
    call<void>(api.delete(`${base(tripId)}/dependencies/${dependencyId}`)),
}
