import { describe, expect, it } from 'vitest'
import { extractTicketCode, shouldSuppressDuplicateScan } from '../../utils/qrScannerHelpers'

describe('QR scanner helpers', () => {
  it('extracts trimmed ticket codes and rejects empty or malformed QR payloads', () => {
    expect(extractTicketCode('  ERS-ABCD1234EFGH  ')).toBe('ERS-ABCD1234EFGH')
    expect(extractTicketCode('   ')).toBeNull()
    expect(extractTicketCode('https://example.com/some path with spaces')).toBeNull()
    expect(extractTicketCode('A'.repeat(65))).toBeNull()
  })

  it('suppresses repeated scans of the same ticket code within cooldown', () => {
    const last = { code: 'ERS-1234', at: 1000 }
    expect(shouldSuppressDuplicateScan('ERS-1234', last, 2500, 3000)).toBe(true)
    expect(shouldSuppressDuplicateScan('ERS-1234', last, 4500, 3000)).toBe(false)
    expect(shouldSuppressDuplicateScan('ERS-9999', last, 1500, 3000)).toBe(false)
    expect(shouldSuppressDuplicateScan('ERS-1234', null, 1500, 3000)).toBe(false)
  })
})
