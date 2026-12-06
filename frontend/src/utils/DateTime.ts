import type { EventLifecycle, EventStatus } from '../api/types'

export function formatDateTime(value: string, includeTime = true) {
  const options: Intl.DateTimeFormatOptions = {
    timeZone: 'Asia/Manila',
    weekday: 'short',
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  }
  if (includeTime) {
    options.hour = 'numeric'
    options.minute = '2-digit'
  }
  return new Intl.DateTimeFormat('en-PH', options).format(new Date(value))
}

export function formatCsvDateTime(value: string) {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Asia/Manila',
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: true,
  }).formatToParts(new Date(value))
  const byType = new Map(parts.map((part) => [part.type, part.value]))
  const day = byType.get('day') ?? ''
  const month = byType.get('month') ?? ''
  const year = byType.get('year') ?? ''
  const hour = byType.get('hour') ?? ''
  const minute = byType.get('minute') ?? ''
  const dayPeriod = (byType.get('dayPeriod') ?? '').toUpperCase()
  return `${day} ${month} ${year}, ${hour}:${minute} ${dayPeriod}`
}

export function formatDateOnly(value: string) {
  return new Intl.DateTimeFormat('en-PH', {
    timeZone: 'Asia/Manila',
    month: 'long',
    day: 'numeric',
    year: 'numeric',
  }).format(new Date(value))
}

export function formatShortDate(value: string) {
  return new Intl.DateTimeFormat('en-PH', {
    timeZone: 'Asia/Manila',
    weekday: 'short',
    month: 'short',
    day: 'numeric',
  }).format(new Date(value))
}

export function formatTimeRange(startsAt: string, endsAt: string) {
  const formatter = new Intl.DateTimeFormat('en-PH', {
    timeZone: 'Asia/Manila',
    hour: 'numeric',
    minute: '2-digit',
  })
  return `${formatter.format(new Date(startsAt))} to ${formatter.format(new Date(endsAt))}`
}

function manilaDateKey(value: Date) {
  const parts = new Intl.DateTimeFormat('en', {
    timeZone: 'Asia/Manila',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(value)
  const fields = Object.fromEntries(parts.map(({ type, value: part }) => [type, part]))
  return `${fields.year}-${fields.month}-${fields.day}`
}

export function isEventDay(value: string, now = new Date()) {
  return manilaDateKey(new Date(value)) === manilaDateKey(now)
}

export function toManilaInputValue(isoValue: string) {
  const parts = new Intl.DateTimeFormat('en', {
    timeZone: 'Asia/Manila',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).formatToParts(new Date(isoValue))
  const fields = Object.fromEntries(parts.map(({ type, value }) => [type, value]))
  const hour = fields.hour === '24' ? '00' : fields.hour
  return `${fields.year}-${fields.month}-${fields.day}T${hour}:${fields.minute}`
}

export function manilaInputToOffsetIso(localInput: string) {
  return `${localInput}:00+08:00`
}

export interface LifecycleLikeEvent {
  status: EventStatus
  startsAt: string
  endsAt: string
  lifecycle?: EventLifecycle
}

export function getEventLifecycle(
  event: LifecycleLikeEvent,
  now = new Date(),
): EventLifecycle {
  if (event.status === 'DRAFT') return 'DRAFT'
  const nowMs = now.getTime()
  const startMs = new Date(event.startsAt).getTime()
  const endMs = new Date(event.endsAt).getTime()
  if (nowMs >= endMs) return 'ENDED'
  if (event.status === 'CLOSED') return 'CLOSED'
  if (nowMs < startMs) return 'UPCOMING'
  return 'ONGOING'
}

function manilaDayIndex(value: Date): number {
  const [year, month, day] = manilaDateKey(value).split('-').map(Number)
  return Math.floor(Date.UTC(year, month - 1, day) / 86_400_000)
}

function sortByStartAsc<T extends { startsAt: string }>(items: T[]): T[] {
  return [...items].sort(
    (a, b) => new Date(a.startsAt).getTime() - new Date(b.startsAt).getTime(),
  )
}

export interface EventSection<T> {
  id: string
  title: string
  events: T[]
}

export function groupPublicEvents<T extends LifecycleLikeEvent>(
  events: T[],
  now = new Date(),
): EventSection<T>[] {
  const todayDay = manilaDayIndex(now)
  const ongoing: T[] = []
  const today: T[] = []
  const thisWeek: T[] = []
  const later: T[] = []
  const past: T[] = []

  for (const event of sortByStartAsc(events)) {
    const lifecycle = getEventLifecycle(event, now)
    if (lifecycle === 'DRAFT') continue
    if (lifecycle === 'ENDED') {
      past.push(event)
      continue
    }
    const nowMs = now.getTime()
    const startMs = new Date(event.startsAt).getTime()
    const endMs = new Date(event.endsAt).getTime()
    if (lifecycle === 'ONGOING' || (lifecycle === 'CLOSED' && nowMs >= startMs && nowMs < endMs)) {
      ongoing.push(event)
      continue
    }
    const dayDiff = manilaDayIndex(new Date(event.startsAt)) - todayDay
    if (dayDiff <= 0) {
      today.push(event)
    } else if (dayDiff <= 7) {
      thisWeek.push(event)
    } else {
      later.push(event)
    }
  }

  return [
    { id: 'ongoing', title: 'Ongoing', events: ongoing },
    { id: 'today', title: 'Today', events: today },
    { id: 'this-week', title: 'This week', events: thisWeek },
    { id: 'later', title: 'Later', events: later },
    { id: 'past', title: 'Past events', events: past },
  ].filter((section) => section.events.length > 0)
}

export function groupStaffEvents<T extends LifecycleLikeEvent>(
  events: T[],
  now = new Date(),
): EventSection<T>[] {
  const buckets: Record<EventLifecycle, T[]> = {
    DRAFT: [],
    UPCOMING: [],
    ONGOING: [],
    CLOSED: [],
    ENDED: [],
  }

  for (const event of sortByStartAsc(events)) {
    buckets[getEventLifecycle(event, now)].push(event)
  }

  return [
    { id: 'draft', title: 'Draft', events: buckets.DRAFT },
    { id: 'ongoing', title: 'Ongoing', events: buckets.ONGOING },
    { id: 'upcoming', title: 'Upcoming', events: buckets.UPCOMING },
    { id: 'closed', title: 'Closed', events: buckets.CLOSED },
    { id: 'ended', title: 'Ended', events: buckets.ENDED },
  ].filter((section) => section.events.length > 0)
}
