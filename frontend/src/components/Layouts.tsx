import { useState } from 'react'
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { Icon } from './Icons'
import './Layouts.css'

export function PublicLayout() {
  return (
    <div className="app-frame">
      <header className="site-header">
        <div className="page-width flex min-h-[76px] items-center justify-between gap-5">
          <Link className="brand-lockup" to="/" aria-label="Event Desk home">
            <span className="brand-mark" aria-hidden="true">
              <span />
              <span />
              <span />
            </span>
            <span>Event Desk</span>
          </Link>
          <nav className="flex items-center gap-2 sm:gap-6" aria-label="Main navigation">
            <NavLink className="header-events-link gap-1.5" to="/">
              <Icon name="calendar" size={16} />
              Find events
            </NavLink>
            <NavLink
              aria-label="Retrieve ticket"
              className="header-link gap-1.5"
              to="/tickets/lookup"
            >
              <Icon name="ticket" size={16} />
              <span className="header-label-full">Retrieve ticket</span>
              <span className="header-label-short">Ticket</span>
            </NavLink>
            <NavLink
              aria-label="Staff sign in"
              className="header-staff-link gap-1.5"
              to="/staff/login"
            >
              <Icon name="lock" size={16} />
              <span className="header-label-full">Staff sign in</span>
              <span className="header-label-short">Staff</span>
            </NavLink>
          </nav>
        </div>
      </header>
      <Outlet />
      <footer className="site-footer">
        <div className="page-width flex flex-wrap items-center justify-between gap-3 py-6 text-sm text-muted">
          <span>Event Desk</span>
          <span>Event details and ticket records are managed by the event team.</span>
        </div>
      </footer>
    </div>
  )
}

export function StaffLayout() {
  const { staff, signOut } = useAuth()
  const navigate = useNavigate()
  const [signingOut, setSigningOut] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function handleSignOut() {
    setError(null)
    setSigningOut(true)
    try {
      await signOut()
      navigate('/staff/login', { replace: true })
    } catch {
      setError('You could not be signed out. Check your connection and try again.')
    } finally {
      setSigningOut(false)
    }
  }

  return (
    <div className="app-frame">
      <header className="site-header">
        <div className="page-width flex min-h-[76px] items-center justify-between gap-4">
          <Link className="brand-lockup" to="/staff" aria-label="Staff dashboard">
            <span className="brand-mark" aria-hidden="true">
              <span />
              <span />
              <span />
            </span>
            <span>Event Desk</span>
            <span className="brand-divider" />
            <span className="text-sm font-medium text-muted">Staff</span>
          </Link>
          <div className="flex items-center gap-3">
            <span className="hidden text-sm font-medium text-muted sm:inline">
              {staff?.name}
            </span>
            <button
              className="button-secondary min-h-10 px-3 py-2"
              onClick={() => void handleSignOut()}
              disabled={signingOut}
            >
              <Icon name="logout" width={17} height={17} />
              <span className="hidden sm:inline">
                {signingOut ? 'Signing out' : 'Sign out'}
              </span>
            </button>
          </div>
        </div>
      </header>
      <div className="staff-nav-wrap">
        <nav className="page-width staff-nav" aria-label="Staff navigation">
          <NavLink end to="/staff">
            Events
          </NavLink>
          <span className="staff-nav-context">Staff workspace</span>
        </nav>
      </div>
      {error && (
        <div className="page-width pt-5">
          <p className="notice notice-error" role="alert">
            {error}
          </p>
        </div>
      )}
      <Outlet />
      <footer className="site-footer mt-auto">
        <div className="page-width py-6 text-sm text-muted">
          Staff access is protected by your Event Desk session.
        </div>
      </footer>
    </div>
  )
}
