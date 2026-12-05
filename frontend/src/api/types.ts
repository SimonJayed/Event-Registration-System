export interface EventListItem {
  id: number
  title: string
  venue: string
  startsAt: string
  endsAt: string
  capacity: number
  registeredCount: number
  spotsLeft: number
  status: 'DRAFT' | 'PUBLISHED' | 'CLOSED'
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

export interface StaffProfile {
  id: number
  name: string
  username: string
  role: string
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
  status: 'DRAFT' | 'PUBLISHED' | 'CLOSED'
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

export interface CsrfToken {
  headerName: string
  token: string
}
