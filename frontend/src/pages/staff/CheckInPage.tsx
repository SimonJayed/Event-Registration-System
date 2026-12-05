import { useCallback, useRef, useState, type FormEvent } from 'react'
import { Link, useOutletContext } from 'react-router-dom'
import { api } from '../../api/client'
import type { CheckInResult } from '../../api/types'
import { Icon } from '../../components/Icons'
import { QrScanner } from '../../components/QrScanner'
import { Notice } from '../../components/States'
import { formatDateTime, isEventDay } from '../../utils/DateTime'
import { messageFrom } from '../../utils/staffHelpers'
import { type StaffEventOutlet } from './staffShared'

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
      <div className="check-in-main staff-surface-card">
        <h2 className="text-xl font-semibold text-ink">Check in a ticket</h2>
        <p className="mt-2 max-w-xl text-sm leading-6 text-muted">
          Enter the code printed on the attendee&apos;s ticket. The server verifies the
          event and registration before recording check-in.
        </p>

        {!eventIsToday && (
          <div className="mt-5 flex items-center gap-2.5 rounded-xl border border-line bg-surface px-4 py-3 text-sm text-ink">
            <Icon name="calendar" className="shrink-0 text-muted" size={16} />
            <span>Check-in is available on the event&apos;s calendar date in Cebu Time (UTC+8).</span>
          </div>
        )}

        <form className="mt-7" onSubmit={submitCheckIn}>
          <label className="field-label" htmlFor="check-in-ticket-code">
            Ticket code
          </label>
          <div className="flex flex-col gap-3 sm:flex-row">
            <input
              aria-describedby={error ? 'check-in-error' : undefined}
              aria-invalid={Boolean(error)}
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
          {error && <p className="field-error" id="check-in-error" role="alert">{error}</p>}
        </form>

        {result && (
          <div className="check-in-result mt-6">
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
          disabledReason={
            !eventIsToday
              ? "Camera scanner is disabled because check-in is only open on the event's calendar date in Cebu Time (UTC+8)."
              : undefined
          }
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
            <Icon name="clock" className="mt-1 shrink-0 text-blue-primary" width={16} height={16} />
            Check-in follows the event date in Cebu Time (UTC+8).
          </li>
          <li className="flex gap-2">
            <Icon name="people" className="mt-1 shrink-0 text-blue-primary" width={16} height={16} />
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
