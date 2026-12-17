import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from '@/components/ui/tooltip'
import { cn } from '@/lib/utils'

export type KnownStatus =
  | 'INITIATED'
  | 'FUNDS_HELD'
  | 'SENT_TO_BILLER'
  | 'UNKNOWN'
  | 'COMPLETED'
  | 'FAILED'
  | 'REJECTED'
  | 'REFUNDED'
  | 'ACTIVE'
  | 'DISABLED'
  | 'PENDING'
  | 'APPROVED'
  | 'DECLINED'
  | 'SENT'
  | 'UNDELIVERED'
  | 'DELIVERED'
  | 'RETRYING'
  | 'MATCHED'
  | 'DISCREPANCIES_FOUND'
  | 'BLOCKED'
  | 'SCHEDULED'
  | 'ENDED'

interface StatusStyle {
  label: string
  bg: string
}

const STATUS_MAP: Record<string, StatusStyle> = {
  COMPLETED: {
    label: 'Completed',
    bg: 'bg-success-tint text-success',
  },
  ACTIVE: {
    label: 'Active',
    bg: 'bg-success-tint text-success',
  },
  APPROVED: {
    label: 'Approved',
    bg: 'bg-success-tint text-success',
  },
  SENT: {
    label: 'Sent',
    bg: 'bg-success-tint text-success',
  },
  UNKNOWN: {
    label: 'Waiting for biller',
    bg: 'bg-warning-tint text-warning',
  },
  PENDING: {
    label: 'Pending',
    bg: 'bg-warning-tint text-warning',
  },
  FUNDS_HELD: {
    label: 'Funds held',
    bg: 'bg-info-tint text-info',
  },
  SENT_TO_BILLER: {
    label: 'Sent to biller',
    bg: 'bg-info-tint text-info',
  },
  INITIATED: {
    label: 'Initiated',
    bg: 'bg-info-tint text-info',
  },
  REFUNDED: {
    label: 'Refunded',
    bg: 'bg-refund-tint text-refund',
  },
  FAILED: {
    label: 'Failed',
    bg: 'bg-danger-tint text-danger',
  },
  REJECTED: {
    label: 'Rejected',
    bg: 'bg-danger-tint text-danger',
  },
  DECLINED: {
    label: 'Declined',
    bg: 'bg-danger-tint text-danger',
  },
  UNDELIVERED: {
    label: 'Undelivered',
    bg: 'bg-danger-tint text-danger',
  },
  DISABLED: {
    label: 'Disabled',
    bg: 'bg-muted text-muted-foreground',
  },
  DELIVERED: {
    label: 'Delivered',
    bg: 'bg-success-tint text-success',
  },
  RETRYING: {
    label: 'Retrying',
    bg: 'bg-warning-tint text-warning',
  },
  MATCHED: {
    label: 'Matched',
    bg: 'bg-success-tint text-success',
  },
  DISCREPANCIES_FOUND: {
    label: 'Differences',
    bg: 'bg-warning-tint text-warning',
  },
  BLOCKED: {
    label: 'Blocked',
    bg: 'bg-danger-tint text-danger',
  },
  SCHEDULED: {
    label: 'Scheduled',
    bg: 'bg-warning-tint text-warning',
  },
  ENDED: {
    label: 'Ended',
    bg: 'bg-muted text-muted-foreground',
  },
}

interface StatusBadgeProps {
  status: KnownStatus | string
  className?: string
}

export function StatusBadge({ status, className }: StatusBadgeProps) {
  const entry = STATUS_MAP[status] ?? {
    label: status
      .replaceAll('_', ' ')
      .toLowerCase()
      .replace(/^\w/, (c) => c.toUpperCase()),
    bg: 'bg-muted text-muted-foreground',
  }

  const pill = (
    <span
      className={cn(
        'inline-flex items-center rounded-full px-3 py-1.5 text-[13px] leading-none font-semibold whitespace-nowrap',
        entry.bg,
        className,
      )}
    >
      {entry.label}
    </span>
  )

  if (status === 'UNKNOWN') {
    return (
      <Tooltip>
        <TooltipTrigger render={<span className="inline-flex cursor-help">{pill}</span>} />
        <TooltipContent>
          Waiting for the biller; your money is held, not spent
        </TooltipContent>
      </Tooltip>
    )
  }

  return pill
}
