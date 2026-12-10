import type { Money } from '@/shared/api/types/common'

// draft, owner A
export type VerificationLevel = 'BASIC' | 'VERIFIED'

// draft, owner A
export type LedgerEntryType =
  | 'TOP_UP'
  | 'HOLD'
  | 'CAPTURE'
  | 'HOLD_RELEASE'
  | 'FEE_INCOME'
  | 'COMMISSION'
  | 'REFUND'

// draft, owner A (FR-3)
export interface WalletSummary {
  walletId: string
  available: Money
  held: Money
  currency: 'EGP'
  verificationLevel: VerificationLevel
}

// draft, owner A (FR-5)
export interface LedgerEntryDto {
  id: string
  type: LedgerEntryType
  amount: Money
  signedDirection: '+' | '-'
  reference: string
  createdAt: string
}

// draft, owner A (FR-4)
export interface TopUpRequest {
  amount: Money
}

// draft, owner A (FR-1, FR-2)
export interface CustomerSummaryDto {
  id: string
  fullName: string
  phone: string
  email: string
  level: VerificationLevel
  blockedUntil: string | null
  createdAt: string
}

// draft, owner A (FR-1). Customers sign in with their phone number as the username.
export interface RegisterCustomerRequest {
  fullName: string
  phone: string
  email: string
  password: string
}

// draft, owner A (FR-1)
export interface RegisteredCustomerDto {
  customerId: string
  walletId: string
  level: VerificationLevel
}

// draft, owner A (FR-2)
export interface VerifyCustomerRequest {
  reason: string
}
