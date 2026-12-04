import { useEffect } from 'react'
import { BrowserRouter, Navigate, Outlet, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './auth/AuthProvider'
import { useAuth } from './auth/useAuth'
import { PublicLayout, StaffLayout } from './components/Layouts'
import { LoadingState } from './components/States'
import {
  AttendeesPage,
  CheckInPage,
  EventDetailsPage,
  EventsPage,
  NotFoundPage,
  RegistrationPage,
  StaffDashboardPage,
  StaffEventLayout,
  StaffLoginPage,
  TicketConfirmationPage,
  TicketLookupPage,
} from './pages'

function RequireStaff() {
  const { status, ensureSession } = useAuth()

  useEffect(() => {
    if (status === 'idle') void ensureSession().catch(() => undefined)
  }, [status, ensureSession])

  if (status === 'idle' || status === 'checking') {
    return <LoadingState message="Checking staff session" />
  }

  if (status === 'error') {
    return (
      <main className="page-width py-16">
        <p className="notice notice-error" role="alert">
          Could not verify your staff session. Check your connection and try again.
        </p>
        <button className="button-secondary mt-5" onClick={() => void ensureSession(true)}>
          Try again
        </button>
      </main>
    )
  }

  if (status !== 'authenticated') {
    return <Navigate to="/staff/login" replace />
  }

  return <Outlet />
}

function AppRoutes() {
  return (
    <Routes>
      <Route element={<PublicLayout />}>
        <Route index element={<EventsPage />} />
        <Route path="events/:eventId" element={<EventDetailsPage />} />
        <Route path="events/:eventId/register" element={<RegistrationPage />} />
        <Route path="tickets/lookup" element={<TicketLookupPage />} />
        <Route path="tickets/confirmation" element={<TicketConfirmationPage />} />
        <Route path="staff/login" element={<StaffLoginPage />} />
      </Route>
      <Route element={<RequireStaff />}>
        <Route path="staff" element={<StaffLayout />}>
          <Route index element={<StaffDashboardPage />} />
          <Route path="events/:eventId" element={<StaffEventLayout />}>
            <Route index element={<CheckInPage />} />
            <Route path="attendees" element={<AttendeesPage />} />
          </Route>
        </Route>
      </Route>
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <AppRoutes />
      </AuthProvider>
    </BrowserRouter>
  )
}
