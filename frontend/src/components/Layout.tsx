import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { Button, cx } from './ui'

const link = ({ isActive }: { isActive: boolean }) =>
  cx('rounded-md px-3 py-1.5 text-sm font-medium', isActive ? 'bg-sky-50 text-sky-700' : 'text-slate-600 hover:bg-slate-100')

export default function Layout() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-10 border-b border-slate-200 bg-white/90 backdrop-blur">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-2 px-4 py-2.5">
          <Link to="/dashboard" className="flex items-center gap-2 font-bold text-slate-900">
            <span aria-hidden className="grid h-7 w-7 place-items-center rounded-lg bg-sky-600 text-sm text-white">T</span>
            Travel Accountability
          </Link>
          <nav className="flex items-center gap-1" aria-label="Main">
            <NavLink to="/dashboard" end className={link}>Trips</NavLink>
            <NavLink to="/trips/new" className={link}>Plan a trip</NavLink>
            <NavLink to="/profile" className={link}>Profile</NavLink>
            <span className="mx-2 hidden text-sm text-slate-500 sm:inline">{user?.fullName}</span>
            <Button
              variant="secondary"
              size="sm"
              onClick={() => {
                logout()
                navigate('/')
              }}
            >
              Sign out
            </Button>
          </nav>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-4 py-6">
        <Outlet />
      </main>
    </div>
  )
}
