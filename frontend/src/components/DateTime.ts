export function formatDateTime(value: string, includeTime = true) {
  const options: Intl.DateTimeFormatOptions = {
    timeZone: 'Asia/Manila',
    weekday: 'short',
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  }
  if (includeTime) {
    options.hour = 'numeric'
    options.minute = '2-digit'
  }
  return new Intl.DateTimeFormat('en-PH', options).format(new Date(value))
}

function manilaDateKey(value: Date) {
  const parts = new Intl.DateTimeFormat('en', {
    timeZone: 'Asia/Manila',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(value)
  const fields = Object.fromEntries(parts.map(({ type, value: part }) => [type, part]))
  return `${fields.year}-${fields.month}-${fields.day}`
}

export function isEventDay(value: string, now = new Date()) {
  return manilaDateKey(new Date(value)) === manilaDateKey(now)
}

export function toManilaInputValue(isoValue: string) {
  const parts = new Intl.DateTimeFormat('en', {
    timeZone: 'Asia/Manila',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).formatToParts(new Date(isoValue))
  const fields = Object.fromEntries(parts.map(({ type, value }) => [type, value]))
  const hour = fields.hour === '24' ? '00' : fields.hour
  return `${fields.year}-${fields.month}-${fields.day}T${hour}:${fields.minute}`
}

export function manilaInputToOffsetIso(localInput: string) {
  return `${localInput}:00+08:00`
}
