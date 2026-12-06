import { useEffect, useState, type FormEvent } from 'react'
import { QRCodeSVG } from 'qrcode.react'
import {
  Link,
  Navigate,
  useLocation,
  useNavigate,
  useParams,
} from 'react-router-dom'
import { ApiError, api } from '../api/client'
import type { EventDetail, EventListItem, PageResponse, Ticket } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { BrandMark } from '../components/BrandMark'
import {
  formatDateOnly,
  formatDateTime,
  formatTimeRange,
  getEventLifecycle,
  groupPublicEvents,
} from '../utils/DateTime'
import { Icon } from '../components/Icons'
import { PaginationBar } from '../components/PaginationBar'
import { PasswordInput } from '../components/PasswordInput'
import {
  EmptyState,
  ErrorState,
  LoadingState,
  Notice,
  SkeletonList,
} from '../components/States'
import { TicketPass } from '../components/TicketPass'

function getErrorMessage(error: unknown, fallback: string) {
  return error instanceof Error ? error.message : fallback
}

function EventCard({ event }: { event: EventListItem }) {
  const lifecycle = getEventLifecycle(event)
  const isUpcoming = lifecycle === 'UPCOMING'
  const isOngoing = lifecycle === 'ONGOING'
  const isEnded = lifecycle === 'ENDED'
  const available = isUpcoming && event.spotsLeft > 0
  const waitlistOpen = isUpcoming && event.spotsLeft === 0

  let badgeClass = 'status-neutral'
  let badgeLabel = 'Ended'
  if (isUpcoming) {
    badgeClass = available ? 'status-confirmed' : 'status-full'
    badgeLabel = available
      ? `${event.spotsLeft} of ${event.capacity} spots left`
      : 'Full · Waitlist open'
  } else if (isOngoing) {
    badgeClass = 'status-available'
    badgeLabel = 'Ongoing'
  } else if (lifecycle === 'CLOSED') {
    badgeClass = 'status-danger'
    badgeLabel = 'Registration closed'
  }

  return (
    <article
      className={`flex flex-col rounded-2xl border border-line p-6 shadow-xs ${
        isEnded ? 'bg-surface opacity-85' : 'bg-paper'
      }`}
    >
      <div>
        <span className={`status-pill ${badgeClass}`}>{badgeLabel}</span>
      </div>
      <h3 className="mt-3 text-lg font-bold leading-snug text-ink">
        <Link className="hover:text-blue-primary" to={`/events/${event.id}`}>
          {event.title}
        </Link>
      </h3>
      <div className="mt-2.5 space-y-1 text-sm text-muted">
        <p>
          {formatDateOnly(event.startsAt)} · {formatTimeRange(event.startsAt, event.endsAt)}
        </p>
        <p>{event.venue}</p>
      </div>
      <div className="mt-auto pt-5">
        <Link
          className={
            available
              ? 'button-primary w-full'
              : 'button-secondary w-full'
          }
          to={`/events/${event.id}`}
        >
          {waitlistOpen ? 'Join waitlist' : 'View details'}
        </Link>
      </div>
    </article>
  )
}

const HOW_IT_WORKS_STEPS = [
  {
    step: '1',
    title: 'Find an event',
    description: 'Browse and register in a minute.',
  },
  {
    step: '2',
    title: 'Get your QR ticket',
    description: "Or join the waitlist if it's full.",
  },
  {
    step: '3',
    title: 'Check in',
    description: 'Show your code at the door.',
  },
]

