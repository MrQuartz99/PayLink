import type { BillerCategory, Money } from '@/shared/api/types/common'

export interface InputFieldResponse {
  name: string
  label: string
  pattern: string | null
  required: boolean
}

export interface ServiceResponse {
  id: string
  code: string
  name: string
  minAmount: Money
  maxAmount: Money
  inputFields: InputFieldResponse[]
}

export interface BillerResponse {
  id: string
  code: string
  name: string
  category: BillerCategory
  services: ServiceResponse[]
}

// draft, owner A (FR-6, FR-7)
export interface AdminBillerDto {
  id: string
  code: string
  name: string
  category: BillerCategory
  active: boolean
  servicesCount: number
}

// draft, owner A (FR-6)
export interface ToggleBillerRequest {
  active: boolean
  reason: string
}
