import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import type { Ticket } from '../../api/types'
import { TicketPass } from '../../components/TicketPass'

function makeTicket(overrides: Partial<Ticket> = {}): Ticket {
  return {
    ticketCode: 'ERS-TEST1234',
    status: 'CONFIRMED',
    waitlistPosition: null,
    attendee: {
      fullName: 'Andrea Santos',
      email: 'andrea@example.test',
      mobile: '09171234567',
    },
    event: {
      title: 'Cebu Dev Meetup 2026',
      venue: 'Ayala Center Cebu, Function Room 2',
      startsAt: '2026-12-05T18:00:00+08:00',
      endsAt: '2026-12-06T18:00:00+08:00',
    },
    ...overrides,
  }
}

describe('TicketPass waitlist position display', () => {
  it('shows waitlist position and omits QR code for WAITLISTED tickets', () => {
    const html = renderToStaticMarkup(
      <TicketPass ticket={makeTicket({ status: 'WAITLISTED', waitlistPosition: 2 })} />,
    )
    expect(html).toContain('You are #2 on the waitlist.')
    expect(html).not.toContain('ticket-qr-frame')
  })

  it('hides waitlist position and renders QR code for CONFIRMED and CHECKED_IN tickets', () => {
    const confirmedHtml = renderToStaticMarkup(
      <TicketPass ticket={makeTicket({ status: 'CONFIRMED', waitlistPosition: 1 })} />,
    )
    expect(confirmedHtml).not.toContain('on the waitlist.')
    expect(confirmedHtml).toContain('ticket-qr-frame')

    const checkedInHtml = renderToStaticMarkup(
      <TicketPass ticket={makeTicket({ status: 'CHECKED_IN', waitlistPosition: null })} />,
    )
    expect(checkedInHtml).not.toContain('on the waitlist.')
    expect(checkedInHtml).toContain('ticket-qr-frame')
  })

  it('hides waitlist position and QR code for CANCELLED tickets', () => {
    const html = renderToStaticMarkup(
      <TicketPass ticket={makeTicket({ status: 'CANCELLED', waitlistPosition: 3 })} />,
    )
    expect(html).not.toContain('on the waitlist.')
    expect(html).not.toContain('ticket-qr-frame')
  })
})
