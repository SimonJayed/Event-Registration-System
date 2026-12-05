import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import {
  Link,
  NavLink,
  Outlet,
  useOutletContext,
  useParams,
} from 'react-router-dom'
import { api } from '../api/client'
import type {
  CheckInResult,
  StaffEvent,
  StaffEventInput,
  StaffRegistrations,
} from '../api/types'
import { formatDateTime, isEventDay } from '../components/DateTime'
import { Icon } from '../components/Icons'
import { QrScanner } from '../components/QrScanner'
import { StaffEventForm } from '../components/StaffEventForm'
import { StaffEventMetrics } from '../components/StaffEventMetrics'
import { EmptyState, ErrorState, LoadingState, Notice } from '../components/States'

function messageFrom(error: unknown, fallback: string) {
  return error instanceof Error ? error.message : fallback
}

async function getStaffEvent(eventId: number) {
  const events = await api.staff.events()
  return events.find((item) => item.id === eventId) ?? null
}

export function StaffDashboardPage() {
  const [reloadKey, setReloadKey] = useState(0)
  const [response, setResponse] = useState<{
    key: number
    events: StaffEvent[]
    error: string | null
  } | null>(null)
  const [creating, setCreating] = useState(false)
  const [editingEvent, setEditingEvent] = useState<StaffEvent | null>(null)
  const [confirmCloseId, setConfirmCloseId] = useState<number | null>(null)
  const [busyEventId, setBusyEventId] = useState<number | null>(null)
  const [actionSuccess, setActionSuccess] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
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
            error: messageFrom(cause, 'Events could not be loaded.'),
          })
        }
      })
    return () => {
      active = false
    }
  }, [reloadKey])

  async function handleCreate(payload: StaffEventInput) {
    const created = await api.staff.createEvent(payload)
    setCreating(false)
    setActionError(null)
    setActionSuccess(`Created draft event "${created.title}".`)
    setReloadKey((key) => key + 1)
  }

  async function handleUpdate(payload: StaffEventInput) {
    if (!editingEvent) return
    const updated = await api.staff.updateEvent(editingEvent.id, payload)
    setEditingEvent(null)
    setActionError(null)
    setActionSuccess(`Updated "${updated.title}".`)
    setReloadKey((key) => key + 1)
  }

  async function handlePublish(event: StaffEvent) {
    setBusyEventId(event.id)
    setActionError(null)
    setActionSuccess(null)
    try {
      const published = await api.staff.publishEvent(event.id)
      setActionSuccess(`Published "${published.title}".`)
      setReloadKey((key) => key + 1)
    } catch (cause) {
      setActionError(messageFrom(cause, 'Event could not be published.'))
    } finally {
      setBusyEventId(null)
    }
  }

  async function handleClose(event: StaffEvent) {
    setBusyEventId(event.id)
    setActionError(null)
    setActionSuccess(null)
    try {
      const closed = await api.staff.closeEvent(event.id)
      setConfirmCloseId(null)
      setActionSuccess(`Closed "${closed.title}". Existing registrations are preserved.`)
      setReloadKey((key) => key + 1)
    } catch (cause) {
      setActionError(messageFrom(cause, 'Event could not be closed.'))
    } finally {
      setBusyEventId(null)
    }
  }

  return (
    <main className="page-width flex-1 py-10 sm:py-14">
      <div className="mb-9 flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="page-title">Choose an event</h1>
          <p className="page-copy mt-4">
            Open an event to check in attendees, review registrations, or manage event details.
          </p>
        </div>
        {!creating && !editingEvent && (
          <button
            className="button-secondary"
            onClick={() => {
              setActionSuccess(null)
              setActionError(null)
              setCreating(true)
            }}
            type="button"
          >
            <Icon name="plus" size={16} />
            Create event
          </button>
        )}
      </div>

      {actionSuccess && (
        <div className="mb-6">
          <Notice tone="success">{actionSuccess}</Notice>
        </div>
      )}
      {actionError && (
        <div className="mb-6">
          <Notice tone="error">{actionError}</Notice>
        </div>
      )}

      {creating && (
        <StaffEventForm
          onCancel={() => setCreating(false)}
          onSubmit={handleCreate}
        />
      )}

      {editingEvent && (
        <StaffEventForm
          key={editingEvent.id}
          initialEvent={editingEvent}
          onCancel={() => setEditingEvent(null)}
          onSubmit={handleUpdate}
        />
      )}

      {loading && <LoadingState message="Loading staff events" />}
      {!loading && error && (
        <ErrorState message={error} onRetry={() => setReloadKey((key) => key + 1)} />
      )}
      {!loading && !error && events.length === 0 && (
        <EmptyState
          title="No events to manage"
          message="Create a draft event to get started."
        />
      )}
      {!loading && !error && events.length > 0 && (
        <section className="staff-event-list" aria-label="Staff events">
          <div className="hidden grid-cols-[minmax(0,1fr)_10rem_8rem_8rem_auto] gap-4 border-b border-line px-5 py-3 text-xs font-semibold text-muted sm:grid">
            <span>Event</span>
            <span>Date</span>
            <span>Registered</span>
            <span>Checked in</span>
            <span />
          </div>
          {events.map((event) => (
            <article key={event.id} className="staff-event-row">
              <div className="min-w-0">
                <p className="code-text text-[11px] font-semibold text-blue">
                  EVENT RECORD {String(event.id).padStart(4, '0')}
                </p>
                <h2 className="mt-1 truncate text-base font-semibold text-ink">
                  {event.title}
                </h2>
                <p className="mt-1 truncate text-sm text-muted">{event.venue}</p>
                <span
                  className={`status-pill mt-3 ${
                    event.status === 'PUBLISHED'
                      ? 'status-available'
                      : event.status === 'CLOSED'
                        ? 'status-full'
                        : 'status-draft'
                  }`}
                >
                  {event.status === 'PUBLISHED'
                    ? 'Published'
                    : event.status === 'CLOSED'
                      ? 'Closed'
                      : 'Draft'}
                </span>
                <StaffEventMetrics event={event} />
              </div>
              <p className="staff-event-date">{formatDateTime(event.startsAt)}</p>
              <p className="staff-event-count">
                <span className="sm:hidden">Registered</span>
                <strong>
                  {event.registeredCount} / {event.capacity}
                </strong>
              </p>
              <p className="staff-event-count">
                <span className="sm:hidden">Checked in</span>
                <strong>
                  {event.checkedInCount} / {event.registeredCount}
                </strong>
              </p>
              <div className="flex flex-wrap items-center gap-2">
                <Link className="button-primary min-h-10 px-3.5 py-2" to={`/staff/events/${event.id}`}>
                  Open event
                  <Icon name="arrow-right" size={16} />
                </Link>
                {event.status !== 'CLOSED' && (
                  <button
                    className="button-secondary min-h-10 px-3 py-2"
                    disabled={busyEventId === event.id}
                    onClick={() => {
                      setCreating(false)
                      setActionSuccess(null)
                      setActionError(null)
                      setEditingEvent(event)
                    }}
                    type="button"
                  >
                    <Icon name="pencil" size={15} />
                    Edit
                  </button>
                )}
                {event.status === 'DRAFT' && (
                  <button
                    className="button-secondary min-h-10 px-3 py-2"
                    disabled={busyEventId === event.id}
                    onClick={() => void handlePublish(event)}
                    type="button"
                  >
                    <Icon name="check" size={15} />
                    Publish
                  </button>
                )}
                {event.status === 'PUBLISHED' && confirmCloseId !== event.id && (
                  <button
                    className="button-secondary min-h-10 px-3 py-2"
                    disabled={busyEventId === event.id}
                    onClick={() => setConfirmCloseId(event.id)}
                    type="button"
                  >
                    <Icon name="close" size={15} />
                    Close
                  </button>
                )}
                {event.status === 'PUBLISHED' && confirmCloseId === event.id && (
                  <div className="flex flex-wrap items-center gap-2">
                    <button
                      className="button-secondary min-h-10 border-red px-3 py-2 text-red"
                      disabled={busyEventId === event.id}
                      onClick={() => void handleClose(event)}
                      type="button"
                    >
                      Confirm close
                    </button>
                    <button
                      className="text-link text-sm"
                      disabled={busyEventId === event.id}
                      onClick={() => setConfirmCloseId(null)}
                      type="button"
                    >
                      Cancel
                    </button>
                  </div>
                )}
              </div>
            </article>
          ))}
        </section>
      )}
    </main>
  )
}

