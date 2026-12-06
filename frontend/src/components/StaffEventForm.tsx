import { useState, type FormEvent } from 'react'
import { ApiError } from '../api/client'
import type { StaffEvent, StaffEventInput } from '../api/types'
import { getEventLifecycle, manilaInputToOffsetIso, toManilaInputValue } from '../utils/DateTime'
import { Notice } from './States'

interface StaffEventFormProps {
  initialEvent?: StaffEvent | null
  onSubmit: (payload: StaffEventInput) => Promise<void>
  onCancel: () => void
  onDirtyChange?: (dirty: boolean) => void
  variant?: 'card' | 'modal'
  headingId?: string
}

interface EventFormState {
  title: string
  description: string
  venue: string
  startDate: string
  startTime: string
  endDate: string
  endTime: string
  capacity: string
}

function splitManilaDateTime(isoValue: string) {
  const local = toManilaInputValue(isoValue)
  const [date = '', time = ''] = local.split('T')
  return { date, time }
}

function buildInitialFormState(initialEvent: StaffEvent | null): EventFormState {
  const start = initialEvent ? splitManilaDateTime(initialEvent.startsAt) : { date: '', time: '' }
  const end = initialEvent ? splitManilaDateTime(initialEvent.endsAt) : { date: '', time: '' }

  return {
    title: initialEvent?.title ?? '',
    description: initialEvent?.description ?? '',
    venue: initialEvent?.venue ?? '',
    startDate: start.date,
    startTime: start.time,
    endDate: end.date,
    endTime: end.time,
    capacity: initialEvent ? String(initialEvent.capacity) : '30',
  }
}

