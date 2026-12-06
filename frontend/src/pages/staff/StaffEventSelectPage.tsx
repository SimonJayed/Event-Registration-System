import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../../api/client'
import type { EventLifecycle, PageResponse, StaffEvent } from '../../api/types'
import { useAuth } from '../../auth/useAuth'
import { Icon } from '../../components/Icons'
import { KebabMenu } from '../../components/KebabMenu'
import { PaginationBar } from '../../components/PaginationBar'
import { EmptyState, ErrorState, SkeletonList } from '../../components/States'
import { formatDateTime, getEventLifecycle, isEventDay } from '../../utils/DateTime'
import { paginateItems } from '../../utils/pagination'
import { messageFrom } from '../../utils/staffHelpers'
import { EventStatusBadge } from './staffShared'

type AttendeesFilter = 'ALL' | 'ONGOING' | 'UPCOMING' | 'CLOSED'

export function StaffEventSelectPage({ target }: { target: 'check-in' | 'attendees' }) {
  const { staff } = useAuth()
  const isOrganizer = staff?.role === 'ORGANIZER'
  const [reloadKey, setReloadKey] = useState(0)
  const [search, setSearch] = useState('')
  const [filter, setFilter] = useState<AttendeesFilter>('ALL')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [selectedIds, setSelectedIds] = useState<number[]>([])
  const [allEvents, setAllEvents] = useState<StaffEvent[]>([])
  const [pagedResponse, setPagedResponse] = useState<{
    key: string
    data: PageResponse<StaffEvent> | null
    error: string | null
  } | null>(null)
  const [loadingAll, setLoadingAll] = useState(true)
  const [allError, setAllError] = useState<string | null>(null)

  const isCheckIn = target === 'check-in'
  const requestKey = `${reloadKey}:${page}:${pageSize}:${search.trim()}:${filter}`

  useEffect(() => {
    if (!isCheckIn) return
    let active = true
    api.staff
      .events()
      .then((result) => {
        if (active) {
          setAllEvents(result)
          setAllError(null)
        }
      })
      .catch((cause: unknown) => {
        if (active) setAllError(messageFrom(cause, 'Events could not be loaded.'))
      })
      .finally(() => {
        if (active) setLoadingAll(false)
      })
    return () => {
      active = false
    }
  }, [isCheckIn, reloadKey])

  useEffect(() => {
    if (isCheckIn) return
    let active = true
    const timer = window.setTimeout(() => {
      api.staff
        .eventsPaged({
          page,
          size: pageSize,
          search: search.trim(),
          status: filter === 'CLOSED' ? 'CLOSED' : 'ALL',
        })
        .then((result) => {
          if (active) setPagedResponse({ key: requestKey, data: result, error: null })
        })
        .catch((cause: unknown) => {
          if (active) {
            setPagedResponse({
              key: requestKey,
              data: null,
              error: messageFrom(cause, 'Events could not be loaded.'),
            })
          }
        })
    }, search ? 200 : 0)
    return () => {
      active = false
      window.clearTimeout(timer)
    }
  }, [filter, isCheckIn, page, pageSize, requestKey, search])

  if (isCheckIn) {
    const todayEvents = allEvents.filter((event) => {
      const lifecycle = getEventLifecycle(event)
      return lifecycle === 'ONGOING' || (lifecycle === 'UPCOMING' && isEventDay(event.startsAt))
    })
    const remainingEvents = allEvents.filter(
      (event) => !todayEvents.some((todayItem) => todayItem.id === event.id),
    )
    const paginatedRemaining = paginateItems(remainingEvents, page, pageSize)
    const upcomingRows = paginatedRemaining.items.filter((event) => {
      const lifecycle = getEventLifecycle(event)
      return lifecycle === 'UPCOMING' || lifecycle === 'DRAFT'
    })
    const pastRows = paginatedRemaining.items.filter((event) => {
      const lifecycle = getEventLifecycle(event)
      return lifecycle === 'ENDED' || lifecycle === 'CLOSED'
    })

    return (
      <main id="main-content" tabIndex={-1} className="staff-content-width flex-1 py-8 sm:py-10">
        <div className="mb-6">
          <h1 className="staff-page-title">Check-in</h1>
          <p className="staff-page-copy">
            Scan QR tickets or enter ticket codes for events scheduled today in Cebu Time (UTC+8).
          </p>
        </div>

        {loadingAll && <SkeletonList message="Loading staff events" />}
        {!loadingAll && allError && (
          <ErrorState
            message={allError}
            onRetry={() => {
              setLoadingAll(true)
              setReloadKey((key) => key + 1)
            }}
          />
        )}
        {!loadingAll && !allError && allEvents.length === 0 && (
          <EmptyState
            title="No events available"
            message="Create an event from the Events tab to get started."
          />
        )}

        {!loadingAll && !allError && todayEvents.length > 0 && (
          <section className="mb-7 space-y-3" aria-labelledby="checkin-today-heading">
            <h2 className="section-title" id="checkin-today-heading">
              Today
            </h2>
            {todayEvents.map((event) => {
              const percent =
                event.registeredCount > 0
                  ? Math.min(100, Math.round((event.checkedInCount / event.registeredCount) * 100))
                  : 0
              return (
                <article
                  key={event.id}
                  className="staff-surface-card flex flex-col justify-between gap-4 sm:flex-row sm:items-center"
                >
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
                  <Link className="button-primary button-sm shrink-0" to={`/staff/events/${event.id}`}>
                    Scan tickets
                    <Icon name="arrow-right" size={15} />
                  </Link>
                </article>
              )
            })}
          </section>
        )}

        {!loadingAll && !allError && upcomingRows.length > 0 && (
          <section className="mb-7" aria-labelledby="checkin-upcoming-heading">
            <h2 className="section-title mb-3" id="checkin-upcoming-heading">
              Upcoming
            </h2>
            <ul className="registration-cards sm:hidden">
              {upcomingRows.map((event) => (
                <li className="registration-card" key={event.id}>
                  <div className="registration-card-head">
                    <div className="min-w-0">
                      <p className="font-semibold text-ink">{event.title}</p>
                      <p className="mt-0.5 text-sm text-muted">{event.venue}</p>
                    </div>
                  </div>
                  <p className="mt-2 text-xs font-medium text-muted">
                    {formatDateTime(event.startsAt)}
                  </p>
                  <div className="mt-3 border-t border-line-soft pt-3">
                    <Link className="button-secondary button-sm w-full" to={`/staff/events/${event.id}`}>
                      Open check-in
                    </Link>
                  </div>
                </li>
              ))}
            </ul>
            <div className="attendee-table-wrap hidden sm:block">
              <table className="attendee-table">
                <caption className="sr-only">Upcoming events for check-in</caption>
                <thead>
                  <tr>
                    <th scope="col">Event</th>
                    <th scope="col">Date</th>
                    <th scope="col">Check-in</th>
                  </tr>
                </thead>
                <tbody>
                  {upcomingRows.map((event) => (
                    <tr key={event.id}>
                      <td>
                        <strong>{event.title}</strong>
                        <span className="cell-sub">{event.venue}</span>
                      </td>
                      <td className="whitespace-nowrap">{formatDateTime(event.startsAt)}</td>
                      <td className="whitespace-nowrap">
                        <Link className="text-link text-sm" to={`/staff/events/${event.id}`}>
                          Available on event day
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        )}

        {!loadingAll && !allError && pastRows.length > 0 && (
          <section aria-labelledby="checkin-past-heading">
            <h2 className="section-title mb-3" id="checkin-past-heading">
              Past
            </h2>
            <ul className="registration-cards sm:hidden">
              {pastRows.map((event) => (
                <li className="registration-card" key={event.id}>
                  <div className="registration-card-head">
                    <div className="min-w-0">
                      <p className="font-semibold text-ink">{event.title}</p>
                      <p className="mt-0.5 text-sm text-muted">{event.venue}</p>
                    </div>
                  </div>
                  <p className="mt-2 text-xs font-medium text-muted">
                    {formatDateTime(event.startsAt)}
                  </p>
                  <div className="mt-3 border-t border-line-soft pt-3">
                    <Link
                      className="button-secondary button-sm w-full"
                      to={`/staff/events/${event.id}/attendees`}
                    >
                      View attendance
                    </Link>
                  </div>
                </li>
              ))}
            </ul>
            <div className="attendee-table-wrap hidden sm:block">
              <table className="attendee-table">
                <caption className="sr-only">Past events</caption>
                <thead>
                  <tr>
                    <th scope="col">Event</th>
                    <th scope="col">Date</th>
                    <th scope="col">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {pastRows.map((event) => (
                    <tr key={event.id}>
                      <td>
                        <strong>{event.title}</strong>
                        <span className="cell-sub">{event.venue}</span>
                      </td>
                      <td className="whitespace-nowrap">{formatDateTime(event.startsAt)}</td>
                      <td>
                        <Link
                          className="row-action"
                          to={`/staff/events/${event.id}/attendees`}
                        >
                          View attendance
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        )}

        {!loadingAll && !allError && remainingEvents.length > 0 && (
          <PaginationBar
            endIndex={paginatedRemaining.endIndex}
            itemLabel="events"
            onPageChange={setPage}
            onPageSizeChange={(nextSize) => {
              setPageSize(nextSize)
              setPage(1)
            }}
            page={paginatedRemaining.page}
            pageSize={paginatedRemaining.pageSize}
            startIndex={paginatedRemaining.startIndex}
            totalItems={paginatedRemaining.totalItems}
            totalPages={paginatedRemaining.totalPages}
          />
        )}
      </main>
    )
  }

  const currentResponse = pagedResponse?.key === requestKey ? pagedResponse : null
  const pageData = currentResponse?.data ?? null
  const rawEvents = pageData?.items ?? []
  const loading = currentResponse === null
  const error = currentResponse?.error ?? null
  const events = rawEvents.filter((event) => {
    if (filter === 'ALL') return true
    const lifecycle: EventLifecycle = getEventLifecycle(event)
    return lifecycle === filter
  })

  const filterPills: Array<{ id: AttendeesFilter; label: string }> = [
    { id: 'ALL', label: 'All' },
    { id: 'ONGOING', label: 'Ongoing' },
    { id: 'UPCOMING', label: 'Upcoming' },
    { id: 'CLOSED', label: 'Closed' },
  ]

  const totalItems = pageData?.totalItems ?? 0
  const currentPage = (pageData?.page ?? 0) + 1
  const totalPages = pageData?.totalPages ?? 1
  const startIndex = totalItems === 0 ? 0 : (currentPage - 1) * pageSize + 1
  const endIndex = totalItems === 0 ? 0 : startIndex + events.length - 1
  const visibleIds = new Set(events.map((event) => event.id))
  const selectedEvents = events.filter((event) => selectedIds.includes(event.id))
  const selectedSet = new Set(selectedEvents.map((event) => event.id))
  const allOnPageSelected =
    events.length > 0 && events.every((event) => selectedSet.has(event.id))

  function toggleOne(eventId: number) {
    setSelectedIds((current) =>
      current.includes(eventId)
        ? current.filter((id) => id !== eventId)
        : [...current.filter((id) => visibleIds.has(id)), eventId],
    )
  }

  function toggleAll() {
    if (allOnPageSelected) {
      setSelectedIds([])
    } else {
      setSelectedIds(events.map((event) => event.id))
    }
  }

  return (
    <main id="main-content" tabIndex={-1} className="staff-content-width flex-1 py-8 sm:py-10">
      <div className="mb-6">
        <h1 className="staff-page-title">Attendees</h1>
        <p className="staff-page-copy">
          Select an event to view registrations, check in attendees, or manage waitlists.
        </p>
      </div>

      <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
        <div
          className="inline-flex flex-wrap items-center gap-1.5"
          role="group"
          aria-label="Filter events by lifecycle"
        >
          {filterPills.map((pill) => (
            <button
              aria-pressed={filter === pill.id}
              className={
                filter === pill.id
                  ? 'button-primary button-sm rounded-full'
                  : 'button-secondary button-sm rounded-full'
              }
              key={pill.id}
              onClick={() => {
                setFilter(pill.id)
                setPage(1)
              }}
              type="button"
            >
              {pill.label}
            </button>
          ))}
        </div>
        <label className="search-field w-full sm:w-72">
          <Icon name="search" size={17} />
          <span className="sr-only">Search events</span>
          <input
            onChange={(inputEvent) => {
              setSearch(inputEvent.target.value)
              setPage(1)
            }}
            placeholder="Search events"
            type="search"
            value={search}
          />
        </label>
      </div>

      {loading && <SkeletonList message="Loading staff events" />}
      {!loading && error && (
        <ErrorState message={error} onRetry={() => setReloadKey((key) => key + 1)} />
      )}
      {!loading && !error && events.length === 0 && (
        <EmptyState
          title="No matching events"
          message="Try clearing your search or selecting another filter."
        />
      )}
      {!loading && !error && events.length > 0 && (
        <>
          {selectedEvents.length > 0 && (
            <div className="bulk-bar mb-4" role="region" aria-label="Bulk attendee event actions">
              <div className="flex items-center gap-3 text-sm font-medium text-ink">
                <span>{selectedEvents.length} selected</span>
                <button
                  className="text-link text-xs"
                  onClick={() => setSelectedIds([])}
                  type="button"
                >
                  Clear
                </button>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                {selectedEvents.length === 1 && (
                  <Link
                    className="button-secondary button-sm"
                    to={`/staff/events/${selectedEvents[0].id}/attendees`}
                  >
                    View attendees
                  </Link>
                )}
                {isOrganizer && (
                  <button
                    className="button-secondary button-sm"
                    onClick={() => {
                      selectedEvents.forEach((ev) => {
                        window.open(api.staff.exportRegistrationsUrl(ev.id, ''), '_blank', 'noopener')
                      })
                    }}
                    type="button"
                  >
                    Export CSV ({selectedEvents.length})
                  </button>
                )}
              </div>
            </div>
          )}

          <div className="registration-cards sm:hidden">
            {events.map((event) => (
              <article key={event.id} className="registration-card">
                <div className="registration-card-head">
                  <div className="min-w-0">
                    <h2 className="text-base font-semibold text-ink">{event.title}</h2>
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
                  <Link
                    className="row-action"
                    to={`/staff/events/${event.id}/attendees`}
                  >
                    View attendees
                    <Icon name="arrow-right" size={14} />
                  </Link>
                </div>
              </article>
            ))}
          </div>

          <div className="attendee-table-wrap hidden sm:block">
            <table className="attendee-table">
              <caption className="sr-only">Events with attendee lists</caption>
              <thead>
                <tr>
                  <th scope="col" className="w-10">
                    <input
                      aria-label="Select all events on page"
                      checked={allOnPageSelected}
                      className="table-checkbox"
                      onChange={toggleAll}
                      type="checkbox"
                    />
                  </th>
                  <th scope="col">Event</th>
                  <th scope="col">Date</th>
                  <th scope="col">Status</th>
                  <th scope="col">Registered</th>
                  <th scope="col">Waitlist</th>
                  <th scope="col" className="text-right">Actions</th>
                </tr>
              </thead>
              <tbody>
                {events.map((event) => {
                  const isSelected = selectedSet.has(event.id)
                  return (
                    <tr className={isSelected ? 'table-row-selected' : undefined} key={event.id}>
                      <td>
                        <input
                          aria-label={`Select ${event.title}`}
                          checked={isSelected}
                          className="table-checkbox"
                          onChange={() => toggleOne(event.id)}
                          type="checkbox"
                        />
                      </td>
                      <td>
                        <Link
                          className="font-semibold text-ink hover:text-blue-primary"
                          to={`/staff/events/${event.id}/attendees`}
                        >
                          {event.title}
                        </Link>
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
                      <td className="text-right">
                        <KebabMenu
                          items={[
                            { label: 'View attendees', to: `/staff/events/${event.id}/attendees` },
                            { label: 'Open check-in', to: `/staff/events/${event.id}` },
                          ]}
                          label={`Actions for ${event.title}`}
                        />
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>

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
            startIndex={startIndex}
            totalItems={totalItems}
            totalPages={totalPages}
          />
        </>
      )}
    </main>
  )
}