export function LandingPage() {
  const [events, setEvents] = useState<EventListItem[] | null>(null)
  const [upcomingCount, setUpcomingCount] = useState<number | null>(null)
  const [reloadKey, setReloadKey] = useState(0)

  useEffect(() => {
    const interval = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        setReloadKey((key) => key + 1)
      }
    }, 20_000)
    return () => window.clearInterval(interval)
  }, [])

  useEffect(() => {
    let active = true
    api.events
      .list()
      .then((result) => {
        if (active) {
          const upcoming = result.filter((event) => getEventLifecycle(event) === 'UPCOMING')
          setUpcomingCount(upcoming.length)
          setEvents(upcoming.slice(0, 3))
        }
      })
      .catch(() => {
        if (active) {
          setUpcomingCount(0)
          setEvents([])
        }
      })
    return () => {
      active = false
    }
  }, [reloadKey])

  return (
    <main id="main-content" tabIndex={-1} className="flex-1">
      <section className="page-width grid grid-cols-1 items-center gap-12 py-12 sm:py-16 lg:grid-cols-12 lg:gap-14">
        <div className="min-w-0 lg:col-span-7">
          <p className="inline-flex rounded-full bg-blue-soft px-3.5 py-1 text-base font-semibold text-blue-primary">
            Events move forward.
          </p>
          <h1 className="mt-4 max-w-[16ch] text-4xl font-bold leading-[1.08] tracking-tight text-ink sm:text-5xl lg:text-6xl">
            Your next event{' '}
            <span className="block text-blue-primary">starts here.</span>
          </h1>
          <p className="page-copy mt-5 max-w-lg">
            Discover events, register with ease, and keep your tickets in one place.
          </p>
          <div className="mt-8 flex flex-wrap items-center gap-3">
            <Link
              className="button-primary"
              to="/events"
            >
              Explore events
              <Icon name="arrow-right" width={17} height={17} />
            </Link>
            <Link className="button-secondary" to="/tickets/lookup">
              Retrieve ticket
            </Link>
          </div>
          <div className="mt-8 flex flex-wrap items-center gap-x-5 gap-y-2 text-sm text-muted">
            {upcomingCount !== null && (
              <>
                <span>
                  <strong className="font-semibold text-ink">{upcomingCount}</strong> upcoming{' '}
                  {upcomingCount === 1 ? 'event' : 'events'}
                </span>
                <span aria-hidden="true" className="text-line-strong">|</span>
              </>
            )}
            <span>
              <strong className="font-semibold text-ink">Free</strong> to join
            </span>
            <span aria-hidden="true" className="text-line-strong">|</span>
            <span>
              <strong className="font-semibold text-ink">QR</strong> check-in
            </span>
          </div>
        </div>

        <div className="flex justify-center lg:col-span-5 lg:justify-end" aria-hidden="true">
          <div className="relative w-full max-w-xs">
            <div className="rounded-2xl border border-line bg-paper p-6 text-center shadow-md lg:rotate-2">
              <div className="mx-auto h-1.5 w-10 rounded-full bg-cyan-400" />
              <p className="mt-4 text-lg font-bold text-ink">Cebu Dev Meetup 2026</p>
              <p className="mt-1 text-xs text-muted">
                Wed, Dec 30 · 6:00 PM · Ayala Center Cebu
              </p>
              <div className="mx-auto mt-5 inline-flex rounded-xl border border-line bg-paper p-3">
                <QRCodeSVG
                  fgColor="#172F52"
                  level="M"
                  marginSize={1}
                  size={140}
                  value="https://avante.events"
                />
              </div>
              <div className="relative mt-5 border-t border-dashed border-line-strong pt-3.5">
                <p className="code-text text-sm font-bold tracking-wider text-ink">
                  ERS-7K3P9Q2M
                </p>
                <span className="mt-1 inline-flex items-center gap-1.5 text-xs font-semibold text-success">
                  <span className="h-1.5 w-1.5 rounded-full bg-success" />
                  Confirmed
                </span>
              </div>
            </div>
            <div className="absolute -left-5 bottom-24 hidden items-center gap-1.5 rounded-full border border-line bg-paper px-3 py-1.5 text-xs font-semibold text-ink shadow-sm sm:inline-flex">
              <Icon name="check" size={14} className="text-success" />
              <span>You&apos;re registered</span>
            </div>
            <div className="absolute -bottom-3 right-3 hidden items-center gap-1.5 rounded-full border border-line bg-paper px-3 py-1.5 text-xs font-semibold text-ink shadow-sm sm:inline-flex">
              <Icon name="check" size={14} className="text-success" />
              <span>Checked in · 6:02 PM</span>
            </div>
          </div>
        </div>
      </section>

      <section
        aria-labelledby="how-it-works-heading"
        className="bg-blue-soft py-12 text-ink sm:py-16"
      >
        <div className="page-width">
          <h2
            className="text-2xl font-bold tracking-tight text-ink sm:text-3xl"
            id="how-it-works-heading"
          >
            How it works
          </h2>
          <div className="mt-8 grid grid-cols-1 gap-6 md:grid-cols-3">
            {HOW_IT_WORKS_STEPS.map((step) => (
              <article
                className="rounded-2xl bg-paper p-6 text-ink shadow-xs"
                key={step.title}
              >
                <span
                  className="inline-flex h-7 w-7 items-center justify-center rounded-full bg-blue-soft text-xs font-bold text-blue-primary"
                  aria-hidden="true"
                >
                  {step.step}
                </span>
                <h3 className="mt-4 text-base font-bold text-ink">{step.title}</h3>
                <p className="mt-1.5 text-sm leading-6 text-muted">{step.description}</p>
              </article>
            ))}
          </div>
        </div>
      </section>

      {(events === null || events.length > 0) && (
        <section
          aria-labelledby="landing-upcoming-heading"
          className="page-width py-12 sm:py-16"
        >
          <div className="flex flex-wrap items-center justify-between gap-4">
            <h2
              className="text-2xl font-bold tracking-tight text-ink sm:text-3xl"
              id="landing-upcoming-heading"
            >
              Upcoming events
            </h2>
            <Link className="text-link inline-flex items-center gap-1.5 text-sm" to="/events">
              View all events
              <Icon name="arrow-right" size={16} />
            </Link>
          </div>
          {events === null ? (
            <SkeletonList message="Loading upcoming events" rows={3} />
          ) : (
            <div className="mt-6 grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
              {events.map((event) => (
                <EventCard key={event.id} event={event} />
              ))}
            </div>
          )}
        </section>
      )}
    </main>
  )
}

