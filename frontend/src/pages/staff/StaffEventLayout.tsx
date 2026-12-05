import { useCallback, useEffect, useState } from 'react'
import {
  Link,
  NavLink,
  Outlet,
  useLocation,
  useNavigate,
  useOutletContext,
  useParams,
} from 'react-router-dom'
import { api } from '../../api/client'
import type { StaffEvent, StaffEventInput } from '../../api/types'
import { useAuth } from '../../auth/useAuth'
import { Icon } from '../../components/Icons'
import { Modal } from '../../components/Modal'
import { StaffEventForm } from '../../components/StaffEventForm'
import { ErrorState, LoadingState, Notice } from '../../components/States'
import { getStaffEvent, messageFrom } from '../../utils/staffHelpers'
import { StaffEventHeader, type StaffEventOutlet } from './staffShared'

export function StaffEventLayout() {
  const { staff } = useAuth()
  const isOrganizer = staff?.role === 'ORGANIZER'
  const { eventId: eventIdParam } = useParams()
  const location = useLocation()
  const eventId = Number(eventIdParam)
  const [response, setResponse] = useState<{
    eventId: number
    event: StaffEvent | null
    error: string | null
  } | null>(null)
  const [confirmClose, setConfirmClose] = useState(false)
  const [confirmReopen, setConfirmReopen] = useState(false)
  const [busyAction, setBusyAction] = useState(false)
  const [editModalOpen, setEditModalOpen] = useState(false)
  const [editDirty, setEditDirty] = useState(false)
  const [confirmDiscardEdit, setConfirmDiscardEdit] = useState(false)
  const [actionSuccess, setActionSuccess] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const validEventId = Number.isSafeInteger(eventId) && eventId > 0
  const locationSuccess =
    typeof (location.state as { actionSuccess?: unknown } | null)?.actionSuccess === 'string'
      ? (location.state as { actionSuccess: string }).actionSuccess
      : null
  const displayedSuccess = actionSuccess ?? locationSuccess
  const isEditingRoute = location.pathname.endsWith('/edit')

  const refresh = useCallback(async () => {
    try {
      const selectedEvent = await getStaffEvent(eventId)
      if (!selectedEvent) return false
      setResponse({ eventId, event: selectedEvent, error: null })
      return true
    } catch {
      return false
    }
  }, [eventId])

  useEffect(() => {
    let active = true
    if (!validEventId) return

    getStaffEvent(eventId)
      .then((event) => {
        if (!active) return
        setResponse({
          eventId,
          event,
          error: event ? null : 'This event could not be found.',
        })
      })
      .catch((cause: unknown) => {
        if (!active) return
        setResponse({
          eventId,
          event: null,
          error: messageFrom(cause, 'Event details could not be loaded.'),
        })
      })
    return () => {
      active = false
    }
  }, [eventId, validEventId])

  const currentResponse =
    validEventId && response?.eventId === eventId ? response : null
  const event = currentResponse?.event ?? null
  const error = currentResponse?.error ?? null
  const loading = validEventId && currentResponse === null

  const requestCloseEditModal = useCallback(() => {
    if (editDirty) {
      setConfirmDiscardEdit(true)
      return
    }
    setEditModalOpen(false)
    setConfirmDiscardEdit(false)
  }, [editDirty])

  async function handleCloseEvent() {
    if (!event) return
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    try {
      const closed = await api.staff.closeEvent(event.id)
      setConfirmClose(false)
      setActionSuccess(`Closed "${closed.title}". Existing registrations are preserved.`)
      await refresh()
    } catch (cause) {
      setActionError(messageFrom(cause, 'Event could not be closed.'))
    } finally {
      setBusyAction(false)
    }
  }

  async function handleReopenEvent() {
    if (!event) return
    setBusyAction(true)
    setActionError(null)
    setActionSuccess(null)
    try {
      const reopened = await api.staff.reopenEvent(event.id)
      setConfirmReopen(false)
      setActionSuccess(`Reopened "${reopened.title}". Existing registrations were preserved.`)
      await refresh()
    } catch (cause) {
      setActionError(messageFrom(cause, 'Event could not be reopened.'))
    } finally {
      setBusyAction(false)
    }
  }

  async function handleModalUpdate(payload: StaffEventInput) {
    if (!event) return
    const updated = await api.staff.updateEvent(event.id, payload)
    setEditModalOpen(false)
    setEditDirty(false)
    setConfirmDiscardEdit(false)
    setActionError(null)
    setActionSuccess(`Updated "${updated.title}".`)
    await refresh()
  }

  if (!validEventId) {
    return (
      <main id="main-content" tabIndex={-1} className="staff-content-width flex-1 py-10">
        <ErrorState message="This event could not be found." />
        <Link className="text-link mt-5 inline-block text-sm" to="/staff">
          Return to events
        </Link>
      </main>
    )
  }

  if (loading) {
    return (
      <main id="main-content" tabIndex={-1} className="staff-content-width flex-1 py-10">
        <LoadingState message="Loading event workspace" />
      </main>
    )
  }
  if (error || !event) {
    return (
      <main id="main-content" tabIndex={-1} className="staff-content-width flex-1 py-10">
        <ErrorState message={error ?? 'This event could not be found.'} />
        <Link className="text-link mt-5 inline-block text-sm" to="/staff">
          Return to events
        </Link>
      </main>
    )
  }

  return (
    <main id="main-content" tabIndex={-1} className="staff-content-width flex-1 py-8 sm:py-10">
      <Link className="back-link" to="/staff">
        <Icon name="arrow-left" width={17} height={17} />
        All events
      </Link>
      <StaffEventHeader
        actionError={actionError}
        actionSuccess={displayedSuccess}
        busyAction={busyAction}
        confirmClose={confirmClose}
        confirmReopen={confirmReopen}
        event={event}
        isEditingRoute={isEditingRoute}
        isOrganizer={isOrganizer}
        onCancelClose={() => setConfirmClose(false)}
        onCancelReopen={() => setConfirmReopen(false)}
        onConfirmClose={() => void handleCloseEvent()}
        onConfirmReopen={() => void handleReopenEvent()}
        onEditClick={() => {
          setActionError(null)
          setActionSuccess(null)
          setEditDirty(false)
          setConfirmDiscardEdit(false)
          setEditModalOpen(true)
        }}
        onRequestClose={() => {
          setConfirmReopen(false)
          setActionError(null)
          setActionSuccess(null)
          setConfirmClose(true)
        }}
        onRequestReopen={() => {
          setConfirmClose(false)
          setActionError(null)
          setActionSuccess(null)
          setConfirmReopen(true)
        }}
      />

      <Modal
        onClose={requestCloseEditModal}
        open={editModalOpen && isOrganizer && event.status !== 'CLOSED'}
        titleId="edit-event-modal-title"
      >
        {confirmDiscardEdit && (
          <div className="mb-4 rounded-xl border border-amber-line bg-amber-soft p-4 pr-12 text-sm text-amber">
            <p className="font-semibold">Discard unsaved changes?</p>
            <div className="mt-3 flex flex-wrap gap-2">
              <button
                className="button-danger button-sm"
                onClick={() => {
                  setEditModalOpen(false)
                  setEditDirty(false)
                  setConfirmDiscardEdit(false)
                }}
                type="button"
              >
                Discard changes
              </button>
              <button
                className="button-secondary button-sm"
                onClick={() => setConfirmDiscardEdit(false)}
                type="button"
              >
                Keep editing
              </button>
            </div>
          </div>
        )}
        <StaffEventForm
          key={event.id}
          headingId="edit-event-modal-title"
          initialEvent={event}
          onCancel={requestCloseEditModal}
          onDirtyChange={setEditDirty}
          onSubmit={handleModalUpdate}
          variant="modal"
        />
      </Modal>

      <nav className="workspace-tabs mt-6" aria-label="Event workspace">
        <NavLink end to={`/staff/events/${event.id}`}>
          Check-in
        </NavLink>
        <NavLink to={`/staff/events/${event.id}/attendees`}>
          Attendees
        </NavLink>
      </nav>
      <div className="mt-7">
        <Outlet context={{ event, refresh } satisfies StaffEventOutlet} />
      </div>
    </main>
  )
}

