import { useEffect, useState, type FormEvent } from 'react'
import {
  Link,
  Navigate,
  useLocation,
  useNavigate,
  useParams,
} from 'react-router-dom'
import { ApiError, api } from '../api/client'
import type { EventDetail, EventListItem, Ticket } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { formatDateTime } from '../components/DateTime'
import { FALLBACK_EVENT_COVER_SRC, getEventCoverAsset } from '../components/eventMedia'
import { Icon } from '../components/Icons'
import { EmptyState, ErrorState, LoadingState, Notice } from '../components/States'
import { TicketPass } from '../components/TicketPass'

function getErrorMessage(error: unknown, fallback: string) {
  return error instanceof Error ? error.message : fallback
}

function eventDateParts(value: string) {
  const parts = new Intl.DateTimeFormat('en-PH', {
    timeZone: 'Asia/Manila',
    month: 'short',
    day: 'numeric',
  }).formatToParts(new Date(value))
  const fields = Object.fromEntries(parts.map(({ type, value: part }) => [type, part]))
  return { month: fields.month ?? '', day: fields.day ?? '' }
}

function EventRow({ event }: { event: EventListItem }) {
  const date = eventDateParts(event.startsAt)
  const cover = getEventCoverAsset(event.title)
  const available = event.spotsLeft > 0
  const capacityPercent =
    event.capacity > 0
      ? Math.min(100, Math.max(0, (event.registeredCount / event.capacity) * 100))
      : 0

  return (
    <article className="event-row">
      <Link className="event-card-cover" to={`/events/${event.id}`}>
        <img
          alt={cover.alt}
          src={cover.src}
          onError={(imgEvent) => {
            if (!imgEvent.currentTarget.src.endsWith(FALLBACK_EVENT_COVER_SRC)) {
              imgEvent.currentTarget.src = FALLBACK_EVENT_COVER_SRC
            }
          }}
        />
      </Link>
      <div className="event-date-block" aria-label={formatDateTime(event.startsAt, false)}>
        <strong>{date.day}</strong>
        <span>{date.month}</span>
      </div>
      <div className="min-w-0">
        <h2 className="text-lg font-semibold leading-snug text-ink sm:text-xl">
          <Link className="hover:text-blue" to={`/events/${event.id}`}>
            {event.title}
          </Link>
        </h2>
        <div className="event-meta mt-2">
          <span className="event-meta-item">
            <Icon name="calendar" width={16} height={16} />
            {formatDateTime(event.startsAt)}
          </span>
          <span className="event-meta-item">
            <Icon name="pin" width={16} height={16} />
            {event.venue}
          </span>
        </div>
        <div className="mt-4 flex flex-wrap items-center gap-x-4 gap-y-2">
          <span className={`status-pill ${available ? 'status-available' : 'status-full'}`}>
            {available ? `${event.spotsLeft} spots left` : 'Registration full'}
          </span>
          <span className="text-xs text-muted">
            {event.registeredCount} of {event.capacity} registered
          </span>
        </div>
        <div
          className="capacity-track mt-2 max-w-sm"
          role="progressbar"
          aria-label="Event capacity"
          aria-valuemin={0}
          aria-valuemax={event.capacity}
          aria-valuenow={event.registeredCount}
        >
          <div className="capacity-fill" style={{ width: `${capacityPercent}%` }} />
        </div>
      </div>
      <Link className="button-secondary min-h-10 shrink-0 px-3.5 py-2" to={`/events/${event.id}`}>
        View event
        <Icon name="arrow-right" width={16} height={16} />
      </Link>
    </article>
  )
}

