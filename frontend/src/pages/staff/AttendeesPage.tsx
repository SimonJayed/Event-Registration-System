import { useEffect, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { api } from '../../api/client'
import type {
  RegistrationStatus,
  StaffRegistration,
  StaffRegistrationsPage,
} from '../../api/types'
import { useAuth } from '../../auth/useAuth'
import { Icon } from '../../components/Icons'
import { KebabMenu, type KebabMenuItem } from '../../components/KebabMenu'
import { Modal } from '../../components/Modal'
import { PaginationBar } from '../../components/PaginationBar'
import {
  EmptyState,
  ErrorState,
  Notice,
  SkeletonList,
} from '../../components/States'
import { formatDateTime, isEventDay } from '../../utils/DateTime'
import { downloadSelectedRegistrationsCsv, messageFrom } from '../../utils/staffHelpers'
import { type StaffEventOutlet } from './staffShared'

const REGISTRATION_STATUS_DISPLAY: Record<
  RegistrationStatus,
  { label: string; className: string }
> = {
  CHECKED_IN: { label: 'Checked in', className: 'status-confirmed' },
  WAITLISTED: { label: 'Waitlisted', className: 'status-full' },
  CANCELLED: { label: 'Cancelled', className: 'status-danger' },
  CONFIRMED: { label: 'Confirmed', className: 'status-available' },
}

export function AttendeesPage() {
  const { staff } = useAuth()
  const isOrganizer = staff?.role === 'ORGANIZER'
  const { event, refresh } = useOutletContext<StaffEventOutlet>()
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<'ALL' | RegistrationStatus>('ALL')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(25)
  const [data, setData] = useState<StaffRegistrationsPage | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [reloadKey, setReloadKey] = useState(0)
  const [selectedIds, setSelectedIds] = useState<number[]>([])
  const [bulkCancelOpen, setBulkCancelOpen] = useState(false)
  const [confirmUndoCode, setConfirmUndoCode] = useState<string | null>(null)
  const [confirmCancelId, setConfirmCancelId] = useState<number | null>(null)
  const [confirmPromote, setConfirmPromote] = useState(false)
  const [busyAction, setBusyAction] = useState(false)
  const [actionSuccess, setActionSuccess] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const eventIsToday = isEventDay(event.startsAt)

  useEffect(() => {
    let active = true
    const timer = window.setTimeout(() => {
      setLoading(true)
      setError(null)
      api.staff
        .registrationsPaged(event.id, {
          page,
          size: pageSize,
          search: search.trim(),
          status: statusFilter,
        })
        .then((result) => {
          if (active) {
            setData(result)
            setSelectedIds([])
          }
        })
        .catch((cause: unknown) => {
          if (active) setError(messageFrom(cause, 'Attendee records could not be loaded.'))
        })
        .finally(() => {
          if (active) setLoading(false)
        })
    }, 200)

    return () => {
      active = false
      window.clearTimeout(timer)
    }
  }, [event.id, page, pageSize, search, statusFilter, reloadKey])

  useEffect(() => {
    const timer = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        setReloadKey((key) => key + 1)
      }
    }, 20000)
    return () => window.clearInterval(timer)
  }, [])

  const registrations = data?.items ?? []
  const selectedSet = new Set(selectedIds)
  const selectedRows = registrations.filter((row) => selectedSet.has(row.id))
  const allOnPageSelected =
    registrations.length > 0 && selectedRows.length === registrations.length
  const checkInEligibleSelected = selectedRows.filter((row) => row.status === 'CONFIRMED')
  const cancellableSelected = selectedRows.filter(
    (row) => row.status === 'CONFIRMED' || row.status === 'WAITLISTED',
  )

  function toggleOne(registrationId: number) {
    setSelectedIds((current) =>
      current.includes(registrationId)
        ? current.filter((id) => id !== registrationId)
        : [...current, registrationId],
    )
  }

  function toggleAll() {
    setSelectedIds(allOnPageSelected ? [] : registrations.map((row) => row.id))
  }

  async function handleRowCheckIn(ticketCode: string, fullName: string) {
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    try {
      const checkInResponse = await api.staff.checkIn(event.id, ticketCode)
      if (checkInResponse.result === 'CHECKED_IN') {
        setActionSuccess(`Checked in ${checkInResponse.attendeeName ?? fullName}.`)
      } else if (checkInResponse.result === 'ALREADY_CHECKED_IN') {
        setActionSuccess(`${checkInResponse.attendeeName ?? fullName} was already checked in.`)
      } else {
        setActionError(checkInResponse.message ?? 'Check-in could not be completed.')
      }
      setReloadKey((key) => key + 1)
      await refresh()
    } catch (cause) {
      setActionError(messageFrom(cause, 'Check-in could not be completed.'))
    } finally {
      setBusyAction(false)
    }
  }

  async function handleBulkCheckIn() {
    if (!eventIsToday || checkInEligibleSelected.length === 0) return
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    let succeeded = 0
    let failed = 0
    for (const row of checkInEligibleSelected) {
      try {
        const res = await api.staff.checkIn(event.id, row.ticketCode)
        if (res.result === 'CHECKED_IN' || res.result === 'ALREADY_CHECKED_IN') succeeded += 1
        else failed += 1
      } catch {
        failed += 1
      }
    }
    setBusyAction(false)
    setSelectedIds([])
    if (succeeded > 0) {
      setActionSuccess(`Checked in ${succeeded} ${succeeded === 1 ? 'attendee' : 'attendees'}.`)
      setReloadKey((key) => key + 1)
      await refresh()
    }
    if (failed > 0) {
      setActionError(`${failed} ${failed === 1 ? 'attendee' : 'attendees'} could not be checked in.`)
    }
  }

  async function handleBulkCancel() {
    if (!isOrganizer || cancellableSelected.length === 0) return
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    let succeeded = 0
    let failed = 0
    for (const row of cancellableSelected) {
      try {
        await api.staff.cancelRegistration(event.id, row.id)
        succeeded += 1
      } catch {
        failed += 1
      }
    }
    setBusyAction(false)
    setBulkCancelOpen(false)
    setSelectedIds([])
    if (succeeded > 0) {
      setActionSuccess(`Cancelled ${succeeded} ${succeeded === 1 ? 'registration' : 'registrations'}.`)
      setReloadKey((key) => key + 1)
      await refresh()
    }
    if (failed > 0) {
      setActionError(`${failed} ${failed === 1 ? 'registration' : 'registrations'} could not be cancelled.`)
    }
  }

  async function handleUndoCheckIn(ticketCode: string) {
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    try {
      const updated = await api.staff.undoCheckIn(event.id, ticketCode)
      setConfirmUndoCode(null)
      setActionSuccess(`Undid check-in for ${updated.fullName}.`)
      setReloadKey((key) => key + 1)
      await refresh()
    } catch (cause) {
      setActionError(messageFrom(cause, 'Check-in could not be undone.'))
    } finally {
      setBusyAction(false)
    }
  }

  async function handleCancelRegistration(registrationId: number) {
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    try {
      const cancelled = await api.staff.cancelRegistration(event.id, registrationId)
      setConfirmCancelId(null)
      setActionSuccess(`Cancelled registration for ${cancelled.fullName}.`)
      setReloadKey((key) => key + 1)
      await refresh()
    } catch (cause) {
      setActionError(messageFrom(cause, 'Registration could not be cancelled.'))
    } finally {
      setBusyAction(false)
    }
  }

  async function handlePromoteNext() {
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    try {
      const promoted = await api.staff.promoteNextWaitlisted(event.id)
      setConfirmPromote(false)
      setActionSuccess(`Promoted ${promoted.fullName} from the waitlist to confirmed.`)
      setReloadKey((key) => key + 1)
      await refresh()
    } catch (cause) {
      setActionError(messageFrom(cause, 'Waitlisted attendee could not be promoted.'))
    } finally {
      setBusyAction(false)
    }
  }

  const canPromote =
    Boolean(data) &&
    data !== null &&
    data.totals.waitlisted > 0 &&
    data.totals.registered < event.capacity
  const promoteDisabledReason =
    data && data.totals.waitlisted === 0
      ? 'No waitlisted attendees'
      : data && data.totals.registered >= event.capacity
        ? 'Event is at capacity'
        : null
  const hasAttendeeFilter = statusFilter !== 'ALL' || Boolean(search.trim())
  const showActionsColumn = isOrganizer || eventIsToday
  const totalItems = data?.totalItems ?? 0
  const currentPage = (data?.page ?? 0) + 1
  const totalPages = data?.totalPages ?? 1
  const startIndex = totalItems === 0 ? 0 : (currentPage - 1) * pageSize + 1
  const endIndex = totalItems === 0 ? 0 : startIndex + registrations.length - 1

  return (
    <section>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2.5">
          <label className="search-field w-full sm:w-64">
            <Icon name="search" width={17} height={17} />
            <span className="sr-only">Search attendees</span>
            <input
              onChange={(inputEvent) => {
                setSearch(inputEvent.target.value)
                setPage(1)
              }}
              placeholder="Search name, email or ticket"
              type="search"
              value={search}
            />
          </label>
          <label className="sr-only" htmlFor="attendee-status-filter">
            Filter by registration status
          </label>
          <select
            className="field-control min-h-10 w-auto py-1.5 text-sm"
            id="attendee-status-filter"
            onChange={(selectEvent) => {
              setStatusFilter(selectEvent.target.value as 'ALL' | RegistrationStatus)
              setPage(1)
            }}
            value={statusFilter}
          >
            <option value="ALL">All statuses</option>
            <option value="CONFIRMED">Confirmed</option>
            <option value="CHECKED_IN">Checked in</option>
            <option value="WAITLISTED">Waitlisted</option>
            <option value="CANCELLED">Cancelled</option>
          </select>
        </div>
        {isOrganizer && (
          <div className="flex flex-wrap items-center gap-2.5">
            <a
              className="button-secondary button-sm shrink-0"
              href={api.staff.exportRegistrationsUrl(event.id, search.trim())}
            >
              <Icon name="download" size={16} />
              Export CSV
            </a>
            {!confirmPromote ? (
              <button
                className="button-secondary button-sm shrink-0"
                disabled={!canPromote || busyAction}
                onClick={() => setConfirmPromote(true)}
                title={promoteDisabledReason ?? 'Promote the earliest waitlisted attendee (FIFO)'}
                type="button"
              >
                <Icon name="user" size={16} />
                Promote next
              </button>
            ) : (
              <div className="flex flex-wrap items-center gap-2">
                <button
                  className="button-primary button-sm shrink-0"
                  disabled={!canPromote || busyAction}
                  onClick={() => void handlePromoteNext()}
                  type="button"
                >
                  {busyAction ? 'Promoting' : 'Confirm promote'}
                </button>
                <button
                  className="button-secondary button-sm"
                  disabled={busyAction}
                  onClick={() => setConfirmPromote(false)}
                  type="button"
                >
                  Cancel
                </button>
              </div>
            )}
          </div>
        )}
      </div>
      {isOrganizer && data && (
        <p className="mt-2 text-right text-xs text-muted">
          {data.totals.registered >= event.capacity
            ? 'Event is full. Promotion opens when a spot is free.'
            : data.totals.waitlisted === 0
              ? 'No waitlisted attendees to promote.'
              : `Waitlisted: ${data.totals.waitlisted}. Earliest waitlisted attendee is promoted first (FIFO).`}
        </p>
      )}

      {actionSuccess && (
        <div className="mt-5">
          <Notice tone="success">{actionSuccess}</Notice>
        </div>
      )}
      {actionError && (
        <div className="mt-5">
          <Notice tone="error">{actionError}</Notice>
        </div>
      )}

      {data && (
        <div className="attendee-totals mt-6" aria-live="polite">
          <p className="items-center">
            <Icon name="people" className="text-blue-primary" size={16} />
            <span>Registered</span>
            <strong>{data.totals.registered} / {event.capacity}</strong>
          </p>
          <p className="items-center">
            <Icon name="check" className="text-green" size={16} />
            <span>Checked in</span>
            <strong>{data.totals.checkedIn} / {data.totals.registered}</strong>
          </p>
          <p className="items-center">
            <Icon name="clock" className="text-amber" size={16} />
            <span>Waitlisted</span>
            <strong>{data.totals.waitlisted}</strong>
          </p>
        </div>
      )}

      {selectedRows.length > 0 && (
        <div className="bulk-bar mt-5" role="region" aria-label="Bulk attendee actions">
          <div className="flex items-center gap-3 text-sm font-medium text-ink">
            <span>{selectedRows.length} selected</span>
            <button
              className="text-link text-xs"
              onClick={() => setSelectedIds([])}
              type="button"
            >
              Clear
            </button>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {eventIsToday && checkInEligibleSelected.length > 0 && (
              <button
                className="button-secondary button-sm"
                disabled={busyAction}
                onClick={() => void handleBulkCheckIn()}
                type="button"
              >
                Check in ({checkInEligibleSelected.length})
              </button>
            )}
            <button
              className="button-secondary button-sm"
              disabled={busyAction}
              onClick={() => downloadSelectedRegistrationsCsv(event.id, selectedRows)}
              type="button"
            >
              Export selected
            </button>
            {isOrganizer && cancellableSelected.length > 0 && (
              <button
                className="button-danger button-sm"
                disabled={busyAction}
                onClick={() => setBulkCancelOpen(true)}
                type="button"
              >
                Cancel registrations ({cancellableSelected.length})
              </button>
            )}
          </div>
        </div>
      )}

      {loading && <SkeletonList message="Loading attendee records" />}
      {!loading && error && (
        <div className="mt-6">
          <ErrorState message={error} onRetry={() => setReloadKey((key) => key + 1)} />
        </div>
      )}
      {!loading && !error && data && registrations.length === 0 && (
        <EmptyState
          title={hasAttendeeFilter ? 'No matching attendees' : 'No registrations yet'}
          message={
            hasAttendeeFilter
              ? 'Try another attendee name, ticket code, or status filter.'
              : 'Attendee registrations will appear here.'
          }
          action={
            hasAttendeeFilter ? (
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
            ) : undefined
          }
        />
      )}
      {!loading && !error && data && registrations.length > 0 && (
        <>
          <div className="registration-cards mt-5 sm:hidden">
            {registrations.map((registration) => {
              const statusDisplay = REGISTRATION_STATUS_DISPLAY[registration.status]
              return (
                <article className="registration-card" key={registration.id}>
                  <div className="registration-card-head">
                    <div className="min-w-0">
                      <h3 className="text-base font-semibold text-ink">
                        {registration.fullName}
                      </h3>
                      <p className="code-text mt-1 text-xs text-muted">
                        {registration.ticketCode}
                      </p>
                    </div>
                    <span className={`status-pill ${statusDisplay.className}`}>
                      {statusDisplay.label}
                    </span>
                  </div>
                  <dl>
                    <div>
                      <dt>Email</dt>
                      <dd>{registration.email}</dd>
                    </div>
                    <div>
                      <dt>Mobile</dt>
                      <dd>{registration.mobile}</dd>
                    </div>
                    <div>
                      <dt>Registered</dt>
                      <dd>{formatDateTime(registration.registeredAt)}</dd>
                    </div>
                    {registration.checkedInAt && (
                      <div>
                        <dt>Checked in</dt>
                        <dd>{formatDateTime(registration.checkedInAt)}</dd>
                      </div>
                    )}
                  </dl>
                  {showActionsColumn && (
                    <RegistrationRowActions
                      busyAction={busyAction}
                      confirmCancelId={confirmCancelId}
                      confirmUndoCode={confirmUndoCode}
                      eventIsToday={eventIsToday}
                      isOrganizer={isOrganizer}
                      mobile
                      onCancelRegistration={handleCancelRegistration}
                      onCheckIn={handleRowCheckIn}
                      onConfirmCancel={setConfirmCancelId}
                      onConfirmUndo={setConfirmUndoCode}
                      onUndoCheckIn={handleUndoCheckIn}
                      registration={registration}
                    />
                  )}
                </article>
              )
            })}
          </div>
          <div className="attendee-table-wrap mt-6 hidden sm:block">
            <table className="attendee-table">
              <caption className="sr-only">
                Attendee registrations for {event.title}
              </caption>
              <thead>
                <tr>
                  <th scope="col" className="w-10">
                    <input
                      aria-label="Select all attendees on page"
                      checked={allOnPageSelected}
                      className="table-checkbox"
                      onChange={toggleAll}
                      type="checkbox"
                    />
                  </th>
                  <th scope="col">Name</th>
                  <th scope="col">Email</th>
                  <th scope="col">Ticket</th>
                  <th scope="col">Status</th>
                  <th scope="col">Registered on</th>
                  {showActionsColumn && <th scope="col" className="text-right">Actions</th>}
                </tr>
              </thead>
              <tbody>
                {registrations.map((registration) => {
                  const statusDisplay = REGISTRATION_STATUS_DISPLAY[registration.status]
                  const isSelected = selectedSet.has(registration.id)
                  return (
                    <tr className={isSelected ? 'table-row-selected' : undefined} key={registration.id}>
                      <td>
                        <input
                          aria-label={`Select ${registration.fullName}`}
                          checked={isSelected}
                          className="table-checkbox"
                          onChange={() => toggleOne(registration.id)}
                          type="checkbox"
                        />
                      </td>
                      <td>
                        <strong>{registration.fullName}</strong>
                      </td>
                      <td>
                        <span>{registration.email}</span>
                        <span className="cell-sub">{registration.mobile}</span>
                      </td>
                      <td>
                        <span className="ticket-code-chip code-text">
                          {registration.ticketCode}
                        </span>
                      </td>
                      <td>
                        <span className={`status-pill ${statusDisplay.className}`}>
                          {statusDisplay.label}
                        </span>
                        {registration.checkedInAt && (
                          <span className="cell-sub">
                            {formatDateTime(registration.checkedInAt)}
                          </span>
                        )}
                      </td>
                      <td>{formatDateTime(registration.registeredAt)}</td>
                      {showActionsColumn && (
                        <td className="text-right">
                          <RegistrationRowActions
                            busyAction={busyAction}
                            confirmCancelId={confirmCancelId}
                            confirmUndoCode={confirmUndoCode}
                            eventIsToday={eventIsToday}
                            isOrganizer={isOrganizer}
                            onCancelRegistration={handleCancelRegistration}
                            onCheckIn={handleRowCheckIn}
                            onConfirmCancel={setConfirmCancelId}
                            onConfirmUndo={setConfirmUndoCode}
                            onUndoCheckIn={handleUndoCheckIn}
                            registration={registration}
                          />
                        </td>
                      )}
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
          <PaginationBar
            endIndex={endIndex}
            itemLabel="attendees"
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
          if (!busyAction) setBulkCancelOpen(false)
        }}
        open={bulkCancelOpen}
        showCloseButton={false}
        titleId="bulk-cancel-registrations-title"
      >
        <h2 className="text-lg font-semibold text-ink" id="bulk-cancel-registrations-title">
          Cancel {cancellableSelected.length}{' '}
          {cancellableSelected.length === 1 ? 'registration' : 'registrations'}?
        </h2>
        <p className="mt-2 text-sm leading-6 text-muted">
          {cancellableSelected
            .slice(0, 3)
            .map((r) => r.fullName)
            .join(', ')}
          {cancellableSelected.length > 3
            ? ` and ${cancellableSelected.length - 3} more`
            : ''}{' '}
          will lose their spots, and their QR tickets will stop working. The records stay in the audit log.
        </p>
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <button
            className="button-secondary button-sm"
            disabled={busyAction}
            onClick={() => setBulkCancelOpen(false)}
            type="button"
          >
            Keep registrations
          </button>
          <button
            className="button-danger button-sm"
            disabled={busyAction}
            onClick={() => void handleBulkCancel()}
            type="button"
          >
            {busyAction
              ? 'Cancelling'
              : `Cancel ${cancellableSelected.length} ${cancellableSelected.length === 1 ? 'registration' : 'registrations'}`}
          </button>
        </div>
      </Modal>
    </section>
  )
}

interface RegistrationRowActionsProps {
  registration: StaffRegistration
  busyAction: boolean
  isOrganizer: boolean
  eventIsToday: boolean
  mobile?: boolean
  confirmUndoCode: string | null
  confirmCancelId: number | null
  onConfirmUndo: (ticketCode: string | null) => void
  onConfirmCancel: (registrationId: number | null) => void
  onCheckIn: (ticketCode: string, fullName: string) => Promise<void>
  onUndoCheckIn: (ticketCode: string) => Promise<void>
  onCancelRegistration: (registrationId: number) => Promise<void>
}

function RegistrationRowActions({
  registration,
  busyAction,
  isOrganizer,
  eventIsToday,
  mobile = false,
  confirmUndoCode,
  confirmCancelId,
  onConfirmUndo,
  onConfirmCancel,
  onCheckIn,
  onUndoCheckIn,
  onCancelRegistration,
}: RegistrationRowActionsProps) {
  if (registration.status === 'CHECKED_IN') {
    if (!isOrganizer) return null
    if (confirmUndoCode === registration.ticketCode) {
      return (
        <div className={mobile ? 'row-actions' : 'row-actions justify-end'}>
          <button
            className="row-action row-action-danger"
            disabled={busyAction}
            onClick={() => void onUndoCheckIn(registration.ticketCode)}
            type="button"
          >
            {busyAction ? 'Undoing' : 'Confirm undo'}
          </button>
          <button
            className="row-action"
            disabled={busyAction}
            onClick={() => onConfirmUndo(null)}
            type="button"
          >
            Keep check-in
          </button>
        </div>
      )
    }
    if (mobile) {
      return (
        <div className="row-actions">
          <button
            className="button-secondary button-sm"
            disabled={busyAction}
            onClick={() => {
              onConfirmCancel(null)
              onConfirmUndo(registration.ticketCode)
            }}
            type="button"
          >
            Undo check-in
          </button>
        </div>
      )
    }
    return (
      <KebabMenu
        items={[
          {
            label: 'Undo check-in',
            disabled: busyAction,
            onClick: () => {
              onConfirmCancel(null)
              onConfirmUndo(registration.ticketCode)
            },
          },
        ]}
        label={`Actions for ${registration.fullName}`}
      />
    )
  }

  if (registration.status === 'CONFIRMED' || registration.status === 'WAITLISTED') {
    if (registration.status === 'CONFIRMED' && !isOrganizer && !eventIsToday) {
      return null
    }
    if (registration.status === 'WAITLISTED' && !isOrganizer) {
      return null
    }
    if (isOrganizer && confirmCancelId === registration.id) {
      return (
        <div className={mobile ? 'row-actions' : 'row-actions justify-end'}>
          <button
            className="row-action row-action-danger"
            disabled={busyAction}
            onClick={() => void onCancelRegistration(registration.id)}
            type="button"
          >
            {busyAction ? 'Cancelling' : 'Confirm cancel'}
          </button>
          <button
            className="row-action"
            disabled={busyAction}
            onClick={() => onConfirmCancel(null)}
            type="button"
          >
            Keep
          </button>
        </div>
      )
    }

    if (mobile) {
      return (
        <div className="row-actions">
          {registration.status === 'CONFIRMED' && eventIsToday && (
            <button
              className="button-primary button-sm"
              disabled={busyAction}
              onClick={() => void onCheckIn(registration.ticketCode, registration.fullName)}
              type="button"
            >
              Check in
            </button>
          )}
          {isOrganizer && (
            <button
              className="button-secondary button-sm text-danger"
              disabled={busyAction}
              onClick={() => {
                onConfirmUndo(null)
                onConfirmCancel(registration.id)
              }}
              type="button"
            >
              Cancel registration
            </button>
          )}
        </div>
      )
    }

    const items: KebabMenuItem[] = []
    if (registration.status === 'CONFIRMED' && eventIsToday) {
      items.push({
        label: 'Check in',
        disabled: busyAction,
        onClick: () => void onCheckIn(registration.ticketCode, registration.fullName),
      })
    }
    if (isOrganizer) {
      items.push({
        label: 'Cancel registration',
        tone: 'danger',
        disabled: busyAction,
        onClick: () => {
          onConfirmUndo(null)
          onConfirmCancel(registration.id)
        },
      })
    }
    return <KebabMenu items={items} label={`Actions for ${registration.fullName}`} />
  }

  return null
}
