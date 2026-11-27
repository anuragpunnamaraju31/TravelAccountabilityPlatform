// Types mirror the Spring Boot DTOs (camelCase JSON). Money (BigDecimal) arrives as a JSON number and is
// only ever displayed, never used for calculations in the browser.

export type TravelMode = 'FLIGHT' | 'TRAIN' | 'BUS' | 'CAR' | 'MIXED'
export type AccommodationTier = 'HOSTEL' | 'BUDGET' | 'STANDARD' | 'LUXURY'
export type BudgetTier = 'MINIMUM' | 'RECOMMENDED' | 'COMFORTABLE' | 'PREMIUM'
export type TripStatus = 'PLANNING' | 'PREPARING' | 'READY' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED'
export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL'
export type TaskStatus = 'PENDING' | 'IN_PROGRESS' | 'COMPLETED' | 'OVERDUE' | 'SKIPPED' | 'BLOCKED'
export type BudgetCategory =
  | 'TRANSPORTATION'
  | 'ACCOMMODATION'
  | 'FOOD'
  | 'LOCAL_TRANSPORTATION'
  | 'ACTIVITIES'
  | 'EMERGENCY_RESERVE'
  | 'MISCELLANEOUS'

export const TRAVEL_MODES: TravelMode[] = ['FLIGHT', 'TRAIN', 'BUS', 'CAR', 'MIXED']
export const ACCOMMODATION_TIERS: AccommodationTier[] = ['HOSTEL', 'BUDGET', 'STANDARD', 'LUXURY']
export const BUDGET_TIERS: BudgetTier[] = ['MINIMUM', 'RECOMMENDED', 'COMFORTABLE', 'PREMIUM']
export const TASK_PRIORITIES: TaskPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL']
export const BUDGET_CATEGORIES: BudgetCategory[] = [
  'TRANSPORTATION',
  'ACCOMMODATION',
  'FOOD',
  'LOCAL_TRANSPORTATION',
  'ACTIVITIES',
  'EMERGENCY_RESERVE',
  'MISCELLANEOUS',
]
/** Statuses a user may set directly; BLOCKED and OVERDUE are derived by the server. */
export const SETTABLE_TASK_STATUSES: TaskStatus[] = ['PENDING', 'IN_PROGRESS', 'COMPLETED', 'SKIPPED']

// ---- auth / user
export interface UserProfile {
  id: number
  email: string
  fullName: string
  travelPreferences: Record<string, unknown> | null
  createdAt: string
}
export interface AuthResponse {
  token: string
  tokenType: string
  expiresInSeconds: number
  user: UserProfile
}
export interface RegisterRequest {
  email: string
  password: string
  fullName: string
}
export interface LoginRequest {
  email: string
  password: string
}
export interface UpdateProfileRequest {
  fullName: string
  travelPreferences: Record<string, unknown> | null
}

// ---- trips
export interface Trip {
  id: number
  title: string
  destinationName: string
  destinationCountry: string | null
  startDate: string
  endDate: string
  travelerCount: number
  travelMode: TravelMode
  accommodationTier: AccommodationTier
  budgetTier: BudgetTier
  totalBudgetCap: number | null
  currencyCode: string
  status: TripStatus
  createdAt: string
  destinationLat: number | null
  destinationLng: number | null
}
export interface CreateTripRequest {
  title: string
  destinationName: string
  destinationCountry?: string
  startDate: string
  endDate: string
  travelerCount: number
  travelMode: TravelMode
  accommodationTier: AccommodationTier
  budgetTier: BudgetTier
  totalBudgetCap?: number
  currencyCode?: string
  generateBudget?: boolean
  reservePercent?: number
  destinationLat?: number
  destinationLng?: number
  /** Server default is true: create the dependency-aware starter task timeline. */
  autoGenerateTasks?: boolean
}

// ---- budget
export interface BudgetItem {
  id: number
  category: BudgetCategory
  plannedAmount: number
  actualAmount: number
  notes: string | null
}
export interface BudgetSummary {
  currencyCode: string
  totalBudgetCap: number | null
  items: BudgetItem[]
  totalPlanned: number
  totalActual: number
  reservePlanned: number
  reserveActual: number
  reserveRemaining: number
  remainingCap: number | null
  plannedExceedsCap: boolean
}
export interface TierBreakdown {
  tier: BudgetTier
  byCategory: Record<BudgetCategory, number>
  total: number
}
export interface BudgetEstimate {
  currencyCode: string
  tiers: Record<BudgetTier, TierBreakdown>
}
export interface EstimateResponse {
  estimate: BudgetEstimate
  tripBudgetTier: BudgetTier | null
  highestAffordableTier: BudgetTier | null
}
export interface BudgetPreviewRequest {
  startDate: string
  endDate: string
  travelerCount: number
  travelMode: TravelMode
  accommodationTier: AccommodationTier
  currencyCode?: string
  totalBudgetCap?: number
  reservePercent?: number
}

