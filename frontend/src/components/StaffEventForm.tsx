import { useState, type FormEvent } from 'react'
import { ApiError } from '../api/client'
import type { StaffEvent, StaffEventInput } from '../api/types'
import { manilaInputToOffsetIso, toManilaInputValue } from './DateTime'
import { Notice } from './States'

interface StaffEventFormProps {
  initialEvent?: StaffEvent | null
  onSubmit: (payload: StaffEventInput) => Promise<void>
  onCancel: () => void
}

interface EventFormState {
  title: string
  description: string
  venue: string
  startsAt: string
  endsAt: string
  capacity: string
}

export function StaffEventForm({ initialEvent = null, onSubmit, onCancel }: StaffEventFormProps) {
  const [form, setForm] = useState<EventFormState>({
    title: initialEvent?.title ?? '',
    description: initialEvent?.description ?? '',
    venue: initialEvent?.venue ?? '',
    startsAt: initialEvent ? toManilaInputValue(initialEvent.startsAt) : '',
    endsAt: initialEvent ? toManilaInputValue(initialEvent.endsAt) : '',
    capacity: initialEvent ? String(initialEvent.capacity) : '30',
  })
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<keyof EventFormState, string>>>({})
  const [submitError, setSubmitError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  function updateField(field: keyof EventFormState, value: string) {
    setForm((current) => ({ ...current, [field]: value }))
    setFieldErrors((current) => ({ ...current, [field]: undefined }))
    setSubmitError(null)
  }

  async function handleSubmit(formEvent: FormEvent<HTMLFormElement>) {
    formEvent.preventDefault()
    const errors: Partial<Record<keyof EventFormState, string>> = {}
    if (!form.title.trim()) errors.title = 'Title is required.'
    if (!form.venue.trim()) errors.venue = 'Venue is required.'
    if (!form.startsAt) errors.startsAt = 'Start date and time are required.'
    if (!form.endsAt) errors.endsAt = 'End date and time are required.'
    if (form.startsAt && form.endsAt && form.endsAt <= form.startsAt) {
      errors.endsAt = 'End date and time must be after start date and time.'
    }
    const parsedCapacity = Number(form.capacity)
    if (!Number.isInteger(parsedCapacity) || parsedCapacity < 1) {
      errors.capacity = 'Capacity must be at least 1.'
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
        startsAt: manilaInputToOffsetIso(form.startsAt),
        endsAt: manilaInputToOffsetIso(form.endsAt),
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
    <section className="mb-8 rounded-xl border border-line bg-white p-6">
      <h2 className="text-lg font-semibold text-ink">
        {initialEvent ? `Edit ${initialEvent.title}` : 'Create draft event'}
      </h2>
      <p className="mt-1 text-sm text-muted">
        All dates and times use Manila time (Asia/Manila).
      </p>

      <form className="mt-5 space-y-4" onSubmit={handleSubmit} noValidate>
        {submitError && <Notice tone="error">{submitError}</Notice>}

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className="field-label" htmlFor="event-title">
              Title
            </label>
            <input
              className="field-control"
              id="event-title"
              maxLength={150}
              onChange={(e) => updateField('title', e.target.value)}
              value={form.title}
            />
            {fieldErrors.title && <p className="mt-1 text-sm text-red">{fieldErrors.title}</p>}
          </div>
          <div>
            <label className="field-label" htmlFor="event-venue">
              Venue
            </label>
            <input
              className="field-control"
              id="event-venue"
              maxLength={255}
              onChange={(e) => updateField('venue', e.target.value)}
              value={form.venue}
            />
            {fieldErrors.venue && <p className="mt-1 text-sm text-red">{fieldErrors.venue}</p>}
          </div>
        </div>

        <div>
          <label className="field-label" htmlFor="event-description">
            Description
          </label>
          <textarea
            className="field-control min-h-24"
            id="event-description"
            maxLength={5000}
            onChange={(e) => updateField('description', e.target.value)}
            value={form.description}
          />
          {fieldErrors.description && (
            <p className="mt-1 text-sm text-red">{fieldErrors.description}</p>
          )}
        </div>

        <div className="grid gap-4 sm:grid-cols-3">
          <div>
            <label className="field-label" htmlFor="event-starts-at">
              Starts (Manila)
            </label>
            <input
              className="field-control"
              id="event-starts-at"
              onChange={(e) => updateField('startsAt', e.target.value)}
              type="datetime-local"
              value={form.startsAt}
            />
            {fieldErrors.startsAt && (
              <p className="mt-1 text-sm text-red">{fieldErrors.startsAt}</p>
            )}
          </div>
          <div>
            <label className="field-label" htmlFor="event-ends-at">
              Ends (Manila)
            </label>
            <input
              className="field-control"
              id="event-ends-at"
              onChange={(e) => updateField('endsAt', e.target.value)}
              type="datetime-local"
              value={form.endsAt}
            />
            {fieldErrors.endsAt && <p className="mt-1 text-sm text-red">{fieldErrors.endsAt}</p>}
          </div>
          <div>
            <label className="field-label" htmlFor="event-capacity">
              Capacity
            </label>
            <input
              className="field-control"
              id="event-capacity"
              min={1}
              onChange={(e) => updateField('capacity', e.target.value)}
              type="number"
              value={form.capacity}
            />
            {fieldErrors.capacity && (
              <p className="mt-1 text-sm text-red">{fieldErrors.capacity}</p>
            )}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-3 pt-2">
          <button className="button-primary" disabled={submitting}>
            {submitting ? 'Saving' : initialEvent ? 'Save changes' : 'Create draft event'}
          </button>
          <button className="button-secondary" disabled={submitting} onClick={onCancel} type="button">
            Cancel
          </button>
        </div>
      </form>
    </section>
  )
}
