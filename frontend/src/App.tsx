import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import Layout from './components/Layout'
import ProtectedRoute from './components/ProtectedRoute'
import DashboardPage from './pages/DashboardPage'
import LandingPage from './pages/LandingPage'
import LoginPage from './pages/LoginPage'
import ProfilePage from './pages/ProfilePage'
import RegisterPage from './pages/RegisterPage'
import { Spinner } from './components/ui'

// The two pages that embed Leaflet maps are loaded on demand to keep the first load small.
const TripWizardPage = lazy(() => import('./pages/TripWizardPage'))
const TripWorkspacePage = lazy(() => import('./pages/TripWorkspacePage'))

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<LandingPage />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route element={<ProtectedRoute />}>
        <Route element={<Layout />}>
          <Route path="dashboard" element={<DashboardPage />} />
          <Route path="trips/new" element={<Suspense fallback={<Spinner />}><TripWizardPage /></Suspense>} />
          <Route path="trips/:tripId" element={<Suspense fallback={<Spinner />}><TripWorkspacePage /></Suspense>} />
          <Route path="profile" element={<ProfilePage />} />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
