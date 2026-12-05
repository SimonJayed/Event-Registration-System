interface BrandMarkProps {
  size?: 'md' | 'sm'
}

export function BrandMark({ size = 'md' }: BrandMarkProps) {
  return (
    <span className={`brand-mark brand-mark-${size}`}>
      <img
        alt=""
        aria-hidden="true"
        className="brand-mark-ticket"
        src="/assets/branding/avante-ticket.svg"
      />
      <span className="brand-wordmark">avante</span>
    </span>
  )
}