// ---- tasks
export interface Task {
  id: number
  title: string
  description: string | null
  taskType: string
  priority: TaskPriority
  status: TaskStatus
  effectiveStatus: TaskStatus
  blockingPrerequisiteIds: number[]
  deadline: string
  estimatedLeadDays: number
  effectiveStartDeadline: string
  estimatedCost: number
  mandatory: boolean
  completedAt: string | null
  /** Proof (PNR, booking id, policy number, note) recorded when the task was completed. */
  verificationReference: string | null
  verifiedAt: string | null
}
export interface TaskDependency {
  id: number
  prerequisiteTaskId: number
  dependentTaskId: number
}
export interface TaskList {
  tasks: Task[]
  executionOrder: number[]
  dependencies: TaskDependency[]
}
export interface CreateTaskRequest {
  title: string
  description?: string
  taskType: string
  priority: TaskPriority
  deadline: string
  estimatedLeadDays?: number
  estimatedCost?: number
  mandatory?: boolean
}
export interface UpdateTaskRequest {
  title?: string
  priority?: TaskPriority
  status?: TaskStatus
  deadline?: string
  estimatedLeadDays?: number
  estimatedCost?: number
  mandatory?: boolean
  verificationReference?: string
}

// ---- accountability
export type ReadinessBand = 'ON_TRACK' | 'AT_RISK' | 'OFF_TRACK'
export interface ReadinessFactor {
  name: string
  weight: number
  value: number
  contribution: number
  explanation: string
}
export interface TaskAssessment {
  taskId: number
  title: string
  mandatory: boolean
  effectiveStatus: TaskStatus
  deadline: string
  effectiveStartDeadline: string
  earliestFinish: string
  floatDays: number
  infeasible: boolean
  overdue: boolean
  blocksDownstream: boolean
  onCriticalPath: boolean
}
export interface ReadinessReport {
  strategy: string
  score: number
  band: ReadinessBand
  atRisk: boolean
  factors: ReadinessFactor[]
  assessments: TaskAssessment[]
  criticalIncompleteTasks: TaskAssessment[]
  budgetShortfall: number
  scoreCapApplied: boolean
}
export interface ReadinessResponse {
  tripId: number
  evaluatedOn: string
  departure: string
  daysToDeparture: number
  report: ReadinessReport
}
export type RecoveryActionType =
  | 'EXPEDITE_PREREQUISITE'
  | 'RESCHEDULE_DEPENDENT'
  | 'DROP_OPTIONAL_TASK'
  | 'REALLOCATE_RESERVE_BUDGET'
export interface RecoveryAction {
  type: RecoveryActionType
  taskId: number | null
  description: string
  reserveCost: number
  budgetRelief: number
  newDeadline: string | null
  leadDaysSaved: number
  fullyResolves: boolean
}
export interface RejectedAction {
  type: RecoveryActionType
  taskId: number | null
  reason: string
}
export interface RecoveryResponse {
  tripId: number
  evaluatedOn: string
  plan: { feasible: RecoveryAction[]; rejected: RejectedAction[] }
}
export interface ApplyRecoveryRequest {
  type: RecoveryActionType
  taskId: number | null
  confirmed: boolean
}
export interface ApplyRecoveryResponse {
  applied: RecoveryAction
  readiness: ReadinessResponse
}

// ---- AI (advisory only)
export interface TravelContext {
  durationDays: number | null
  travelers: number | null
  party: string | null
  budgetTier: BudgetTier | null
  interests: string[]
  energyLevel: string | null
  crowdPreference: string | null
  season: string | null
  scope: string | null
  extractionMethod: string
}
export interface FactorScore {
  name: string
  score: number
  weight: number
  contribution: number
  applied: boolean
  detail: string
}
export interface DestinationRecommendation {
  rank: number
  destinationId: string
  name: string
  country: string
  region: string
  state: string
  latitude: number
  longitude: number
  imageUrl: string
  nearestHub: string
  budgetTier: BudgetTier
  idealDurationDays: [number, number]
  score: number
  semanticSimilarity: number | null
  factors: FactorScore[]
  explanation: string
  highlights: string[]
  visaAndPrepNotes: string
}
export interface RecommendationResult {
  context: TravelContext
  shortlistSize: number
  recommendations: DestinationRecommendation[]
  generatedBy: string
}
export interface RagSource {
  id: string
  title: string
  source: string
  kind: string
  score: number
  excerpt: string
}
export interface AnswerResult {
  answer: string
  grounded: boolean
  refused: boolean
  topSimilarity: number
  termCoverage: number
  sources: RagSource[]
  generatedBy: string
}
export interface ReadinessExplanation {
  tripId: number
  readinessScore: number
  band: string
  atRisk: boolean
  explanation: string
  keyRisks: string[]
  nextSteps: string[]
  source: 'AI_SERVICE' | 'DETERMINISTIC_FALLBACK'
  generatedBy: string
  aiAvailable: boolean
}

// ---- notifications / feedback
export interface NotificationItem {
  id: number
  tripId: number | null
  channel: string
  subject: string
  body: string
  status: 'PENDING' | 'SENT' | 'LOGGED' | 'FAILED'
  scheduledFor: string
  sentAt: string | null
}
export interface DispatchAlertsResponse {
  alertCount: number
  alerts: string[]
  notification: NotificationItem | null
}
export interface FeedbackRequest {
  readinessAccuracyRating: number
  usefulnessRating: number
  comments?: string
}
export interface Feedback {
  id: number
  tripId: number
  readinessAccuracyRating: number
  usefulnessRating: number
  comments: string | null
  createdAt: string
}