export function EventsPage() {
  const [reloadKey, setReloadKey] = useState(0)
  const [response, setResponse] = useState<{
    key: number
    events: EventListItem[]
    error: string | null
  } | null>(null)
  const currentResponse = response?.key === reloadKey ? response : null
  const events = currentResponse?.events ?? []
  const loading = currentResponse === null
  const error = currentResponse?.error ?? null

  useEffect(() => {
    let active = true
    api.events
      .list()
      .then((result) => {
        if (active) setResponse({ key: reloadKey, events: result, error: null })
      })
      .catch((cause: unknown) => {
        if (active) {
          setResponse({
            key: reloadKey,
            events: [],
            error: getErrorMessage(cause, 'Events could not be loaded.'),
          })
        }
      })
    return () => {
      active = false
    }
  }, [reloadKey])

  return (
    <main className="page-width flex-1 py-12 sm:py-16">
      <div className="mb-10 flex flex-wrap items-end justify-between gap-5">
        <div>
          <h1 className="page-title">Find an event</h1>
          <p className="page-copy mt-4">
            Browse upcoming events, check availability, and reserve your place.
          </p>
        </div>
        <Link className="text-link inline-flex items-center gap-2 text-sm" to="/tickets/lookup">
          <Icon name="ticket" width={17} height={17} />
          Retrieve an existing ticket
        </Link>
      </div>

      {loading && <LoadingState message="Loading upcoming events" />}
      {!loading && error && (
        <ErrorState message={error} onRetry={() => setReloadKey((key) => key + 1)} />
      )}
      {!loading && !error && events.length === 0 && (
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
      {!loading && !error && events.length > 0 && (
        <section aria-label="Upcoming events">
          <div className="flex items-center justify-between border-b border-line pb-3 text-sm text-muted">
            <span>{events.length} upcoming {events.length === 1 ? 'event' : 'events'}</span>
            <span className="hidden sm:inline">Times shown in Manila time</span>
          </div>
          <div>
            {events.map((event) => (
              <EventRow key={event.id} event={event} />
            ))}
          </div>
        </section>
      )}
    </main>
  )
}

function EventFacts({ event }: { event: EventDetail }) {
  const capacityPercent =
    event.capacity > 0
      ? Math.min(100, Math.max(0, (event.registeredCount / event.capacity) * 100))
      : 0

  return (
    <div className="mt-8 grid gap-6 border-y border-line py-6 sm:grid-cols-2">
      <div className="flex gap-3">
        <Icon name="calendar" className="mt-0.5 shrink-0 text-blue" />
        <div>
          <p className="detail-label">Date and time</p>
          <p className="mt-1 font-medium text-ink">{formatDateTime(event.startsAt)}</p>
          <p className="mt-1 text-sm text-muted">Until {formatDateTime(event.endsAt)}</p>
        </div>
      </div>
      <div className="flex gap-3">
        <Icon name="pin" className="mt-0.5 shrink-0 text-blue" />
        <div>
          <p className="detail-label">Venue</p>
          <p className="mt-1 font-medium text-ink">{event.venue}</p>
        </div>
      </div>
      <div className="sm:col-span-2">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p className="detail-label">Registration</p>
          <p className="text-sm text-muted">
            {event.registeredCount} of {event.capacity} places reserved
          </p>
        </div>
        <div
          className="capacity-track mt-2"
          role="progressbar"
          aria-label="Event capacity"
          aria-valuemin={0}
          aria-valuemax={event.capacity}
          aria-valuenow={event.registeredCount}
        >
          <div className="capacity-fill" style={{ width: `${capacityPercent}%` }} />
        </div>
        <p className="mt-2 text-sm text-muted">
          {event.spotsLeft > 0
            ? `${event.spotsLeft} places remaining`
            : 'Registration is full'}
        </p>
      </div>
    </div>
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
  const currentResponse =
    response?.eventId === eventId && response.key === reloadKey ? response : null
  const event = currentResponse?.event ?? null
  const loading = validEventId && currentResponse === null
  const error = currentResponse?.error ?? null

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
          setResponse({
            eventId,
            key: reloadKey,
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
  }, [eventId, reloadKey, validEventId])

  if (!validEventId) {
    return (
      <main className="page-width flex-1 py-10 sm:py-14">
        <Link className="back-link" to="/">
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
    <main className="page-width flex-1 py-10 sm:py-14">
      <Link className="back-link" to="/">
        <Icon name="arrow-left" width={17} height={17} />
        All events
      </Link>
      {loading && <LoadingState message="Loading event details" />}
      {!loading && error && (
        <div className="mt-8">
          <ErrorState message={error} onRetry={() => setReloadKey((key) => key + 1)} />
        </div>
      )}
      {!loading && !error && event && (() => {
        const cover = getEventCoverAsset(event.title)
        return (
          <article className="mx-auto mt-8 max-w-4xl rounded-2xl border border-line bg-white p-6 shadow-xs sm:p-8">
            <div className="event-detail-cover mb-6">
              <img
                alt={cover.alt}
                src={cover.src}
                onError={(imgEvent) => {
                  if (!imgEvent.currentTarget.src.endsWith(FALLBACK_EVENT_COVER_SRC)) {
                    imgEvent.currentTarget.src = FALLBACK_EVENT_COVER_SRC
                  }
                }}
              />
            </div>
            <div className="event-record-heading">
              <p className="code-text text-xs font-semibold text-blue">
                EVENT RECORD {String(event.id).padStart(4, '0')}
              </p>
              <h1 className="page-title mt-3">{event.title}</h1>
              {event.description && <p className="page-copy mt-4">{event.description}</p>}
            </div>
            <EventFacts event={event} />
            <ul className="mt-6 grid gap-2 text-sm text-muted sm:grid-cols-3">
              <li className="flex items-center gap-2">
                <Icon name="clock" className="shrink-0 text-blue" size={16} />
                Asia/Manila (UTC+8)
              </li>
              <li className="flex items-center gap-2">
                <Icon name="people" className="shrink-0 text-blue" size={16} />
                {event.capacity} total seats
              </li>
              <li className="flex items-center gap-2">
                <Icon name="qr-code" className="shrink-0 text-blue" size={16} />
                QR pass issued on confirmation
              </li>
            </ul>
            <div className="mt-8 flex flex-wrap items-center gap-4">
              {event.spotsLeft > 0 ? (
                <Link className="button-primary" to={`/events/${event.id}/register`}>
                  Register for this event
                </Link>
              ) : (
                <>
                  <span className="status-pill status-full">Registration full</span>
                  <Link className="button-secondary" to={`/events/${event.id}/register`}>
                    Join waitlist
                  </Link>
                </>
              )}
              <Link className="text-link text-sm" to="/tickets/lookup">
                Already registered? Retrieve your ticket
              </Link>
            </div>
          </article>
        )
      })()}
    </main>
  )
}

interface AttendeeForm {
  fullName: string
  email: string
  mobile: string
}

export function RegistrationPage() {
  const { eventId: eventIdParam } = useParams()
  const eventId = Number(eventIdParam)
  const navigate = useNavigate()
  const [eventResponse, setEventResponse] = useState<{
    eventId: number
    event: EventDetail | null
    error: string | null
  } | null>(null)
  const [form, setForm] = useState<AttendeeForm>({ fullName: '', email: '', mobile: '' })
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<keyof AttendeeForm, string>>>({})
  const [submitError, setSubmitError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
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
      const ticket =
        event && event.spotsLeft < 1
          ? await api.events.joinWaitlist(eventId, payload)
          : await api.events.register(eventId, payload)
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

  if (!validEventId) {
    return (
      <main className="page-width flex-1 py-12">
        <ErrorState message="This event could not be found." />
        <Link className="text-link mt-5 inline-block text-sm" to="/">
          Return to events
        </Link>
      </main>
    )
  }
  if (loadingEvent) {
    return (
      <main className="page-width flex-1 py-12">
        <LoadingState message="Loading event" />
      </main>
    )
  }
  if (eventError || !event) {
    return (
      <main className="page-width flex-1 py-12">
        <ErrorState message={eventError ?? 'This event could not be found.'} />
        <Link className="text-link mt-5 inline-block text-sm" to="/">
          Return to events
        </Link>
      </main>
    )
  }

  const isWaitlist = event.spotsLeft < 1

  return (
    <main className="page-width flex-1 py-10 sm:py-14">
      <Link className="back-link" to={`/events/${event.id}`}>
        <Icon name="arrow-left" width={17} height={17} />
        Event details
      </Link>
      <div className="mx-auto mt-8 grid max-w-5xl gap-10 lg:grid-cols-[minmax(0,1fr)_20rem] lg:gap-16">
        <section>
          <p className="code-text text-xs font-semibold text-blue">
            EVENT RECORD {String(event.id).padStart(4, '0')}
          </p>
          <h1 className="mt-3 text-3xl font-semibold tracking-tight text-ink sm:text-4xl">
            {isWaitlist ? `Join waitlist for ${event.title}` : `Register for ${event.title}`}
          </h1>
          <p className="page-copy mt-4">
            {isWaitlist
              ? 'This event is currently full. Submit your details to join the waitlist.'
              : `Enter your details to reserve one of the ${event.spotsLeft} remaining places.`}
          </p>

          <form className="mt-8 space-y-5" onSubmit={submitRegistration} noValidate>
            {submitError && <Notice tone="error">{submitError}</Notice>}
            <div>
              <label className="field-label" htmlFor="full-name">
                Full name
              </label>
              <input
                autoComplete="name"
                className="field-control"
                id="full-name"
                maxLength={150}
                onChange={(eventObject) => updateField('fullName', eventObject.target.value)}
                required
                value={form.fullName}
              />
              {fieldErrors.fullName && (
                <p className="mt-1.5 text-sm text-red">{fieldErrors.fullName}</p>
              )}
            </div>
            <div>
              <label className="field-label" htmlFor="email">
                Email address
              </label>
              <input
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
                <p className="mt-1.5 text-sm text-red">{fieldErrors.email}</p>
              )}
            </div>
            <div>
              <label className="field-label" htmlFor="mobile">
                Philippine mobile number
              </label>
              <input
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
                <p className="mt-1.5 text-sm text-red">{fieldErrors.mobile}</p>
              )}
            </div>
            <button className="button-primary w-full sm:w-auto" disabled={submitting}>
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
    <main className="page-width flex-1 py-10 sm:py-14">
      <Link className="back-link" to="/">
        <Icon name="arrow-left" width={17} height={17} />
        Find events
      </Link>
      <section className="mx-auto mt-8 max-w-xl">
        <span className="ticket-heading-mark" aria-hidden="true">
          <Icon name="ticket" />
        </span>
        <h1 className="mt-5 text-3xl font-semibold tracking-tight text-ink sm:text-4xl">
          Retrieve your ticket
        </h1>
        <p className="page-copy mt-3">
          Enter the ticket code and the same email address or mobile number used to register.
        </p>

        <form className="mt-8 space-y-5" onSubmit={lookupTicket} noValidate>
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
              placeholder="For example, CDM-7K3P9Q"
              required
              value={ticketCode}
            />
          </div>
          <div>
            <label className="field-label" htmlFor="contact-method">
              Verify with
            </label>
            <select
              className="field-control"
              id="contact-method"
              onChange={(eventObject) => {
                setContactMethod(eventObject.target.value as 'email' | 'mobile')
                setContact('')
              }}
              value={contactMethod}
            >
              <option value="email">Email address</option>
              <option value="mobile">Mobile number</option>
            </select>
          </div>
          <div>
            <label className="field-label" htmlFor="contact-detail">
              {contactMethod === 'email' ? 'Email address' : 'Philippine mobile number'}
            </label>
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
          <button className="button-primary w-full" disabled={submitting}>
            {submitting ? 'Looking up ticket' : 'Find my ticket'}
          </button>
          <p className="text-xs leading-5 text-muted">
            For your privacy, the same message appears when ticket details do not match.
          </p>
        </form>
      </section>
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
    <main className="page-width flex-1 py-10 sm:py-14">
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
        <Link className="text-link mt-6 inline-flex items-center gap-2 text-sm" to="/">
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
    <main className="page-width flex flex-1 items-start justify-center py-12 sm:py-16">
      <section className="login-panel w-full max-w-md">
        <img
          alt="avante — Events move forward."
          className="h-11 w-auto"
          src="/assets/branding/avante-logo.svg"
        />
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
            <input
              autoComplete="current-password"
              className="field-control"
              id="password"
              onChange={(eventObject) => setPassword(eventObject.target.value)}
              required
              type="password"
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
    <main className="page-width flex flex-1 flex-col items-center justify-center py-16 text-center">
      <p className="code-text text-sm font-semibold text-blue">404</p>
      <h1 className="mt-3 text-3xl font-semibold text-ink">Page not found</h1>
      <p className="mt-3 max-w-md text-sm leading-6 text-muted">
        This page may have moved, or the address may be incorrect.
      </p>
      <Link className="button-primary mt-6" to={isStaff ? '/staff' : '/'}>
        {isStaff ? 'Return to staff events' : 'Browse events'}
      </Link>
    </main>
  )
}
