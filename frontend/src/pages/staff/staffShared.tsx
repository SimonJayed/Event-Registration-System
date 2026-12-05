import { Link } from 'react-router-dom'
import type { StaffEvent } from '../../api/types'
import { Icon } from '../../components/Icons'
import { StaffEventMetrics } from '../../components/StaffEventMetrics'
import { Notice } from '../../components/States'
import { formatDateTime, getEventLifecycle } from '../../utils/DateTime'
import { canReopenEvent } from '../../utils/staffHelpers'

export interface StaffEventOutlet {
  event: StaffEvent
  refresh: () => Promise<boolean>
}

export function EventStatusBadge({ event }: { event: StaffEvent }) {
  const lifecycle = getEventLifecycle(event)
  const badgeMeta =
    lifecycle === 'DRAFT'
      ? { className: 'status-draft', label: 'Draft' }
      : lifecycle === 'CLOSED'
        ? { className: 'status-danger', label: 'Closed' }
        : lifecycle === 'ONGOING'
          ? { className: 'status-available', label: 'Ongoing' }
          : lifecycle === 'ENDED'
            ? { className: 'status-neutral', label: 'Ended' }
            : { className: 'status-confirmed', label: 'Published' }
  return <span className={`status-pill ${badgeMeta.className}`}>{badgeMeta.label}</span>
}

export interface StaffEventHeaderProps {
  event: StaffEvent
  isOrganizer: boolean
  isEditingRoute?: boolean
  confirmClose: boolean
  confirmReopen?: boolean
  busyAction: boolean
  actionSuccess: string | null
  actionError: string | null
  onEditClick?: () => void
  onRequestClose: () => void
  onCancelClose: () => void
  onConfirmClose: () => void
  onRequestReopen?: () => void
  onCancelReopen?: () => void
  onConfirmReopen?: () => void
}

export function StaffEventHeader({
  event,
  isOrganizer,
  isEditingRoute = false,
  confirmClose,
  confirmReopen = false,
  busyAction,
  actionSuccess,
  actionError,
  onEditClick,
  onRequestClose,
  onCancelClose,
  onConfirmClose,
  onRequestReopen,
  onCancelReopen,
  onConfirmReopen,
}: StaffEventHeaderProps) {
  return (
    <div className="mt-5 space-y-5">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-start">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
            <h1 className="staff-page-title">{event.title}</h1>
            <EventStatusBadge event={event} />
          </div>
          <div className="event-meta mt-2">
            <span className="event-meta-item">
              <Icon name="calendar" width={16} height={16} />
              {formatDateTime(event.startsAt)}
            </span>
            <span className="event-meta-item">
              <Icon name="pin" width={16} height={16} />
              {event.venue}
            </span>
          </div>
        </div>
        {isOrganizer && (
          <div className="staff-event-actions shrink-0">
            {event.status !== 'CLOSED' && !isEditingRoute && (
              onEditClick ? (
                <button
                  aria-label="Edit event"
                  className="button-secondary button-sm"
                  disabled={busyAction}
                  onClick={onEditClick}
                  type="button"
                >
                  <Icon name="pencil" size={15} />
                  Edit
                </button>
              ) : (
                <Link
                  aria-label="Edit event"
                  className="button-secondary button-sm"
                  to={`/staff/events/${event.id}/edit`}
                >
                  <Icon name="pencil" size={15} />
                  Edit
                </Link>
              )
            )}
            {event.status === 'PUBLISHED' && !confirmClose && (
              <button
                aria-label="Close event"
                className="button-danger button-sm"
                disabled={busyAction}
                onClick={onRequestClose}
                type="button"
              >
                <Icon name="close" size={15} />
                Close
              </button>
            )}
            {event.status === 'PUBLISHED' && confirmClose && (
              <div className="flex flex-wrap items-center gap-2">
                <button
                  className="button-danger button-sm"
                  disabled={busyAction}
                  onClick={onConfirmClose}
                  type="button"
                >
                  {busyAction ? 'Closing' : 'Confirm close'}
                </button>
                <button
                  className="button-secondary button-sm"
                  disabled={busyAction}
                  onClick={onCancelClose}
                  type="button"
                >
                  Keep open
                </button>
              </div>
            )}
            {canReopenEvent(event) && !confirmReopen && onRequestReopen && (
              <button
                aria-label="Reopen event"
                className="button-secondary button-sm"
                disabled={busyAction}
                onClick={onRequestReopen}
                type="button"
              >
                <Icon name="undo" size={15} />
                Reopen
              </button>
            )}
            {canReopenEvent(event) && confirmReopen && onConfirmReopen && onCancelReopen && (
              <div className="flex flex-wrap items-center gap-2">
                <button
                  className="button-primary button-sm"
                  disabled={busyAction}
                  onClick={onConfirmReopen}
                  type="button"
                >
                  {busyAction ? 'Reopening' : 'Confirm reopen'}
                </button>
                <button
                  className="button-secondary button-sm"
                  disabled={busyAction}
                  onClick={onCancelReopen}
                  type="button"
                >
                  Keep closed
                </button>
              </div>
            )}
          </div>
        )}
      </div>
      {actionSuccess && <Notice tone="success">{actionSuccess}</Notice>}
      {actionError && <Notice tone="error">{actionError}</Notice>}
      <StaffEventMetrics event={event} />
    </div>
  )
}
