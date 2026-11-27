import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../api/client'
import type { Trip } from '../api/types'
import TripWorkspacePage from './TripWorkspacePage'

const mocks = vi.hoisted(() => ({ tripApi: { get: vi.fn(), updateStatus: vi.fn() } }))
vi.mock('../api/tripApi', () => ({ tripApi: mocks.tripApi }))
vi.mock('./workspace/AccountabilityTab', () => ({ default: () => <p>accountability tab</p> }))
vi.mock('./workspace/TasksTab', () => ({ default: () => <p>tasks tab</p> }))
vi.mock('./workspace/BudgetTab', () => ({ default: () => <p>budget tab</p> }))
vi.mock('./workspace/KnowledgeTab', () => ({ default: () => <p>knowledge tab</p> }))
vi.mock('../components/DestinationMap', () => ({
  default: ({ markers, ariaLabel }: { markers: Array<{ id: string; title: string }>; ariaLabel?: string }) => (
    <div role="region" aria-label={ariaLabel}>{markers.map((m) => <span key={m.id} data-testid="pin">{m.title}</span>)}</div>
  ),
}))

const trip = (extra: Partial<Trip> = {}): Trip => ({
  id: 7, title: 'Munnar break', destinationName: 'Munnar', destinationCountry: 'India', startDate: '2026-05-01', endDate: '2026-05-05',
  travelerCount: 2, travelMode: 'TRAIN', accommodationTier: 'STANDARD', budgetTier: 'RECOMMENDED', totalBudgetCap: 80000, currencyCode: 'INR',
  status: 'PLANNING', createdAt: '2026-03-01T00:00:00Z', destinationLat: 10.08917, destinationLng: 77.05972, ...extra,
})

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/trips/7']}>
      <Routes>
        <Route path="/trips/:tripId" element={<TripWorkspacePage />} />
      </Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  mocks.tripApi.get.mockResolvedValue(trip())
})

describe('TripWorkspacePage', () => {
  it('shows a destination photo banner, the map pin, regional context and the cap in rupees', async () => {
    renderPage()
    expect(await screen.findByText('Munnar break')).toBeInTheDocument()
    expect(screen.getAllByRole('img', { name: /Munnar/ }).length).toBeGreaterThan(0)
    expect(screen.getByRole('region', { name: 'Map showing Munnar' })).toHaveTextContent('Munnar')
    expect(screen.getByText(/Cochin International Airport/)).toBeInTheDocument()
    expect(screen.getByText(/cap ₹80,000/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Start Trip' })).toBeInTheDocument()
  })

  it('lists the exact blocking tasks when the departure gate refuses to start the trip', async () => {
    mocks.tripApi.updateStatus.mockRejectedValue(new ApiError(409, 'DEPARTURE_GATE_BLOCKED', 'Cannot move the trip yet: 2 mandatory task(s) are not completed and verified.', {
      blockingTasks: [{ taskId: 1, title: 'Book train tickets (IRCTC) to Munnar', reason: 'INCOMPLETE' }, { taskId: 2, title: 'Buy travel insurance', reason: 'UNVERIFIED' }],
      blockingTaskTitles: ['Book train tickets (IRCTC) to Munnar', 'Buy travel insurance'],
    }))
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Start Trip' }))

    const alert = (await screen.findByText('Departure gate: the trip cannot start yet')).closest('[role="status"]') as HTMLElement
    expect(alert).toBeInTheDocument()
    const items = within(alert).getAllByRole('listitem')
    expect(items[0]).toHaveTextContent('Book train tickets (IRCTC) to Munnar')
    expect(items[0]).toHaveTextContent('INCOMPLETE')
    expect(items[1]).toHaveTextContent('Buy travel insurance')
    expect(items[1]).toHaveTextContent('NEEDS PROOF')
    expect(mocks.tripApi.updateStatus).toHaveBeenCalledWith(7, 'IN_PROGRESS')

    await user.click(within(alert).getByRole('button', { name: 'Open Task Plan' }))
    expect(await screen.findByText('tasks tab')).toBeInTheDocument()
  })

  it('celebrates once the server lets the trip start', async () => {
    mocks.tripApi.updateStatus.mockResolvedValue(trip({ status: 'IN_PROGRESS' }))
    const user = userEvent.setup()
    renderPage()
    mocks.tripApi.get.mockResolvedValue(trip({ status: 'IN_PROGRESS' }))
    await user.click(await screen.findByRole('button', { name: 'Start Trip' }))
    expect(await screen.findByText('Trip Active — Bon Voyage!')).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Start Trip' })).not.toBeInTheDocument())
  })

  it('falls back to a India-wide map note when the trip has no saved location and no curated match', async () => {
    mocks.tripApi.get.mockResolvedValue(trip({ destinationName: 'Somewhere unlisted', destinationLat: null, destinationLng: null }))
    renderPage()
    expect(await screen.findByText(/No location saved for this trip yet/)).toBeInTheDocument()
    expect(screen.queryAllByTestId('pin')).toHaveLength(0)
  })
})
