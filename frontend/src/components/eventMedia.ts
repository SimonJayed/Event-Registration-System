export interface EventCoverAsset {
  src: string
  alt: string
}

const DEFAULT_COVER = '/images/event-default.svg'

export function getEventCoverAsset(title: string): EventCoverAsset {
  const normalized = title.toLowerCase()
  if (normalized.includes('dev') || normalized.includes('software') || normalized.includes('code')) {
    return {
      src: '/images/event-dev-meetup.svg',
      alt: `Illustrative developer meetup graphic for ${title}`,
    }
  }
  if (normalized.includes('builder') || normalized.includes('product')) {
    return {
      src: '/images/event-builders-night.svg',
      alt: `Illustrative product builders graphic for ${title}`,
    }
  }
  return {
    src: DEFAULT_COVER,
    alt: `Illustrative event calendar graphic for ${title}`,
  }
}

export const FALLBACK_EVENT_COVER_SRC = DEFAULT_COVER
