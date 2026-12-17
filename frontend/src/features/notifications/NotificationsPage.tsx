import { useMemo, useState } from 'react'
import { Link } from 'react-router'
import { Bell, BellOff, ChevronRight, MessageSquare } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { useNotifications } from '@/features/notifications/api'
import {
  groupByDay,
  linksToPayment,
  templateTitle,
  timeFormat,
} from '@/features/notifications/notificationLabels'
import type { NotificationChannel, NotificationDto } from '@/shared/api/types/notifications'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { IconCircle } from '@/shared/components/IconCircle'
import { LoadingState } from '@/shared/components/LoadingState'
import { PageHeader } from '@/shared/components/PageHeader'
import { StatusBadge } from '@/shared/components/StatusBadge'
import { cn } from '@/lib/utils'

type ChannelTab = 'ALL' | NotificationChannel

const CHANNEL_TABS: Array<{ value: ChannelTab; label: string }> = [
  { value: 'ALL', label: 'All' },
  { value: 'SMS', label: 'SMS' },
  { value: 'PUSH', label: 'Push' },
]

/** Statuses other than DELIVERED need a badge; a normal delivered item stays clean. */
const SHOWN_STATUSES = new Set(['PENDING', 'RETRYING', 'UNDELIVERED'])

/** FR-22 / FR-23: the customer's own payment notifications, newest first. */
export function NotificationsPage() {
  const [tab, setTab] = useState<ChannelTab>('ALL')
  const [now] = useState(() => new Date())
  const channel = tab === 'ALL' ? null : tab
  const inbox = useNotifications(channel)

  const items = useMemo(() => inbox.data?.pages.flatMap((page) => page.items) ?? [], [inbox.data])
  const groups = useMemo(() => groupByDay(items, now), [items, now])

  return (
    <div className="space-y-6">
      <PageHeader
        title="Notifications"
        description="Payment updates we sent you by SMS and push."
      />

      <Tabs value={tab} onValueChange={(value) => setTab(value as ChannelTab)}>
        <TabsList aria-label="Filter by channel">
          {CHANNEL_TABS.map((item) => (
            <TabsTrigger key={item.value} value={item.value}>
              {item.label}
            </TabsTrigger>
          ))}
        </TabsList>
      </Tabs>

      {inbox.isError ? (
        <ErrorState error={inbox.error} onRetry={() => void inbox.refetch()} />
      ) : inbox.isLoading ? (
        <LoadingState variant="cards" count={4} />
      ) : items.length === 0 ? (
        <EmptyState
          icon={BellOff}
          title={emptyTitle(tab)}
          description={emptyDescription(tab)}
        />
      ) : (
        <div className="space-y-6">
          {groups.map((group) => (
            <section key={group.key} aria-label={group.label} className="space-y-1">
              <h2 className="px-2.5 text-[13px] font-medium text-muted-foreground">{group.label}</h2>
              <ul className="space-y-1">
                {group.items.map((item) => (
                  <li key={item.id}>
                    <NotificationRow notification={item} />
                  </li>
                ))}
              </ul>
            </section>
          ))}

          {inbox.hasNextPage && (
            <div className="flex justify-center">
              <Button
                type="button"
                variant="outline"
                disabled={inbox.isFetchingNextPage}
                onClick={() => void inbox.fetchNextPage()}
              >
                {inbox.isFetchingNextPage ? 'Loading...' : 'Load more'}
              </Button>
            </div>
          )}
        </div>
      )}
    </div>
  )
}

function emptyTitle(tab: ChannelTab): string {
  if (tab === 'SMS') return 'No SMS notifications'
  if (tab === 'PUSH') return 'No push notifications'
  return 'No notifications yet'
}

function emptyDescription(tab: ChannelTab): string {
  if (tab === 'ALL') return 'When you pay a bill we will let you know how it went.'
  return 'Switch to all notifications to see everything we sent you.'
}

function NotificationRow({ notification }: { notification: NotificationDto }) {
  const Icon = notification.channel === 'SMS' ? MessageSquare : Bell
  const showStatus = SHOWN_STATUSES.has(notification.status)
  const content = (
    <>
      <IconCircle>
        <Icon className="size-5" aria-hidden="true" />
      </IconCircle>

      <div className="min-w-0">
        <p className="text-[15px] font-semibold tracking-[-0.01em]">
          {templateTitle(notification.templateCode)}
        </p>
        <p className="mt-0.5 text-[13px] break-words text-muted-foreground">{notification.body}</p>
        <p className="mt-1 font-mono text-[12px] text-muted-foreground">
          {notification.paymentRef} · {notification.channel === 'SMS' ? 'SMS' : 'Push'}
        </p>
      </div>

      <div className="flex items-center gap-2 text-right">
        <div className="flex flex-col items-end gap-1.5">
          <time
            dateTime={notification.createdAt}
            className="text-[13px] tabular-nums text-muted-foreground"
          >
            {timeFormat.format(new Date(notification.createdAt))}
          </time>
          {showStatus && <StatusBadge status={notification.status} />}
        </div>
        {linksToPayment(notification) && (
          <ChevronRight className="size-4 text-muted-foreground" aria-hidden="true" />
        )}
      </div>
    </>
  )

  const rowClass =
    'grid grid-cols-[48px_minmax(0,1fr)_auto] items-center gap-3.5 rounded-2xl px-2.5 py-2.5'

  if (!linksToPayment(notification)) {
    return <div className={rowClass}>{content}</div>
  }

  return (
    <Link
      to={`/payments/${notification.paymentRef}`}
      className={cn(
        rowClass,
        'transition-colors hover:bg-muted focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none',
      )}
    >
      {content}
    </Link>
  )
}
