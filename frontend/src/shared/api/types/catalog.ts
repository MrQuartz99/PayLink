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

// draft, owner A (FR-6). Detail view: every service, active or not.
export interface AdminServiceDto {
  id: string
  code: string
  name: string
  minAmount: Money
  maxAmount: Money
  active: boolean
  inputFields: InputFieldResponse[]
}

// draft, owner A (FR-6)
export interface AdminBillerDetailDto {
  id: string
  code: string
  name: string
  category: BillerCategory
  active: boolean
  services: AdminServiceDto[]
  updatedAt: string
}

// draft, owner A (FR-6). code: ^[A-Z][A-Z0-9_]{2,19}$, fixed after creation.
export interface CreateBillerRequest {
  code: string
  name: string
  category: BillerCategory
  reason: string
}

// draft, owner A (FR-6). Every field optional except reason.
export interface UpdateBillerRequest {
  name?: string
  category?: BillerCategory
  active?: boolean
  reason: string
}

// draft, owner A (FR-6). code: ^[A-Z][A-Z0-9_]{2,29}$; field name: ^[a-z][a-z0-9_]{1,39}$.
export interface UpsertServiceRequest {
  code: string
  name: string
  minAmount: Money
  maxAmount: Money
  inputFields: InputFieldResponse[]
  reason: string
}

// draft, owner A (FR-6). The code cannot change; inputFields, if sent, replaces the whole list.
export interface UpdateServiceRequest {
  name?: string
  minAmount?: Money
  maxAmount?: Money
  inputFields?: InputFieldResponse[]
  active?: boolean
  reason: string
}
