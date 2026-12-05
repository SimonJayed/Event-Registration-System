import { describe, expect, it } from 'vitest'
import { paginateItems } from '../../utils/pagination'

describe('paginateItems', () => {
  const sample = Array.from({ length: 27 }, (_, index) => index + 1)

  it('slices items and computes start/end indices and total pages', () => {
    const page1 = paginateItems(sample, 1, 10)
    expect(page1.items).toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9, 10])
    expect(page1.startIndex).toBe(1)
    expect(page1.endIndex).toBe(10)
    expect(page1.totalPages).toBe(3)

    const page3 = paginateItems(sample, 3, 10)
    expect(page3.items).toEqual([21, 22, 23, 24, 25, 26, 27])
    expect(page3.startIndex).toBe(21)
    expect(page3.endIndex).toBe(27)
  })

  it('clamps out-of-range pages and handles empty lists', () => {
    const clamped = paginateItems(sample, 99, 10)
    expect(clamped.page).toBe(3)
    expect(clamped.items).toEqual([21, 22, 23, 24, 25, 26, 27])

    const empty = paginateItems([], 1, 10)
    expect(empty.items).toEqual([])
    expect(empty.totalPages).toBe(1)
    expect(empty.startIndex).toBe(0)
    expect(empty.endIndex).toBe(0)
  })
})
