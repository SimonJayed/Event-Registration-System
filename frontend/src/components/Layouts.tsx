import { useEffect, useState } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigate, useParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { BrandMark } from './BrandMark'
import { Icon } from './Icons'
import '../styles/Layouts.css'

function SkipLink() {
  return (
    <a className="skip-link" href="#main-content">
      Skip to main content
    </a>
  )
}

export function PublicLayout() {
  const location = useLocation()
  const [openMenuPath, setOpenMenuPath] = useState<string | null>(null)
  const mobileMenuOpen = openMenuPath === location.pathname

  useEffect(() => {
    if (!mobileMenuOpen) return
    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setOpenMenuPath(null)
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [mobileMenuOpen])

  return (
    <div className="app-frame">
      <SkipLink />
      <header className="site-header">
        <div className="page-width flex min-h-[76px] items-center justify-between gap-3 sm:gap-5">
          <Link className="brand-lockup min-w-0" to="/" aria-label="avante home">
            <BrandMark />
          </Link>
          <nav className="hidden items-center gap-4 sm:flex" aria-label="Main navigation">
            <NavLink className="header-link gap-1.5" to="/events">
              <Icon name="calendar" size={16} />
              Find events
            </NavLink>
            <NavLink className="header-link gap-1.5" to="/tickets/lookup">
              <Icon name="ticket" size={16} />
              Retrieve ticket
            </NavLink>
            <NavLink className="header-staff-link gap-1.5" to="/staff/login">
              <Icon name="lock" size={16} />
              Staff sign in
            </NavLink>
          </nav>
          <button
            aria-controls="public-mobile-nav"
            aria-expanded={mobileMenuOpen}
            aria-label={mobileMenuOpen ? 'Close navigation menu' : 'Open navigation menu'}
            className="button-secondary min-h-11 shrink-0 px-3 py-2 sm:hidden"
            onClick={() =>
              setOpenMenuPath((current) =>
                current === location.pathname ? null : location.pathname,
              )
            }
            type="button"
          >
            <Icon name={mobileMenuOpen ? 'close' : 'menu'} size={18} />
            <span>Menu</span>
          </button>
        </div>
        {mobileMenuOpen && (
          <nav
            id="public-mobile-nav"
            className="mobile-nav-panel sm:hidden"
            aria-label="Mobile navigation"
          >
            <div className="page-width flex flex-col gap-1 py-3">
              <NavLink
                className="mobile-nav-link"
                onClick={() => setOpenMenuPath(null)}
                to="/events"
              >
                <Icon name="calendar" size={16} />
                Find events
              </NavLink>
              <NavLink
                className="mobile-nav-link"
                onClick={() => setOpenMenuPath(null)}
                to="/tickets/lookup"
              >
                <Icon name="ticket" size={16} />
                Retrieve ticket
              </NavLink>
              <NavLink
                className="mobile-nav-link mobile-nav-staff-link"
                onClick={() => setOpenMenuPath(null)}
                to="/staff/login"
              >
                <Icon name="lock" size={16} />
                Staff sign in
              </NavLink>
            </div>
          </nav>
        )}
      </header>
      <Outlet />
      <footer className="site-footer">
        <div className="page-width flex flex-wrap items-center justify-between gap-3 py-6 text-sm text-muted">
          <BrandMark size="sm" />
          <span>Free event registration and QR check-in for community events.</span>
        </div>
      </footer>
    </div>
  )
}

export function StaffLayout() {
  const { staff, signOut } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const { eventId } = useParams()
  const [signingOut, setSigningOut] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [openMenuPath, setOpenMenuPath] = useState<string | null>(null)
  const mobileMenuOpen = openMenuPath === location.pathname

  useEffect(() => {
    if (!mobileMenuOpen) return
    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setOpenMenuPath(null)
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [mobileMenuOpen])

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

  function renderNavLinks(onNavigate?: () => void) {
    const attendeesPath = eventId ? `/staff/events/${eventId}/attendees` : '/staff/attendees'
    const checkInPath = eventId ? `/staff/events/${eventId}` : '/staff/check-in'

    return (
      <>
        <NavLink className="staff-sidebar-link" onClick={onNavigate} to="/staff/dashboard">
          <Icon name="people" size={16} />
          <span>Dashboard</span>
        </NavLink>
        <NavLink className="staff-sidebar-link" end onClick={onNavigate} to="/staff">
          <Icon name="calendar" size={16} />
          <span>Events</span>
        </NavLink>
        <NavLink className="staff-sidebar-link" onClick={onNavigate} to={attendeesPath}>
          <Icon name="user" size={16} />
          <span>Attendees</span>
        </NavLink>
        <NavLink className="staff-sidebar-link" end onClick={onNavigate} to={checkInPath}>
          <Icon name="qr-code" size={16} />
          <span>Check-in</span>
        </NavLink>
        {staff?.role === 'ORGANIZER' && (
          <>
            <NavLink
              className="staff-sidebar-link"
              onClick={onNavigate}
              to="/staff/users"
            >
              <Icon name="people" size={16} />
              <span>Staff</span>
            </NavLink>
            <NavLink
              className="staff-sidebar-link"
              onClick={onNavigate}
              to="/staff/audit-logs"
            >
              <Icon name="clock" size={16} />
              <span>Audit logs</span>
            </NavLink>
          </>
        )}
      </>
    )
  }

  return (
    <div className="staff-shell">
      <SkipLink />
      <aside className="staff-sidebar hidden md:flex" aria-label="Staff sidebar">
        <div className="staff-sidebar-brand">
          <Link className="inline-flex items-center gap-2.5" to="/staff" aria-label="Staff dashboard">
            <img
              alt=""
              aria-hidden="true"
              className="h-8 w-auto shrink-0"
              src="/assets/branding/avante-ticket-light.svg"
            />
            <span className="font-brand text-xl font-bold tracking-tight text-paper">
              avante
            </span>
          </Link>
          <span className="mt-1 block text-xs font-medium text-blue-line/80">
            Management console
          </span>
        </div>

        <nav className="staff-sidebar-nav" aria-label="Staff navigation">
          {renderNavLinks()}
        </nav>

        <div className="staff-sidebar-footer">
          <div className="flex flex-wrap items-center gap-2">
            <span className="truncate text-sm font-medium text-paper">{staff?.name}</span>
            {staff?.role && (
              <span className="role-badge">
                {staff.role === 'ORGANIZER' ? 'Organizer' : 'Door staff'}
              </span>
            )}
          </div>
          <button
            aria-label="Sign out"
            className="staff-sidebar-signout mt-3"
            onClick={() => void handleSignOut()}
            disabled={signingOut}
            type="button"
          >
            <Icon name="logout" size={16} />
            <span>{signingOut ? 'Signing out' : 'Sign out'}</span>
          </button>
        </div>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="staff-mobile-header md:hidden">
          <div className="flex min-h-16 items-center justify-between gap-3 px-5">
            <Link className="inline-flex min-w-0 items-center gap-2" to="/staff" aria-label="Staff dashboard">
              <img
                alt=""
                aria-hidden="true"
                className="h-7 w-auto shrink-0"
                src="/assets/branding/avante-ticket-light.svg"
              />
              <span className="font-brand text-lg font-bold tracking-tight text-paper">
                avante
              </span>
            </Link>
            <div className="flex shrink-0 items-center gap-2">
              {staff?.role && (
                <span className="role-badge">
                  {staff.role === 'ORGANIZER' ? 'Organizer' : 'Door staff'}
                </span>
              )}
              <button
                aria-controls="staff-mobile-nav"
                aria-expanded={mobileMenuOpen}
                aria-label={mobileMenuOpen ? 'Close staff menu' : 'Open staff menu'}
                className="staff-mobile-menu-btn"
                onClick={() =>
                  setOpenMenuPath((current) =>
                    current === location.pathname ? null : location.pathname,
                  )
                }
                type="button"
              >
                <Icon name={mobileMenuOpen ? 'close' : 'menu'} size={18} />
                <span>Menu</span>
              </button>
            </div>
          </div>
          {mobileMenuOpen && (
            <nav
              id="staff-mobile-nav"
              className="border-t border-paper/15 px-5 py-3"
              aria-label="Staff mobile navigation"
            >
              <div className="flex flex-col gap-1">
                {renderNavLinks(() => setOpenMenuPath(null))}
              </div>
              <div className="mt-3 flex items-center justify-between gap-3 border-t border-paper/15 pt-3">
                <span className="truncate text-sm font-medium text-paper">{staff?.name}</span>
                <button
                  aria-label="Sign out"
                  className="staff-mobile-menu-btn"
                  onClick={() => void handleSignOut()}
                  disabled={signingOut}
                  type="button"
                >
                  <Icon name="logout" size={16} />
                  <span>{signingOut ? 'Signing out' : 'Sign out'}</span>
                </button>
              </div>
            </nav>
          )}
        </header>

        {error && (
          <div className="staff-content-width pt-5">
            <p className="notice notice-error" role="alert">
              {error}
            </p>
          </div>
        )}
        <Outlet />
      </div>
    </div>
  )
}