export function EventsPage() {
  const [reloadKey, setReloadKey] = useState(0)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<'all' | 'open' | 'full'>('all')
  const [whenFilter, setWhenFilter] = useState<
    'all' | 'ongoing' | 'today' | 'this-week' | 'later' | 'past'
  >('all')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(6)
  const [response, setResponse] = useState<{
    key: string
    data: PageResponse<EventListItem> | null
    error: string | null
  } | null>(null)
  const requestKey = `${page}:${pageSize}:${search.trim()}:${statusFilter}`
  const currentResponse = response?.key === requestKey ? response : null
  const pageData = currentResponse?.data ?? null
  const events = pageData?.items ?? []
  const loading = currentResponse === null
  const error = currentResponse?.error ?? null
  const hasFilter = statusFilter !== 'all' || whenFilter !== 'all' || Boolean(search.trim())
  const groupedSections = groupPublicEvents(events).filter(
    (section) => whenFilter === 'all' || section.id === whenFilter,
  )

  useEffect(() => {
    const interval = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        setReloadKey((key) => key + 1)
      }
    }, 20_000)
    return () => window.clearInterval(interval)
  }, [])

  useEffect(() => {
    let active = true
    const timer = window.setTimeout(() => {
      api.events
        .listPaged({
          page,
          size: pageSize,
          search: search.trim(),
          availability: statusFilter,
        })
        .then((result) => {
          if (active) setResponse({ key: requestKey, data: result, error: null })
        })
        .catch((cause: unknown) => {
          if (active) {
            setResponse({
              key: requestKey,
              data: null,
              error: getErrorMessage(cause, 'Events could not be loaded.'),
            })
          }
        })
    }, search ? 200 : 0)
    return () => {
      active = false
      window.clearTimeout(timer)
    }
  }, [page, pageSize, reloadKey, requestKey, search, statusFilter])

  const totalItems = pageData?.totalItems ?? 0
  const currentPage = (pageData?.page ?? 0) + 1
  const totalPages = pageData?.totalPages ?? 1
  const startIndex = totalItems === 0 ? 0 : (currentPage - 1) * pageSize + 1
  const endIndex = totalItems === 0 ? 0 : startIndex + events.length - 1

  const filterOptions: Array<{ id: 'all' | 'open' | 'full'; label: string }> = [
    { id: 'all', label: 'All' },
    { id: 'open', label: 'Open' },
    { id: 'full', label: 'Full / Waitlist' },
  ]

  return (
    <main id="main-content" tabIndex={-1} className="page-width flex-1 py-10 sm:py-14">
      <h1 className="page-title">Events</h1>
      <div className="mt-5 mb-8 flex flex-wrap items-start justify-between gap-4">
        <div>
          <div
            className="inline-flex flex-wrap items-center gap-1.5"
            role="group"
            aria-label="Filter events by availability"
          >
            {filterOptions.map((option) => (
              <button
                aria-pressed={statusFilter === option.id}
                className={
                  statusFilter === option.id
                    ? 'min-h-9 rounded-full bg-navy px-4 text-sm font-semibold text-paper'
                    : 'min-h-9 rounded-full border border-line bg-paper px-4 text-sm font-medium text-ink hover:bg-blue-soft'
                }
                key={option.id}
                onClick={() => {
                  setStatusFilter(option.id)
                  setPage(1)
                }}
                type="button"
              >
                {option.label}
              </button>
            ))}
          </div>
          <p className="mt-2.5 text-xs text-muted">Times shown in Cebu time (UTC+8)</p>
        </div>
        <div className="flex w-full flex-wrap items-center gap-2.5 sm:w-auto">
          <label className="search-field relative w-auto px-0" htmlFor="public-events-when-filter">
            <Icon
              name="calendar"
              size={16}
              className="pointer-events-none absolute left-3 shrink-0 text-muted"
            />
            <span className="sr-only">Filter events by time</span>
            <select
              className="min-h-10 w-full cursor-pointer rounded-xl bg-transparent pl-9 pr-3 text-sm font-medium text-ink focus:outline-none"
              id="public-events-when-filter"
              onChange={(selectEvent) => {
                setWhenFilter(
                  selectEvent.target.value as
                    | 'all'
                    | 'ongoing'
                    | 'today'
                    | 'this-week'
                    | 'later'
                    | 'past',
                )
                setPage(1)
              }}
              value={whenFilter}
            >
              <option value="all">Any time</option>
              <option value="ongoing">Happening now</option>
              <option value="today">Today</option>
              <option value="this-week">This week</option>
              <option value="later">Later</option>
              <option value="past">Past events</option>
            </select>
          </label>
          <label className="search-field w-full sm:w-72">
            <Icon name="search" width={17} height={17} />
            <span className="sr-only">Search events</span>
            <input
              onChange={(inputEvent) => {
                setSearch(inputEvent.target.value)
                setPage(1)
              }}
              placeholder="Search by title or venue"
              type="search"
              value={search}
            />
          </label>
          {hasFilter && (
            <button
              className="button-secondary button-sm"
              onClick={() => {
                setSearch('')
                setStatusFilter('all')
                setWhenFilter('all')
                setPage(1)
              }}
              type="button"
            >
              Clear filters
            </button>
          )}
        </div>
      </div>

      {loading && <SkeletonList message="Loading upcoming events" />}
      {!loading && error && (
        <ErrorState message={error} onRetry={() => setReloadKey((key) => key + 1)} />
      )}
      {!loading && !error && groupedSections.length === 0 && !hasFilter && (
        <EmptyState
          title="No upcoming events"
          message="There are no published events to register for right now. Check back later."
          action={
            <button
              className="button-secondary"
              onClick={() => setReloadKey((key) => key + 1)}
            >
              Refresh events
            </button>
          }
        />
      )}
      {!loading && !error && groupedSections.length === 0 && hasFilter && (
        <EmptyState
          title="No events match"
          message="Try clearing the search or switching the availability and time filters."
          action={
            <button
              className="button-secondary"
              onClick={() => {
                setSearch('')
                setStatusFilter('all')
                setWhenFilter('all')
                setPage(1)
              }}
              type="button"
            >
              Clear filters
            </button>
          }
        />
      )}
      {!loading && !error && groupedSections.length > 0 && (
        <div className="space-y-10">
          {groupedSections.map((section) =>
            section.id === 'ongoing' ? (
              <section aria-labelledby={`public-events-${section.id}`} key={section.id} className="space-y-4">
                <h2 className="section-title" id={`public-events-${section.id}`}>
                  Happening now
                </h2>
                {section.events.map((event) => (
                  <article
                    className="flex flex-col justify-between gap-4 rounded-2xl border border-line bg-paper p-6 shadow-xs sm:flex-row sm:items-center"
                    key={event.id}
                  >
                    <div className="min-w-0">
                      <span
                        className={`status-pill ${
                          getEventLifecycle(event) === 'CLOSED'
                            ? 'status-danger'
                            : 'status-available'
                        }`}
                      >
                        {getEventLifecycle(event) === 'CLOSED'
                          ? 'Registration closed'
                          : 'Happening now'}
                      </span>
                      <h3 className="mt-3 text-xl font-bold text-ink">
                        <Link className="hover:text-blue-primary" to={`/events/${event.id}`}>
                          {event.title}
                        </Link>
                      </h3>
                      <p className="mt-1 text-sm text-muted">
                        {formatDateOnly(event.startsAt)} · {formatTimeRange(event.startsAt, event.endsAt)} · {event.venue}
                      </p>
                    </div>
                    <Link className="button-primary shrink-0" to={`/events/${event.id}`}>
                      View details
                      <Icon name="arrow-right" size={16} />
                    </Link>
                  </article>
                ))}
              </section>
            ) : (
              <section aria-labelledby={`public-events-${section.id}`} key={section.id}>
                <h2
                  className="section-title mb-4"
                  id={`public-events-${section.id}`}
                >
                  {section.title}
                </h2>
                <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
                  {section.events.map((event) => (
                    <EventCard event={event} key={event.id} />
                  ))}
                </div>
              </section>
            ),
          )}
          <PaginationBar
            endIndex={endIndex}
            itemLabel="events"
            onPageChange={setPage}
            onPageSizeChange={(nextSize) => {
              setPageSize(nextSize)
              setPage(1)
            }}
            page={currentPage}
            pageSize={pageSize}
            pageSizeLabel="Events per page"
            pageSizeOptions={[6, 12, 24]}
            startIndex={startIndex}
            totalItems={totalItems}
            totalPages={totalPages}
          />
        </div>
      )}
    </main>
  )
}

