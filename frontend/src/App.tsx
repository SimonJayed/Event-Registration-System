import { useEffect } from 'react'
import { BrowserRouter, Navigate, Outlet, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './auth/AuthProvider'
import { useAuth } from './auth/useAuth'
import { PublicLayout, StaffLayout } from './components/Layouts'
import { LoadingState } from './components/States'
import {
  AttendeesPage,
  AuditLogsPage,
  CheckInPage,
  EventDetailsPage,
  EventsPage,
  LandingPage,
  NotFoundPage,
  RegistrationPage,
  StaffDashboardPage,
  StaffEventEditPage,
  StaffEventLayout,
  StaffEventSelectPage,
  StaffLoginPage,
  StaffManagementPage,
  StaffMetricsDashboardPage,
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
        <Route index element={<LandingPage />} />
        <Route path="events" element={<EventsPage />} />
        <Route path="events/:eventId" element={<EventDetailsPage />} />
        <Route path="events/:eventId/register" element={<RegistrationPage />} />
        <Route path="tickets/lookup" element={<TicketLookupPage />} />
        <Route path="tickets/confirmation" element={<TicketConfirmationPage />} />
        <Route path="staff/login" element={<StaffLoginPage />} />
      </Route>
      <Route element={<RequireStaff />}>
        <Route path="staff" element={<StaffLayout />}>
          <Route index element={<StaffDashboardPage />} />
          <Route path="dashboard" element={<StaffMetricsDashboardPage />} />
          <Route path="attendees" element={<StaffEventSelectPage target="attendees" />} />
          <Route path="check-in" element={<StaffEventSelectPage target="check-in" />} />
          <Route path="audit-logs" element={<AuditLogsPage />} />
          <Route path="users" element={<StaffManagementPage />} />
          <Route path="events/:eventId" element={<StaffEventLayout />}>
            <Route index element={<CheckInPage />} />
            <Route path="attendees" element={<AttendeesPage />} />
            <Route path="edit" element={<StaffEventEditPage />} />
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
