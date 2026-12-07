import { Card } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'

interface LoadingStateProps {
  variant?: 'cards' | 'table'
  count?: number
}

export function LoadingState({ variant = 'cards', count = 6 }: LoadingStateProps) {
  if (variant === 'table') {
    return (
      <Card className="gap-3 p-6" aria-busy="true">
        <Skeleton className="h-9 w-full rounded-xl bg-muted" />
        {Array.from({ length: count }).map((_, i) => (
          <Skeleton key={i} className="h-14 w-full rounded-xl bg-muted" />
        ))}
      </Card>
    )
  }

  return (
    <div
      className="grid grid-cols-1 gap-[18px] sm:grid-cols-2 xl:grid-cols-3"
      aria-busy="true"
      aria-label="Loading content"
    >
      {Array.from({ length: count }).map((_, i) => (
        <Card key={i} className="gap-4">
          <div className="flex items-center gap-3.5">
            <Skeleton className="size-14 rounded-full bg-muted" />
            <div className="space-y-2">
              <Skeleton className="h-5 w-32 rounded-xl bg-muted" />
              <Skeleton className="h-4 w-20 rounded-xl bg-muted" />
            </div>
          </div>
          <Skeleton className="h-20 w-full rounded-xl bg-muted" />
        </Card>
      ))}
    </div>
  )
}
