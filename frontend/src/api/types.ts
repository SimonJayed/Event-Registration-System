export interface EventListItem {
  id: number
  title: string
  venue: string
  startsAt: string
  endsAt: string
  capacity: number
  registeredCount: number
  spotsLeft: number
  status: 'DRAFT' | 'PUBLISHED'
}

export interface EventDetail extends EventListItem {
  description: string
}

export interface Ticket {
  ticketCode: string
  status: 'CONFIRMED' | 'CHECKED_IN'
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
  venue: string
  startsAt: string
  endsAt: string
  capacity: number
  registeredCount: number
  checkedInCount: number
  status: 'DRAFT' | 'PUBLISHED'
}

export interface StaffRegistration {
  id: number
  fullName: string
  email: string
  mobile: string
  ticketCode: string
  registeredAt: string
  status: 'CONFIRMED' | 'CHECKED_IN'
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
  }
  registrations: StaffRegistration[]
}

export interface CheckInResult {
  result: 'CHECKED_IN' | 'ALREADY_CHECKED_IN' | 'INVALID_TICKET'
  attendeeName: string | null
  checkedInAt: string | null
  message: string | null
}

export interface CsrfToken {
  headerName: string
  token: string
}
