import { useState } from 'react'
import { Check, Copy } from 'lucide-react'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

interface CopyableIdProps {
  value: string
  className?: string
}

export function CopyableId({ value, className }: CopyableIdProps) {
  const [copied, setCopied] = useState(false)

  async function handleCopy() {
    try {
      await navigator.clipboard.writeText(value)
      setCopied(true)
      toast.success('Copied reference to clipboard')
      window.setTimeout(() => setCopied(false), 1800)
    } catch {
      toast.error('Could not copy to clipboard')
    }
  }

  return (
    <span className={cn('inline-flex items-center gap-1.5 font-mono text-[13px]', className)}>
      <span className="rounded-xl bg-muted px-2.5 py-1 tabular-nums">{value}</span>
      <Button
        type="button"
        variant="ghost"
        size="icon-xs"
        onClick={handleCopy}
        aria-label={`Copy ${value}`}
      >
        {copied ? (
          <Check className="size-3.5 text-success" aria-hidden="true" />
        ) : (
          <Copy className="size-3.5 text-muted-foreground" aria-hidden="true" />
        )}
      </Button>
    </span>
  )
}
