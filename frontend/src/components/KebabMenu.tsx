import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { Icon } from './Icons'

export interface KebabMenuItem {
  label: string
  onClick?: () => void
  to?: string
  tone?: 'default' | 'danger'
  disabled?: boolean
}

interface KebabMenuProps {
  label: string
  items: KebabMenuItem[]
}

export function KebabMenu({ label, items }: KebabMenuProps) {
  const [open, setOpen] = useState(false)
  const containerRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!open) return

    function handleMouseDown(event: MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setOpen(false)
      }
    }

    document.addEventListener('mousedown', handleMouseDown)
    window.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('mousedown', handleMouseDown)
      window.removeEventListener('keydown', handleKeyDown)
    }
  }, [open])

  if (items.length === 0) return null

  return (
    <div className="kebab-menu" ref={containerRef}>
      <button
        aria-expanded={open}
        aria-haspopup="menu"
        aria-label={label}
        className="kebab-trigger"
        onClick={() => setOpen((current) => !current)}
        type="button"
      >
        <Icon name="more-vertical" size={16} />
      </button>
      {open && (
        <div className="kebab-dropdown" role="menu">
          {items.map((item) => {
            const itemClass =
              item.tone === 'danger' ? 'kebab-item kebab-item-danger' : 'kebab-item'

            if (item.to) {
              return (
                <Link
                  className={itemClass}
                  key={item.label}
                  onClick={() => setOpen(false)}
                  role="menuitem"
                  to={item.to}
                >
                  {item.label}
                </Link>
              )
            }

            return (
              <button
                className={itemClass}
                disabled={item.disabled}
                key={item.label}
                onClick={() => {
                  setOpen(false)
                  item.onClick?.()
                }}
                role="menuitem"
                type="button"
              >
                {item.label}
              </button>
            )
          })}
        </div>
      )}
    </div>
  )
}
