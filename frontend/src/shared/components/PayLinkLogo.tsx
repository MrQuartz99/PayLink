import { cn } from '@/lib/utils'

interface PayLinkLogoProps {
  inverted?: boolean
  className?: string
}

export function PayLinkLogo({ inverted = false, className }: PayLinkLogoProps) {
  return (
    <span
      className={cn(
        'inline-flex items-center gap-2.5 text-[20px] font-bold tracking-[-0.03em]',
        inverted ? 'text-white' : 'text-foreground',
        className,
      )}
    >
      <span
        className={cn(
          'grid size-9 shrink-0 place-items-center rounded-xl',
          inverted ? 'bg-ink-card' : 'bg-primary',
        )}
      >
        <svg
          width="18"
          height="18"
          viewBox="0 0 24 24"
          fill="none"
          stroke="var(--brand)"
          strokeWidth="2.6"
          strokeLinecap="round"
          aria-hidden="true"
        >
          <path d="M4 12h10M10 6l6 6-6 6" />
          <path d="M20 5v14" />
        </svg>
      </span>
      <span>PayLink</span>
    </span>
  )
}