function EventMetadata({ event }: { event: EventDetail }) {
  return (
    <dl className="mt-6 grid gap-4 border-y border-line py-5 sm:grid-cols-3">
      <div className="flex items-start gap-2.5">
        <Icon name="calendar" className="mt-0.5 shrink-0 text-blue-primary" width={17} height={17} />
        <div>
          <dt className="detail-label">Date</dt>
          <dd className="mt-1 text-sm font-medium text-ink">{formatDateOnly(event.startsAt)}</dd>
        </div>
      </div>
      <div className="flex items-start gap-2.5 sm:border-l sm:border-line sm:pl-4">
        <Icon name="clock" className="mt-0.5 shrink-0 text-blue-primary" width={17} height={17} />
        <div>
          <dt className="detail-label">Time</dt>
          <dd className="mt-1 text-sm font-medium text-ink">
            {formatTimeRange(event.startsAt, event.endsAt)}
          </dd>
          <dd className="mt-0.5 text-xs text-muted">Cebu Time (UTC+8)</dd>
        </div>
      </div>
      <div className="flex items-start gap-2.5 sm:border-l sm:border-line sm:pl-4">
        <Icon name="pin" className="mt-0.5 shrink-0 text-blue-primary" width={17} height={17} />
        <div className="min-w-0">
          <dt className="detail-label">Venue</dt>
          <dd className="mt-1 break-words text-sm font-medium text-ink">{event.venue}</dd>
        </div>
      </div>
    </dl>
  )
}

export function EventRegistrationCard({ event }: { event: EventDetail }) {
  const [showForm, setShowForm] = useState(false)
  const lifecycle = getEventLifecycle(event)
  const isUpcoming = lifecycle === 'UPCOMING'
  const isFull = event.spotsLeft < 1
  const capacityPercent =
    event.capacity > 0
      ? Math.min(100, Math.max(0, (event.registeredCount / event.capacity) * 100))
      : 0

  let pillClass = 'status-neutral'
  let pillLabel = 'Ended'
  if (isUpcoming) {
    pillClass = isFull ? 'status-full' : 'status-available'
    pillLabel = isFull ? 'Full' : 'Open'
  } else if (lifecycle === 'ONGOING') {
    pillClass = 'status-available'
    pillLabel = 'Ongoing'
  } else if (lifecycle === 'CLOSED') {
    pillClass = 'status-danger'
    pillLabel = 'Closed'
  }

  const unavailableMessage =
    lifecycle === 'ONGOING'
      ? 'This event is currently ongoing. Registration and waitlist sign-up are closed.'
      : lifecycle === 'CLOSED'
        ? 'Registration for this event has been closed by the organizer.'
        : 'This event has ended. Registration is no longer available.'

  return (
    <aside className="rounded-2xl border border-line bg-paper p-6 shadow-sm lg:sticky lg:top-8">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className={`status-pill ${pillClass}`}>{pillLabel}</span>
        <p className="text-sm font-medium text-muted">
          {isFull
            ? `${event.registeredCount} of ${event.capacity} spots reserved`
            : `${event.spotsLeft} of ${event.capacity} spots left`}
        </p>
      </div>
      <div
        className="capacity-track mt-3"
        role="progressbar"
        aria-label="Event capacity"
        aria-valuemin={0}
        aria-valuemax={event.capacity}
        aria-valuenow={event.registeredCount}
      >
        <div className="capacity-fill" style={{ width: `${capacityPercent}%` }} />
      </div>

      {!isUpcoming ? (
        <div className="mt-5">
          <Notice tone="info">{unavailableMessage}</Notice>
        </div>
      ) : !showForm ? (
        <button
          className="mt-6 button-primary w-full"
          onClick={() => setShowForm(true)}
          type="button"
        >
          {isFull ? 'Join waitlist' : 'Register now'}
        </button>
      ) : (
        <div className="mt-6 border-t border-line pt-5">
          <div className="mb-4 flex items-center justify-between gap-3">
            <h2 className="text-base font-semibold text-ink">
              {isFull ? 'Join waitlist' : 'Complete registration'}
            </h2>
            <button
              className="text-link text-xs"
              onClick={() => setShowForm(false)}
              type="button"
            >
              Hide form
            </button>
          </div>
          <RegistrationForm
            className="space-y-4"
            event={event}
            submitClassName="button-primary w-full"
          />
        </div>
      )}

      <p className="mt-5 text-center text-sm">
        <Link className="text-link" to="/tickets/lookup">
          Already registered? Retrieve your ticket
        </Link>
      </p>
    </aside>
  )
}

