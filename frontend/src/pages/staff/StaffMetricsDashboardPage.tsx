import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../../api/client'
import type { StaffEvent } from '../../api/types'
import { Icon } from '../../components/Icons'
import { PaginationBar } from '../../components/PaginationBar'
import { EmptyState, ErrorState, SkeletonList } from '../../components/States'
import { formatDateTime, getEventLifecycle, isEventDay } from '../../utils/DateTime'
import { paginateItems } from '../../utils/pagination'
import { messageFrom } from '../../utils/staffHelpers'
import { EventStatusBadge } from './staffShared'

function CheckInProgressRow({
  event,
  primaryLabel,
}: {
  event: StaffEvent
  primaryLabel: string
}) {
  const percent =
    event.registeredCount > 0
      ? Math.min(100, Math.round((event.checkedInCount / event.registeredCount) * 100))
      : 0

  return (
    <article className="staff-surface-card flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
      <div className="min-w-0 flex-1">
        <EventStatusBadge event={event} />
        <h3 className="mt-2 text-lg font-semibold text-ink">{event.title}</h3>
        <p className="mt-1 text-sm text-muted">
          {formatDateTime(event.startsAt)} · {event.venue}
        </p>
        <div className="capacity-track mt-3 max-w-md" aria-hidden="true">
          <div className="capacity-fill" style={{ width: `${percent}%` }} />
        </div>
        <p className="mt-1.5 text-xs font-medium text-muted">
          <strong className="text-ink">{event.checkedInCount}</strong> of{' '}
          {event.registeredCount} checked in
        </p>
      </div>
      <div className="flex shrink-0 flex-wrap items-center gap-2">
        <Link
          className="button-secondary button-sm"
          to={`/staff/events/${event.id}/attendees`}
        >
          View attendees
        </Link>
        <Link className="button-primary button-sm" to={`/staff/events/${event.id}`}>
          {primaryLabel}
          <Icon name="arrow-right" size={15} />
        </Link>
      </div>
    </article>
  )
}

