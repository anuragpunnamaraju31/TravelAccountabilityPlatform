import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { ReadinessResponse, RecoveryResponse, Task, TaskList, Trip } from '../../api/types'
import AccountabilityTab from './AccountabilityTab'
import KnowledgeTab from './KnowledgeTab'
import TasksTab from './TasksTab'

const mocks = vi.hoisted(() => ({
  taskApi: { list: vi.fn(), addDependency: vi.fn(), create: vi.fn(), update: vi.fn(), remove: vi.fn(), removeDependency: vi.fn() },
  accountabilityApi: { readiness: vi.fn(), recovery: vi.fn(), applyRecovery: vi.fn() },
  aiApi: { ask: vi.fn(), explainReadiness: vi.fn() },
  notificationApi: { list: vi.fn(), dispatchAlerts: vi.fn() },
  feedbackApi: { get: vi.fn(), submit: vi.fn() },
}))
vi.mock('../../api/taskApi', () => ({ taskApi: mocks.taskApi }))
vi.mock('../../api/accountabilityApi', () => ({ accountabilityApi: mocks.accountabilityApi }))
vi.mock('../../api/aiApi', () => ({ aiApi: mocks.aiApi }))
vi.mock('../../api/notificationApi', () => ({ notificationApi: mocks.notificationApi }))
vi.mock('../../api/feedbackApi', () => ({ feedbackApi: mocks.feedbackApi }))

const task = (id: number, title: string, extra: Partial<Task> = {}): Task => ({
  id, title, description: null, taskType: 'DOCUMENT', priority: 'MEDIUM', status: 'PENDING', effectiveStatus: 'PENDING',
  blockingPrerequisiteIds: [], deadline: '2026-03-20', estimatedLeadDays: 5, effectiveStartDeadline: '2026-03-15',
  estimatedCost: 10, mandatory: true, completedAt: null, verificationReference: null, verifiedAt: null, ...extra,
})

const taskList: TaskList = {
  tasks: [task(1, 'Passport'), task(2, 'Visa', { effectiveStatus: 'BLOCKED', blockingPrerequisiteIds: [1] }), task(3, 'Flight', { effectiveStatus: 'OVERDUE' })],
  executionOrder: [1, 2, 3],
  dependencies: [{ id: 10, prerequisiteTaskId: 1, dependentTaskId: 2 }],
}

const assessment = (taskId: number, title: string) => ({
  taskId, title, mandatory: true, effectiveStatus: 'PENDING' as const, deadline: '2026-03-20', effectiveStartDeadline: '2026-02-27',
  earliestFinish: '2026-03-25', floatDays: -3, infeasible: true, overdue: false, blocksDownstream: true, onCriticalPath: true,
})

const readiness: ReadinessResponse = {
  tripId: 7, evaluatedOn: '2026-03-01', departure: '2026-03-25', daysToDeparture: 24,
  report: {
    strategy: 'DTRR', score: 38.5, band: 'OFF_TRACK', atRisk: true,
    factors: [{ name: 'dependency_feasibility', weight: 0.3, value: 0.2, contribution: 6, explanation: 'chain cannot fit' }],
    assessments: [assessment(1, 'Passport')], criticalIncompleteTasks: [assessment(1, 'Passport')], budgetShortfall: 0, scoreCapApplied: true,
  },
}

const recovery: RecoveryResponse = {
  tripId: 7, evaluatedOn: '2026-03-01',
  plan: {
    feasible: [{ type: 'EXPEDITE_PREREQUISITE', taskId: 1, description: "Expedite 'Passport' (saves 10 day(s))", reserveCost: 60, budgetRelief: 0, newDeadline: null, leadDaysSaved: 10, fullyResolves: true }],
    rejected: [{ type: 'EXPEDITE_PREREQUISITE', taskId: 2, reason: 'expedite surcharge 80.00 exceeds available emergency reserve 40.00' }],
  },
}

