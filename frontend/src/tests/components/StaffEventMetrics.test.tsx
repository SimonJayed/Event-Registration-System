import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import type { StaffEvent } from '../../api/types'
import { StaffEventMetrics } from '../../components/StaffEventMetrics'

function makeStaffEvent(overrides: Partial<StaffEvent> = {}): StaffEvent {
  return {
    id: 1,
    title: 'Cebu Dev Meetup 2026',
    description: 'Community meetup',
    venue: 'Ayala Center Cebu, Function Room 2',
    startsAt: '2026-12-05T18:00:00+08:00',
    endsAt: '2026-12-06T18:00:00+08:00',
    capacity: 30,
    registeredCount: 12,
    checkedInCount: 5,
    confirmedCount: 7,
    waitlistedCount: 3,
    cancelledCount: 2,
    noShowCount: null,
    status: 'PUBLISHED',
    ...overrides,
  }
}

describe('StaffEventMetrics', () => {
  it('renders capacity usage and separate status counts while hiding no-shows before start', () => {
    const html = renderToStaticMarkup(<StaffEventMetrics event={makeStaffEvent()} />)
    expect(html).toContain('12 / 30')
    expect(html).toContain('Confirmed')
    expect(html).toContain('>7<')
    expect(html).toContain('Checked in')
    expect(html).toContain('>5<')
    expect(html).toContain('Waitlisted')
    expect(html).toContain('>3<')
    expect(html).toContain('Cancelled')
    expect(html).toContain('>2<')
    expect(html).not.toContain('No-shows')
  })

  it('displays no-shows once the event has started', () => {
    const html = renderToStaticMarkup(
      <StaffEventMetrics event={makeStaffEvent({ noShowCount: 7 })} />,
    )
    expect(html).toContain('No-shows')
    expect(html).toContain('>7<')
  })
})
