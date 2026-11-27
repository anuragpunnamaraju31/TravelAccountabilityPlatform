import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { Spinner } from './ui'

/** Renders child routes only for a signed-in user; otherwise redirects to /login and remembers the target. */
export default function ProtectedRoute() {
  const { user, initializing } = useAuth()
  const location = useLocation()
  if (initializing) {
    return (
      <div className="flex min-h-screen items-center justify-center">
        <Spinner label="Restoring your session..." />
      </div>
    )
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  return <Outlet />
}
