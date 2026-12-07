import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiClient } from '@/shared/api/client'
import type { TopUpRequest, WalletSummary } from '@/shared/api/types/accounts'
import type { BillerResponse } from '@/shared/api/types/catalog'
import type { PageResponse } from '@/shared/api/types/common'
import type { PaymentSummaryDto } from '@/shared/api/types/payments'

export const WALLET_QUERY_KEY = ['accounts', 'wallet'] as const
export const RECENT_PAYMENTS_QUERY_KEY = ['payments', 'recent'] as const
export const QUICK_PAY_BILLERS_QUERY_KEY = ['catalog', 'billers'] as const

export function useWallet() {
  return useQuery({
    queryKey: WALLET_QUERY_KEY,
    queryFn: ({ signal }) => apiClient.get<WalletSummary>('/wallets/me', { signal }),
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

export function useTopUp() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload: TopUpRequest) =>
      apiClient.post<WalletSummary>('/wallets/me/top-ups', payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: WALLET_QUERY_KEY })
    },
  })
}
