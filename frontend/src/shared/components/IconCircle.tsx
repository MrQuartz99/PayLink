import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'

interface IconCircleProps {
  children: ReactNode
  tone?: 'muted' | 'brand' | 'ink'
  size?: 'md' | 'lg' | 'xl'
  className?: string
}

const sizeClasses: Record<NonNullable<IconCircleProps['size']>, string> = {
  md: 'size-12',
  lg: 'size-14',
  xl: 'size-[60px]',
}

const toneClasses: Record<NonNullable<IconCircleProps['tone']>, string> = {
  muted: 'bg-muted text-foreground',
  brand: 'bg-brand text-white',
  ink: 'bg-white/10 text-ink-card-foreground',
}

/**
 * Circular icon container (48px default, 56px catalog, 60px quick-pay) with muted, brand, or ink surface.
 */
export function IconCircle({
  children,
  tone = 'muted',
  size = 'md',
  className,
}: IconCircleProps) {
  return (
    <span
      className={cn(
        'grid shrink-0 place-items-center rounded-full',
        sizeClasses[size],
        toneClasses[tone],
        className,
      )}
    >
      {children}
    </span>
  )
}
