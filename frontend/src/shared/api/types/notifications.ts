/** Channels a customer can receive notifications on (FR-22). */
export type NotificationChannel = 'SMS' | 'PUSH'

/** Lifecycle of one delivery; UNDELIVERED is terminal after all attempts fail (FR-23). */
export type DeliveryStatus = 'PENDING' | 'RETRYING' | 'DELIVERED' | 'UNDELIVERED'

/** One notification in the customer inbox. Never carries the phone number or provider error. */
export interface NotificationDto {
  id: string
  channel: NotificationChannel
  templateCode: string
  body: string
  status: DeliveryStatus
  attempts: number
  /** Payment reference the notification is about. */
  paymentRef: string
  createdAt: string
  sentAt: string | null
}