export interface StaffEventOutlet {
  event: StaffEvent
  refresh: () => Promise<boolean>
}

export function StaffEventLayout() {
  const { eventId: eventIdParam } = useParams()
  const eventId = Number(eventIdParam)
  const [response, setResponse] = useState<{
    eventId: number
    event: StaffEvent | null
    error: string | null
  } | null>(null)
  const validEventId = Number.isSafeInteger(eventId) && eventId > 0

  const refresh = useCallback(async () => {
    try {
      const selectedEvent = await getStaffEvent(eventId)
      if (!selectedEvent) {
        return false
      }
      setResponse({ eventId, event: selectedEvent, error: null })
      return true
    } catch {
      return false
    }
  }, [eventId])

  useEffect(() => {
    let active = true
    if (!validEventId) return

    getStaffEvent(eventId)
      .then((event) => {
        if (!active) return
        setResponse({
          eventId,
          event,
          error: event ? null : 'This event could not be found.',
        })
      })
      .catch((cause: unknown) => {
        if (!active) return
        setResponse({
          eventId,
          event: null,
          error: messageFrom(cause, 'Event details could not be loaded.'),
        })
      })
    return () => {
      active = false
    }
  }, [eventId, validEventId])

  const currentResponse =
    validEventId && response?.eventId === eventId ? response : null
  const event = currentResponse?.event ?? null
  const error = currentResponse?.error ?? null
  const loading = validEventId && currentResponse === null

  if (!validEventId) {
    return (
      <main className="page-width flex-1 py-10">
        <ErrorState message="This event could not be found." />
        <Link className="text-link mt-5 inline-block text-sm" to="/staff">
          Return to events
        </Link>
      </main>
    )
  }

  if (loading) {
    return (
      <main className="page-width flex-1 py-10">
        <LoadingState message="Loading event workspace" />
      </main>
    )
  }
  if (error || !event) {
    return (
      <main className="page-width flex-1 py-10">
        <ErrorState message={error ?? 'This event could not be found.'} />
        <Link className="text-link mt-5 inline-block text-sm" to="/staff">
          Return to events
        </Link>
      </main>
    )
  }

  return (
    <main className="page-width flex-1 py-8 sm:py-10">
      <Link className="back-link" to="/staff">
        <Icon name="arrow-left" width={17} height={17} />
        All staff events
      </Link>
      <div className="mt-6 border-b border-line pb-6">
        <p className="code-text text-xs font-semibold text-blue">
          EVENT RECORD {String(event.id).padStart(4, '0')}
        </p>
        <h1 className="mt-2 text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
          {event.title}
        </h1>
        <div className="event-meta mt-3">
          <span className="event-meta-item">
            <Icon name="calendar" width={16} height={16} />
            {formatDateTime(event.startsAt)}
          </span>
          <span className="event-meta-item">
            <Icon name="pin" width={16} height={16} />
            {event.venue}
          </span>
        </div>
        <div className="mt-4">
          <StaffEventMetrics event={event} />
        </div>
      </div>

      <nav className="workspace-tabs mt-5" aria-label="Event workspace">
        <NavLink end to={`/staff/events/${event.id}`}>
          Check in
        </NavLink>
        <NavLink to={`/staff/events/${event.id}/attendees`}>
          Attendees
        </NavLink>
      </nav>
      <div className="mt-7">
        <Outlet context={{ event, refresh } satisfies StaffEventOutlet} />
      </div>
    </main>
  )
}

