import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

beforeEach(() => {
  vi.resetModules()
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('API client', () => {
  it('sends session credentials and the fetched CSRF token on registration', async () => {
    const { api } = await import('../../api/client')
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'csrf-1' }))
      .mockResolvedValueOnce(jsonResponse({ ticketCode: 'EVT-123' }, 201))
    vi.stubGlobal('fetch', fetchMock)

    await api.events.register(4, {
      fullName: 'A. Attendee',
      email: 'attendee@example.com',
      mobile: '09171234567',
    })

    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(fetchMock.mock.calls[0][1]).toMatchObject({
      method: 'GET',
      credentials: 'include',
    })
    expect(fetchMock.mock.calls[1][0]).toBe('/api/events/4/registrations')
    expect(fetchMock.mock.calls[1][1]).toMatchObject({
      method: 'POST',
      credentials: 'include',
    })
    expect(new Headers(fetchMock.mock.calls[1][1]?.headers).get('X-XSRF-TOKEN')).toBe('csrf-1')
  })

  it('refreshes CSRF material after login and logout', async () => {
    const { api } = await import('../../api/client')
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'csrf-1' }))
      .mockResolvedValueOnce(
        jsonResponse({ id: 8, name: 'Staff User', username: 'staff', role: 'ORGANIZER' }),
      )
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'csrf-2' }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'csrf-3' }))
    vi.stubGlobal('fetch', fetchMock)

    await api.auth.login({ username: 'staff', password: 'example-password' })
    await api.auth.logout()

    expect(fetchMock).toHaveBeenCalledTimes(5)
    expect(new Headers(fetchMock.mock.calls[1][1]?.headers).get('X-XSRF-TOKEN')).toBe('csrf-1')
    expect(new Headers(fetchMock.mock.calls[3][1]?.headers).get('X-XSRF-TOKEN')).toBe('csrf-2')
    expect(fetchMock.mock.calls[4][0]).toBe('/api/auth/csrf')
    expect(fetchMock.mock.calls[4][1]).toMatchObject({ credentials: 'include' })
  })

  it('refreshes the CSRF token and retries once when a POST receives 403', async () => {
    const { api } = await import('../../api/client')
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'stale-csrf' }))
      .mockResolvedValueOnce(jsonResponse({ message: 'Access is denied.' }, 403))
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'fresh-csrf' }))
      .mockResolvedValueOnce(
        jsonResponse({ id: 8, name: 'Staff User', username: 'staff', role: 'ORGANIZER' }),
      )
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'post-login-csrf' }))
    vi.stubGlobal('fetch', fetchMock)

    const profile = await api.auth.login({ username: 'staff', password: 'example-password' })

    expect(profile.username).toBe('staff')
    expect(fetchMock).toHaveBeenCalledTimes(5)
    expect(new Headers(fetchMock.mock.calls[1][1]?.headers).get('X-XSRF-TOKEN')).toBe('stale-csrf')
    expect(new Headers(fetchMock.mock.calls[3][1]?.headers).get('X-XSRF-TOKEN')).toBe('fresh-csrf')
  })

  it('sends CSRF token on waitlist registration and ticket cancellation', async () => {
    const { api } = await import('../../api/client')
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'csrf-w1' }))
      .mockResolvedValueOnce(jsonResponse({ ticketCode: 'ERS-WAIT1', status: 'WAITLISTED' }, 201))
      .mockResolvedValueOnce(jsonResponse({ ticketCode: 'ERS-WAIT1', status: 'CANCELLED' }, 200))
    vi.stubGlobal('fetch', fetchMock)

    const waitlisted = await api.events.joinWaitlist(7, {
      fullName: 'Wait Attendee',
      email: 'wait@example.com',
      mobile: '09171234567',
    })
    const cancelled = await api.tickets.cancel({
      ticketCode: waitlisted.ticketCode,
      email: 'wait@example.com',
    })

    expect(waitlisted.status).toBe('WAITLISTED')
    expect(cancelled.status).toBe('CANCELLED')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/events/7/waitlist')
    expect(fetchMock.mock.calls[2][0]).toBe('/api/tickets/cancel')
    expect(new Headers(fetchMock.mock.calls[2][1]?.headers).get('X-XSRF-TOKEN')).toBe('csrf-w1')
  })

  it('supports staff event management, undo check-in, and CSV export URLs', async () => {
    const { api } = await import('../../api/client')
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'csrf-s1' }))
      .mockResolvedValueOnce(jsonResponse({ id: 9, status: 'DRAFT' }, 201))
      .mockResolvedValueOnce(jsonResponse({ id: 9, status: 'PUBLISHED' }, 200))
      .mockResolvedValueOnce(jsonResponse({ id: 1, status: 'CONFIRMED' }, 200))
    vi.stubGlobal('fetch', fetchMock)

    const created = await api.staff.createEvent({
      title: 'New Event',
      description: 'Desc',
      venue: 'Venue',
      startsAt: '2026-12-20T09:00:00+08:00',
      endsAt: '2026-12-20T17:00:00+08:00',
      capacity: 25,
    })
    const published = await api.staff.publishEvent(9)
    const undone = await api.staff.undoCheckIn(9, 'ERS-1234')

    expect(created.status).toBe('DRAFT')
    expect(published.status).toBe('PUBLISHED')
    expect(undone.status).toBe('CONFIRMED')
    expect(fetchMock.mock.calls[2][0]).toBe('/api/staff/events/9/publish')
    expect(fetchMock.mock.calls[3][0]).toBe('/api/staff/events/9/check-ins/undo')
    expect(api.staff.exportRegistrationsUrl(9, 'Alice')).toBe(
      '/api/staff/events/9/registrations/export?search=Alice',
    )
  })

  it('sends CSRF token for staff registration cancellation and waitlist promotion', async () => {
    const { api } = await import('../../api/client')
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'csrf-m17' }))
      .mockResolvedValueOnce(jsonResponse({ id: 12, status: 'CANCELLED' }, 200))
      .mockResolvedValueOnce(jsonResponse({ id: 15, status: 'CONFIRMED' }, 200))
    vi.stubGlobal('fetch', fetchMock)

    const cancelled = await api.staff.cancelRegistration(3, 12)
    const promoted = await api.staff.promoteNextWaitlisted(3)

    expect(cancelled.status).toBe('CANCELLED')
    expect(promoted.status).toBe('CONFIRMED')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/staff/events/3/registrations/12/cancel')
    expect(fetchMock.mock.calls[2][0]).toBe('/api/staff/events/3/waitlist/promote')
    expect(new Headers(fetchMock.mock.calls[1][1]?.headers).get('X-XSRF-TOKEN')).toBe('csrf-m17')
    expect(new Headers(fetchMock.mock.calls[2][1]?.headers).get('X-XSRF-TOKEN')).toBe('csrf-m17')
  })
})
