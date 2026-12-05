import type { ReactNode } from 'react'
import { Icon } from './Icons'

export function LoadingState({ message = 'Loading' }: { message?: string }) {
  return (
    <div
      className="flex min-h-48 items-center justify-center gap-3 text-sm text-muted"
      role="status"
    >
      <span className="loading-mark" aria-hidden="true" />
      <span>{message}</span>
    </div>
  )
}

export function SkeletonList({
  message = 'Loading',
  rows = 3,
}: {
  message?: string
  rows?: number
}) {
  return (
    <div className="skeleton-list mt-4" role="status">
      <span className="sr-only">{message}</span>
      {Array.from({ length: rows }, (_, index) => (
        <div className="skeleton-row" aria-hidden="true" key={index} />
      ))}
    </div>
  )
}

export function ErrorState({
  message,
  onRetry,
}: {
  message: string
  onRetry?: () => void
}) {
  return (
    <div
      className="notice notice-error flex flex-wrap items-center justify-between gap-4"
      role="alert"
    >
      <span>{message}</span>
      {onRetry && (
        <button className="button-secondary button-sm" onClick={onRetry}>
          Try again
        </button>
      )}
    </div>
  )
}

export function EmptyState({
  title,
  message,
  action,
}: {
  title: string
  message: string
  action?: ReactNode
}) {
  return (
    <div className="empty-state">
      <span className="empty-state-mark" aria-hidden="true">
        <Icon name="ticket" />
      </span>
      <h2 className="text-xl font-semibold text-ink">{title}</h2>
      <p className="mt-2 max-w-md text-sm leading-6 text-muted">{message}</p>
      {action && <div className="mt-5">{action}</div>}
    </div>
  )
}

export function Notice({
  tone,
  children,
}: {
  tone: 'success' | 'warning' | 'error' | 'info'
  children: ReactNode
}) {
  return (
    <div
      className={`notice notice-${tone}`}
      role={tone === 'error' ? 'alert' : 'status'}
    >
      {children}
    </div>
  )
}
