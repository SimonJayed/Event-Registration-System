import type {
  AuditAction,
  AuditLog,
  CheckInResult,
  CreateStaffUserInput,
  CsrfToken,
  EventDetail,
  EventListItem,
  EventStatus,
  PageResponse,
  RegistrationStatus,
  ResetStaffPasswordResponse,
  StaffEvent,
  StaffEventInput,
  StaffProfile,
  StaffRegistration,
  StaffRegistrations,
  StaffRegistrationsPage,
  StaffUserAccount,
  Ticket,
  UpdateStaffUserInput,
} from './types'

const apiBaseUrl = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/$/, '')
const unsafeMethods = new Set(['POST', 'PUT', 'PATCH', 'DELETE'])

export class ApiError extends Error {
  readonly status: number
  readonly code: string | null
  readonly fieldErrors: Record<string, string>

  constructor(
    message: string,
    status: number,
    code: string | null = null,
    fieldErrors: Record<string, string> = {},
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

let csrfToken: CsrfToken | null = null
let csrfRequest: Promise<CsrfToken> | null = null

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

function toFieldErrors(value: unknown): Record<string, string> {
  if (!isRecord(value)) return {}
  return Object.fromEntries(
    Object.entries(value).filter(
      (entry): entry is [string, string] => typeof entry[1] === 'string',
    ),
  )
}

async function readJson(response: Response): Promise<unknown> {
  try {
    return await response.json()
  } catch {
    return null
  }
}

async function parseError(response: Response): Promise<ApiError> {
  const body = await readJson(response)
  const message =
    isRecord(body) && typeof body.message === 'string'
      ? body.message
      : `The request failed (${response.status}). Please try again.`
  const code =
    isRecord(body) && typeof body.error === 'string' ? body.error : null
  const fieldErrors = isRecord(body) ? toFieldErrors(body.fieldErrors) : {}
  return new ApiError(message, response.status, code, fieldErrors)
}

async function fetchCsrfToken(force = false): Promise<CsrfToken> {
  if (!force && csrfToken) return csrfToken
  if (!force && csrfRequest) return csrfRequest

  csrfRequest = (async () => {
    const response = await fetch(`${apiBaseUrl}/auth/csrf`, {
      method: 'GET',
      credentials: 'include',
      headers: { Accept: 'application/json' },
    })
    if (!response.ok) throw await parseError(response)

    const body: unknown = await readJson(response)
    if (
      !isRecord(body) ||
      typeof body.headerName !== 'string' ||
      typeof body.token !== 'string'
    ) {
      throw new ApiError(
        'The server returned an invalid CSRF token response.',
        response.status,
      )
    }

    csrfToken = { headerName: body.headerName, token: body.token }
    return csrfToken
  })()

  try {
    return await csrfRequest
  } finally {
    csrfRequest = null
  }
}

async function request<T>(
  path: string,
  options: {
    method?: string
    body?: unknown
    headers?: HeadersInit
  } = {},
): Promise<T> {
  const method = (options.method ?? 'GET').toUpperCase()
  const headers = new Headers(options.headers)
  headers.set('Accept', 'application/json')

  let body: string | undefined
  if (options.body !== undefined) {
    headers.set('Content-Type', 'application/json')
    body = JSON.stringify(options.body)
  }

  if (unsafeMethods.has(method)) {
    const csrf = await fetchCsrfToken()
    headers.set(csrf.headerName, csrf.token)
  }

  let response = await fetch(`${apiBaseUrl}${path}`, {
    method,
    credentials: 'include',
    headers,
    body,
  })

  if (response.status === 403 && unsafeMethods.has(method)) {
    clearCsrfToken()
    const freshCsrf = await fetchCsrfToken(true)
    const retryHeaders = new Headers(headers)
    retryHeaders.set(freshCsrf.headerName, freshCsrf.token)
    response = await fetch(`${apiBaseUrl}${path}`, {
      method,
      credentials: 'include',
      headers: retryHeaders,
      body,
    })
  }

  if (
    typeof window !== 'undefined' &&
    response.status === 401 &&
    (path.startsWith('/staff/') ||
      path === '/auth/me' ||
      path === '/auth/logout')
  ) {
    window.dispatchEvent(new Event('eventdesk:session-expired'))
  }

  if (!response.ok) throw await parseError(response)
  if (response.status === 204) return undefined as T

  const responseBody = await readJson(response)
  if (responseBody === null) {
    throw new ApiError('The server returned an unreadable response.', response.status)
  }
  return responseBody as T
}

function clearCsrfToken() {
  csrfToken = null
  csrfRequest = null
}

export const api = {
  events: {
    list: () => request<EventListItem[]>('/events'),
    listPaged: (params: {
      page: number
      size: number
      search?: string
      availability?: 'all' | 'open' | 'full'
    }) => {
      const qs = new URLSearchParams({
        page: String(Math.max(0, params.page - 1)),
        size: String(params.size),
      })
      if (params.search?.trim()) qs.set('search', params.search.trim())
      if (params.availability && params.availability !== 'all') {
        qs.set('availability', params.availability)
      }
      return request<PageResponse<EventListItem>>(`/events?${qs.toString()}`)
    },
    get: (eventId: number) => request<EventDetail>(`/events/${eventId}`),
    register: (
      eventId: number,
      attendee: { fullName: string; email: string; mobile: string },
    ) =>
      request<Ticket>(`/events/${eventId}/registrations`, {
        method: 'POST',
        body: attendee,
      }),
    joinWaitlist: (
      eventId: number,
      attendee: { fullName: string; email: string; mobile: string },
    ) =>
      request<Ticket>(`/events/${eventId}/waitlist`, {
        method: 'POST',
        body: attendee,
      }),
  },
  tickets: {
    lookup: (details: { ticketCode: string; email?: string; mobile?: string }) =>
      request<Ticket>('/tickets/lookup', { method: 'POST', body: details }),
    cancel: (details: { ticketCode: string; email?: string; mobile?: string }) =>
      request<Ticket>('/tickets/cancel', { method: 'POST', body: details }),
  },
  auth: {
    async login(credentials: { username: string; password: string }) {
      const profile = await request<StaffProfile>('/auth/login', {
        method: 'POST',
        body: credentials,
      })
      clearCsrfToken()
      await fetchCsrfToken(true)
      return profile
    },
    me: () => request<StaffProfile>('/auth/me'),
    async logout() {
      await request<void>('/auth/logout', { method: 'POST' })
      clearCsrfToken()
      await fetchCsrfToken(true)
    },
    changePassword: (currentPassword: string, newPassword: string) =>
      request<StaffProfile>('/auth/change-password', {
        method: 'POST',
        body: { currentPassword, newPassword },
      }),
  },
  staff: {
    events: () => request<StaffEvent[]>('/staff/events'),
    eventsPaged: (params: {
      page: number
      size: number
      search?: string
      status?: 'ALL' | EventStatus
      lifecycle?: 'ALL' | 'DRAFT' | 'UPCOMING' | 'ONGOING' | 'CLOSED' | 'ENDED'
    }) => {
      const qs = new URLSearchParams({
        page: String(Math.max(0, params.page - 1)),
        size: String(params.size),
      })
      if (params.search?.trim()) qs.set('search', params.search.trim())
      if (params.status && params.status !== 'ALL') qs.set('status', params.status)
      if (params.lifecycle && params.lifecycle !== 'ALL') qs.set('lifecycle', params.lifecycle)
      return request<PageResponse<StaffEvent>>(`/staff/events?${qs.toString()}`)
    },
    createEvent: (details: StaffEventInput) =>
      request<StaffEvent>('/staff/events', { method: 'POST', body: details }),
    updateEvent: (eventId: number, details: StaffEventInput) =>
      request<StaffEvent>(`/staff/events/${eventId}`, {
        method: 'PUT',
        body: details,
      }),
    publishEvent: (eventId: number) =>
      request<StaffEvent>(`/staff/events/${eventId}/publish`, { method: 'POST' }),
    closeEvent: (eventId: number) =>
      request<StaffEvent>(`/staff/events/${eventId}/close`, { method: 'POST' }),
    reopenEvent: (eventId: number) =>
      request<StaffEvent>(`/staff/events/${eventId}/reopen`, { method: 'POST' }),
    registrations: (eventId: number, search: string) => {
      const query = search ? `?search=${encodeURIComponent(search)}` : ''
      return request<StaffRegistrations>(
        `/staff/events/${eventId}/registrations${query}`,
      )
    },
    registrationsPaged: (
      eventId: number,
      params: {
        page: number
        size: number
        search?: string
        status?: 'ALL' | RegistrationStatus
      },
    ) => {
      const qs = new URLSearchParams({
        page: String(Math.max(0, params.page - 1)),
        size: String(params.size),
      })
      if (params.search?.trim()) qs.set('search', params.search.trim())
      if (params.status && params.status !== 'ALL') qs.set('status', params.status)
      return request<StaffRegistrationsPage>(
        `/staff/events/${eventId}/registrations?${qs.toString()}`,
      )
    },
    exportRegistrationsUrl: (eventId: number, search: string) => {
      const query = search ? `?search=${encodeURIComponent(search)}` : ''
      return `${apiBaseUrl}/staff/events/${eventId}/registrations/export${query}`
    },
    checkIn: (eventId: number, ticketCode: string) =>
      request<CheckInResult>(`/staff/events/${eventId}/check-ins`, {
        method: 'POST',
        body: { ticketCode },
      }),
    undoCheckIn: (eventId: number, ticketCode: string) =>
      request<StaffRegistration>(`/staff/events/${eventId}/check-ins/undo`, {
        method: 'POST',
        body: { ticketCode },
      }),
    cancelRegistration: (eventId: number, registrationId: number) =>
      request<StaffRegistration>(
        `/staff/events/${eventId}/registrations/${registrationId}/cancel`,
        { method: 'POST' },
      ),
    promoteNextWaitlisted: (eventId: number) =>
      request<StaffRegistration>(`/staff/events/${eventId}/waitlist/promote`, {
        method: 'POST',
      }),
    auditLogs: (limit = 50) =>
      request<AuditLog[]>(`/staff/audit-logs?limit=${encodeURIComponent(String(limit))}`),
    auditLogsPaged: (params: {
      page: number
      size: number
      search?: string
      action?: 'ALL' | AuditAction
    }) => {
      const qs = new URLSearchParams({
        page: String(Math.max(0, params.page - 1)),
        size: String(params.size),
      })
      if (params.search?.trim()) qs.set('search', params.search.trim())
      if (params.action && params.action !== 'ALL') qs.set('action', params.action)
      return request<PageResponse<AuditLog>>(`/staff/audit-logs?${qs.toString()}`)
    },
    users: {
      list: () => request<StaffUserAccount[]>('/staff/users'),
      create: (input: CreateStaffUserInput) =>
        request<StaffUserAccount>('/staff/users', { method: 'POST', body: input }),
      update: (userId: number, input: UpdateStaffUserInput) =>
        request<StaffUserAccount>(`/staff/users/${userId}`, {
          method: 'PATCH',
          body: input,
        }),
      resetPassword: (userId: number) =>
        request<ResetStaffPasswordResponse>(`/staff/users/${userId}/reset-password`, {
          method: 'POST',
        }),
      remove: (userId: number) =>
        request<void>(`/staff/users/${userId}`, { method: 'DELETE' }),
    },
  },
}

export const csrf = {
  get: () => fetchCsrfToken(),
  refresh: () => fetchCsrfToken(true),
}
