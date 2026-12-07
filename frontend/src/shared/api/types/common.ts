export type Money = string

export interface PageResponse<T> {
  items: T[]
  page: number
  size: number
  total: number
}

export interface ProblemDetail {
  type?: string
  title: string
  status: number
  detail: string
  instance?: string
  code: string
  errors?: Array<{ field: string; message: string }>
}

export type PaymentStatus =
  | 'INITIATED'
  | 'FUNDS_HELD'
  | 'SENT_TO_BILLER'
  | 'UNKNOWN'
  | 'COMPLETED'
  | 'FAILED'
  | 'REJECTED'
  | 'REFUNDED'

export type BillerCategory =
  | 'ELECTRICITY'
  | 'WATER'
  | 'MOBILE_TOPUP'
  | 'INTERNET'
