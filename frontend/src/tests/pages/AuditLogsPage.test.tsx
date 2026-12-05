import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import type { AuditLog, StaffProfile } from '../../api/types'
import { AuthContext, type AuthContextValue } from '../../auth/AuthContext'
import { StaffLayout } from '../../components/Layouts'
import { AuditLogsContent, AuditLogsPage } from '../../pages/AuditLogsPage'

function makeAuthValue(staff: StaffProfile): AuthContextValue {
  return {
    staff,
    status: 'authenticated',
    ensureSession: async () => {},
    signIn: async () => {},
    signOut: async () => {},
  }
}

const sampleLog: AuditLog = {
  id: 1,
  action: 'EVENT_PUBLISHED',
  targetType: 'EVENT',
  targetId: 42,
  details: 'Published event "Cebu Dev Meetup 2026"',
  actor: {
    id: 1,
    name: 'Ada Organizer',
    username: 'ada.org',
    role: 'ORGANIZER',
  },
  createdAt: '2026-12-05T10:00:00+08:00',
}

describe('AuditLogsPage role access and states', () => {
  it('shows Audit logs navigation and page access for ORGANIZER', () => {
    const authValue = makeAuthValue({
      id: 1,
      name: 'Ada Organizer',
      username: 'ada.org',
      role: 'ORGANIZER',
    })

    const html = renderToStaticMarkup(
      <MemoryRouter>
        <AuthContext.Provider value={authValue}>
          <StaffLayout />
          <AuditLogsPage />
        </AuthContext.Provider>
      </MemoryRouter>,
    )

    expect(html).toContain('Audit logs')
    expect(html).toContain('Loading audit logs')
    expect(html).not.toContain('Only organizers can view audit logs.')
  })

  it('hides Audit logs navigation and blocks view for DOOR_STAFF', () => {
    const authValue = makeAuthValue({
      id: 2,
      name: 'Ben Door',
      username: 'ben.door',
      role: 'DOOR_STAFF',
    })

    const navHtml = renderToStaticMarkup(
      <MemoryRouter>
        <AuthContext.Provider value={authValue}>
          <StaffLayout />
        </AuthContext.Provider>
      </MemoryRouter>,
    )
    expect(navHtml).not.toContain('Audit logs')

    const pageHtml = renderToStaticMarkup(
      <MemoryRouter>
        <AuthContext.Provider value={authValue}>
          <AuditLogsPage />
        </AuthContext.Provider>
      </MemoryRouter>,
    )
    expect(pageHtml).toContain('Only organizers can view audit logs.')
  })

  it('renders loading, empty, error, and populated states', () => {
    const loadingHtml = renderToStaticMarkup(
      <AuditLogsContent loading={true} error={null} logs={[]} onRetry={() => {}} />,
    )
    expect(loadingHtml).toContain('Loading audit logs')

    const emptyHtml = renderToStaticMarkup(
      <AuditLogsContent loading={false} error={null} logs={[]} onRetry={() => {}} />,
    )
    expect(emptyHtml).toContain('No audit activity yet')

    const errorHtml = renderToStaticMarkup(
      <AuditLogsContent
        loading={false}
        error="Could not load audit logs."
        logs={[]}
        onRetry={() => {}}
      />,
    )
    expect(errorHtml).toContain('Could not load audit logs.')

    const tableHtml = renderToStaticMarkup(
      <AuditLogsContent loading={false} error={null} logs={[sampleLog]} onRetry={() => {}} />,
    )
    expect(tableHtml).toContain('registration-cards mt-6 sm:hidden')
    expect(tableHtml).toContain('attendee-table-wrap mt-6 hidden sm:block')
    expect(tableHtml).toContain('Event published')
    expect(tableHtml).toContain('Ada Organizer')
    expect(tableHtml).toContain('EVENT #42')
    expect(tableHtml).toContain('Published event &quot;Cebu Dev Meetup 2026&quot;')
  })
})
