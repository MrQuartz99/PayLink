import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiClient } from '@/shared/api/client'
import type {
  CustomerSummaryDto,
  LedgerEntryDto,
  LedgerEntryType,
  RegisterCustomerRequest,
  RegisteredCustomerDto,
  TopUpRequest,
  VerificationLevel,
  VerifyCustomerRequest,
  WalletSummary,
} from '@/shared/api/types/accounts'
import type { BillerResponse } from '@/shared/api/types/catalog'
import type { PageResponse } from '@/shared/api/types/common'
import type { PaymentSummaryDto } from '@/shared/api/types/payments'

export const WALLET_QUERY_KEY = ['accounts', 'wallet'] as const
export const LEDGER_QUERY_KEY = ['accounts', 'ledger'] as const
export const RECENT_PAYMENTS_QUERY_KEY = ['payments', 'recent'] as const
export const QUICK_PAY_BILLERS_QUERY_KEY = ['catalog', 'billers'] as const
export const ADMIN_CUSTOMERS_QUERY_KEY = ['accounts', 'admin-customers'] as const

/** Mirrors paylink.accounts.top-up-min / top-up-max in the backend application.yaml (FR-4). */
export const TOP_UP_LIMITS = { min: '10.00', max: '30000.00' } as const

export const LEDGER_PAGE_SIZE = 10

export function useWallet() {
  return useQuery({
    queryKey: WALLET_QUERY_KEY,
    queryFn: ({ signal }) => apiClient.get<WalletSummary>('/wallets/me', { signal }),
  })
}

export interface LedgerParams {
  page: number
  type: LedgerEntryType | null
}

export function useLedger({ page, type }: LedgerParams) {
  return useQuery({
    queryKey: [...LEDGER_QUERY_KEY, { page, type }],
    queryFn: ({ signal }) => {
      const params = new URLSearchParams({ page: String(page), size: String(LEDGER_PAGE_SIZE) })
      if (type) params.set('type', type)
      return apiClient.get<PageResponse<LedgerEntryDto>>(`/wallets/me/ledger?${params}`, {
        signal,
      })
    },
    placeholderData: keepPreviousData,
  })
}

export function useRecentPayments() {
  return useQuery({
    queryKey: RECENT_PAYMENTS_QUERY_KEY,
    queryFn: ({ signal }) =>
      apiClient.get<PageResponse<PaymentSummaryDto>>('/payments', { signal }),
  })
}

export function useQuickPayBillers() {
  return useQuery({
    queryKey: QUICK_PAY_BILLERS_QUERY_KEY,
    queryFn: ({ signal }) =>
      apiClient.get<PageResponse<BillerResponse>>('/billers', { signal }),
  })
}

export interface TopUpVariables {
  payload: TopUpRequest
  /** One key per opened dialog, so a double submit cannot top up twice. */
  idempotencyKey: string
}

export function useTopUp() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ payload, idempotencyKey }: TopUpVariables) =>
      apiClient.post<WalletSummary>('/wallets/me/top-ups', payload, { idempotencyKey }),
    meta: { inlineErrors: true },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: WALLET_QUERY_KEY })
      void queryClient.invalidateQueries({ queryKey: LEDGER_QUERY_KEY })
    },
  })
}

export function useRegisterCustomer() {
  return useMutation({
    mutationFn: (payload: RegisterCustomerRequest) =>
      apiClient.post<RegisteredCustomerDto>('/customers', payload, { skipAuthRedirect: true }),
    meta: { inlineErrors: true },
  })
}

export const ADMIN_CUSTOMERS_PAGE_SIZE = 10

export interface AdminCustomersParams {
  query: string
  level: VerificationLevel | null
  page: number
}

export function useAdminCustomers({ query, level, page }: AdminCustomersParams) {
  return useQuery({
    queryKey: [...ADMIN_CUSTOMERS_QUERY_KEY, { query, level, page }],
    queryFn: ({ signal }) => {
      const params = new URLSearchParams({
        page: String(page),
        size: String(ADMIN_CUSTOMERS_PAGE_SIZE),
      })
      if (query) params.set('query', query)
      if (level) params.set('level', level)
      return apiClient.get<PageResponse<CustomerSummaryDto>>(`/admin/customers?${params}`, {
        signal,
      })
    },
    placeholderData: keepPreviousData,
  })
}

export interface VerifyCustomerVariables extends VerifyCustomerRequest {
  id: string
}

export function useVerifyCustomer() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, reason }: VerifyCustomerVariables) =>
      apiClient.post<CustomerSummaryDto>(`/admin/customers/${id}/verification`, { reason }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ADMIN_CUSTOMERS_QUERY_KEY })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
  })
}
