import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../../api/client'
import type { PageResponse, StaffEvent, StaffEventInput } from '../../api/types'
import { useAuth } from '../../auth/useAuth'
import { Icon } from '../../components/Icons'
import { KebabMenu, type KebabMenuItem } from '../../components/KebabMenu'
import { Modal } from '../../components/Modal'
import { PaginationBar } from '../../components/PaginationBar'
import { StaffEventForm } from '../../components/StaffEventForm'
import { StaffEventMetrics } from '../../components/StaffEventMetrics'
import {
  EmptyState,
  ErrorState,
  Notice,
  SkeletonList,
} from '../../components/States'
import { formatDateTime } from '../../utils/DateTime'
import { canReopenEvent, messageFrom } from '../../utils/staffHelpers'
import { EventStatusBadge } from './staffShared'

type BulkEventAction = 'PUBLISH' | 'CLOSE' | 'REOPEN'

type StaffEventFilter = 'ALL' | StaffEvent['status'] | 'ONGOING' | 'ENDED'

export function StaffDashboardPage() {
  const { staff } = useAuth()
  const isOrganizer = staff?.role === 'ORGANIZER'
  const [reloadKey, setReloadKey] = useState(0)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<StaffEventFilter>('ALL')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [response, setResponse] = useState<{
    key: string
    data: PageResponse<StaffEvent> | null
    error: string | null
  } | null>(null)
  const [creating, setCreating] = useState(false)
  const [editingEvent, setEditingEvent] = useState<StaffEvent | null>(null)
  const [confirmCloseId, setConfirmCloseId] = useState<number | null>(null)
  const [confirmReopenId, setConfirmReopenId] = useState<number | null>(null)
  const [selectedIds, setSelectedIds] = useState<number[]>([])
  const [bulkConfirm, setBulkConfirm] = useState<BulkEventAction | null>(null)
  const [busyEventId, setBusyEventId] = useState<number | null>(null)
  const [busyBulk, setBusyBulk] = useState(false)
  const [actionSuccess, setActionSuccess] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)

  const requestKey = `${reloadKey}:${page}:${pageSize}:${search.trim()}:${statusFilter}`
  const currentResponse = response?.key === requestKey ? response : null
  const pageData = currentResponse?.data ?? null
  const events = pageData?.items ?? []
  const loading = currentResponse === null
  const error = currentResponse?.error ?? null
  const hasEventFilter = statusFilter !== 'ALL' || Boolean(search.trim())

  useEffect(() => {
    let active = true
    const isLifecycleFilter = statusFilter === 'ONGOING' || statusFilter === 'ENDED'
    const timer = window.setTimeout(() => {
      api.staff
        .eventsPaged({
          page,
          size: pageSize,
          search: search.trim(),
          status: isLifecycleFilter ? 'ALL' : statusFilter,
          lifecycle: isLifecycleFilter ? statusFilter : 'ALL',
        })
        .then((result) => {
          if (active) {
            setResponse({ key: requestKey, data: result, error: null })
            setSelectedIds([])
          }
        })
        .catch((cause: unknown) => {
          if (active) {
            setResponse({
              key: requestKey,
              data: null,
              error: messageFrom(cause, 'Events could not be loaded.'),
            })
          }
        })
    }, search ? 200 : 0)
    return () => {
      active = false
      window.clearTimeout(timer)
    }
  }, [page, pageSize, requestKey, search, statusFilter])

  useEffect(() => {
    const timer = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        setReloadKey((key) => key + 1)
      }
    }, 20000)
    return () => window.clearInterval(timer)
  }, [])

  const selectedSet = new Set(selectedIds)
  const selectedEvents = events.filter((event) => selectedSet.has(event.id))
  const allOnPageSelected = events.length > 0 && selectedEvents.length === events.length
  const publishableSelected = selectedEvents.filter((event) => event.status === 'DRAFT')
  const closableSelected = selectedEvents.filter((event) => event.status === 'PUBLISHED')
  const reopenableSelected = selectedEvents.filter(canReopenEvent)

  function toggleOne(eventId: number) {
    setSelectedIds((current) =>
      current.includes(eventId)
        ? current.filter((id) => id !== eventId)
        : [...current, eventId],
    )
  }

  function toggleAll() {
    setSelectedIds(allOnPageSelected ? [] : events.map((event) => event.id))
  }

  async function handleCreate(payload: StaffEventInput) {
    const created = await api.staff.createEvent(payload)
    setCreating(false)
    setActionError(null)
    setActionSuccess(`Created draft event "${created.title}".`)
    setReloadKey((key) => key + 1)
  }

  async function handleUpdate(payload: StaffEventInput) {
    if (!editingEvent) return
    const updated = await api.staff.updateEvent(editingEvent.id, payload)
    setEditingEvent(null)
    setActionError(null)
    setActionSuccess(`Updated "${updated.title}".`)
    setReloadKey((key) => key + 1)
  }

  async function handlePublish(event: StaffEvent) {
    setBusyEventId(event.id)
    setActionError(null)
    setActionSuccess(null)
    try {
      const published = await api.staff.publishEvent(event.id)
      setActionSuccess(`Published "${published.title}".`)
      setReloadKey((key) => key + 1)
    } catch (cause) {
      setActionError(messageFrom(cause, 'Event could not be published.'))
    } finally {
      setBusyEventId(null)
    }
  }

  async function handleClose(event: StaffEvent) {
    setBusyEventId(event.id)
    setActionError(null)
    setActionSuccess(null)
    try {
      const closed = await api.staff.closeEvent(event.id)
      setConfirmCloseId(null)
      setActionSuccess(`Closed "${closed.title}". Existing registrations are preserved.`)
      setReloadKey((key) => key + 1)
    } catch (cause) {
      setActionError(messageFrom(cause, 'Event could not be closed.'))
    } finally {
      setBusyEventId(null)
    }
  }

  async function handleReopen(event: StaffEvent) {
    setBusyEventId(event.id)
    setActionError(null)
    setActionSuccess(null)
    try {
      const reopened = await api.staff.reopenEvent(event.id)
      setConfirmReopenId(null)
      setActionSuccess(`Reopened "${reopened.title}". Existing registrations were preserved.`)
      setReloadKey((key) => key + 1)
    } catch (cause) {
      setActionError(messageFrom(cause, 'Event could not be reopened.'))
    } finally {
      setBusyEventId(null)
    }
  }

  async function executeBulkAction(action: BulkEventAction) {
    const targets =
      action === 'PUBLISH'
        ? publishableSelected
        : action === 'CLOSE'
          ? closableSelected
          : reopenableSelected
    if (targets.length === 0) return

    setBusyBulk(true)
    setActionError(null)
    setActionSuccess(null)
    let succeeded = 0
    let failed = 0
    for (const target of targets) {
      try {
        if (action === 'PUBLISH') await api.staff.publishEvent(target.id)
        else if (action === 'CLOSE') await api.staff.closeEvent(target.id)
        else await api.staff.reopenEvent(target.id)
        succeeded += 1
      } catch {
        failed += 1
      }
    }
    setBusyBulk(false)
    setBulkConfirm(null)
    setSelectedIds([])
    if (succeeded > 0) {
      const verb = action === 'PUBLISH' ? 'Published' : action === 'CLOSE' ? 'Closed' : 'Reopened'
      setActionSuccess(`${verb} ${succeeded} ${succeeded === 1 ? 'event' : 'events'}.`)
      setReloadKey((key) => key + 1)
    }
    if (failed > 0) {
      setActionError(`${failed} ${failed === 1 ? 'event' : 'events'} could not be updated.`)
    }
  }

  const totalItems = pageData?.totalItems ?? 0
  const currentPage = (pageData?.page ?? 0) + 1
  const totalPages = pageData?.totalPages ?? 1
  const startIndex = totalItems === 0 ? 0 : (currentPage - 1) * pageSize + 1
  const endIndex = totalItems === 0 ? 0 : startIndex + events.length - 1

  const bulkTargets =
    bulkConfirm === 'CLOSE'
      ? closableSelected
      : bulkConfirm === 'REOPEN'
        ? reopenableSelected
        : publishableSelected

  return (
    <main id="main-content" tabIndex={-1} className="staff-content-width flex-1 py-8 sm:py-10">
      <div className="mb-6 flex flex-col justify-between gap-4 lg:flex-row lg:items-start">
        <div>
          <h1 className="staff-page-title">Events</h1>
          <p className="staff-page-copy">
            Open an event to scan tickets, manage attendees, or edit event details.
          </p>
        </div>
        <div className="flex w-full flex-col gap-3 sm:w-auto sm:flex-row sm:items-center">
          <label className="search-field w-full sm:w-64">
            <Icon name="search" size={17} />
            <span className="sr-only">Search staff events</span>
            <input
              onChange={(inputEvent) => {
                setSearch(inputEvent.target.value)
                setPage(1)
              }}
              placeholder="Search title or venue..."
              type="search"
              value={search}
            />
          </label>
          <div className="flex flex-wrap items-center gap-2.5">
            <label className="sr-only" htmlFor="staff-event-status-filter">
              Filter by event status
            </label>
            <select
              className="field-control min-h-10 w-auto py-1.5 text-sm"
              id="staff-event-status-filter"
              onChange={(selectEvent) => {
                setStatusFilter(selectEvent.target.value as StaffEventFilter)
                setPage(1)
              }}
              value={statusFilter}
            >
              <option value="ALL">All statuses</option>
              <option value="PUBLISHED">Published</option>
              <option value="ONGOING">Ongoing</option>
              <option value="ENDED">Ended</option>
              <option value="DRAFT">Draft</option>
              <option value="CLOSED">Closed</option>
            </select>
            {isOrganizer && !creating && !editingEvent && (
              <button
                className="button-primary button-sm"
                onClick={() => {
                  setActionSuccess(null)
                  setActionError(null)
                  setCreating(true)
                }}
                type="button"
              >
                <Icon name="plus" size={16} />
                Create event
              </button>
            )}
          </div>
        </div>
      </div>

      {actionSuccess && (
        <div className="mb-5">
          <Notice tone="success">{actionSuccess}</Notice>
        </div>
      )}
      {actionError && (
        <div className="mb-5">
          <Notice tone="error">{actionError}</Notice>
        </div>
      )}

      <Modal
        maxWidthClass="max-w-2xl"
        onClose={() => {
          setCreating(false)
          setEditingEvent(null)
        }}
        open={creating || editingEvent !== null}
        titleId="staff-event-form-modal-title"
      >
        <StaffEventForm
          headingId="staff-event-form-modal-title"
          initialEvent={editingEvent}
          key={editingEvent ? `edit-${editingEvent.id}` : 'create-event'}
          onCancel={() => {
            setCreating(false)
            setEditingEvent(null)
          }}
          onSubmit={editingEvent ? handleUpdate : handleCreate}
          variant="modal"
        />
      </Modal>

      {isOrganizer && selectedEvents.length > 0 && (
        <div className="bulk-bar mb-4" role="region" aria-label="Bulk event actions">
          <div className="flex items-center gap-3 text-sm font-medium text-ink">
            <span>{selectedEvents.length} selected</span>
            <button
              className="text-link text-xs"
              onClick={() => setSelectedIds([])}
              type="button"
            >
              Clear
            </button>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {publishableSelected.length > 0 && (
              <button
                className="button-secondary button-sm"
                disabled={busyBulk}
                onClick={() => void executeBulkAction('PUBLISH')}
                type="button"
              >
                Publish ({publishableSelected.length})
              </button>
            )}
            {reopenableSelected.length > 0 && (
              <button
                className="button-secondary button-sm"
                disabled={busyBulk}
                onClick={() => setBulkConfirm('REOPEN')}
                type="button"
              >
                Reopen ({reopenableSelected.length})
              </button>
            )}
            {closableSelected.length > 0 && (
              <button
                className="button-danger button-sm"
                disabled={busyBulk}
                onClick={() => setBulkConfirm('CLOSE')}
                type="button"
              >
                Close ({closableSelected.length})
              </button>
            )}
          </div>
        </div>
      )}

      {loading && <SkeletonList message="Loading staff events" />}
      {!loading && error && (
        <ErrorState message={error} onRetry={() => setReloadKey((key) => key + 1)} />
      )}
      {!loading && !error && events.length === 0 && !hasEventFilter && (
        <EmptyState
          title="No events to manage"
          message="Create a draft event to get started."
        />
      )}
      {!loading && !error && events.length === 0 && hasEventFilter && (
        <EmptyState
          title="No matching events"
          message="Try clearing your search or selecting another status."
          action={
            <button
              className="button-secondary"
              onClick={() => {
                setSearch('')
                setStatusFilter('ALL')
                setPage(1)
              }}
              type="button"
            >
              Reset filters
            </button>
          }
        />
      )}
      {!loading && !error && events.length > 0 && (
        <>
          <div className="registration-cards sm:hidden">
            {events.map((event) => (
              <article key={event.id} className="staff-event-row">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
                    <h2 className="text-lg font-semibold leading-snug text-ink">
                      {event.title}
                    </h2>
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
                <div className="staff-event-actions">
                  <Link className="button-primary button-sm" to={`/staff/events/${event.id}`}>
                    Open event
                    <Icon name="arrow-right" size={16} />
                  </Link>
                  {isOrganizer && (
                    <button
                      className="button-secondary button-sm"
                      disabled={busyEventId === event.id}
                      onClick={() => {
                        setCreating(false)
                        setEditingEvent(event)
                      }}
                      type="button"
                    >
                      <Icon name="pencil" size={15} />
                      Edit
                    </button>
                  )}
                  {isOrganizer && event.status === 'DRAFT' && (
                    <button
                      className="button-secondary button-sm"
                      disabled={busyEventId === event.id}
                      onClick={() => void handlePublish(event)}
                      type="button"
                    >
                      <Icon name="check" size={15} />
                      Publish
                    </button>
                  )}
                  {isOrganizer && event.status === 'PUBLISHED' && confirmCloseId !== event.id && (
                    <button
                      className="button-secondary button-sm"
                      disabled={busyEventId === event.id}
                      onClick={() => setConfirmCloseId(event.id)}
                      type="button"
                    >
                      <Icon name="close" size={15} />
                      Close
                    </button>
                  )}
                  {isOrganizer && event.status === 'PUBLISHED' && confirmCloseId === event.id && (
                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        className="button-danger button-sm"
                        disabled={busyEventId === event.id}
                        onClick={() => void handleClose(event)}
                        type="button"
                      >
                        Confirm close
                      </button>
                      <button
                        className="button-secondary button-sm"
                        disabled={busyEventId === event.id}
                        onClick={() => setConfirmCloseId(null)}
                        type="button"
                      >
                        Keep open
                      </button>
                    </div>
                  )}
                  {isOrganizer && canReopenEvent(event) && confirmReopenId !== event.id && (
                    <button
                      className="button-secondary button-sm"
                      disabled={busyEventId === event.id}
                      onClick={() => setConfirmReopenId(event.id)}
                      type="button"
                    >
                      <Icon name="undo" size={15} />
                      Reopen
                    </button>
                  )}
                  {isOrganizer && canReopenEvent(event) && confirmReopenId === event.id && (
                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        className="button-primary button-sm"
                        disabled={busyEventId === event.id}
                        onClick={() => void handleReopen(event)}
                        type="button"
                      >
                        Confirm reopen
                      </button>
                      <button
                        className="button-secondary button-sm"
                        disabled={busyEventId === event.id}
                        onClick={() => setConfirmReopenId(null)}
                        type="button"
                      >
                        Keep closed
                      </button>
                    </div>
                  )}
                </div>
                <StaffEventMetrics event={event} />
              </article>
            ))}
          </div>

          <div className="attendee-table-wrap hidden sm:block">
            <table className="attendee-table">
              <caption className="sr-only">Staff events</caption>
              <thead>
                <tr>
                  {isOrganizer && (
                    <th scope="col" className="w-10">
                      <input
                        aria-label="Select all events on page"
                        checked={allOnPageSelected}
                        className="table-checkbox"
                        onChange={toggleAll}
                        type="checkbox"
                      />
                    </th>
                  )}
                  <th scope="col">Event</th>
                  <th scope="col">Date</th>
                  <th scope="col">Status</th>
                  <th scope="col">Registered</th>
                  <th scope="col">Checked in</th>
                  <th scope="col">Waitlist</th>
                  <th scope="col" className="text-right">Actions</th>
                </tr>
              </thead>
              <tbody>
                {events.map((event) => {
                  const isSelected = selectedSet.has(event.id)
                  const menuItems: KebabMenuItem[] = [
                    { label: 'Open', to: `/staff/events/${event.id}` },
                  ]
                  if (isOrganizer) {
                    menuItems.push({
                      label: 'Edit',
                      disabled: busyEventId === event.id,
                      onClick: () => {
                        setCreating(false)
                        setEditingEvent(event)
                      },
                    })
                  }
                  if (isOrganizer && event.status === 'DRAFT') {
                    menuItems.push({
                      label: 'Publish',
                      disabled: busyEventId === event.id,
                      onClick: () => void handlePublish(event),
                    })
                  }
                  if (isOrganizer && event.status === 'PUBLISHED') {
                    menuItems.push({
                      label: 'Close',
                      tone: 'danger',
                      disabled: busyEventId === event.id,
                      onClick: () => setConfirmCloseId(event.id),
                    })
                  }
                  if (isOrganizer && canReopenEvent(event)) {
                    menuItems.push({
                      label: 'Reopen',
                      disabled: busyEventId === event.id,
                      onClick: () => setConfirmReopenId(event.id),
                    })
                  }

                  const percent =
                    event.capacity > 0
                      ? Math.min(100, Math.round((event.registeredCount / event.capacity) * 100))
                      : 0

                  return (
                    <tr className={isSelected ? 'table-row-selected' : undefined} key={event.id}>
                      {isOrganizer && (
                        <td>
                          <input
                            aria-label={`Select ${event.title}`}
                            checked={isSelected}
                            className="table-checkbox"
                            onChange={() => toggleOne(event.id)}
                            type="checkbox"
                          />
                        </td>
                      )}
                      <td>
                        <Link className="font-semibold text-ink hover:text-blue-primary" to={`/staff/events/${event.id}`}>
                          {event.title}
                        </Link>
                        <span className="cell-sub">{event.venue}</span>
                      </td>
                      <td className="whitespace-nowrap">{formatDateTime(event.startsAt)}</td>
                      <td>
                        <EventStatusBadge event={event} />
                      </td>
                      <td className="min-w-28 whitespace-nowrap">
                        <div>
                          {event.registeredCount} / {event.capacity}
                        </div>
                        <div className="capacity-track mt-1.5" aria-hidden="true">
                          <div className="capacity-fill" style={{ width: `${percent}%` }} />
                        </div>
                      </td>
                      <td>{event.checkedInCount}</td>
                      <td>{event.waitlistedCount}</td>
                      <td className="text-right">
                        {isOrganizer && event.status === 'PUBLISHED' && confirmCloseId === event.id ? (
                          <div className="flex flex-wrap justify-end gap-1.5">
                            <button
                              className="row-action row-action-danger"
                              disabled={busyEventId === event.id}
                              onClick={() => void handleClose(event)}
                              type="button"
                            >
                              Confirm
                            </button>
                            <button
                              className="row-action"
                              disabled={busyEventId === event.id}
                              onClick={() => setConfirmCloseId(null)}
                              type="button"
                            >
                              Keep
                            </button>
                          </div>
                        ) : isOrganizer && canReopenEvent(event) && confirmReopenId === event.id ? (
                          <div className="flex flex-wrap justify-end gap-1.5">
                            <button
                              className="row-action"
                              disabled={busyEventId === event.id}
                              onClick={() => void handleReopen(event)}
                              type="button"
                            >
                              Confirm
                            </button>
                            <button
                              className="row-action"
                              disabled={busyEventId === event.id}
                              onClick={() => setConfirmReopenId(null)}
                              type="button"
                            >
                              Keep
                            </button>
                          </div>
                        ) : (
                          <KebabMenu items={menuItems} label={`Actions for ${event.title}`} />
                        )}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>

          <PaginationBar
            endIndex={endIndex}
            itemLabel="events"
            onPageChange={setPage}
            onPageSizeChange={(nextSize) => {
              setPageSize(nextSize)
              setPage(1)
            }}
            page={currentPage}
            pageSize={pageSize}
            startIndex={startIndex}
            totalItems={totalItems}
            totalPages={totalPages}
          />
        </>
      )}

      <Modal
        maxWidthClass="max-w-md"
        onClose={() => {
          if (!busyBulk) setBulkConfirm(null)
        }}
        open={bulkConfirm !== null}
        showCloseButton={false}
        titleId="bulk-event-confirm-title"
      >
        <h2 className="text-lg font-semibold text-ink" id="bulk-event-confirm-title">
          {bulkConfirm === 'CLOSE'
            ? `Close ${bulkTargets.length} ${bulkTargets.length === 1 ? 'event' : 'events'}?`
            : `Reopen ${bulkTargets.length} ${bulkTargets.length === 1 ? 'event' : 'events'}?`}
        </h2>
        <p className="mt-2 text-sm leading-6 text-muted">
          {bulkConfirm === 'CLOSE'
            ? 'New registrations will be blocked while existing registrations and check-ins remain preserved.'
            : 'Reopened events that have not started will accept registrations again while preserving existing records.'}
        </p>
        <ul className="mt-3 list-disc space-y-1 pl-5 text-sm text-ink">
          {bulkTargets.slice(0, 5).map((item) => (
            <li key={item.id}>{item.title}</li>
          ))}
          {bulkTargets.length > 5 && <li>and {bulkTargets.length - 5} more</li>}
        </ul>
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <button
            className="button-secondary button-sm"
            disabled={busyBulk}
            onClick={() => setBulkConfirm(null)}
            type="button"
          >
            Cancel
          </button>
          <button
            className={bulkConfirm === 'CLOSE' ? 'button-danger button-sm' : 'button-primary button-sm'}
            disabled={busyBulk}
            onClick={() => bulkConfirm && void executeBulkAction(bulkConfirm)}
            type="button"
          >
            {busyBulk
              ? 'Updating'
              : bulkConfirm === 'CLOSE'
                ? `Close ${bulkTargets.length}`
                : `Reopen ${bulkTargets.length}`}
          </button>
        </div>
      </Modal>
    </main>
  )
}
