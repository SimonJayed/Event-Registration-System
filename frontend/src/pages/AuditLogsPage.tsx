import { Fragment, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import type { AuditAction, AuditLog, PageResponse } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { Icon } from '../components/Icons'
import { Modal } from '../components/Modal'
import { PaginationBar } from '../components/PaginationBar'
import {
  EmptyState,
  ErrorState,
  Notice,
  SkeletonList,
} from '../components/States'
import { formatDateTime, formatShortDate, isEventDay } from '../utils/DateTime'

type DateFilter = 'ALL' | 'TODAY' | 'LAST_7_DAYS' | 'LAST_30_DAYS'

const ACTION_META: Record<AuditAction, { label: string; pillClass: string }> = {
  EVENT_CREATED: { label: 'Event created', pillClass: 'status-confirmed' },
  EVENT_UPDATED: { label: 'Event updated', pillClass: 'status-available' },
  EVENT_PUBLISHED: { label: 'Event published', pillClass: 'status-confirmed' },
  EVENT_CLOSED: { label: 'Event closed', pillClass: 'status-full' },
  EVENT_REOPENED: { label: 'Event reopened', pillClass: 'status-confirmed' },
  REGISTRATION_CANCELLED: { label: 'Registration cancelled', pillClass: 'status-danger' },
  WAITLIST_PROMOTED: { label: 'Waitlist promoted', pillClass: 'status-confirmed' },
  CHECK_IN_COMPLETED: { label: 'Checked in', pillClass: 'status-confirmed' },
  CHECK_IN_UNDONE: { label: 'Check-in undone', pillClass: 'status-full' },
}

function formatAuditTimeOnly(value: string) {
  return new Intl.DateTimeFormat('en-PH', {
    timeZone: 'Asia/Manila',
    hour: 'numeric',
    minute: '2-digit',
  }).format(new Date(value))
}

function formatDateGroupLabel(value: string) {
  const shortDate = formatShortDate(value)
  return isEventDay(value) ? `Today · ${shortDate}` : shortDate
}

function groupLogsByDate(logs: AuditLog[]) {
  const groups: Array<{ label: string; entries: AuditLog[] }> = []
  for (const entry of logs) {
    const label = formatDateGroupLabel(entry.createdAt)
    const last = groups[groups.length - 1]
    if (last && last.label === label) {
      last.entries.push(entry)
    } else {
      groups.push({ label, entries: [entry] })
    }
  }
  return groups
}

function matchesDateFilter(createdAt: string, filter: DateFilter) {
  if (filter === 'ALL') return true
  if (filter === 'TODAY') return isEventDay(createdAt)
  const days = filter === 'LAST_7_DAYS' ? 7 : 30
  const cutoff = Date.now() - days * 24 * 60 * 60 * 1000
  return new Date(createdAt).getTime() >= cutoff
}

function escapeCsvCell(value: string) {
  if (/[",\n\r]/.test(value)) {
    return `"${value.replace(/"/g, '""')}"`
  }
  return value
}

function downloadAuditLogsCsv(logs: AuditLog[]) {
  const headers = ['Time', 'Action', 'Target', 'Details', 'By', 'Username']
  const rows = logs.map((entry) =>
    [
      formatDateTime(entry.createdAt),
      ACTION_META[entry.action].label,
      `${entry.targetType} #${entry.targetId}`,
      entry.details,
      entry.actor.name,
      entry.actor.username,
    ]
      .map(escapeCsvCell)
      .join(','),
  )
  const csv = [headers.join(','), ...rows].join('\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = 'audit-logs.csv'
  link.click()
  URL.revokeObjectURL(url)
}

interface AuditLogsContentProps {
  loading: boolean
  error: string | null
  logs: AuditLog[]
  hasFilter?: boolean
  onResetFilters?: () => void
  onRetry: () => void
}

export function AuditLogsContent({
  loading,
  error,
  logs,
  hasFilter = false,
  onResetFilters,
  onRetry,
}: AuditLogsContentProps) {
  const [selectedEntry, setSelectedEntry] = useState<AuditLog | null>(null)

  if (loading) {
    return <SkeletonList message="Loading audit logs" />
  }

  if (error) {
    return (
      <div className="mt-6">
        <ErrorState message={error} onRetry={onRetry} />
      </div>
    )
  }

  if (logs.length === 0) {
    return (
      <EmptyState
        title={hasFilter ? 'No matching audit entries' : 'No audit activity yet'}
        message={
          hasFilter
            ? 'Try clearing your search or selecting another filter.'
            : 'Staff actions on events, registrations, and check-ins will appear here.'
        }
        action={
          hasFilter && onResetFilters ? (
            <button className="button-secondary" onClick={onResetFilters} type="button">
              Reset filters
            </button>
          ) : undefined
        }
      />
    )
  }

  const groupedLogs = groupLogsByDate(logs)

  return (
    <>
      <div className="registration-cards mt-6 sm:hidden">
        {logs.map((entry) => {
          const actionMeta = ACTION_META[entry.action]
          return (
            <article className="registration-card" key={entry.id}>
              <div className="registration-card-head">
                <span className={`status-pill ${actionMeta.pillClass}`}>
                  {actionMeta.label}
                </span>
                <span className="text-xs text-muted">
                  {formatDateTime(entry.createdAt)}
                </span>
              </div>
              <dl>
                <div>
                  <dt>By</dt>
                  <dd>
                    {entry.actor.name} ({entry.actor.username})
                  </dd>
                </div>
                <div>
                  <dt>Target</dt>
                  <dd>
                    <span className="status-pill status-neutral code-text">
                      {entry.targetType} #{entry.targetId}
                    </span>
                  </dd>
                </div>
                <div>
                  <dt>Details</dt>
                  <dd>{entry.details}</dd>
                </div>
              </dl>
              <div className="mt-3 flex justify-end">
                <button
                  className="text-link text-sm font-medium"
                  onClick={() => setSelectedEntry(entry)}
                  type="button"
                >
                  Details
                </button>
              </div>
            </article>
          )
        })}
      </div>

      <div className="attendee-table-wrap mt-6 hidden sm:block">
        <table className="attendee-table">
          <caption className="sr-only">Recent staff audit log entries</caption>
          <thead>
            <tr>
              <th scope="col">Time</th>
              <th scope="col">Action</th>
              <th scope="col">Target</th>
              <th scope="col">Summary</th>
              <th scope="col">By</th>
              <th scope="col" className="text-right">
                <span className="sr-only">Details</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {groupedLogs.map((group) => (
              <Fragment key={group.label}>
                <tr>
                  <td
                    colSpan={6}
                    className="bg-blue-soft py-2.5 text-xs font-semibold text-ink"
                  >
                    {group.label}
                  </td>
                </tr>
                {group.entries.map((entry) => {
                  const actionMeta = ACTION_META[entry.action]
                  return (
                    <tr key={entry.id}>
                      <td className="whitespace-nowrap text-muted">
                        {formatAuditTimeOnly(entry.createdAt)}
                      </td>
                      <td className="whitespace-nowrap">
                        <span className={`status-pill ${actionMeta.pillClass}`}>
                          {actionMeta.label}
                        </span>
                      </td>
                      <td className="whitespace-nowrap">
                        <span className="status-pill status-neutral code-text">
                          {entry.targetType} #{entry.targetId}
                        </span>
                      </td>
                      <td className="font-medium text-ink">{entry.details}</td>
                      <td className="whitespace-nowrap text-muted">{entry.actor.name}</td>
                      <td className="whitespace-nowrap text-right">
                        <button
                          className="text-link text-sm font-medium"
                          onClick={() => setSelectedEntry(entry)}
                          type="button"
                        >
                          Details
                        </button>
                      </td>
                    </tr>
                  )
                })}
              </Fragment>
            ))}
          </tbody>
        </table>
      </div>

      <Modal
        maxWidthClass="max-w-lg"
        onClose={() => setSelectedEntry(null)}
        open={selectedEntry !== null}
        titleId="audit-entry-detail-title"
      >
        {selectedEntry && (
          <div>
            <div className="border-b border-line pb-4 pr-10">
              <span
                className={`status-pill ${ACTION_META[selectedEntry.action].pillClass}`}
              >
                {ACTION_META[selectedEntry.action].label}
              </span>
              <h2
                className="mt-2.5 text-xl font-bold text-ink"
                id="audit-entry-detail-title"
              >
                {selectedEntry.details}
              </h2>
            </div>
            <dl className="divide-y divide-line text-sm">
              <div className="flex items-center justify-between gap-4 py-3.5">
                <dt className="text-muted">When</dt>
                <dd className="text-right font-semibold text-ink">
                  {formatDateTime(selectedEntry.createdAt)}
                </dd>
              </div>
              <div className="flex items-center justify-between gap-4 py-3.5">
                <dt className="text-muted">By</dt>
                <dd className="text-right font-semibold text-ink">
                  {selectedEntry.actor.name} ({selectedEntry.actor.username})
                </dd>
              </div>
              <div className="flex items-center justify-between gap-4 py-3.5">
                <dt className="text-muted">
                  {selectedEntry.targetType === 'EVENT' ? 'Event ID' : 'Target ID'}
                </dt>
                <dd className="text-right font-semibold text-ink">
                  #{selectedEntry.targetId}
                </dd>
              </div>
              <div className="flex items-center justify-between gap-4 py-3.5">
                <dt className="text-muted">Audit entry</dt>
                <dd className="text-right font-semibold text-ink">
                  #{selectedEntry.id}
                </dd>
              </div>
            </dl>
            <div className="mt-2 flex justify-end gap-2.5 border-t border-line pt-4">
              <button
                className="button-secondary button-sm"
                onClick={() => setSelectedEntry(null)}
                type="button"
              >
                Close
              </button>
              {selectedEntry.targetType === 'EVENT' && (
                <Link
                  className="button-primary button-sm"
                  onClick={() => setSelectedEntry(null)}
                  to={`/staff/events/${selectedEntry.targetId}`}
                >
                  View event
                </Link>
              )}
            </div>
          </div>
        )}
      </Modal>
    </>
  )
}

export function AuditLogsPage() {
  const { staff } = useAuth()
  const isOrganizer = staff?.role === 'ORGANIZER'
  const [reloadKey, setReloadKey] = useState(0)
  const [search, setSearch] = useState('')
  const [actionFilter, setActionFilter] = useState<'ALL' | AuditAction>('ALL')
  const [dateFilter, setDateFilter] = useState<DateFilter>('ALL')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(25)
  const [response, setResponse] = useState<{
    key: string
    data: PageResponse<AuditLog> | null
    error: string | null
  } | null>(null)

  const requestKey = `${reloadKey}:${page}:${pageSize}:${search.trim()}:${actionFilter}`
  const currentResponse = response?.key === requestKey ? response : null
  const loading = isOrganizer && currentResponse === null
  const pageData = currentResponse?.data ?? null
  const rawLogs = pageData?.items ?? []
  const logs = rawLogs.filter((entry) => matchesDateFilter(entry.createdAt, dateFilter))
  const error = currentResponse?.error ?? null
  const hasFilter = actionFilter !== 'ALL' || dateFilter !== 'ALL' || Boolean(search.trim())

  useEffect(() => {
    if (!isOrganizer) return
    let active = true
    const timer = window.setTimeout(() => {
      api.staff
        .auditLogsPaged({
          page,
          size: pageSize,
          search: search.trim(),
          action: actionFilter,
        })
        .then((result) => {
          if (active) setResponse({ key: requestKey, data: result, error: null })
        })
        .catch((cause: unknown) => {
          if (active) {
            setResponse({
              key: requestKey,
              data: null,
              error:
                cause instanceof Error
                  ? cause.message
                  : 'Audit logs could not be loaded.',
            })
          }
        })
    }, search ? 200 : 0)
    return () => {
      active = false
      window.clearTimeout(timer)
    }
  }, [actionFilter, isOrganizer, page, pageSize, requestKey, search])

  const totalItems = pageData?.totalItems ?? 0
  const currentPage = (pageData?.page ?? 0) + 1
  const totalPages = pageData?.totalPages ?? 1
  const startIndex = totalItems === 0 ? 0 : (currentPage - 1) * pageSize + 1
  const endIndex = totalItems === 0 ? 0 : startIndex + rawLogs.length - 1

  return (
    <main id="main-content" tabIndex={-1} className="staff-content-width flex-1 py-8 sm:py-10">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <h1 className="staff-page-title">Audit logs</h1>
        {isOrganizer && (
          <div className="flex flex-wrap items-center gap-2.5">
            <button
              className="button-secondary button-sm"
              onClick={() => setReloadKey((key) => key + 1)}
              type="button"
            >
              <Icon name="undo" size={16} />
              Refresh
            </button>
            <button
              className="button-secondary button-sm"
              disabled={logs.length === 0}
              onClick={() => downloadAuditLogsCsv(logs)}
              type="button"
            >
              <Icon name="download" size={16} />
              Export CSV
            </button>
          </div>
        )}
      </div>

      {isOrganizer && (
        <div className="flex flex-wrap items-center gap-2.5">
          <label className="search-field w-full sm:w-72">
            <Icon name="search" size={17} />
            <span className="sr-only">Search audit logs</span>
            <input
              onChange={(inputEvent) => {
                setSearch(inputEvent.target.value)
                setPage(1)
              }}
              placeholder="Search name, event or ID"
              type="search"
              value={search}
            />
          </label>
          <label className="sr-only" htmlFor="audit-action-filter">
            Filter by action
          </label>
          <select
            className="field-control min-h-10 w-auto py-1.5 text-sm"
            id="audit-action-filter"
            onChange={(selectEvent) => {
              setActionFilter(selectEvent.target.value as 'ALL' | AuditAction)
              setPage(1)
            }}
            value={actionFilter}
          >
            <option value="ALL">All actions</option>
            {(Object.keys(ACTION_META) as AuditAction[]).map((action) => (
              <option key={action} value={action}>
                {ACTION_META[action].label}
              </option>
            ))}
          </select>
          <label className="sr-only" htmlFor="audit-date-filter">
            Filter by date
          </label>
          <select
            className="field-control min-h-10 w-auto py-1.5 text-sm"
            id="audit-date-filter"
            onChange={(selectEvent) => {
              setDateFilter(selectEvent.target.value as DateFilter)
            }}
            value={dateFilter}
          >
            <option value="ALL">Any date</option>
            <option value="TODAY">Today</option>
            <option value="LAST_7_DAYS">Last 7 days</option>
            <option value="LAST_30_DAYS">Last 30 days</option>
          </select>
        </div>
      )}

      {!isOrganizer ? (
        <Notice tone="error">
          Only organizers can view audit logs.
        </Notice>
      ) : (
        <>
          <AuditLogsContent
            error={error}
            hasFilter={hasFilter}
            loading={loading}
            logs={logs}
            onResetFilters={() => {
              setSearch('')
              setActionFilter('ALL')
              setDateFilter('ALL')
              setPage(1)
            }}
            onRetry={() => setReloadKey((key) => key + 1)}
          />
          {!loading && !error && totalItems > 0 && (
            <PaginationBar
              endIndex={endIndex}
              itemLabel="audit entries"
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
          )}
        </>
      )}
    </main>
  )
}