export function StaffEventEditPage() {
  const { staff } = useAuth()
  const isOrganizer = staff?.role === 'ORGANIZER'
  const navigate = useNavigate()
  const { event, refresh } = useOutletContext<StaffEventOutlet>()

  if (!isOrganizer) {
    return (
      <section className="space-y-4">
        <Notice tone="error">Only organizers can edit events.</Notice>
        <Link className="text-link inline-block text-sm" to={`/staff/events/${event.id}`}>
          Return to event
        </Link>
      </section>
    )
  }

  if (event.status === 'CLOSED') {
    return (
      <section className="space-y-4">
        <Notice tone="warning">Closed events cannot be edited.</Notice>
        <Link className="text-link inline-block text-sm" to={`/staff/events/${event.id}`}>
          Return to event
        </Link>
      </section>
    )
  }

  async function handleUpdate(payload: StaffEventInput) {
    const updated = await api.staff.updateEvent(event.id, payload)
    await refresh()
    navigate(`/staff/events/${event.id}`, {
      replace: true,
      state: { actionSuccess: `Updated "${updated.title}".` },
    })
  }

  return (
    <StaffEventForm
      key={event.id}
      initialEvent={event}
      onCancel={() => navigate(`/staff/events/${event.id}`)}
      onSubmit={handleUpdate}
    />
  )
}
