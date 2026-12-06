import { useState, type InputHTMLAttributes } from 'react'
import { Icon } from './Icons'

type PasswordInputProps = Omit<InputHTMLAttributes<HTMLInputElement>, 'type'>

export function PasswordInput({ className = '', ...props }: PasswordInputProps) {
  const [visible, setVisible] = useState(false)

  return (
    <div className="relative">
      <input
        {...props}
        className={`field-control pr-11 ${className}`.trim()}
        type={visible ? 'text' : 'password'}
      />
      <button
        aria-label={visible ? 'Hide password' : 'Show password'}
        aria-pressed={visible}
        className="absolute right-1.5 top-1/2 inline-flex min-h-9 min-w-9 -translate-y-1/2 items-center justify-center rounded-lg text-muted hover:bg-surface hover:text-ink"
        onClick={() => setVisible((current) => !current)}
        type="button"
      >
        <Icon name={visible ? 'eye-off' : 'eye'} size={17} />
      </button>
    </div>
  )
}
