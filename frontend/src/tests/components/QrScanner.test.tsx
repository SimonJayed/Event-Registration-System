import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import { QrScanner } from '../../components/QrScanner'

describe('QrScanner disabled and enabled states', () => {
  it('explains why the camera button is disabled and links aria-describedby', () => {
    const html = renderToStaticMarkup(
      <QrScanner
        disabled={true}
        disabledReason="Camera scanner is disabled because check-in is only open on the event&#39;s calendar date."
        onScan={async () => {}}
      />,
    )

    expect(html).toContain('disabled=""')
    expect(html).toContain('aria-describedby="qr-scanner-disabled-reason"')
    expect(html).toContain('id="qr-scanner-disabled-reason"')
    expect(html).toContain('Start camera')
  })

  it('enables the camera button when check-in is eligible', () => {
    const html = renderToStaticMarkup(
      <QrScanner disabled={false} onScan={async () => {}} />,
    )

    expect(html).toContain('Start camera')
    expect(html).not.toContain('disabled=""')
    expect(html).not.toContain('qr-scanner-disabled-reason')
  })
})
