export type EventStatus = 'DRAFT' | 'PUBLISHED' | 'CLOSED'
export type EventLifecycle = 'DRAFT' | 'UPCOMING' | 'ONGOING' | 'ENDED' | 'CLOSED'

export interface EventListItem {
  id: number
  title: string
  venue: string
  startsAt: string
  endsAt: string
  capacity: number
  registeredCount: number
  spotsLeft: number
  status: EventStatus
  lifecycle?: EventLifecycle
}

export interface EventDetail extends EventListItem {
  description: string
}

export type RegistrationStatus =
  | 'CONFIRMED'
  | 'CHECKED_IN'
  | 'WAITLISTED'
  | 'CANCELLED'

export interface Ticket {
  ticketCode: string
  status: RegistrationStatus
  waitlistPosition?: number | null
  attendee: {
    fullName: string
    email: string
    mobile: string
  }
  event: {
    title: string
    venue: string
    startsAt: string
    endsAt: string
  }
}

export type StaffRole = 'ORGANIZER' | 'DOOR_STAFF'

export interface StaffProfile {
  id: number
  name: string
  username: string
  role: StaffRole
  passwordChangeRequired?: boolean
}

export interface ResetStaffPasswordResponse {
  userId: number
  username: string
  name: string
  temporaryPassword: string
}

export interface StaffUserAccount {
  id: number
  name: string
  username: string
  role: StaffRole
  createdAt: string
}

export interface CreateStaffUserInput {
  name: string
  username: string
  password: string
  role: StaffRole
}

export interface UpdateStaffUserInput {
  name: string
  role: StaffRole
}

export interface StaffEvent {
  id: number
  title: string
  description?: string | null
  venue: string
  startsAt: string
  endsAt: string
  capacity: number
  registeredCount: number
  checkedInCount: number
  confirmedCount: number
  waitlistedCount: number
  cancelledCount: number
  noShowCount: number | null
  status: EventStatus
  lifecycle?: EventLifecycle
}

export interface StaffEventInput {
  title: string
  description: string
  venue: string
  startsAt: string
  endsAt: string
  capacity: number
}

export interface StaffRegistration {
  id: number
  fullName: string
  email: string
  mobile: string
  ticketCode: string
  registeredAt: string
  status: RegistrationStatus
  checkedInAt: string | null
}

export interface StaffRegistrations {
  event: {
    id: number
    title: string
    capacity: number
  }
  totals: {
    registered: number
    checkedIn: number
    waitlisted: number
  }
  registrations: StaffRegistration[]
}

export interface CheckInResult {
  result:
    | 'CHECKED_IN'
    | 'ALREADY_CHECKED_IN'
    | 'WAITLISTED'
    | 'CANCELLED'
    | 'INVALID_TICKET'
  attendeeName: string | null
  checkedInAt: string | null
  message: string | null
}

export type AuditAction =
  | 'EVENT_CREATED'
  | 'EVENT_UPDATED'
  | 'EVENT_PUBLISHED'
  | 'EVENT_CLOSED'
  | 'EVENT_REOPENED'
  | 'REGISTRATION_CANCELLED'
  | 'WAITLIST_PROMOTED'
  | 'CHECK_IN_COMPLETED'
  | 'CHECK_IN_UNDONE'
  | 'STAFF_PASSWORD_RESET'

export type AuditTargetType = 'EVENT' | 'REGISTRATION' | 'STAFF_USER'

export interface AuditLog {
  id: number
  action: AuditAction
  targetType: AuditTargetType
  targetId: number
  details: string
  actor: {
    id: number
    name: string
    username: string
    role: StaffRole
  }
  createdAt: string
}

export interface PageResponse<T> {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export interface StaffRegistrationsPage {
  event: {
    id: number
    title: string
    capacity: number
  }
  totals: {
    registered: number
    checkedIn: number
    waitlisted: number
  }
  items: StaffRegistration[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export interface CsrfToken {
  headerName: string
  token: string
}