export function StaffMetricsDashboardPage() {
  const [reloadKey, setReloadKey] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [response, setResponse] = useState<{
    key: number
    events: StaffEvent[]
    error: string | null
  } | null>(null)

  const currentResponse = response?.key === reloadKey ? response : null
  const events = currentResponse?.events ?? []
  const loading = currentResponse === null
  const error = currentResponse?.error ?? null

  useEffect(() => {
    let active = true
    api.staff
      .events()
      .then((result) => {
        if (active) setResponse({ key: reloadKey, events: result, error: null })
      })
      .catch((cause: unknown) => {
        if (active) {
          setResponse({
            key: reloadKey,
            events: [],
            error: messageFrom(cause, 'Dashboard metrics could not be loaded.'),
          })
        }
      })
    return () => {
      active = false
    }
  }, [reloadKey])

  useEffect(() => {
    const timer = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        setReloadKey((key) => key + 1)
      }
    }, 20000)
    return () => window.clearInterval(timer)
  }, [])

  const totals = events.reduce(
    (acc, event) => {
      acc.capacity += event.capacity
      acc.registered += event.registeredCount
      acc.checkedIn += event.checkedInCount
      acc.waitlisted += event.waitlistedCount
      acc.cancelled += event.cancelledCount
      acc.noShows += event.noShowCount ?? 0
      return acc
    },
    { capacity: 0, registered: 0, checkedIn: 0, waitlisted: 0, cancelled: 0, noShows: 0 },
  )

  const happeningNow = events.filter((event) => {
    const lifecycle = getEventLifecycle(event)
    return lifecycle === 'ONGOING' || (lifecycle === 'UPCOMING' && isEventDay(event.startsAt))
  })
  const upcomingOrOther = events.filter(
    (event) => !happeningNow.some((activeItem) => activeItem.id === event.id),
  )
  const paginatedEvents = paginateItems(upcomingOrOther, page, pageSize)

  return (
    <main id="main-content" tabIndex={-1} className="staff-content-width flex-1 py-8 sm:py-10">
      <div className="mb-6 flex flex-col justify-between gap-4 sm:flex-row sm:items-start">
        <div>
          <h1 className="staff-page-title">Dashboard</h1>
          <p className="staff-page-copy">
            Live capacity, check-in progress, waitlist, and cancellation metrics across events.
          </p>
        </div>
        <Link className="button-secondary button-sm shrink-0" to="/staff">
          Manage events
          <Icon name="arrow-right" size={15} />
        </Link>
      </div>

      {!loading && !error && events.length > 0 && (
        <dl className="metric-strip mb-9" aria-label="Overall event metrics">
          <div className="metric">
            <dt>Spots filled</dt>
            <dd>
              {totals.registered} / {totals.capacity}
            </dd>
            <span className="cell-sub">across all events</span>
          </div>
          <div className="metric">
            <dt>Checked in</dt>
            <dd>{totals.checkedIn}</dd>
            <span className="cell-sub">across all events</span>
          </div>
          <div className="metric">
            <dt>Waitlisted</dt>
            <dd>{totals.waitlisted}</dd>
            <span className="cell-sub">across all events</span>
          </div>
          <div className="metric">
            <dt>Cancelled</dt>
            <dd>{totals.cancelled}</dd>
            <span className="cell-sub">across all events</span>
          </div>
          <div className="metric metric-warn">
            <dt>No-shows</dt>
            <dd>{totals.noShows}</dd>
            <span className="cell-sub">started events</span>
          </div>
        </dl>
      )}

      {loading && <SkeletonList message="Loading event metrics" />}
      {!loading && error && (
        <ErrorState message={error} onRetry={() => setReloadKey((key) => key + 1)} />
      )}
      {!loading && !error && events.length === 0 && (
        <EmptyState
          title="No events yet"
          message="Create an event in the Events tab to view metrics here."
        />
      )}

      {!loading && !error && happeningNow.length > 0 && (
        <section className="mt-2 mb-9 space-y-4" aria-labelledby="dashboard-happening-heading">
          <h2 className="section-title" id="dashboard-happening-heading">
            Happening now
          </h2>
          {happeningNow.map((event) => (
            <CheckInProgressRow
              key={event.id}
              event={event}
              primaryLabel="Open check-in"
            />
          ))}
        </section>
      )}

      {!loading && !error && upcomingOrOther.length > 0 && (
        <section aria-labelledby="dashboard-upcoming-heading">
          <h2 className="section-title mb-3" id="dashboard-upcoming-heading">
            Upcoming &amp; other events
          </h2>
          <div className="registration-cards sm:hidden">
            {paginatedEvents.items.map((event) => (
              <article key={event.id} className="registration-card">
                <div className="registration-card-head">
                  <div className="min-w-0">
                    <h3 className="text-base font-semibold text-ink">{event.title}</h3>
                    <p className="mt-1 text-xs text-muted">{event.venue}</p>
                  </div>
                  <EventStatusBadge event={event} />
                </div>
                <dl>
                  <div>
                    <dt>Date</dt>
                    <dd>{formatDateTime(event.startsAt)}</dd>
                  </div>
                  <div>
                    <dt>Registered</dt>
                    <dd>{event.registeredCount} / {event.capacity}</dd>
                  </div>
                  <div>
                    <dt>Waitlist</dt>
                    <dd>{event.waitlistedCount}</dd>
                  </div>
                </dl>
                <div className="row-actions">
                  <Link className="row-action" to={`/staff/events/${event.id}`}>
                    Open
                  </Link>
                </div>
              </article>
            ))}
          </div>

          <div className="attendee-table-wrap hidden sm:block">
            <table className="attendee-table">
              <caption className="sr-only">Event metrics overview</caption>
              <thead>
                <tr>
                  <th scope="col">Event</th>
                  <th scope="col">Date</th>
                  <th scope="col">Status</th>
                  <th scope="col">Registered</th>
                  <th scope="col">Waitlist</th>
                  <th scope="col">Actions</th>
                </tr>
              </thead>
              <tbody>
                {paginatedEvents.items.map((event) => (
                  <tr key={event.id}>
                    <td>
                      <strong>{event.title}</strong>
                      <span className="cell-sub">{event.venue}</span>
                    </td>
                    <td className="whitespace-nowrap">{formatDateTime(event.startsAt)}</td>
                    <td>
                      <EventStatusBadge event={event} />
                    </td>
                    <td className="whitespace-nowrap">
                      {event.registeredCount} / {event.capacity}
                    </td>
                    <td>{event.waitlistedCount}</td>
                    <td>
                      <Link className="row-action" to={`/staff/events/${event.id}`}>
                        Open
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <PaginationBar
            endIndex={paginatedEvents.endIndex}
            itemLabel="events"
            onPageChange={setPage}
            onPageSizeChange={(nextSize) => {
              setPageSize(nextSize)
              setPage(1)
            }}
            page={paginatedEvents.page}
            pageSize={paginatedEvents.pageSize}
            startIndex={paginatedEvents.startIndex}
            totalItems={paginatedEvents.totalItems}
            totalPages={paginatedEvents.totalPages}
          />
        </section>
      )}
    </main>
  )
}
