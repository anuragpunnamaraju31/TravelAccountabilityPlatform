import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../api/client'
import type { BudgetTier, EstimateResponse, RecommendationResult } from '../api/types'
import TripWizardPage from './TripWizardPage'

const mocks = vi.hoisted(() => ({
  aiApi: { recommendDestinations: vi.fn() },
  budgetApi: { preview: vi.fn() },
  tripApi: { create: vi.fn() },
}))
vi.mock('../api/aiApi', () => ({ aiApi: mocks.aiApi }))
vi.mock('../api/budgetApi', () => ({ budgetApi: mocks.budgetApi }))
vi.mock('../api/tripApi', () => ({ tripApi: mocks.tripApi }))
// Leaflet needs a real layout engine; the map has its own test.
vi.mock('../components/DestinationMap', () => ({
  default: ({ markers, ariaLabel }: { markers: Array<{ id: string; title: string }>; ariaLabel?: string }) => (
    <div role="region" aria-label={ariaLabel}>{markers.map((m) => <span key={m.id} data-testid="pin">{m.title}</span>)}</div>
  ),
}))

const tier = (t: BudgetTier, total: number) => ({ tier: t, total, byCategory: { TRANSPORTATION: 1, ACCOMMODATION: 2, FOOD: 3, LOCAL_TRANSPORTATION: 4, ACTIVITIES: 5, EMERGENCY_RESERVE: 6, MISCELLANEOUS: 7 } })
const estimate: EstimateResponse = {
  estimate: { currencyCode: 'INR', tiers: { MINIMUM: tier('MINIMUM', 1000), RECOMMENDED: tier('RECOMMENDED', 2000), COMFORTABLE: tier('COMFORTABLE', 3000), PREMIUM: tier('PREMIUM', 4000) } },
  tripBudgetTier: null, highestAffordableTier: 'COMFORTABLE',
}

const factor = (name: string, score: number, weight: number) => ({ name, score, weight, contribution: score * weight * 100, applied: true, detail: `${name} detail` })
const recs: RecommendationResult = {
  context: { durationDays: 3, travelers: 2, party: 'couple', budgetTier: 'MINIMUM', interests: ['relaxation'], energyLevel: 'low', crowdPreference: 'low', season: null, scope: null, extractionMethod: 'rules' },
  shortlistSize: 8, generatedBy: 'weighted-scoring',
  recommendations: ['Rishikesh', 'Munnar', 'Coorg'].map((name, i) => ({
    rank: i + 1, destinationId: name.toLowerCase(), name, country: 'India', region: 'Kerala', state: 'Kerala', latitude: 10.1 + i, longitude: 77 + i,
    imageUrl: 'https://example.test/' + name + '.jpg', nearestHub: 'Kochi airport', budgetTier: 'MINIMUM' as const, idealDurationDays: [2, 4] as [number, number],
    score: 90 - i, semanticSimilarity: 0.3,
    factors: [factor('interest_overlap', 1, 0.5), factor('budget_compatibility', 0.8, 0.5)], explanation: `${name} fits well.`, highlights: ['yoga'], visaAndPrepNotes: 'Domestic trip.',
  })),
}

function renderWizard() {
  return render(<MemoryRouter><TripWizardPage /></MemoryRouter>)
}

beforeEach(() => {
  vi.clearAllMocks()
  mocks.budgetApi.preview.mockResolvedValue(estimate)
})

