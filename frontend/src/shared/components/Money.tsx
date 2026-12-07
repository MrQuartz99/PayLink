import { cn } from '@/lib/utils'
import { splitMoney } from '@/shared/money'

interface MoneyProps {
  value: string
  sign?: '+' | '-' | 'none'
  size?: 'sm' | 'md' | 'lg' | 'xl' | 'hero'
  showCurrency?: boolean
  tone?: 'default' | 'void' | 'muted'
  onBrand?: boolean
  onInk?: boolean
  className?: string
}

const sizeClasses: Record<NonNullable<MoneyProps['size']>, string> = {
  sm: 'text-[14px] font-medium',
  md: 'text-[15px] font-medium',
  lg: 'text-[18px] font-medium tracking-[-0.02em]',
  xl: 'text-[32px] font-medium tracking-[-0.03em]',
  hero: 'text-[clamp(56px,7vw,88px)] font-medium tracking-[-0.055em] leading-[0.95]',
}

export function Money({
  value,
  sign = 'none',
  size = 'md',
  showCurrency = true,
  tone = 'default',
  onBrand = false,
  onInk = false,
  className,
}: MoneyProps) {
  const { whole, decimals } = splitMoney(value)
  const isVoidOrMuted = tone === 'void' || tone === 'muted'
  const signPrefix =
    isVoidOrMuted || sign === 'none' ? '' : sign === '+' ? '+ ' : '− '

  const containerToneClass =
    tone === 'void'
      ? 'text-muted-foreground line-through'
      : tone === 'muted'
        ? 'text-muted-foreground'
        : onBrand
          ? 'text-white'
          : onInk
            ? 'text-ink-card-foreground'
            : sign === '+'
              ? 'text-success'
              : 'text-foreground'

  const decimalClass =
    tone !== 'default'
      ? ''
      : onBrand
        ? 'text-white/60'
        : onInk
          ? 'text-ink-card-foreground/65'
          : 'text-muted-foreground'

  const currencyClass =
    size === 'hero'
      ? 'text-[0.35em] font-medium tracking-normal text-white/80'
      : onBrand
        ? 'text-xs font-medium text-white/80'
        : onInk
          ? 'text-xs font-medium text-ink-card-foreground/75'
          : 'text-xs font-medium text-muted-foreground'

  return (
    <span
      className={cn(
        'inline-flex items-baseline gap-[0.3em] whitespace-nowrap tabular-nums',
        sizeClasses[size],
        containerToneClass,
        className,
      )}
    >
      <span>
        {signPrefix}
        {whole}
        <span className={decimalClass}>{decimals}</span>
      </span>
      {showCurrency && <span className={currencyClass}>EGP</span>}
    </span>
  )
}