export function EventDetailsPage() {
  const { eventId: eventIdParam } = useParams()
  const eventId = Number(eventIdParam)
  const [reloadKey, setReloadKey] = useState(0)
  const [response, setResponse] = useState<{
    eventId: number
    key: number
    event: EventDetail | null
    error: string | null
  } | null>(null)
  const validEventId = Number.isSafeInteger(eventId) && eventId > 0
  const currentResponse = response?.eventId === eventId ? response : null
  const event = currentResponse?.event ?? null
  const loading = validEventId && currentResponse === null
  const error = currentResponse?.error ?? null

  useEffect(() => {
    const interval = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        setReloadKey((key) => key + 1)
      }
    }, 20_000)
    return () => window.clearInterval(interval)
  }, [])

  useEffect(() => {
    let active = true
    if (!validEventId) return
    api.events
      .get(eventId)
      .then((result) => {
        if (active) setResponse({ eventId, key: reloadKey, event: result, error: null })
      })
      .catch((cause: unknown) => {
        if (active) {
          setResponse((prev) =>
            prev?.eventId === eventId && prev.event
              ? prev
              : {
                  eventId,
                  key: reloadKey,
                  event: null,
                  error:
                    cause instanceof ApiError && cause.status === 404
                      ? 'This event could not be found.'
                      : getErrorMessage(cause, 'Event details could not be loaded.'),
                },
          )
        }
      })
    return () => {
      active = false
    }
  }, [eventId, reloadKey, validEventId])

  if (!validEventId) {
    return (
      <main id="main-content" tabIndex={-1} className="page-width flex-1 py-10 sm:py-14">
        <Link className="back-link" to="/events">
          <Icon name="arrow-left" width={17} height={17} />
          All events
        </Link>
        <div className="mt-8">
          <ErrorState message="This event could not be found." />
        </div>
      </main>
    )
  }

  return (
    <main id="main-content" tabIndex={-1} className="page-width flex-1 py-10 sm:py-14">
      <Link className="back-link" to="/events">
        <Icon name="arrow-left" width={17} height={17} />
        All events
      </Link>
      {loading && <LoadingState message="Loading event details" />}
      {!loading && error && (
        <div className="mt-8">
          <ErrorState message={error} onRetry={() => setReloadKey((key) => key + 1)} />
        </div>
      )}
      {!loading && !error && event && (
        <div className="mt-5 grid grid-cols-1 gap-10 lg:grid-cols-12 lg:items-start lg:gap-12">
          <div className="min-w-0 lg:col-span-7">
            <h1 className="text-4xl font-bold leading-tight tracking-tight text-ink sm:text-5xl">
              {event.title}
            </h1>
            <EventMetadata event={event} />
            {event.description && <p className="page-copy mt-6">{event.description}</p>}
          </div>
          <div className="min-w-0 lg:col-span-5">
            <EventRegistrationCard event={event} />
          </div>
        </div>
      )}
    </main>
  )
}

interface AttendeeForm {
  fullName: string
  email: string
  mobile: string
}

function RegistrationForm({
  event,
  className = 'mt-8 space-y-5',
  submitClassName = 'button-primary w-full sm:w-auto',
}: {
  event: EventDetail
  className?: string
  submitClassName?: string
}) {
  const navigate = useNavigate()
  const [form, setForm] = useState<AttendeeForm>({ fullName: '', email: '', mobile: '' })
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<keyof AttendeeForm, string>>>({})
  const [submitError, setSubmitError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const isWaitlist = event.spotsLeft < 1
  const lifecycle = getEventLifecycle(event)
  const isUpcoming = lifecycle === 'UPCOMING'

  if (!isUpcoming) {
    return (
      <main id="main-content" tabIndex={-1} className="page-width flex-1 py-10 sm:py-14">
        <Link className="back-link" to={`/events/${event.id}`}>
          <Icon name="arrow-left" width={17} height={17} />
          Event details
        </Link>
        <div className="mx-auto mt-8 max-w-2xl space-y-5">
          <h1 className="text-3xl font-semibold tracking-tight text-ink">{event.title}</h1>
          <Notice tone="info">
            {lifecycle === 'ONGOING'
              ? 'This event is currently ongoing. Registration and waitlist sign-up are closed.'
              : lifecycle === 'CLOSED'
                ? 'Registration for this event has been closed by the organizer.'
                : 'This event has ended. Registration is no longer available.'}
          </Notice>
          <Link className="text-link inline-block text-sm" to={`/events/${event.id}`}>
            Return to event details
          </Link>
        </div>
      </main>
    )
  }

  function updateField(field: keyof AttendeeForm, value: string) {
    setForm((current) => ({ ...current, [field]: value }))
    setFieldErrors((current) => ({ ...current, [field]: undefined }))
    setSubmitError(null)
  }

  async function submitRegistration(eventObject: FormEvent<HTMLFormElement>) {
    eventObject.preventDefault()
    const errors: Partial<Record<keyof AttendeeForm, string>> = {}
    if (!form.fullName.trim()) errors.fullName = 'Enter your full name.'
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      errors.email = 'Enter a valid email address.'
    }
    if (!/^09\d{9}$/.test(form.mobile.trim())) {
      errors.mobile = 'Enter an 11-digit Philippine number starting with 09.'
    }
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) return

    setSubmitting(true)
    setSubmitError(null)
    try {
      const payload = {
        fullName: form.fullName.trim(),
        email: form.email.trim().toLowerCase(),
        mobile: form.mobile.trim(),
      }
      const ticket = isWaitlist
        ? await api.events.joinWaitlist(event.id, payload)
        : await api.events.register(event.id, payload)
      navigate('/tickets/confirmation', {
        state: { ticket, contact: { email: ticket.attendee.email } },
      })
    } catch (cause) {
      if (cause instanceof ApiError && Object.keys(cause.fieldErrors).length > 0) {
        setFieldErrors(cause.fieldErrors)
      }
      setSubmitError(
        getErrorMessage(cause, 'Your registration could not be completed. Try again.'),
      )
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form className={className} onSubmit={submitRegistration} noValidate>
      {submitError && <Notice tone="error">{submitError}</Notice>}
      <div>
        <label className="field-label" htmlFor="full-name">
          Full name
        </label>
        <input
          aria-describedby={fieldErrors.fullName ? 'full-name-error' : undefined}
          aria-invalid={Boolean(fieldErrors.fullName)}
          autoComplete="name"
          className="field-control"
          id="full-name"
          maxLength={150}
          onChange={(eventObject) => updateField('fullName', eventObject.target.value)}
          required
          value={form.fullName}
        />
        {fieldErrors.fullName && (
          <p className="field-error" id="full-name-error">{fieldErrors.fullName}</p>
        )}
      </div>
      <div>
        <label className="field-label" htmlFor="email">
          Email address
        </label>
        <input
          aria-describedby={fieldErrors.email ? 'email-error' : undefined}
          aria-invalid={Boolean(fieldErrors.email)}
          autoComplete="email"
          className="field-control"
          id="email"
          maxLength={255}
          onChange={(eventObject) => updateField('email', eventObject.target.value)}
          required
          type="email"
          value={form.email}
        />
        {fieldErrors.email && (
          <p className="field-error" id="email-error">{fieldErrors.email}</p>
        )}
      </div>
      <div>
        <label className="field-label" htmlFor="mobile">
          Philippine mobile number
        </label>
        <input
          aria-describedby={fieldErrors.mobile ? 'mobile-error' : undefined}
          aria-invalid={Boolean(fieldErrors.mobile)}
          autoComplete="tel"
          className="field-control"
          id="mobile"
          inputMode="numeric"
          maxLength={11}
          onChange={(eventObject) => updateField('mobile', eventObject.target.value)}
          pattern="09[0-9]{9}"
          placeholder="09XXXXXXXXX"
          required
          type="tel"
          value={form.mobile}
        />
        {fieldErrors.mobile && (
          <p className="field-error" id="mobile-error">{fieldErrors.mobile}</p>
        )}
      </div>
      <button className={submitClassName} disabled={submitting}>
        {submitting
          ? 'Submitting'
          : isWaitlist
            ? 'Join waitlist'
            : 'Reserve my place'}
      </button>
      <p className="text-xs leading-5 text-muted">
        Your details are used to manage this event registration and retrieve your ticket.
      </p>
    </form>
  )
}

