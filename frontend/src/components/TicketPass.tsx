import { useRef, useState } from 'react'
import { QRCodeSVG } from 'qrcode.react'
import type { RegistrationStatus, Ticket } from '../api/types'
import { formatDateTime } from '../utils/DateTime'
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
  const [copiedQr, setCopiedQr] = useState(false)
  const [copiedCode, setCopiedCode] = useState(false)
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

  async function copyTicketCode() {
    try {
      await navigator.clipboard.writeText(ticket.ticketCode)
      setCopiedCode(true)
      window.setTimeout(() => setCopiedCode(false), 2000)
    } catch {
      setCopiedCode(false)
    }
  }

  function renderQrPngBlob(): Promise<Blob> {
    return new Promise((resolve, reject) => {
      const source = qrRef.current
      if (!source) {
        reject(new Error('The QR code is not ready.'))
        return
      }
      const svg = source.cloneNode(true)
      if (!(svg instanceof SVGSVGElement)) {
        reject(new Error('The QR code could not be prepared.'))
        return
      }
      svg.setAttribute('xmlns', 'http://www.w3.org/2000/svg')
      const svgBlob = new Blob([new XMLSerializer().serializeToString(svg)], {
        type: 'image/svg+xml;charset=utf-8',
      })
      const svgUrl = URL.createObjectURL(svgBlob)
      const image = new Image()
      image.onload = () => {
        const size = 512
        const canvas = document.createElement('canvas')
        canvas.width = size
        canvas.height = size
        const ctx = canvas.getContext('2d')
        if (!ctx) {
          URL.revokeObjectURL(svgUrl)
          reject(new Error('Canvas is unavailable.'))
          return
        }
        ctx.fillStyle = '#FFFFFF'
        ctx.fillRect(0, 0, size, size)
        ctx.drawImage(image, 0, 0, size, size)
        URL.revokeObjectURL(svgUrl)
        canvas.toBlob((pngBlob) => {
          if (!pngBlob) {
            reject(new Error('Could not encode QR image.'))
            return
          }
          resolve(pngBlob)
        }, 'image/png')
      }
      image.onerror = () => {
        URL.revokeObjectURL(svgUrl)
        reject(new Error('The QR code could not be rendered.'))
      }
      image.src = svgUrl
    })
  }

  async function downloadQr() {
    try {
      const pngBlob = await renderQrPngBlob()
      const url = URL.createObjectURL(pngBlob)
      const link = document.createElement('a')
      link.href = url
      link.download = `${ticket.ticketCode}-qr.png`
      link.click()
      URL.revokeObjectURL(url)
      setDownloadError(null)
    } catch (cause) {
      setDownloadError(
        cause instanceof Error ? cause.message : 'The QR code could not be downloaded.',
      )
    }
  }

  async function copyQr() {
    try {
      if (typeof ClipboardItem !== 'undefined' && navigator.clipboard?.write) {
        const pngBlob = await renderQrPngBlob()
        await navigator.clipboard.write([new ClipboardItem({ 'image/png': pngBlob })])
      } else if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(ticket.ticketCode)
      } else {
        throw new Error('Clipboard access is unavailable in this browser.')
      }
      setDownloadError(null)
      setCopiedQr(true)
      window.setTimeout(() => setCopiedQr(false), 2000)
    } catch (cause) {
      setDownloadError(
        cause instanceof Error ? cause.message : 'The QR code could not be copied.',
      )
    }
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
          <button
            aria-label="Copy ticket code"
            className="button-secondary button-sm shrink-0"
            onClick={() => void copyTicketCode()}
            type="button"
          >
            <Icon name="copy" size={15} />
            <span>{copiedCode ? 'Copied' : 'Copy'}</span>
          </button>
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
                className="button-secondary button-sm"
                disabled={cancelling}
                onClick={() => setConfirmingCancel(true)}
                type="button"
              >
                Cancel registration
              </button>
            ) : (
              <div className="space-y-3">
                <p className="text-sm font-medium text-ink">
                  Cancel this registration? This cannot be undone.
                </p>
                <div className="flex flex-wrap items-center gap-2.5">
                  <button
                    className="button-secondary button-sm"
                    disabled={cancelling}
                    onClick={() => setConfirmingCancel(false)}
                    type="button"
                  >
                    Keep registration
                  </button>
                  <button
                    className="button-danger button-sm"
                    disabled={cancelling}
                    onClick={() => {
                      void onCancel?.().finally(() => setConfirmingCancel(false))
                    }}
                    type="button"
                  >
                    {cancelling ? 'Cancelling' : 'Confirm cancellation'}
                  </button>
                </div>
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
          <div className="flex flex-wrap items-center justify-center gap-2">
            <button className="button-primary button-sm" onClick={() => void downloadQr()} type="button">
              <Icon name="download" size={16} />
              Save QR PNG
            </button>
            <button className="button-secondary button-sm" onClick={() => void copyQr()} type="button">
              <Icon name="copy" size={16} />
              {copiedQr ? 'Copied' : 'Copy QR'}
            </button>
          </div>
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
