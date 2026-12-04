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
    const { api } = await import('./client')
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
    const { api } = await import('./client')
    const fetchMock = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(jsonResponse({ headerName: 'X-XSRF-TOKEN', token: 'csrf-1' }))
      .mockResolvedValueOnce(
        jsonResponse({ id: 8, name: 'Staff User', username: 'staff', role: 'ROLE_STAFF' }),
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
})