export function RegistrationPage() {
  const { eventId: eventIdParam } = useParams()
  const eventId = Number(eventIdParam)
  const [eventResponse, setEventResponse] = useState<{
    eventId: number
    event: EventDetail | null
    error: string | null
  } | null>(null)
  const validEventId = Number.isSafeInteger(eventId) && eventId > 0
  const currentEventResponse =
    eventResponse?.eventId === eventId ? eventResponse : null
  const event = currentEventResponse?.event ?? null
  const eventError = currentEventResponse?.error ?? null
  const loadingEvent = validEventId && currentEventResponse === null

  useEffect(() => {
    let active = true
    if (!validEventId) return
    api.events
      .get(eventId)
      .then((result) => {
        if (active) setEventResponse({ eventId, event: result, error: null })
      })
      .catch((cause: unknown) => {
        if (active) {
          setEventResponse({
            eventId,
            event: null,
            error:
              cause instanceof ApiError && cause.status === 404
                ? 'This event could not be found.'
                : getErrorMessage(cause, 'Event details could not be loaded.'),
          })
        }
      })
    return () => {
      active = false
    }
  }, [eventId, validEventId])

  if (!validEventId) {
    return (
      <main id="main-content" tabIndex={-1} className="page-width flex-1 py-12">
        <ErrorState message="This event could not be found." />
        <Link className="text-link mt-5 inline-block text-sm" to="/events">
          Return to events
        </Link>
      </main>
    )
  }
  if (loadingEvent) {
    return (
      <main id="main-content" tabIndex={-1} className="page-width flex-1 py-12">
        <LoadingState message="Loading event" />
      </main>
    )
  }
  if (eventError || !event) {
    return (
      <main id="main-content" tabIndex={-1} className="page-width flex-1 py-12">
        <ErrorState message={eventError ?? 'This event could not be found.'} />
        <Link className="text-link mt-5 inline-block text-sm" to="/events">
          Return to events
        </Link>
      </main>
    )
  }

  const isWaitlist = event.spotsLeft < 1
  const lifecycle = getEventLifecycle(event)
  const isUpcoming = lifecycle === 'UPCOMING'

  if (!isUpcoming) {
    return (
      <main id="main-content" tabIndex={-1} className="page-width flex-1 py-10 sm:py-14">
        <Link className="back-link" to={`/events/${event.id}`}>
          <Icon name="arrow-left" width={17} height={17} />
          Event details
        </Link>
        <div className="mx-auto mt-8 max-w-2xl space-y-5">
          <h1 className="text-3xl font-semibold tracking-tight text-ink">{event.title}</h1>
          <Notice tone="info">
            {lifecycle === 'ONGOING'
              ? 'This event is currently ongoing. Registration and waitlist sign-up are closed.'
              : lifecycle === 'CLOSED'
                ? 'Registration for this event has been closed by the organizer.'
                : 'This event has ended. Registration is no longer available.'}
          </Notice>
          <Link className="text-link inline-block text-sm" to={`/events/${event.id}`}>
            Return to event details
          </Link>
        </div>
      </main>
    )
  }

  return (
    <main id="main-content" tabIndex={-1} className="page-width flex-1 py-10 sm:py-14">
      <Link className="back-link" to={`/events/${event.id}`}>
        <Icon name="arrow-left" width={17} height={17} />
        Event details
      </Link>
      <div className="mx-auto mt-8 grid max-w-5xl gap-10 lg:grid-cols-[minmax(0,1fr)_20rem] lg:gap-16">
        <section>
          <h1 className="text-3xl font-semibold tracking-tight text-ink sm:text-4xl">
            {isWaitlist ? `Join waitlist for ${event.title}` : `Register for ${event.title}`}
          </h1>
          <p className="page-copy mt-4">
            {isWaitlist
              ? 'This event is currently full. Submit your details to join the waitlist.'
              : `Enter your details to reserve one of the ${event.spotsLeft} remaining places.`}
          </p>

          <RegistrationForm event={event} />
        </section>

        <aside className="event-summary">
          <p className="text-sm font-semibold text-ink">Event details</p>
          <h2 className="mt-2 text-lg font-semibold leading-snug text-ink">{event.title}</h2>
          <div className="mt-5 space-y-4 text-sm">
            <p className="event-meta-item">
              <Icon name="calendar" width={17} height={17} />
              {formatDateTime(event.startsAt)}
            </p>
            <p className="event-meta-item">
              <Icon name="pin" width={17} height={17} />
              {event.venue}
            </p>
          </div>
          <p className="mt-6 border-t border-line pt-5 text-sm leading-6 text-muted">
            After registration, your ticket code and QR will appear on the confirmation page.
          </p>
        </aside>
      </div>
    </main>
  )
}

