import type { StaffEvent } from '../api/types'

export function StaffEventMetrics({ event }: { event: StaffEvent }) {
  return (
    <dl className="mt-3 flex flex-wrap gap-x-5 gap-y-2 text-xs text-muted">
      <div>
        <dt className="inline">Capacity </dt>
        <dd className="inline font-semibold text-ink">
          {event.registeredCount} / {event.capacity}
        </dd>
      </div>
      <div>
        <dt className="inline">Confirmed </dt>
        <dd className="inline font-semibold text-ink">{event.confirmedCount}</dd>
      </div>
      <div>
        <dt className="inline">Checked in </dt>
        <dd className="inline font-semibold text-ink">{event.checkedInCount}</dd>
      </div>
      <div>
        <dt className="inline">Waitlisted </dt>
        <dd className="inline font-semibold text-ink">{event.waitlistedCount}</dd>
      </div>
      <div>
        <dt className="inline">Cancelled </dt>
        <dd className="inline font-semibold text-ink">{event.cancelledCount}</dd>
      </div>
      {event.noShowCount !== null && (
        <div>
          <dt className="inline">No-shows </dt>
          <dd className="inline font-semibold text-amber">{event.noShowCount}</dd>
        </div>
      )}
    </dl>
  )
}
