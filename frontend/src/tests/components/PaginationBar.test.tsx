import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import { PaginationBar } from '../../components/PaginationBar'

describe('PaginationBar', () => {
  it('renders item summary, page-size selector, and navigation controls when multi-page', () => {
    const html = renderToStaticMarkup(
      <PaginationBar
        endIndex={10}
        itemLabel="events"
        onPageChange={() => {}}
        onPageSizeChange={() => {}}
        page={1}
        pageSize={10}
        startIndex={1}
        totalItems={25}
        totalPages={3}
      />,
    )

    expect(html).toContain('Showing')
    expect(html).toContain('1–10')
    expect(html).toContain('25')
    expect(html).toContain('events')
    expect(html).toContain('Rows per page')
    expect(html).toContain('Page 1 of 3')
    expect(html).toContain('aria-label="Previous page"')
    expect(html).toContain('aria-label="Next page"')
  })

  it('renders disabled Previous and Next buttons on a single page', () => {
    const html = renderToStaticMarkup(
      <PaginationBar
        endIndex={5}
        itemLabel="attendees"
        onPageChange={() => {}}
        onPageSizeChange={() => {}}
        page={1}
        pageSize={25}
        startIndex={1}
        totalItems={5}
        totalPages={1}
      />,
    )

    expect(html).toContain('1–5')
    expect(html).toContain('attendees')
    expect(html).toContain('aria-label="Previous page"')
    expect(html).toContain('aria-label="Next page"')
  })
})