export function CheckInPage() {
  const { event, refresh } = useOutletContext<StaffEventOutlet>()
  const [ticketCode, setTicketCode] = useState('')
  const [result, setResult] = useState<CheckInResult | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [refreshError, setRefreshError] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const inputRef = useRef<HTMLInputElement>(null)
  const eventIsToday = isEventDay(event.startsAt)

  const processTicketCode = useCallback(
    async (rawCode: string) => {
      const code = rawCode.trim()
      if (!code) {
        setError('Enter a ticket code.')
        return
      }
      setSubmitting(true)
      setError(null)
      setResult(null)
      setRefreshError(false)
      try {
        const response = await api.staff.checkIn(event.id, code)
        setResult(response)
        setTicketCode('')
        if (response.result === 'CHECKED_IN' || response.result === 'ALREADY_CHECKED_IN') {
          setRefreshError(!(await refresh()))
        }
        window.setTimeout(() => inputRef.current?.focus(), 0)
      } catch (cause) {
        setError(messageFrom(cause, 'Check-in could not be completed. Try again.'))
      } finally {
        setSubmitting(false)
      }
    },
    [event.id, refresh],
  )

  async function submitCheckIn(formEvent: FormEvent<HTMLFormElement>) {
    formEvent.preventDefault()
    await processTicketCode(ticketCode)
  }

  return (
    <section className="check-in-grid">
      <div className="check-in-main">
        <h2 className="text-xl font-semibold text-ink">Check in a ticket</h2>
        <p className="mt-2 max-w-xl text-sm leading-6 text-muted">
          Enter the code printed on the attendee’s ticket. The server verifies the
          event and registration before recording check-in.
        </p>

        {!eventIsToday && (
          <div className="mt-5">
            <Notice tone="warning">
              Check-in is available on the event’s calendar date in Manila time.
            </Notice>
          </div>
        )}

        <form className="mt-7" onSubmit={submitCheckIn}>
          <label className="field-label" htmlFor="check-in-ticket-code">
            Ticket code
          </label>
          <div className="flex flex-col gap-3 sm:flex-row">
            <input
              autoComplete="off"
              className="field-control code-text"
              id="check-in-ticket-code"
              maxLength={64}
              onChange={(formEvent) => setTicketCode(formEvent.target.value)}
              placeholder="Enter ticket code"
              ref={inputRef}
              value={ticketCode}
            />
            <button
              className="button-primary shrink-0"
              disabled={submitting || !eventIsToday}
            >
              <Icon name="qr-code" size={17} />
              {submitting ? 'Checking ticket' : 'Check in attendee'}
            </button>
          </div>
          {error && <p className="mt-3 text-sm text-red" role="alert">{error}</p>}
        </form>

        {result && (
          <div className="mt-6">
            {result.result === 'CHECKED_IN' && (
              <Notice tone="success">
                <strong className="block font-semibold">Checked in</strong>
                <span>{result.attendeeName} is checked in for this event.</span>
                {result.checkedInAt && (
                  <span className="mt-1 block">
                    Recorded {formatDateTime(result.checkedInAt)}
                  </span>
                )}
              </Notice>
            )}
            {result.result === 'ALREADY_CHECKED_IN' && (
              <Notice tone="warning">
                <strong className="block font-semibold">Already checked in</strong>
                <span>{result.attendeeName} was checked in previously.</span>
                {result.checkedInAt && (
                  <span className="mt-1 block">
                    Original check-in {formatDateTime(result.checkedInAt)}
                  </span>
                )}
              </Notice>
            )}
            {result.result === 'WAITLISTED' && (
              <Notice tone="error">
                {result.message ?? 'On waitlist — not confirmed'}
              </Notice>
            )}
            {result.result === 'CANCELLED' && (
              <Notice tone="error">
                {result.message ?? 'Cancelled'}
              </Notice>
            )}
            {result.result === 'INVALID_TICKET' && (
              <Notice tone="error">
                This ticket is not valid for this event.
              </Notice>
            )}
          </div>
        )}
        {refreshError && (
          <p className="mt-3 text-sm text-amber" role="status">
            Check-in was recorded, but event totals could not refresh. Reload the page to update them.
          </p>
        )}

        <QrScanner
          disabled={!eventIsToday}
          onScan={processTicketCode}
          submitting={submitting}
        />
      </div>

      <aside className="check-in-side">
        <p className="text-sm font-semibold text-ink">Before you continue</p>
        <ul className="mt-4 space-y-3 text-sm leading-6 text-muted">
          <li className="flex gap-2">
            <Icon name="check" className="mt-1 shrink-0 text-green" width={16} height={16} />
            Use the ticket code for this event.
          </li>
          <li className="flex gap-2">
            <Icon name="clock" className="mt-1 shrink-0 text-blue" width={16} height={16} />
            Check-in follows the event date in Manila time.
          </li>
          <li className="flex gap-2">
            <Icon name="people" className="mt-1 shrink-0 text-blue" width={16} height={16} />
            Only confirmed registrations can be checked in.
          </li>
        </ul>
        <Link
          className="text-link mt-5 inline-flex items-center gap-2 text-sm"
          to={`/staff/events/${event.id}/attendees`}
        >
          View attendee list
          <Icon name="arrow-right" width={16} height={16} />
        </Link>
      </aside>
    </section>
  )
}

