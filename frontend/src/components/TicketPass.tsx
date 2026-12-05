import { useRef, useState } from 'react'
import { QRCodeSVG } from 'qrcode.react'
import type { RegistrationStatus, Ticket } from '../api/types'
import { formatDateTime } from './DateTime'
import { Icon } from './Icons'

const STATUS_META: Record<
  RegistrationStatus,
  { heading: string; headingClass: string; pillLabel: string; pillClass: string; note: string }
> = {
  CONFIRMED: {
    heading: 'Registration confirmed',
    headingClass: 'text-green',
    pillLabel: 'Confirmed',
    pillClass: 'status-confirmed',
    note: 'Keep this code available. Staff can use the QR or ticket code to verify your registration at the event.',
  },
  CHECKED_IN: {
    heading: 'Checked in',
    headingClass: 'text-green',
    pillLabel: 'Checked in',
    pillClass: 'status-checked-in',
    note: 'You have already checked in for this event.',
  },
  WAITLISTED: {
    heading: 'Added to waitlist',
    headingClass: 'text-amber',
    pillLabel: 'Waitlisted',
    pillClass: 'status-full',
    note: 'This event is currently full. If a confirmed spot opens, the earliest waitlisted attendee is promoted automatically.',
  },
  CANCELLED: {
    heading: 'Registration cancelled',
    headingClass: 'text-muted',
    pillLabel: 'Cancelled',
    pillClass: 'status-draft',
    note: 'This registration has been cancelled and is no longer valid for check-in.',
  },
}

interface TicketPassProps {
  ticket: Ticket
  onCancel?: () => Promise<void>
  cancelling?: boolean
  cancelError?: string | null
}

export function TicketPass({
  ticket,
  onCancel,
  cancelling = false,
  cancelError = null,
}: TicketPassProps) {
  const qrRef = useRef<SVGSVGElement>(null)
  const [downloadError, setDownloadError] = useState<string | null>(null)
  const [confirmingCancel, setConfirmingCancel] = useState(false)
  const meta = STATUS_META[ticket.status] ?? STATUS_META.CONFIRMED
  const showQr = ticket.status === 'CONFIRMED' || ticket.status === 'CHECKED_IN'
  const waitlistPosition =
    ticket.status === 'WAITLISTED' &&
    typeof ticket.waitlistPosition === 'number' &&
    ticket.waitlistPosition > 0
      ? ticket.waitlistPosition
      : null
  const canCancel =
    Boolean(onCancel) && (ticket.status === 'CONFIRMED' || ticket.status === 'WAITLISTED')

  function downloadQr() {
    const source = qrRef.current
    if (!source) {
      setDownloadError('The QR code is not ready to download.')
      return
    }

    const svg = source.cloneNode(true)
    if (!(svg instanceof SVGSVGElement)) {
      setDownloadError('The QR code could not be prepared for download.')
      return
    }

    svg.setAttribute('xmlns', 'http://www.w3.org/2000/svg')
    const blob = new Blob([new XMLSerializer().serializeToString(svg)], {
      type: 'image/svg+xml;charset=utf-8',
    })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `${ticket.ticketCode}-qr.svg`
    link.click()
    URL.revokeObjectURL(url)
    setDownloadError(null)
  }

  return (
    <article className="ticket-panel">
      <div className="ticket-panel-main">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex items-start gap-3">
            <img
              alt=""
              aria-hidden="true"
              className="mt-0.5 h-9 w-auto shrink-0"
              src="/assets/branding/avante-ticket.svg"
            />
            <div>
              <p className={`text-sm font-semibold ${meta.headingClass}`}>{meta.heading}</p>
              <h2 className="mt-1 text-2xl font-semibold tracking-tight text-ink">
                {ticket.event.title}
              </h2>
            </div>
          </div>
          <span className={`status-pill ${meta.pillClass}`}>{meta.pillLabel}</span>
        </div>

        <dl className="mt-8 grid gap-5 sm:grid-cols-2">
          <div>
            <dt className="detail-label">Attendee</dt>
            <dd className="mt-1 font-medium text-ink">{ticket.attendee.fullName}</dd>
          </div>
          <div>
            <dt className="detail-label">Venue</dt>
            <dd className="mt-1 font-medium text-ink">{ticket.event.venue}</dd>
          </div>
          <div>
            <dt className="detail-label">Starts</dt>
            <dd className="mt-1 font-medium text-ink">
              {formatDateTime(ticket.event.startsAt)}
            </dd>
          </div>
          <div>
            <dt className="detail-label">Email</dt>
            <dd className="mt-1 break-all font-medium text-ink">{ticket.attendee.email}</dd>
          </div>
        </dl>

        <div className="ticket-code-block mt-8">
          <div>
            <p className="detail-label">Ticket code</p>
            <p className="code-text mt-1 text-xl font-bold text-ink">
              {ticket.ticketCode}
            </p>
          </div>
          <Icon name="ticket" className="text-blue" />
        </div>
        {waitlistPosition !== null && (
          <p className="mt-4 text-sm font-semibold text-amber" role="status">
            You are #{waitlistPosition} on the waitlist.
          </p>
        )}
        <p className="mt-5 max-w-xl text-sm leading-6 text-muted">{meta.note}</p>

        {canCancel && (
          <div className="mt-6 border-t border-line pt-5">
            {!confirmingCancel ? (
              <button
                className="button-secondary min-h-10"
                disabled={cancelling}
                onClick={() => setConfirmingCancel(true)}
                type="button"
              >
                Cancel registration
              </button>
            ) : (
              <div className="flex flex-wrap items-center gap-3">
                <span className="text-sm text-ink">
                  Cancel this registration? This cannot be undone.
                </span>
                <button
                  className="button-secondary min-h-10 border-red text-red"
                  disabled={cancelling}
                  onClick={() => {
                    void onCancel?.().finally(() => setConfirmingCancel(false))
                  }}
                  type="button"
                >
                  {cancelling ? 'Cancelling' : 'Confirm cancellation'}
                </button>
                <button
                  className="text-link text-sm"
                  disabled={cancelling}
                  onClick={() => setConfirmingCancel(false)}
                  type="button"
                >
                  Keep registration
                </button>
              </div>
            )}
            {cancelError && (
              <p className="mt-3 text-sm text-red" role="alert">
                {cancelError}
              </p>
            )}
          </div>
        )}
      </div>

      {showQr ? (
        <div className="ticket-panel-qr">
          <div className="ticket-qr-frame">
            <QRCodeSVG
              ref={qrRef}
              value={ticket.ticketCode}
              size={184}
              level="M"
              marginSize={2}
              title={`QR code for ticket ${ticket.ticketCode}`}
            />
          </div>
          <button className="button-secondary min-h-10" onClick={downloadQr}>
            <Icon name="download" size={16} />
            Save QR code
          </button>
          {downloadError && (
            <p className="max-w-52 text-center text-xs text-red" role="alert">
              {downloadError}
            </p>
          )}
        </div>
      ) : (
        <div className="ticket-panel-qr">
          <p className="max-w-52 text-center text-sm leading-6 text-muted">
            {ticket.status === 'WAITLISTED'
              ? 'A QR code is issued once your registration is confirmed.'
              : 'QR check-in is disabled for cancelled tickets.'}
          </p>
        </div>
      )}
    </article>
  )
}
