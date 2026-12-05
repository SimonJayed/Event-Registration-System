import { useId } from 'react'
import { Icon } from './Icons'

interface PaginationBarProps {
  page: number
  pageSize: number
  totalItems: number
  totalPages: number
  startIndex: number
  endIndex: number
  itemLabel: string
  pageSizeLabel?: string
  pageSizeOptions?: readonly number[]
  onPageChange: (page: number) => void
  onPageSizeChange: (pageSize: number) => void
}

const DEFAULT_PAGE_SIZE_OPTIONS = [10, 25, 50] as const

export function PaginationBar({
  page,
  pageSize,
  totalItems,
  totalPages,
  startIndex,
  endIndex,
  itemLabel,
  pageSizeLabel = 'Rows per page',
  pageSizeOptions = DEFAULT_PAGE_SIZE_OPTIONS,
  onPageChange,
  onPageSizeChange,
}: PaginationBarProps) {
  const selectId = useId()

  if (totalItems === 0) return null

  return (
    <nav
      aria-label={`${itemLabel} pagination`}
      className="mt-5 flex flex-col justify-between gap-3 border-t border-line pt-4 text-sm text-muted sm:flex-row sm:items-center"
    >
      <p>
        Showing{' '}
        <strong className="font-semibold text-ink">
          {startIndex}–{endIndex}
        </strong>{' '}
        of <strong className="font-semibold text-ink">{totalItems}</strong> {itemLabel}
      </p>

      <div className="flex flex-wrap items-center gap-3">
        <div className="flex items-center gap-2">
          <label className="text-xs font-medium text-muted" htmlFor={selectId}>
            {pageSizeLabel}
          </label>
          <select
            className="field-control min-h-9 w-auto rounded-lg px-2.5 py-1 text-sm"
            id={selectId}
            onChange={(event) => onPageSizeChange(Number(event.target.value))}
            value={pageSize}
          >
            {pageSizeOptions.map((option) => (
              <option key={option} value={option}>
                {option}
              </option>
            ))}
          </select>
        </div>

        <div className="flex items-center gap-2">
          <button
            aria-label="Previous page"
            className="button-secondary button-sm"
            disabled={page <= 1}
            onClick={() => onPageChange(page - 1)}
            type="button"
          >
            <Icon name="arrow-left" size={15} />
            <span>Previous</span>
          </button>
          <span className="px-1 text-xs font-medium text-ink" aria-live="polite">
            Page {page} of {totalPages}
          </span>
          <button
            aria-label="Next page"
            className="button-secondary button-sm"
            disabled={page >= totalPages}
            onClick={() => onPageChange(page + 1)}
            type="button"
          >
            <span>Next</span>
            <Icon name="arrow-right" size={15} />
          </button>
        </div>
      </div>
    </nav>
  )
}
