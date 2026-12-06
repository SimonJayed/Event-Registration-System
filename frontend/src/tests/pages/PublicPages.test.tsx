import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import type { EventDetail } from '../../api/types'
import { AuthContext, type AuthContextValue } from '../../auth/AuthContext'
import { PublicLayout } from '../../components/Layouts'
import { EventRegistrationCard, LandingPage, StaffLoginPage, TicketLookupPage } from '../../pages/PublicPages'

const unauthenticatedAuth: AuthContextValue = {
  staff: null,
  status: 'anonymous',
  ensureSession: async () => {},
  signIn: async () => {},
  signOut: async () => {},
}

describe('Public landing and branding placement', () => {
  it('renders the tagline, Explore events CTA, and How it works band on LandingPage', () => {
    const html = renderToStaticMarkup(
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>,
    )

    expect(html).toContain('Events move forward.')
    expect(html).toContain('Your next event')
    expect(html).toContain('starts here.')
    expect(html).toContain(
      'Discover events, register with ease, and keep your tickets in one place.',
    )
    expect(html).toContain('Explore events')
    expect(html).toContain('href="/events"')
    expect(html).toContain('How it works')
    expect(html).toContain('Upcoming events')
  })

  it('renders TicketLookupPage inside a centered card with Email/Mobile toggle', () => {
    const html = renderToStaticMarkup(
      <MemoryRouter>
        <TicketLookupPage />
      </MemoryRouter>,
    )

    expect(html).toContain('Retrieve your ticket')
    expect(html).toContain('Email address')
    expect(html).toContain('Use mobile number instead')
    expect(html).toContain('Find my ticket')
  })

  it('uses BrandMark (ticket icon + avante wordmark) in PublicLayout and StaffLoginPage', () => {
    const html = renderToStaticMarkup(
      <MemoryRouter>
        <AuthContext.Provider value={unauthenticatedAuth}>
          <PublicLayout />
          <StaffLoginPage />
        </AuthContext.Provider>
      </MemoryRouter>,
    )

    expect(html).toContain('href="#main-content"')
    expect(html).toContain('/assets/branding/avante-ticket.svg')
    expect(html).toContain('avante')
    expect(html).not.toContain('/assets/branding/avante-logo.svg')
    expect(html).toContain('aria-controls="public-mobile-nav"')
    expect(html).toContain('aria-expanded="false"')
    expect(html).toContain('aria-label="Open navigation menu"')
    expect(html).toContain('Find events')
    expect(html).toContain('Retrieve ticket')
    expect(html).toContain('Staff sign in')
  })

  it('renders Open and Full states on EventRegistrationCard with navy CTA and lookup link', () => {
    const baseEvent: EventDetail = {
      id: 1,
      title: 'Cebu Dev Meetup 2026',
      description: 'Community meetup',
      venue: 'Ayala Center Cebu',
      startsAt: '2026-12-12T10:30:00+08:00',
      endsAt: '2026-12-12T13:00:00+08:00',
      capacity: 30,
      registeredCount: 18,
      spotsLeft: 12,
      status: 'PUBLISHED',
    }

    const openHtml = renderToStaticMarkup(
      <MemoryRouter>
        <EventRegistrationCard event={baseEvent} />
      </MemoryRouter>,
    )
    expect(openHtml).toContain('Open')
    expect(openHtml).toContain('12 of 30 spots left')
    expect(openHtml).toContain('Register now')
    expect(openHtml).toContain('button-primary')
    expect(openHtml).toContain('lg:sticky')
    expect(openHtml).toContain('Already registered? Retrieve your ticket')

    const fullHtml = renderToStaticMarkup(
      <MemoryRouter>
        <EventRegistrationCard
          event={{ ...baseEvent, registeredCount: 30, spotsLeft: 0 }}
        />
      </MemoryRouter>,
    )
    expect(fullHtml).toContain('Full')
    expect(fullHtml).toContain('30 of 30 spots reserved')
    expect(fullHtml).toContain('Join waitlist')

    const ongoingHtml = renderToStaticMarkup(
      <MemoryRouter>
        <EventRegistrationCard
          event={{
            ...baseEvent,
            startsAt: '2020-01-01T10:00:00+08:00',
            endsAt: '2099-01-01T10:00:00+08:00',
          }}
        />
      </MemoryRouter>,
    )
    expect(ongoingHtml).toContain('Ongoing')
    expect(ongoingHtml).toContain('currently ongoing')
    expect(ongoingHtml).not.toContain('Register now')
    expect(ongoingHtml).not.toContain('Join waitlist')

    const endedHtml = renderToStaticMarkup(
      <MemoryRouter>
        <EventRegistrationCard
          event={{
            ...baseEvent,
            startsAt: '2020-01-01T10:00:00+08:00',
            endsAt: '2020-01-01T12:00:00+08:00',
          }}
        />
      </MemoryRouter>,
    )
    expect(endedHtml).toContain('Ended')
    expect(endedHtml).toContain('has ended')
    expect(endedHtml).not.toContain('Register now')
  })
})
