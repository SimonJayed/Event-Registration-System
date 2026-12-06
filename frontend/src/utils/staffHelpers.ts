import { api } from '../api/client'
import type { StaffEvent, StaffRegistration } from '../api/types'
import { formatCsvDateTime, getEventLifecycle } from './DateTime'

export function messageFrom(error: unknown, fallback: string) {
  return error instanceof Error ? error.message : fallback
}

export async function getStaffEvent(eventId: number) {
  const events = await api.staff.events()
  return events.find((item) => item.id === eventId) ?? null
}

export function canReopenEvent(event: StaffEvent): boolean {
  return (
    event.status === 'CLOSED' &&
    getEventLifecycle({
      status: 'PUBLISHED',
      startsAt: event.startsAt,
      endsAt: event.endsAt,
    }) !== 'ENDED'
  )
}

function csvCell(value: string): string {
  const sanitized = /^[=+\-@\t\r]/.test(value) ? `'${value}` : value
  if (/[",\n\r]/.test(sanitized)) {
    return `"${sanitized.replaceAll('"', '""')}"`
  }
  return sanitized
}

function csvTextCell(value: string): string {
  if (!value) return ''
  const safe = value.replaceAll('"', '').replaceAll(/[\r\n]/g, '')
  return `"=""${safe}"""`
}

export function downloadSelectedRegistrationsCsv(
  eventId: number,
  rows: readonly StaffRegistration[],
) {
  const header = [
    'Attendee',
    'Email',
    'Mobile',
    'Ticket Code',
    'Status',
    'Registered At',
    'Checked In At',
  ]
  const lines = [
    header.join(','),
    ...rows.map((row) =>
      [
        csvCell(row.fullName),
        csvCell(row.email),
        csvTextCell(row.mobile),
        csvCell(row.ticketCode),
        csvCell(row.status),
        csvCell(formatCsvDateTime(row.registeredAt)),
        csvCell(row.checkedInAt ? formatCsvDateTime(row.checkedInAt) : ''),
      ].join(','),
    ),
  ]
  const blob = new Blob([lines.join('\n')], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `event-${eventId}-selected-attendees.csv`
  link.click()
  URL.revokeObjectURL(url)
}