export function AttendeesPage() {
  const { event, refresh } = useOutletContext<StaffEventOutlet>()
  const [search, setSearch] = useState('')
  const [data, setData] = useState<StaffRegistrations | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [reloadKey, setReloadKey] = useState(0)
  const [confirmUndoCode, setConfirmUndoCode] = useState<string | null>(null)
  const [confirmCancelId, setConfirmCancelId] = useState<number | null>(null)
  const [confirmPromote, setConfirmPromote] = useState(false)
  const [busyAction, setBusyAction] = useState(false)
  const [actionSuccess, setActionSuccess] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)

  async function handleUndoCheckIn(ticketCode: string) {
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    try {
      const updated = await api.staff.undoCheckIn(event.id, ticketCode)
      setConfirmUndoCode(null)
      setActionSuccess(`Undid check-in for ${updated.fullName}.`)
      setReloadKey((key) => key + 1)
      await refresh()
    } catch (cause) {
      setActionError(messageFrom(cause, 'Check-in could not be undone.'))
    } finally {
      setBusyAction(false)
    }
  }

  async function handleCancelRegistration(registrationId: number) {
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    try {
      const cancelled = await api.staff.cancelRegistration(event.id, registrationId)
      setConfirmCancelId(null)
      setActionSuccess(`Cancelled registration for ${cancelled.fullName}.`)
      setReloadKey((key) => key + 1)
      await refresh()
    } catch (cause) {
      setActionError(messageFrom(cause, 'Registration could not be cancelled.'))
    } finally {
      setBusyAction(false)
    }
  }

  async function handlePromoteNext() {
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    try {
      const promoted = await api.staff.promoteNextWaitlisted(event.id)
      setConfirmPromote(false)
      setActionSuccess(`Promoted ${promoted.fullName} from the waitlist to confirmed.`)
      setReloadKey((key) => key + 1)
      await refresh()
    } catch (cause) {
      setActionError(messageFrom(cause, 'Waitlisted attendee could not be promoted.'))
    } finally {
      setBusyAction(false)
    }
  }

  const canPromote =
    Boolean(data) &&
    data !== null &&
    data.totals.waitlisted > 0 &&
    data.totals.registered < event.capacity

  useEffect(() => {
    let active = true
    const timer = window.setTimeout(() => {
      setLoading(true)
      setError(null)
      api.staff
        .registrations(event.id, search.trim())
        .then((result) => {
          if (active) setData(result)
        })
        .catch((cause: unknown) => {
          if (active) setError(messageFrom(cause, 'Attendee records could not be loaded.'))
        })
        .finally(() => {
          if (active) setLoading(false)
        })
    }, 250)

    return () => {
      active = false
      window.clearTimeout(timer)
    }
  }, [event.id, search, reloadKey])

  return (
    <section>
      <div className="flex flex-wrap items-end justify-between gap-5">
        <div>
          <h2 className="text-xl font-semibold text-ink">Attendees</h2>
          <p className="mt-1 text-sm text-muted">
            Search by attendee name or ticket code.
          </p>
        </div>
        <div className="flex w-full flex-wrap items-center gap-3 sm:w-auto">
          <label className="search-field w-full sm:w-72">
            <Icon name="search" width={18} height={18} />
            <span className="sr-only">Search attendees</span>
            <input
              onChange={(inputEvent) => setSearch(inputEvent.target.value)}
              placeholder="Search name or ticket code"
              type="search"
              value={search}
            />
          </label>
          <a
            className="button-secondary min-h-10 shrink-0"
            href={api.staff.exportRegistrationsUrl(event.id, search.trim())}
          >
            <Icon name="download" size={16} />
            Export CSV
          </a>
          {!confirmPromote ? (
            <button
              className="button-secondary min-h-10 shrink-0"
              disabled={!canPromote || busyAction}
              onClick={() => setConfirmPromote(true)}
              type="button"
            >
              <Icon name="user" size={16} />
              Promote next attendee
            </button>
          ) : (
            <div className="flex flex-wrap items-center gap-2">
              <button
                className="button-primary min-h-10 shrink-0"
                disabled={!canPromote || busyAction}
                onClick={() => void handlePromoteNext()}
                type="button"
              >
                {busyAction ? 'Promoting' : 'Confirm promote'}
              </button>
              <button
                className="text-link text-sm"
                disabled={busyAction}
                onClick={() => setConfirmPromote(false)}
                type="button"
              >
                Cancel
              </button>
            </div>
          )}
        </div>
      </div>

      {actionSuccess && (
        <div className="mt-5">
          <Notice tone="success">{actionSuccess}</Notice>
        </div>
      )}
      {actionError && (
        <div className="mt-5">
          <Notice tone="error">{actionError}</Notice>
        </div>
      )}

      {data && (
        <div className="attendee-totals mt-6" aria-live="polite">
          <p className="items-center">
            <Icon name="people" className="text-blue" size={16} />
            <span>Registered</span>
            <strong>{data.totals.registered} / {event.capacity}</strong>
          </p>
          <p className="items-center">
            <Icon name="check" className="text-green" size={16} />
            <span>Checked in</span>
            <strong>{data.totals.checkedIn} / {data.totals.registered}</strong>
          </p>
          <p className="items-center">
            <Icon name="clock" className="text-amber" size={16} />
            <span>Waitlisted</span>
            <strong>{data.totals.waitlisted}</strong>
          </p>
        </div>
      )}

      {loading && <LoadingState message="Loading attendee records" />}
      {!loading && error && (
        <div className="mt-6">
          <ErrorState message={error} onRetry={() => setReloadKey((key) => key + 1)} />
        </div>
      )}
      {!loading && !error && data && data.registrations.length === 0 && (
        <EmptyState
          title={search.trim() ? 'No matching attendees' : 'No registrations yet'}
          message={
            search.trim()
              ? 'Try another attendee name or ticket code.'
              : 'Attendee registrations will appear here.'
          }
        />
      )}
      {!loading && !error && data && data.registrations.length > 0 && (
        <div className="attendee-table-wrap mt-6">
          <table className="attendee-table">
            <caption className="sr-only">
              Attendee registrations for {event.title}
            </caption>
            <thead>
              <tr>
                <th scope="col">Attendee</th>
                <th scope="col">Contact</th>
                <th scope="col">Ticket code</th>
                <th scope="col">Registered</th>
                <th scope="col">Check-in</th>
              </tr>
            </thead>
            <tbody>
              {data.registrations.map((registration) => (
                <tr key={registration.id}>
                  <td>
                    <strong>{registration.fullName}</strong>
                    <span className="mobile-detail">{registration.mobile}</span>
                  </td>
                  <td>
                    <span>{registration.email}</span>
                    <span className="mobile-detail">{registration.mobile}</span>
                  </td>
                  <td className="code-text">{registration.ticketCode}</td>
                  <td>{formatDateTime(registration.registeredAt)}</td>
                  <td>
                    <span
                      className={`status-pill ${
                        registration.status === 'CHECKED_IN'
                          ? 'status-confirmed'
                          : registration.status === 'WAITLISTED'
                            ? 'status-full'
                            : registration.status === 'CANCELLED'
                              ? 'status-draft'
                              : 'status-pending'
                      }`}
                    >
                      {registration.status === 'CHECKED_IN'
                        ? 'Checked in'
                        : registration.status === 'WAITLISTED'
                          ? 'Waitlisted'
                          : registration.status === 'CANCELLED'
                            ? 'Cancelled'
                            : 'Not checked in'}
                    </span>
                    {registration.checkedInAt && (
                      <span className="mobile-detail">
                        {formatDateTime(registration.checkedInAt)}
                      </span>
                    )}
                    {registration.status === 'CHECKED_IN' &&
                      (confirmUndoCode === registration.ticketCode ? (
                        <div className="mt-2 flex flex-wrap items-center gap-2">
                          <button
                            className="button-secondary min-h-8 border-red px-2.5 py-1 text-xs text-red"
                            disabled={busyAction}
                            onClick={() => void handleUndoCheckIn(registration.ticketCode)}
                            type="button"
                          >
                            {busyAction ? 'Undoing' : 'Confirm undo'}
                          </button>
                          <button
                            className="text-link text-xs"
                            disabled={busyAction}
                            onClick={() => setConfirmUndoCode(null)}
                            type="button"
                          >
                            Cancel
                          </button>
                        </div>
                      ) : (
                        <button
                          className="text-link mt-2 inline-flex items-center gap-1 text-xs"
                          disabled={busyAction}
                          onClick={() => {
                            setConfirmCancelId(null)
                            setConfirmUndoCode(registration.ticketCode)
                          }}
                          type="button"
                        >
                          <Icon name="undo" size={13} />
                          Undo check-in
                        </button>
                      ))}
                    {(registration.status === 'CONFIRMED' ||
                      registration.status === 'WAITLISTED') &&
                      (confirmCancelId === registration.id ? (
                        <div className="mt-2 flex flex-wrap items-center gap-2">
                          <button
                            className="button-secondary min-h-8 border-red px-2.5 py-1 text-xs text-red"
                            disabled={busyAction}
                            onClick={() => void handleCancelRegistration(registration.id)}
                            type="button"
                          >
                            {busyAction ? 'Cancelling' : 'Confirm cancel'}
                          </button>
                          <button
                            className="text-link text-xs"
                            disabled={busyAction}
                            onClick={() => setConfirmCancelId(null)}
                            type="button"
                          >
                            Keep
                          </button>
                        </div>
                      ) : (
                        <button
                          className="text-link mt-2 inline-flex items-center gap-1 text-xs text-red"
                          disabled={busyAction}
                          onClick={() => {
                            setConfirmUndoCode(null)
                            setConfirmCancelId(registration.id)
                          }}
                          type="button"
                        >
                          <Icon name="close" size={13} />
                          Cancel
                        </button>
                      ))}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
