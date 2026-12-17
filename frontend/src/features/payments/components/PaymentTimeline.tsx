import { Clock } from 'lucide-react'
import type { PaymentEventDto } from '@/shared/api/types/payments'
import { StatusBadge } from '@/shared/components/StatusBadge'

interface PaymentTimelineProps {
  events: PaymentEventDto[]
}

function formatDateTime(iso: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  return date.toLocaleString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  })
}

export function PaymentTimeline({ events }: PaymentTimelineProps) {
  if (events.length === 0) {
    return (
      <div className="flex items-center gap-2 rounded-2xl border border-dashed border-border p-4 text-sm text-muted-foreground">
        <Clock className="size-4" aria-hidden="true" />
        <span>No status transitions recorded yet.</span>
      </div>
    )
  }

  return (
    <ol className="relative space-y-5 border-l-2 border-border pl-6">
      {events.map((event) => (
        <li key={event.id} className="relative">
          <span
            aria-hidden="true"
            className="absolute top-1.5 -left-[31px] size-3 rounded-full border-2 border-background bg-brand"
          />
          <div className="flex flex-wrap items-center gap-2">
            {event.fromStatus && (
              <>
                <span className="text-xs font-medium text-muted-foreground">
                  {event.fromStatus.replaceAll('_', ' ')}
                </span>
                <span className="text-xs text-muted-foreground" aria-hidden="true">
                  →
                </span>
              </>
            )}
            <StatusBadge status={event.status} />
            <span className="text-xs text-muted-foreground tabular-nums">
              {formatDateTime(event.occurredAt)}
            </span>
          </div>
          {event.note && (
            <p className="mt-1.5 text-sm text-foreground/90">{event.note}</p>
          )}
        </li>
      ))}
    </ol>
  )
}