export function TicketLookupPage() {
  const navigate = useNavigate()
  const [ticketCode, setTicketCode] = useState('')
  const [contactMethod, setContactMethod] = useState<'email' | 'mobile'>('email')
  const [contact, setContact] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function lookupTicket(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    const normalizedCode = ticketCode.trim()
    const normalizedContact = contact.trim()
    if (!normalizedCode || !normalizedContact) {
      setError('Enter your ticket code and the contact detail used to register.')
      return
    }
    if (contactMethod === 'mobile' && !/^09\d{9}$/.test(normalizedContact)) {
      setError('Enter an 11-digit Philippine mobile number starting with 09.')
      return
    }
    setSubmitting(true)
    try {
      const contactValue =
        contactMethod === 'email' ? normalizedContact.toLowerCase() : normalizedContact
      const ticket = await api.tickets.lookup({
        ticketCode: normalizedCode,
        [contactMethod]: contactValue,
      })
      navigate('/tickets/confirmation', {
        state: { ticket, contact: { [contactMethod]: contactValue } },
      })
    } catch (cause) {
      setError(
        cause instanceof ApiError && cause.status === 404
          ? 'Ticket not found. Check the code and contact detail, then try again.'
          : getErrorMessage(cause, 'Ticket lookup could not be completed. Try again.'),
      )
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main id="main-content" tabIndex={-1} className="page-width flex flex-1 items-center py-12 sm:py-16">
      <div className="grid w-full items-center gap-10 lg:grid-cols-12 lg:gap-14">
        <div className="lg:col-span-6">
          <h1 className="text-4xl font-bold tracking-tight text-ink sm:text-5xl">
            Retrieve your ticket
          </h1>
          <p className="mt-4 max-w-md text-base leading-7 text-muted">
            Get your QR code back, check your status or cancel your registration.
          </p>
          <div className="mt-8">
            <h2 className="text-sm font-semibold text-ink">Where is my ticket code?</h2>
            <p className="mt-1 text-sm text-muted">
              It&apos;s on your ticket page and in your confirmation email.
            </p>
          </div>
        </div>

        <section className="login-panel w-full max-w-md shadow-sm lg:col-span-6 lg:justify-self-end">
          <form className="space-y-5" onSubmit={lookupTicket} noValidate>
            {error && <Notice tone="error">{error}</Notice>}
            <div>
              <label className="field-label" htmlFor="ticket-code">
                Ticket code
              </label>
              <input
                autoCapitalize="characters"
                autoComplete="off"
                className="field-control code-text"
                id="ticket-code"
                maxLength={64}
                onChange={(eventObject) => setTicketCode(eventObject.target.value)}
                placeholder="ERS-XXXXXXXXXX"
                required
                value={ticketCode}
              />
            </div>
            <div>
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <label className="field-label" htmlFor="contact-detail">
                  {contactMethod === 'email' ? 'Email address' : 'Philippine mobile number'}
                </label>
                <button
                  className="text-link text-xs font-semibold"
                  onClick={() => {
                    setContactMethod((current) => (current === 'email' ? 'mobile' : 'email'))
                    setContact('')
                    setError(null)
                  }}
                  type="button"
                >
                  {contactMethod === 'email'
                    ? 'Use mobile number instead'
                    : 'Use email address instead'}
                </button>
              </div>
              <input
                autoComplete={contactMethod === 'email' ? 'email' : 'tel'}
                className="field-control"
                id="contact-detail"
                inputMode={contactMethod === 'mobile' ? 'numeric' : undefined}
                maxLength={contactMethod === 'mobile' ? 11 : 255}
                onChange={(eventObject) => setContact(eventObject.target.value)}
                placeholder={contactMethod === 'mobile' ? '09XXXXXXXXX' : 'you@example.com'}
                required
                type={contactMethod === 'email' ? 'email' : 'tel'}
                value={contact}
              />
            </div>
            <button
              className="button-primary w-full"
              disabled={submitting}
            >
              {submitting ? 'Looking up ticket' : 'Find my ticket'}
            </button>
            <p className="text-center text-xs leading-5 text-muted">
              Use the same details you registered with.
            </p>
          </form>
        </section>
      </div>
    </main>
  )
}

function isTicket(value: unknown): value is Ticket {
  if (typeof value !== 'object' || value === null) return false
  const ticket = value as Partial<Ticket>
  return (
    typeof ticket.ticketCode === 'string' &&
    typeof ticket.attendee?.fullName === 'string' &&
    typeof ticket.attendee?.email === 'string' &&
    typeof ticket.attendee?.mobile === 'string' &&
    typeof ticket.event?.title === 'string' &&
    typeof ticket.event?.venue === 'string' &&
    typeof ticket.event?.startsAt === 'string' &&
    typeof ticket.event?.endsAt === 'string'
  )
}

export function TicketConfirmationPage() {
  const location = useLocation()
  const initialTicket = isTicket(location.state?.ticket) ? location.state.ticket : null
  const [updatedTicket, setUpdatedTicket] = useState<Ticket | null>(null)
  const [cancelling, setCancelling] = useState(false)
  const [cancelError, setCancelError] = useState<string | null>(null)
  const ticket =
    updatedTicket && updatedTicket.ticketCode === initialTicket?.ticketCode
      ? updatedTicket
      : initialTicket

  if (!ticket) return <Navigate to="/tickets/lookup" replace />

  const contact = location.state?.contact as { email?: string; mobile?: string } | undefined

  async function handleCancel() {
    if (!ticket) return
    setCancelling(true)
    setCancelError(null)
    try {
      const cancelled = await api.tickets.cancel({
        ticketCode: ticket.ticketCode,
        ...(contact?.mobile ? { mobile: contact.mobile } : { email: contact?.email ?? ticket.attendee.email }),
      })
      setUpdatedTicket(cancelled)
    } catch (cause) {
      setCancelError(getErrorMessage(cause, 'Registration could not be cancelled. Try again.'))
    } finally {
      setCancelling(false)
    }
  }

  const pageHeading =
    ticket.status === 'WAITLISTED'
      ? 'You are on the waitlist'
      : ticket.status === 'CANCELLED'
        ? 'Registration cancelled'
        : ticket.status === 'CHECKED_IN'
          ? 'Ticket checked in'
          : 'Your ticket is ready'

  return (
    <main id="main-content" tabIndex={-1} className="page-width flex-1 py-10 sm:py-14">
      <div className="mx-auto max-w-5xl">
        <div className="mb-8">
          <h1 className="page-title">{pageHeading}</h1>
          <p className="page-copy mt-3">
            {ticket.status === 'WAITLISTED'
              ? 'Keep your ticket code to check your status or cancel your waitlist spot.'
              : ticket.status === 'CANCELLED'
                ? 'This registration has been cancelled. You may register again if spots are open.'
                : 'Save the QR code or keep your ticket code available for event check-in.'}
          </p>
        </div>
        <TicketPass
          ticket={ticket}
          onCancel={handleCancel}
          cancelling={cancelling}
          cancelError={cancelError}
        />
        <Link className="text-link mt-6 inline-flex items-center gap-2 text-sm" to="/events">
          Browse more events
          <Icon name="arrow-right" width={17} height={17} />
        </Link>
      </div>
    </main>
  )
}

export function StaffLoginPage() {
  const { status, ensureSession, signIn } = useAuth()
  const navigate = useNavigate()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const checkingSession =
    status === 'idle' || (status === 'checking' && !submitting)
  const sessionError = status === 'error'

  useEffect(() => {
    if (status === 'idle') void ensureSession().catch(() => undefined)
  }, [ensureSession, status])

  if (status === 'authenticated') return <Navigate to="/staff" replace />

  async function submitLogin(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    setSubmitting(true)
    try {
      await signIn(username.trim(), password)
      navigate('/staff', { replace: true })
    } catch (cause) {
      setError(
        cause instanceof ApiError && cause.status === 401
          ? 'Invalid username or password.'
          : getErrorMessage(cause, 'Sign-in could not be completed. Try again.'),
      )
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main id="main-content" tabIndex={-1} className="page-width flex flex-1 items-start justify-center py-12 sm:py-16">
      <section className="login-panel w-full max-w-md">
        <BrandMark />
        <h1 className="mt-5 text-3xl font-semibold tracking-tight text-ink">
          Staff sign in
        </h1>
        <p className="page-copy mt-3">
          Sign in to manage event check-in and attendee records.
        </p>

        {checkingSession && (
          <div className="mt-6">
            <LoadingState message="Checking existing session" />
          </div>
        )}
        {sessionError && (
          <div className="mt-6 space-y-3">
            <Notice tone="error">
              Your session could not be checked. You can try again or continue to sign in.
            </Notice>
            <button
              className="text-link text-sm"
              onClick={() => void ensureSession(true).catch(() => undefined)}
            >
              Check session again
            </button>
          </div>
        )}

        <form className="mt-7 space-y-5" onSubmit={submitLogin}>
          {error && <Notice tone="error">{error}</Notice>}
          <div>
            <label className="field-label" htmlFor="username">
              Username
            </label>
            <input
              autoComplete="username"
              className="field-control"
              id="username"
              onChange={(eventObject) => setUsername(eventObject.target.value)}
              required
              value={username}
            />
          </div>
          <div>
            <label className="field-label" htmlFor="password">
              Password
            </label>
            <PasswordInput
              autoComplete="current-password"
              id="password"
              onChange={(eventObject) => setPassword(eventObject.target.value)}
              required
              value={password}
            />
          </div>
          <button className="button-primary w-full" disabled={submitting}>
            {submitting ? 'Signing in' : 'Sign in'}
          </button>
        </form>
        <p className="mt-5 flex items-center justify-center gap-2 text-xs text-muted">
          <Icon name="lock" width={15} height={15} />
          Your staff session is managed securely by the server.
        </p>
      </section>
    </main>
  )
}

export function NotFoundPage() {
  const { status: authStatus } = useAuth()
  const isStaff = authStatus === 'authenticated'
  return (
    <main id="main-content" tabIndex={-1} className="page-width flex flex-1 flex-col items-center justify-center py-16 text-center">
      <p className="code-text text-sm font-semibold text-blue-primary">404</p>
      <h1 className="mt-3 text-3xl font-semibold text-ink">Page not found</h1>
      <p className="mt-3 max-w-md text-sm leading-6 text-muted">
        This page may have moved, or the address may be incorrect.
      </p>
      <Link className="button-primary mt-6" to={isStaff ? '/staff' : '/events'}>
        {isStaff ? 'Return to staff events' : 'Browse events'}
      </Link>
    </main>
  )
}
