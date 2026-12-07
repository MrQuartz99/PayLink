// draft, owner D (FR-22, FR-23)
export type NotificationChannel = 'SMS' | 'EMAIL' | 'PUSH' | 'IN_APP'
export type NotificationStatus = 'PENDING' | 'SENT' | 'UNDELIVERED'

export interface NotificationDto {
  id: string
  channel: NotificationChannel
  title: string
  body: string
  paymentRef: string
  status: NotificationStatus
  attempts: number
  createdAt: string
}
