import type { NotificationDto } from '@/shared/api/types/notifications'

/** Titles for the template codes in NotificationTemplateCodes.java (FR-22). */
const TEMPLATE_TITLES: Record<string, string> = {
  PAYMENT_COMPLETED: 'Payment completed',
  PAYMENT_FAILED: 'Payment failed',
  REFUND_COMPLETED: 'Refund completed',
  TOP_UP_COMPLETED: 'Top-up completed',
}

/** Payment templates carry the payment reference; a top-up has no payment detail page. */
const PAYMENT_TEMPLATES = new Set(['PAYMENT_COMPLETED', 'PAYMENT_FAILED', 'REFUND_COMPLETED'])

export function linksToPayment(notification: NotificationDto): boolean {
  return Boolean(notification.paymentRef) && PAYMENT_TEMPLATES.has(notification.templateCode)
}

/** Known template titles, or the code read as a sentence for codes added later. */
export function templateTitle(code: string): string {
  const known = TEMPLATE_TITLES[code]
  if (known) return known
  const words = code.replaceAll('_', ' ').toLowerCase()
  return words.charAt(0).toUpperCase() + words.slice(1)
}

export const dayFormat = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
})

export const timeFormat = new Intl.DateTimeFormat('en-GB', {
  hour: '2-digit',
  minute: '2-digit',
})

/** Local calendar day key, so "today" follows the customer's own clock. */
export function dayKey(date: Date): string {
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

export interface NotificationGroup {
  key: string
  label: string
  items: NotificationDto[]
}

/** Groups newest-first items by local day, labelled Today, Yesterday or a date. */
export function groupByDay(items: NotificationDto[], now: Date): NotificationGroup[] {
  const today = dayKey(now)
  const yesterday = dayKey(new Date(now.getFullYear(), now.getMonth(), now.getDate() - 1))
  const groups = new Map<string, NotificationGroup>()
  for (const item of items) {
    const date = new Date(item.createdAt)
    const key = dayKey(date)
    let group = groups.get(key)
    if (!group) {
      const label = key === today ? 'Today' : key === yesterday ? 'Yesterday' : dayFormat.format(date)
      group = { key, label, items: [] }
      groups.set(key, group)
    }
    group.items.push(item)
  }
  return [...groups.values()]
}
