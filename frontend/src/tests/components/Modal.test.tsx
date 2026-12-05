import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import { Modal } from '../../components/Modal'

describe('Modal', () => {
  it('renders dialog attributes and content when open and nothing when closed', () => {
    const closedHtml = renderToStaticMarkup(
      <Modal onClose={() => {}} open={false} titleId="test-modal-title">
        <h2 id="test-modal-title">Hidden dialog</h2>
      </Modal>,
    )
    expect(closedHtml).toBe('')

    const openHtml = renderToStaticMarkup(
      <Modal onClose={() => {}} open={true} titleId="test-modal-title">
        <h2 id="test-modal-title">Cancel registrations?</h2>
      </Modal>,
    )
    expect(openHtml).toContain('role="dialog"')
    expect(openHtml).toContain('aria-modal="true"')
    expect(openHtml).toContain('aria-labelledby="test-modal-title"')
    expect(openHtml).toContain('Cancel registrations?')
  })
})
