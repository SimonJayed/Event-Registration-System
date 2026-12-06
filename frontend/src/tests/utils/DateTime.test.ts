import { describe, expect, it } from 'vitest'
import {
  formatDateOnly,
  formatDateTime,
  formatTimeRange,
  getEventLifecycle,
  groupPublicEvents,
  groupStaffEvents,
  isEventDay,
  manilaInputToOffsetIso,
  toManilaInputValue,
} from '../../utils/DateTime'

describe('Cebu local-time (Asia/Manila) formatting and form conversion', () => {
  it('formats UTC and +08:00 instants consistently as Cebu local time', () => {
    expect(formatDateOnly('2026-12-20T10:00:00Z')).toBe('December 20, 2026')
    expect(formatTimeRange('2026-12-20T10:00:00Z', '2026-12-20T13:00:00Z')).toBe(
      '6:00 PM to 9:00 PM',
    )

    expect(formatDateOnly('2026-12-14T02:00:00Z')).toBe('December 14, 2026')
    expect(formatTimeRange('2026-12-14T02:00:00Z', '2026-12-14T10:00:00Z')).toBe(
      '10:00 AM to 6:00 PM',
    )

    expect(formatDateOnly('2026-12-27T21:30:00Z')).toBe('December 28, 2026')
    expect(formatTimeRange('2026-12-27T21:30:00Z', '2026-12-28T00:00:00Z')).toBe(
      '5:30 AM to 8:00 AM',
    )

    expect(formatDateTime('2026-12-20T10:00:00Z')).toBe(
      formatDateTime('2026-12-20T18:00:00+08:00'),
    )
  })

  it('round-trips event form inputs in Cebu local time without UTC shift', () => {
    expect(toManilaInputValue('2026-12-20T10:00:00Z')).toBe('2026-12-20T18:00')
    expect(toManilaInputValue('2026-12-27T21:30:00Z')).toBe('2026-12-28T05:30')
    expect(manilaInputToOffsetIso('2026-12-20T18:00')).toBe('2026-12-20T18:00:00+08:00')
  })

  it('determines event day using Asia/Manila calendar date', () => {
    expect(isEventDay('2026-12-28T05:30:00+08:00', new Date('2026-12-27T16:30:00Z'))).toBe(true)
    expect(isEventDay('2026-12-28T05:30:00+08:00', new Date('2026-12-27T15:59:59Z'))).toBe(false)
  })

  it('derives lifecycle and groups public and staff events by Cebu local date', () => {
    const now = new Date('2026-12-14T12:00:00+08:00')
    const events = [
      {
        id: 1,
        status: 'PUBLISHED' as const,
        startsAt: '2026-12-14T10:00:00+08:00',
        endsAt: '2026-12-14T18:00:00+08:00',
      },
      {
        id: 2,
        status: 'PUBLISHED' as const,
        startsAt: '2026-12-14T19:00:00+08:00',
        endsAt: '2026-12-14T21:00:00+08:00',
      },
      {
        id: 3,
        status: 'PUBLISHED' as const,
        startsAt: '2026-12-18T18:00:00+08:00',
        endsAt: '2026-12-18T20:00:00+08:00',
      },
      {
        id: 4,
        status: 'PUBLISHED' as const,
        startsAt: '2026-12-28T05:30:00+08:00',
        endsAt: '2026-12-28T08:00:00+08:00',
      },
      {
        id: 5,
        status: 'PUBLISHED' as const,
        startsAt: '2026-12-01T09:00:00+08:00',
        endsAt: '2026-12-01T12:00:00+08:00',
      },
      {
        id: 6,
        status: 'DRAFT' as const,
        startsAt: '2026-12-20T18:00:00+08:00',
        endsAt: '2026-12-20T21:00:00+08:00',
      },
      {
        id: 7,
        status: 'CLOSED' as const,
        startsAt: '2026-12-22T16:00:00+08:00',
        endsAt: '2026-12-22T21:00:00+08:00',
      },
    ]

    expect(getEventLifecycle(events[0], now)).toBe('ONGOING')
    expect(getEventLifecycle(events[1], now)).toBe('UPCOMING')
    expect(getEventLifecycle(events[4], now)).toBe('ENDED')
    expect(getEventLifecycle(events[5], now)).toBe('DRAFT')
    expect(getEventLifecycle(events[6], now)).toBe('CLOSED')

    const publicSections = groupPublicEvents(events, now)
    expect(publicSections.map((s) => s.title)).toEqual([
      'Ongoing',
      'Today',
      'This week',
      'Later',
      'Past events',
    ])
    expect(publicSections.find((s) => s.id === 'later')?.events.map((e) => e.id)).toEqual([7, 4])

    const pastClosed = {
      id: 8,
      status: 'CLOSED' as const,
      startsAt: '2026-12-01T09:00:00+08:00',
      endsAt: '2026-12-01T12:00:00+08:00',
    }
    expect(getEventLifecycle(pastClosed, now)).toBe('ENDED')
    expect(groupPublicEvents([pastClosed], now).map((s) => s.title)).toEqual(['Past events'])

    const staffSections = groupStaffEvents(events, now)
    expect(staffSections.map((s) => s.title)).toEqual([
      'Draft',
      'Ongoing',
      'Upcoming',
      'Closed',
      'Ended',
    ])
  })
})
