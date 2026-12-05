import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import type { StaffEvent, StaffProfile } from '../../api/types'
import { AuthContext, type AuthContextValue } from '../../auth/AuthContext'
import { StaffLayout } from '../../components/Layouts'
import { StaffDashboardPage } from '../../pages/staff/StaffDashboardPage'
import { StaffEventHeader } from '../../pages/staff/staffShared'

function makeAuthValue(staff: StaffProfile): AuthContextValue {
  return {
    staff,
    status: 'authenticated',
    ensureSession: async () => {},
    signIn: async () => {},
    signOut: async () => {},
  }
}

describe('Staff role-based UI visibility', () => {
  it('shows organizer role label and Create event action for ORGANIZER', () => {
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
          <StaffDashboardPage />
        </AuthContext.Provider>
      </MemoryRouter>,
    )

    expect(html).toContain('Ada Organizer')
    expect(html).toContain('role-badge')
    expect(html).toContain('Organizer')
    expect(html).toContain('Create event')
    expect(html).toContain('/assets/branding/avante-ticket-light.svg')
    expect(html).toContain('Dashboard')
    expect(html).toContain('Events')
    expect(html).toContain('Attendees')
    expect(html).toContain('Check-in')
    expect(html).toContain('Audit logs')
  })

  it('shows door staff role label and hides Create event action for DOOR_STAFF', () => {
    const authValue = makeAuthValue({
      id: 2,
      name: 'Ben Door',
      username: 'ben.door',
      role: 'DOOR_STAFF',
    })

    const html = renderToStaticMarkup(
      <MemoryRouter>
        <AuthContext.Provider value={authValue}>
          <StaffLayout />
          <StaffDashboardPage />
        </AuthContext.Provider>
      </MemoryRouter>,
    )

    expect(html).toContain('Ben Door')
    expect(html).toContain('role-badge')
    expect(html).toContain('Door staff')
    expect(html).not.toContain('Create event')
    expect(html).toContain('Events')
    expect(html).toContain('Attendees')
    expect(html).toContain('Check-in')
    expect(html).not.toContain('Audit logs')
  })

  it('shows Edit event, Close event, confirmation, and metrics on event details for ORGANIZER', () => {
    const sampleEvent: StaffEvent = {
      id: 12,
      title: 'Cebu Dev Meetup 2026',
      description: 'Community meetup',
      venue: 'Ayala Center Cebu',
      startsAt: '2026-12-20T18:00:00+08:00',
      endsAt: '2026-12-20T21:00:00+08:00',
      capacity: 30,
      registeredCount: 12,
      checkedInCount: 5,
      confirmedCount: 7,
      waitlistedCount: 2,
      cancelledCount: 1,
      noShowCount: 3,
      status: 'PUBLISHED',
    }

    const defaultHtml = renderToStaticMarkup(
      <MemoryRouter>
        <StaffEventHeader
          actionError={null}
          actionSuccess={null}
          busyAction={false}
          confirmClose={false}
          event={sampleEvent}
          isOrganizer={true}
          onCancelClose={() => {}}
          onConfirmClose={() => {}}
          onRequestClose={() => {}}
        />
      </MemoryRouter>,
    )

    expect(defaultHtml).toContain('aria-label="Edit event"')
    expect(defaultHtml).toContain('href="/staff/events/12/edit"')
    expect(defaultHtml).toContain('aria-label="Close event"')
    expect(defaultHtml).toContain('Capacity')
    expect(defaultHtml).toContain('Confirmed')
    expect(defaultHtml).toContain('Checked in')
    expect(defaultHtml).toContain('Waitlisted')
    expect(defaultHtml).toContain('Cancelled')
    expect(defaultHtml).toContain('No-shows')

    const confirmHtml = renderToStaticMarkup(
      <MemoryRouter>
        <StaffEventHeader
          actionError={null}
          actionSuccess='Updated "Cebu Dev Meetup 2026".'
          busyAction={false}
          confirmClose={true}
          event={sampleEvent}
          isOrganizer={true}
          onCancelClose={() => {}}
          onConfirmClose={() => {}}
          onRequestClose={() => {}}
        />
      </MemoryRouter>,
    )

    expect(confirmHtml).toContain('Confirm close')
    expect(confirmHtml).toContain('Keep open')
    expect(confirmHtml).toContain('Updated &quot;Cebu Dev Meetup 2026&quot;.')
  })

  it('hides Edit event and Close event on event details for DOOR_STAFF', () => {
    const sampleEvent: StaffEvent = {
      id: 12,
      title: 'Cebu Dev Meetup 2026',
      description: 'Community meetup',
      venue: 'Ayala Center Cebu',
      startsAt: '2026-12-20T18:00:00+08:00',
      endsAt: '2026-12-20T21:00:00+08:00',
      capacity: 30,
      registeredCount: 12,
      checkedInCount: 0,
      confirmedCount: 12,
      waitlistedCount: 0,
      cancelledCount: 0,
      noShowCount: null,
      status: 'PUBLISHED',
    }

    const html = renderToStaticMarkup(
      <MemoryRouter>
        <StaffEventHeader
          actionError={null}
          actionSuccess={null}
          busyAction={false}
          confirmClose={false}
          event={sampleEvent}
          isOrganizer={false}
          onCancelClose={() => {}}
          onConfirmClose={() => {}}
          onRequestClose={() => {}}
        />
      </MemoryRouter>,
    )

    expect(html).not.toContain('Edit event')
    expect(html).not.toContain('Close event')
    expect(html).not.toContain('Reopen event')
    expect(html).toContain('12 / 30')
  })

  it('shows Reopen only for non-ended closed events for ORGANIZER', () => {
    const closedFutureEvent: StaffEvent = {
      id: 15,
      title: 'Closed Future Event',
      description: 'Description',
      venue: 'Ayala Center Cebu',
      startsAt: '2030-12-20T18:00:00+08:00',
      endsAt: '2030-12-20T21:00:00+08:00',
      capacity: 30,
      registeredCount: 5,
      checkedInCount: 0,
      confirmedCount: 5,
      waitlistedCount: 0,
      cancelledCount: 0,
      noShowCount: null,
      status: 'CLOSED',
    }

    const reopenHtml = renderToStaticMarkup(
      <MemoryRouter>
        <StaffEventHeader
          actionError={null}
          actionSuccess={null}
          busyAction={false}
          confirmClose={false}
          confirmReopen={false}
          event={closedFutureEvent}
          isOrganizer={true}
          onCancelClose={() => {}}
          onCancelReopen={() => {}}
          onConfirmClose={() => {}}
          onConfirmReopen={() => {}}
          onRequestClose={() => {}}
          onRequestReopen={() => {}}
        />
      </MemoryRouter>,
    )
    expect(reopenHtml).toContain('aria-label="Reopen event"')

    const endedClosedHtml = renderToStaticMarkup(
      <MemoryRouter>
        <StaffEventHeader
          actionError={null}
          actionSuccess={null}
          busyAction={false}
          confirmClose={false}
          confirmReopen={false}
          event={{
            ...closedFutureEvent,
            startsAt: '2020-01-01T10:00:00+08:00',
            endsAt: '2020-01-01T12:00:00+08:00',
          }}
          isOrganizer={true}
          onCancelClose={() => {}}
          onCancelReopen={() => {}}
          onConfirmClose={() => {}}
          onConfirmReopen={() => {}}
          onRequestClose={() => {}}
          onRequestReopen={() => {}}
        />
      </MemoryRouter>,
    )
    expect(endedClosedHtml).not.toContain('aria-label="Reopen event"')
  })
})
