import { useRef, useState } from 'react'
import { QRCodeSVG } from 'qrcode.react'
import type { Ticket } from '../api/types'
import { formatDateTime } from './DateTime'
import { Icon } from './Icons'

export function TicketPass({ ticket }: { ticket: Ticket }) {
  const qrRef = useRef<SVGSVGElement>(null)
  const [downloadError, setDownloadError] = useState<string | null>(null)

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
          <div>
            <p className="text-sm font-semibold text-green">Registration confirmed</p>
            <h2 className="mt-2 text-2xl font-semibold tracking-tight text-ink">
              {ticket.event.title}
            </h2>
          </div>
          <span className="status-pill status-confirmed">Confirmed</span>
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
        <p className="mt-5 max-w-xl text-sm leading-6 text-muted">
          Keep this code available. Staff can use the QR or ticket code to verify your
          registration at the event.
        </p>
      </div>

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
          Save QR code
        </button>
        {downloadError && (
          <p className="max-w-52 text-center text-xs text-red" role="alert">
            {downloadError}
          </p>
        )}
      </div>
    </article>
  )
}
