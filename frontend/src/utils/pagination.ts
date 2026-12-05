export interface PaginationResult<T> {
  items: T[]
  page: number
  pageSize: number
  totalItems: number
  totalPages: number
  startIndex: number
  endIndex: number
}

export function paginateItems<T>(
  allItems: readonly T[],
  requestedPage: number,
  pageSize: number,
): PaginationResult<T> {
  const safePageSize = Math.max(1, pageSize)
  const totalItems = allItems.length
  const totalPages = Math.max(1, Math.ceil(totalItems / safePageSize))
  const page = Math.min(Math.max(1, requestedPage), totalPages)
  const offset = (page - 1) * safePageSize
  const items = allItems.slice(offset, offset + safePageSize)
  const startIndex = totalItems === 0 ? 0 : offset + 1
  const endIndex = totalItems === 0 ? 0 : offset + items.length
  return {
    items,
    page,
    pageSize: safePageSize,
    totalItems,
    totalPages,
    startIndex,
    endIndex,
  }
}
