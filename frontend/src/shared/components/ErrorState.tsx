import { AlertCircle, RefreshCw } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { ApiError } from '@/shared/api/client'
import { getFriendlyErrorMessage } from '@/shared/api/errorMessages'

interface ErrorStateProps {
  error: unknown
  onRetry?: () => void
}

export function ErrorState({ error, onRetry }: ErrorStateProps) {
  const apiError = error instanceof ApiError ? error : null
  const code = apiError?.code ?? 'INTERNAL_ERROR'
  const message = getFriendlyErrorMessage(
    code,
    error instanceof Error ? error.message : undefined,
  )

  return (
    <Card className="items-center justify-center py-10 text-center">
      <div className="flex size-14 items-center justify-center rounded-full bg-danger-tint text-danger">
        <AlertCircle className="size-6" aria-hidden="true" />
      </div>
      <div className="space-y-1.5">
        <h2 className="text-[18px] font-semibold tracking-[-0.02em]">Unable to load data</h2>
        <p className="mx-auto max-w-md text-[15px] text-muted-foreground">{message}</p>
        <p className="font-mono text-[13px] text-muted-foreground">Code: {code}</p>
      </div>
      {onRetry && (
        <Button variant="outline" onClick={onRetry}>
          <RefreshCw className="size-4" aria-hidden="true" />
          Try again
        </Button>
      )}
    </Card>
  )
}
