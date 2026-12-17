import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ADMIN_CUSTOMERS_QUERY_KEY } from '@/features/accounts/api'
import { apiClient } from '@/shared/api/client'
import type {
  CustomerBlockRequest,
  CustomerBlockStatusDto,
  FraudLimitsDto,
  UpdateLimitsRequest,
} from '@/shared/api/types/fraud'

export const LIMITS_QUERY_KEY = ['fraud', 'limits'] as const

export function useFraudLimits() {
  return useQuery({
    queryKey: LIMITS_QUERY_KEY,
    queryFn: ({ signal }) => apiClient.get<FraudLimitsDto>('/admin/limits', { signal }),
  })
}

export function useUpdateFraudLimits() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload: UpdateLimitsRequest) =>
      apiClient.put<FraudLimitsDto>('/admin/limits', payload),
    meta: { inlineErrors: true },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: LIMITS_QUERY_KEY })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
  })
}

export interface CustomerBlockVariables extends CustomerBlockRequest {
  id: string
}

function useCustomerBlockAction(action: 'block' | 'unblock') {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, reason }: CustomerBlockVariables) =>
      apiClient.post<CustomerBlockStatusDto>(`/support/customers/${id}/${action}`, { reason }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ADMIN_CUSTOMERS_QUERY_KEY })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
  })
}

export function useBlockCustomer() {
  return useCustomerBlockAction('block')
}

export function useUnblockCustomer() {
  return useCustomerBlockAction('unblock')
}