export function StaffEventForm({
  initialEvent = null,
  onSubmit,
  onCancel,
  onDirtyChange,
  variant = 'card',
  headingId,
}: StaffEventFormProps) {
  const initialState = buildInitialFormState(initialEvent)
  const [form, setForm] = useState<EventFormState>(initialState)
  const [endDateCustomized, setEndDateCustomized] = useState(
    Boolean(initialState.startDate && initialState.endDate && initialState.startDate !== initialState.endDate),
  )
  const [fieldErrors, setFieldErrors] = useState<
    Partial<Record<keyof EventFormState | 'startsAt' | 'endsAt', string>>
  >({})
  const [submitError, setSubmitError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const minCapacity = initialEvent ? Math.max(1, initialEvent.registeredCount) : 1
  const isEnded = Boolean(initialEvent && getEventLifecycle(initialEvent) === 'ENDED')
  const isMultiDay = Boolean(
    form.startDate && form.endDate && form.endDate !== form.startDate,
  )

  function updateField(field: keyof EventFormState, value: string) {
    setForm((current) => {
      const next = { ...current, [field]: value }
      if (field === 'startDate' && (!endDateCustomized || !current.endDate)) {
        next.endDate = value
      }
      if (onDirtyChange) {
        const dirty = (Object.keys(initialState) as Array<keyof EventFormState>).some(
          (key) => next[key] !== initialState[key],
        )
        onDirtyChange(dirty)
      }
      return next
    })
    if (field === 'endDate') {
      setEndDateCustomized(Boolean(value && value !== form.startDate))
    }
    setFieldErrors((current) => ({
      ...current,
      [field]: undefined,
      startsAt: undefined,
      endsAt: undefined,
    }))
    setSubmitError(null)
  }

  async function handleSubmit(formEvent: FormEvent<HTMLFormElement>) {
    formEvent.preventDefault()
    const errors: Partial<Record<keyof EventFormState | 'startsAt' | 'endsAt', string>> = {}
    if (!form.title.trim()) errors.title = 'Title is required.'
    if (!form.venue.trim()) errors.venue = 'Venue is required.'
    if (!form.startDate) errors.startDate = 'Start date is required.'
    if (!form.startTime) errors.startTime = 'Start time is required.'
    if (!form.endDate) errors.endDate = 'End date is required.'
    if (!form.endTime) errors.endTime = 'End time is required.'
    if (
      form.startDate &&
      form.startTime &&
      form.endDate &&
      form.endTime &&
      `${form.endDate}T${form.endTime}` <= `${form.startDate}T${form.startTime}`
    ) {
      errors.endTime = 'End date and time must be after start date and time.'
    }
    const parsedCapacity = Number(form.capacity)
    if (!Number.isInteger(parsedCapacity) || parsedCapacity < minCapacity) {
      errors.capacity =
        minCapacity > 1
          ? `Capacity must be at least ${minCapacity}.`
          : 'Capacity must be at least 1.'
    }
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) return

    setSubmitting(true)
    setSubmitError(null)
    try {
      await onSubmit({
        title: form.title.trim(),
        description: form.description.trim(),
        venue: form.venue.trim(),
        startsAt: manilaInputToOffsetIso(`${form.startDate}T${form.startTime}`),
        endsAt: manilaInputToOffsetIso(`${form.endDate}T${form.endTime}`),
        capacity: parsedCapacity,
      })
    } catch (cause) {
      if (cause instanceof ApiError && Object.keys(cause.fieldErrors).length > 0) {
        setFieldErrors(cause.fieldErrors)
      }
      setSubmitError(
        cause instanceof Error ? cause.message : 'Event could not be saved. Try again.',
      )
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <section
      className={
        variant === 'modal' ? '' : 'mb-8 rounded-xl border border-line bg-paper p-6'
      }
    >
      <div className="border-b border-line pb-4 pr-10">
        <h2 className="text-xl font-bold text-ink" id={headingId}>
          {initialEvent ? 'Edit event' : 'Create event'}
        </h2>
        <p className="mt-1 text-sm text-muted">
          {initialEvent ? initialEvent.title : 'New draft event'}
        </p>
      </div>

      <form className="mt-5 space-y-4" onSubmit={handleSubmit} noValidate>
        {submitError && <Notice tone="error">{submitError}</Notice>}

        <div>
          <label className="field-label" htmlFor="event-title">
            Title
          </label>
          <input
            aria-describedby={fieldErrors.title ? 'event-title-error' : undefined}
            aria-invalid={Boolean(fieldErrors.title)}
            className="field-control"
            id="event-title"
            maxLength={150}
            onChange={(e) => updateField('title', e.target.value)}
            value={form.title}
          />
          {fieldErrors.title && (
            <p className="field-error" id="event-title-error">{fieldErrors.title}</p>
          )}
        </div>

        <div>
          <label className="field-label" htmlFor="event-venue">
            Venue
          </label>
          <input
            aria-describedby={fieldErrors.venue ? 'event-venue-error' : undefined}
            aria-invalid={Boolean(fieldErrors.venue)}
            className="field-control"
            id="event-venue"
            maxLength={255}
            onChange={(e) => updateField('venue', e.target.value)}
            value={form.venue}
          />
          {fieldErrors.venue && (
            <p className="field-error" id="event-venue-error">{fieldErrors.venue}</p>
          )}
        </div>

        <div>
          <label className="field-label" htmlFor="event-description">
            Description
          </label>
          <textarea
            aria-describedby={fieldErrors.description ? 'event-description-error' : undefined}
            aria-invalid={Boolean(fieldErrors.description)}
            className="field-control min-h-28"
            id="event-description"
            maxLength={5000}
            onChange={(e) => updateField('description', e.target.value)}
            value={form.description}
          />
          {fieldErrors.description && (
            <p className="field-error" id="event-description-error">{fieldErrors.description}</p>
          )}
        </div>

        <div className="space-y-3 rounded-xl border border-line bg-surface/50 p-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="text-xs font-medium text-muted">Schedule · Cebu time (UTC+8)</span>
            <span
              className={`status-pill ${isMultiDay ? 'status-full' : 'status-available'}`}
            >
              {isMultiDay ? 'Multi-day event' : 'Single-day event'}
            </span>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="field-label" htmlFor="event-start-date">
                Start date
              </label>
              <input
                aria-describedby={fieldErrors.startDate ? 'event-start-date-error' : undefined}
                aria-invalid={Boolean(fieldErrors.startDate)}
                className="field-control min-h-11"
                disabled={isEnded}
                id="event-start-date"
                onChange={(e) => updateField('startDate', e.target.value)}
                type="date"
                value={form.startDate}
              />
              {fieldErrors.startDate && (
                <p className="field-error" id="event-start-date-error">{fieldErrors.startDate}</p>
              )}
            </div>
            <div>
              <label className="field-label" htmlFor="event-starts-at">
                Start time
              </label>
              <input
                aria-describedby={
                  fieldErrors.startTime || fieldErrors.startsAt ? 'event-starts-at-error' : undefined
                }
                aria-invalid={Boolean(fieldErrors.startTime || fieldErrors.startsAt)}
                className="field-control min-h-11"
                disabled={isEnded}
                id="event-starts-at"
                onChange={(e) => updateField('startTime', e.target.value)}
                type="time"
                value={form.startTime}
              />
              {(fieldErrors.startTime || fieldErrors.startsAt) && (
                <p className="field-error" id="event-starts-at-error">
                  {fieldErrors.startTime ?? fieldErrors.startsAt}
                </p>
              )}
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="field-label" htmlFor="event-end-date">
                End date
              </label>
              <input
                aria-describedby={fieldErrors.endDate ? 'event-end-date-error' : undefined}
                aria-invalid={Boolean(fieldErrors.endDate)}
                className="field-control min-h-11"
                disabled={isEnded}
                id="event-end-date"
                min={form.startDate || undefined}
                onChange={(e) => updateField('endDate', e.target.value)}
                type="date"
                value={form.endDate}
              />
              {fieldErrors.endDate && (
                <p className="field-error" id="event-end-date-error">{fieldErrors.endDate}</p>
              )}
            </div>
            <div>
              <label className="field-label" htmlFor="event-ends-at">
                End time
              </label>
              <input
                aria-describedby={
                  fieldErrors.endTime || fieldErrors.endsAt ? 'event-ends-at-error' : undefined
                }
                aria-invalid={Boolean(fieldErrors.endTime || fieldErrors.endsAt)}
                className="field-control min-h-11"
                disabled={isEnded}
                id="event-ends-at"
                onChange={(e) => updateField('endTime', e.target.value)}
                type="time"
                value={form.endTime}
              />
              {(fieldErrors.endTime || fieldErrors.endsAt) && (
                <p className="field-error" id="event-ends-at-error">
                  {fieldErrors.endTime ?? fieldErrors.endsAt}
                </p>
              )}
            </div>
          </div>
        </div>

        <div>
          <label className="field-label" htmlFor="event-capacity">
            Capacity
          </label>
          <input
            aria-describedby={fieldErrors.capacity ? 'event-capacity-error' : undefined}
            aria-invalid={Boolean(fieldErrors.capacity)}
            className="field-control sm:w-44"
            disabled={isEnded}
            id="event-capacity"
            min={minCapacity}
            onChange={(e) => updateField('capacity', e.target.value)}
            type="number"
            value={form.capacity}
          />
          {isEnded ? (
            <p className="mt-1.5 text-xs text-muted">
              Schedule and capacity are locked after an event ends.
            </p>
          ) : (
            initialEvent &&
            initialEvent.registeredCount > 0 && (
              <p className="mt-1.5 text-xs text-muted">
                {initialEvent.registeredCount} registered. Capacity can&apos;t go lower than this.
              </p>
            )
          )}
          {fieldErrors.capacity && (
            <p className="field-error" id="event-capacity-error">{fieldErrors.capacity}</p>
          )}
        </div>

        <div className="mt-6 flex flex-wrap items-center justify-end gap-3 border-t border-line pt-4">
          <button className="button-secondary" disabled={submitting} onClick={onCancel} type="button">
            Cancel
          </button>
          <button className="button-primary" disabled={submitting} type="submit">
            {submitting ? 'Saving' : initialEvent ? 'Save changes' : 'Create draft'}
          </button>
        </div>
      </form>
    </section>
  )
}