beforeEach(() => {
  vi.clearAllMocks()
  mocks.taskApi.list.mockResolvedValue(taskList)
  mocks.accountabilityApi.readiness.mockResolvedValue(readiness)
  mocks.accountabilityApi.recovery.mockResolvedValue(recovery)
})

describe('TasksTab', () => {
  it('lists tasks in execution order with BLOCKED / OVERDUE / CRITICAL badges from the server', async () => {
    render(<TasksTab tripId={7} currency="EUR" />)
    const items = await screen.findAllByRole('listitem')
    const taskItems = items.filter((li) => li.closest('ol'))
    expect(taskItems.map((li) => li.querySelector('p')?.textContent)).toEqual(['1.Passport', '2.Visa', '3.Flight'])
    expect(within(taskItems[1]!).getByText('BLOCKED')).toBeInTheDocument()
    expect(within(taskItems[1]!).getByText(/Waiting for: Passport/)).toBeInTheDocument()
    expect(within(taskItems[2]!).getByText('OVERDUE')).toBeInTheDocument()
    await waitFor(() => expect(within(taskItems[0]!).getByText('CRITICAL')).toBeInTheDocument())
  })

  it('shows the cycle path when Spring Boot rejects a dependency', async () => {
    mocks.taskApi.addDependency.mockRejectedValue(new ApiError(400, 'DEPENDENCY_CYCLE', 'cycle', { cycle: [3, 1, 2, 3] }))
    const user = userEvent.setup()
    render(<TasksTab tripId={7} currency="EUR" />)
    await screen.findByText('Dependencies')

    const [prereq, dependent] = screen.getAllByRole('combobox').filter((el) => (el as HTMLSelectElement).required)
    await user.selectOptions(prereq!, 'Flight')
    await user.selectOptions(dependent!, 'Passport')
    await user.click(screen.getByRole('button', { name: 'Add dependency' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Rejected: this would create a dependency cycle')
    expect(alert).toHaveTextContent('Flight -> Passport -> Visa -> Flight')
    expect(mocks.taskApi.addDependency).toHaveBeenCalledWith(7, 3, 1)
  })

  it('surfaces a server-side status rule violation', async () => {
    mocks.taskApi.update.mockRejectedValue(new ApiError(409, 'PREREQUISITES_INCOMPLETE', 'Complete the prerequisite tasks first.'))
    const user = userEvent.setup()
    render(<TasksTab tripId={7} currency="EUR" />)
    await user.selectOptions(await screen.findByLabelText('Status of Visa'), 'COMPLETED')
    expect(await screen.findByRole('alert')).toHaveTextContent('Complete the prerequisite tasks first.')
  })
})

describe('AccountabilityTab', () => {
  it('displays the server-computed score, factors, start-by dates and recovery options', async () => {
    render(<AccountabilityTab tripId={7} currency="INR" />)
    expect(await screen.findByRole('img', { name: /Readiness score 39 out of 100, Off track/ })).toBeInTheDocument()
    expect(screen.getByText('Dependency feasibility')).toBeInTheDocument()
    expect(screen.getAllByText(/Start by/)[0]).toHaveTextContent('27 Feb 2026')
    expect(screen.getByText(/Expedite 'Passport'/)).toBeInTheDocument()
    expect(screen.getByText(/Rejected actions \(1\)/)).toBeInTheDocument()
  })

  it('applies a recovery action only after an explicit confirmation step', async () => {
    mocks.accountabilityApi.applyRecovery.mockResolvedValue({ applied: recovery.plan.feasible[0], readiness })
    const user = userEvent.setup()
    render(<AccountabilityTab tripId={7} currency="INR" />)

    await user.click(await screen.findByRole('button', { name: 'Apply Recovery' }))
    expect(mocks.accountabilityApi.applyRecovery).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Confirm apply' }))
    await waitFor(() => expect(mocks.accountabilityApi.applyRecovery).toHaveBeenCalledWith(7, { type: 'EXPEDITE_PREREQUISITE', taskId: 1, confirmed: true }))
    expect(await screen.findByText('Applied')).toBeInTheDocument()
    expect(mocks.accountabilityApi.readiness).toHaveBeenCalledTimes(2) // reloaded from the server afterwards
  })

  it('labels the explanation as a fallback when the AI service is down', async () => {
    mocks.aiApi.explainReadiness.mockResolvedValue({
      tripId: 7, readinessScore: 38.5, band: 'OFF_TRACK', atRisk: true, explanation: 'Your readiness score is 38/100.', keyRisks: ['Passport'],
      nextSteps: ['Expedite passport'], source: 'DETERMINISTIC_FALLBACK', generatedBy: 'deterministic-template', aiAvailable: false,
    })
    const user = userEvent.setup()
    render(<AccountabilityTab tripId={7} currency="INR" />)
    await user.click(await screen.findByRole('button', { name: 'Explain my readiness' }))
    expect(await screen.findByText('Your readiness score is 38/100.')).toBeInTheDocument()
    expect(screen.getByText(/AI assistant is unavailable/)).toBeInTheDocument()
  })
})

describe('KnowledgeTab', () => {
  const trip = (status: Trip['status']): Trip => ({
    id: 7, title: 'T', destinationName: 'Goa', destinationCountry: 'India', startDate: '2026-03-25', endDate: '2026-03-30', travelerCount: 2,
    travelMode: 'FLIGHT', accommodationTier: 'STANDARD', budgetTier: 'RECOMMENDED', totalBudgetCap: null, currencyCode: 'USD', status, createdAt: '2026-03-01T00:00:00Z', destinationLat: null, destinationLng: null,
  })

  beforeEach(() => {
    mocks.notificationApi.list.mockResolvedValue([])
    mocks.feedbackApi.get.mockRejectedValue(new ApiError(404, 'FEEDBACK_NOT_FOUND', 'No feedback yet.'))
  })

  it('shows a grounded answer with its sources', async () => {
    mocks.aiApi.ask.mockResolvedValue({
      answer: 'Based on the travel knowledge base:\n- Start passport renewal early.', grounded: true, refused: false, topSimilarity: 0.4, termCoverage: 1,
      generatedBy: 'extractive-local', sources: [{ id: 'kb:1', title: 'Visa - Passport first', source: '01-visa.md', kind: 'knowledge', score: 0.4, excerpt: 'A passport is the first dependency' }],
    })
    const user = userEvent.setup()
    render(<MemoryRouter><KnowledgeTab trip={trip('PLANNING')} /></MemoryRouter>)
    await user.type(screen.getByLabelText('Your question'), 'When to renew my passport?')
    await user.click(screen.getByRole('button', { name: 'Ask' }))
    expect(await screen.findByText('Grounded in sources')).toBeInTheDocument()
    expect(screen.getByText(/Visa - Passport first/)).toBeInTheDocument()
  })

  it('clearly shows a refusal for an out-of-domain question', async () => {
    mocks.aiApi.ask.mockResolvedValue({
      answer: "I can't answer that from the travel knowledge base.", grounded: false, refused: true, topSimilarity: 0.05, termCoverage: 0, generatedBy: 'refusal-policy', sources: [],
    })
    const user = userEvent.setup()
    render(<KnowledgeTab trip={trip('PLANNING')} />)
    await user.type(screen.getByLabelText('Your question'), 'What is the stock price of Apple?')
    await user.click(screen.getByRole('button', { name: 'Ask' }))
    expect(await screen.findByText('Not covered by the knowledge base')).toBeInTheDocument()
    expect(screen.queryByText('Grounded in sources')).not.toBeInTheDocument()
  })

  it('degrades to a friendly message when the AI service is unavailable', async () => {
    mocks.aiApi.ask.mockRejectedValue(new ApiError(503, 'AI_SERVICE_UNAVAILABLE', 'The AI assistant is temporarily unavailable.'))
    const user = userEvent.setup()
    render(<KnowledgeTab trip={trip('PLANNING')} />)
    await user.type(screen.getByLabelText('Your question'), 'When to buy insurance?')
    await user.click(screen.getByRole('button', { name: 'Ask' }))
    expect(await screen.findByText('The Q&A assistant is unavailable right now.')).toBeInTheDocument()
  })

  it('enables the feedback form only once the trip is completed', async () => {
    const { unmount } = render(<KnowledgeTab trip={trip('PLANNING')} />)
    expect(await screen.findByText(/Feedback opens once the trip status is/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Submit feedback' })).not.toBeInTheDocument()
    unmount()

    render(<KnowledgeTab trip={trip('COMPLETED')} />)
    expect(await screen.findByRole('button', { name: 'Submit feedback' })).toBeInTheDocument()
  })
})

describe('TasksTab verification', () => {
  it('prompts for a booking reference when the server demands proof, then shows a Verified badge', async () => {
    mocks.taskApi.update
      .mockRejectedValueOnce(new ApiError(400, 'VERIFICATION_REFERENCE_REQUIRED', "Completing 'Passport' needs proof: send verificationReference with a booking ID, PNR or note."))
      .mockResolvedValueOnce(task(1, 'Passport', { status: 'COMPLETED', effectiveStatus: 'COMPLETED', verificationReference: 'PNR 123', verifiedAt: '2026-03-02T10:00:00Z' }))
    const user = userEvent.setup()
    render(<TasksTab tripId={7} currency="INR" />)
    await user.selectOptions(await screen.findByLabelText('Status of Passport'), 'COMPLETED')

    const dialog = await screen.findByRole('dialog', { name: /Verify .Passport./ })
    expect(dialog).toHaveTextContent('needs proof')
    expect(within(dialog).getByRole('button', { name: 'Mark completed' })).toBeDisabled()
    await user.type(within(dialog).getByLabelText('Booking reference / PNR / verification note'), 'PNR 123')
    mocks.taskApi.list.mockResolvedValue({
      ...taskList,
      tasks: [task(1, 'Passport', { status: 'COMPLETED', effectiveStatus: 'COMPLETED', verificationReference: 'PNR 123', verifiedAt: '2026-03-02T10:00:00Z' }), ...taskList.tasks.slice(1)],
    })
    await user.click(within(dialog).getByRole('button', { name: 'Mark completed' }))

    await waitFor(() => expect(mocks.taskApi.update).toHaveBeenLastCalledWith(7, 1, { status: 'COMPLETED', verificationReference: 'PNR 123' }))
    expect(await screen.findByText('Verified (Ref: PNR 123)')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('lets the user cancel the prompt without completing the task', async () => {
    mocks.taskApi.update.mockRejectedValue(new ApiError(400, 'VERIFICATION_REFERENCE_REQUIRED', 'Proof needed.'))
    const user = userEvent.setup()
    render(<TasksTab tripId={7} currency="INR" />)
    await user.selectOptions(await screen.findByLabelText('Status of Passport'), 'COMPLETED')
    await user.click(await screen.findByRole('button', { name: 'Cancel' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(mocks.taskApi.update).toHaveBeenCalledTimes(1)
  })

  it('completes without a prompt when the server does not require proof', async () => {
    mocks.taskApi.update.mockResolvedValue(task(1, 'Passport', { status: 'COMPLETED' }))
    const user = userEvent.setup()
    render(<TasksTab tripId={7} currency="INR" />)
    await user.selectOptions(await screen.findByLabelText('Status of Passport'), 'COMPLETED')
    await waitFor(() => expect(mocks.taskApi.update).toHaveBeenCalledWith(7, 1, { status: 'COMPLETED' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})
