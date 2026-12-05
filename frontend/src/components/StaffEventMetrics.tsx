import type { StaffEvent } from '../api/types'

export function StaffEventMetrics({ event }: { event: StaffEvent }) {
  return (
    <dl className="metric-strip">
      <div className="metric">
        <dt>Capacity</dt>
        <dd>
          {event.registeredCount} / {event.capacity}
        </dd>
      </div>
      <div className="metric">
        <dt>Confirmed</dt>
        <dd>{event.confirmedCount}</dd>
      </div>
      <div className="metric">
        <dt>Checked in</dt>
        <dd>{event.checkedInCount}</dd>
      </div>
      <div className="metric">
        <dt>Waitlisted</dt>
        <dd>{event.waitlistedCount}</dd>
      </div>
      <div className="metric">
        <dt>Cancelled</dt>
        <dd>{event.cancelledCount}</dd>
      </div>
      {event.noShowCount !== null && (
        <div className="metric metric-warn">
          <dt>No-shows</dt>
          <dd>{event.noShowCount}</dd>
        </div>
      )}
    </dl>
  )
}