describe('TripWizardPage', () => {
  it('Path B shows the Top-3 with transparent per-dimension bars and prefills the form on selection', async () => {
    mocks.aiApi.recommendDestinations.mockResolvedValue(recs)
    const user = userEvent.setup()
    renderWizard()

    await user.click(screen.getByRole('radio', { name: /Recommend a destination/ }))
    expect(screen.queryByLabelText('Trip title')).not.toBeInTheDocument() // form waits for a choice
    await user.type(screen.getByLabelText('Trip intent'), 'peaceful three-day trip with my wife, low budget')
    await user.click(screen.getByRole('button', { name: 'Recommend destinations' }))

    expect(mocks.aiApi.recommendDestinations).toHaveBeenCalledWith('peaceful three-day trip with my wife, low budget')
    const munnar = (await screen.findByRole('heading', { name: 'Munnar' })).closest('section')!
    expect(within(munnar).getByText('89.0 / 100')).toBeInTheDocument()
    expect(within(munnar).getByRole('list', { name: 'Score breakdown for Munnar' })).toBeInTheDocument()
    expect(within(munnar).getAllByRole('meter')).toHaveLength(2)
    expect(within(munnar).getByRole('img', { name: 'Munnar' })).toHaveAttribute('src', 'https://example.test/Munnar.jpg')
    expect(within(munnar).getByText(/Kerala, India/)).toBeInTheDocument()
    expect(within(screen.getByRole('region', { name: 'Map of the recommended destinations' })).getAllByTestId('pin')).toHaveLength(3)
    expect(within(munnar).getByText('Munnar fits well.')).toBeInTheDocument()

    await user.click(within(munnar).getByRole('button', { name: 'Use this destination' }))
    expect(screen.getByLabelText('Destination')).toHaveValue('Munnar')
    expect(screen.getByLabelText('Country (optional)')).toHaveValue('India')
    expect(screen.getByLabelText('Trip title')).toHaveValue('Trip to Munnar')
    expect(screen.getByLabelText('Travellers')).toHaveValue(2)
    expect(screen.getByLabelText(/^Currency/)).toHaveValue('INR')
  })

  it('offers Path A when the recommendation service is unavailable', async () => {
    mocks.aiApi.recommendDestinations.mockRejectedValue(new ApiError(503, 'AI_SERVICE_UNAVAILABLE', 'unavailable'))
    const user = userEvent.setup()
    renderWizard()
    await user.click(screen.getByRole('radio', { name: /Recommend a destination/ }))
    await user.type(screen.getByLabelText('Trip intent'), 'beach holiday')
    await user.click(screen.getByRole('button', { name: 'Recommend destinations' }))
    expect(await screen.findByText(/switch to Path A/)).toBeInTheDocument()
  })

  it('requests a four-tier budget preview from Spring Boot once the trip basics are filled in', async () => {
    const user = userEvent.setup()
    renderWizard()
    expect(screen.getByText(/Enter dates, travellers/)).toBeInTheDocument()

    await user.type(screen.getByLabelText('Departure date'), '2026-03-25')
    await user.type(screen.getByLabelText('Return date'), '2026-03-30')

    await waitFor(() => expect(mocks.budgetApi.preview).toHaveBeenCalled())
    expect(mocks.budgetApi.preview).toHaveBeenLastCalledWith(expect.objectContaining({ startDate: '2026-03-25', endDate: '2026-03-30', travelerCount: 2, travelMode: 'FLIGHT', accommodationTier: 'STANDARD' }))
    expect(await screen.findByText('Highest within your cap')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Premium/ }))
    expect(screen.getByRole('button', { name: /Premium/ })).toHaveAttribute('aria-pressed', 'true')
  })

  it('creates the trip with the selected tier and shows server validation errors', async () => {
    mocks.tripApi.create.mockRejectedValueOnce(new ApiError(400, 'INVALID_DATES', 'endDate must not be before startDate.'))
    const user = userEvent.setup()
    renderWizard()
    await user.type(screen.getByLabelText('Trip title'), 'Goa break')
    await user.type(screen.getByLabelText('Destination'), 'Goa')
    await user.type(screen.getByLabelText('Departure date'), '2026-03-25')
    await user.type(screen.getByLabelText('Return date'), '2026-03-20')
    await user.click(screen.getByRole('button', { name: 'Create trip' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('endDate must not be before startDate.')
    expect(mocks.tripApi.create).toHaveBeenCalledWith(expect.objectContaining({ title: 'Goa break', destinationName: 'Goa', budgetTier: 'RECOMMENDED', generateBudget: true, reservePercent: 0.1 }))
  })

  it('sends the chosen destination coordinates and INR when creating the trip', async () => {
    mocks.aiApi.recommendDestinations.mockResolvedValue(recs)
    mocks.tripApi.create.mockResolvedValue({ id: 99 })
    const user = userEvent.setup()
    renderWizard()
    await user.click(screen.getByRole('radio', { name: /Recommend a destination/ }))
    await user.type(screen.getByLabelText('Trip intent'), 'quiet hills')
    await user.click(screen.getByRole('button', { name: 'Recommend destinations' }))
    const munnar = (await screen.findByRole('heading', { name: 'Munnar' })).closest('section')!
    await user.click(within(munnar).getByRole('button', { name: 'Use this destination' }))
    await user.type(screen.getByLabelText('Departure date'), '2026-03-25')
    await user.type(screen.getByLabelText('Return date'), '2026-03-30')
    await user.click(screen.getByRole('button', { name: 'Create trip' }))
    await waitFor(() => expect(mocks.tripApi.create).toHaveBeenCalledWith(expect.objectContaining({
      destinationName: 'Munnar', destinationLat: 11.1, destinationLng: 78, currencyCode: 'INR',
    })))
  })

  it('Path A quick-pick fills the destination and a map pin from the curated list', async () => {
    const user = userEvent.setup()
    renderWizard()
    await user.click(screen.getByRole('button', { name: 'Hampi' }))
    expect(screen.getByLabelText('Destination')).toHaveValue('Hampi')
    expect(screen.getByLabelText('Country (optional)')).toHaveValue('India')
    expect(within(screen.getByRole('region', { name: 'Pick your destination on the map' })).getAllByTestId('pin')).toHaveLength(1)
  })

  it('previews budgets in rupees', async () => {
    const user = userEvent.setup()
    renderWizard()
    await user.type(screen.getByLabelText('Departure date'), '2026-03-25')
    await user.type(screen.getByLabelText('Return date'), '2026-03-30')
    expect(await screen.findByText('₹3,000')).toBeInTheDocument()
  })
})
