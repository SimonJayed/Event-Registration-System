const DUPLICATE_COOLDOWN_MS = 3000

export function extractTicketCode(rawText: string): string | null {
  const trimmed = rawText.trim()
  if (!trimmed || trimmed.length > 64 || /\s/.test(trimmed)) {
    return null
  }
  return trimmed
}

export function shouldSuppressDuplicateScan(
  code: string,
  lastScan: { code: string; at: number } | null,
  now: number,
  cooldownMs = DUPLICATE_COOLDOWN_MS,
): boolean {
  if (!lastScan) return false
  return lastScan.code === code && now - lastScan.at < cooldownMs
}
