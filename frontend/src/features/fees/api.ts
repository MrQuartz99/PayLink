import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiClient } from '@/shared/api/client'
import type {
  FeeCatalogDto,
  FeeRuleDto,
  FeeRuleRequest,
  PromotionDto,
  PromotionRequest,
} from '@/shared/api/types/fees'

export const FEES_QUERY_KEY = ['fees', 'catalog'] as const

export function useFeeCatalog() {
  return useQuery({
    queryKey: FEES_QUERY_KEY,
    queryFn: ({ signal }) => apiClient.get<FeeCatalogDto>('/admin/fees', { signal }),
  })
}

export interface FeeRuleVariables extends FeeRuleRequest {
  id?: string
}

/** Create (no id) or update (with id) a fee rule. Errors stay inline in the sheet. */
export function useSaveFeeRule() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, ...payload }: FeeRuleVariables) =>
      id
        ? apiClient.put<FeeRuleDto>(`/admin/fees/${id}`, payload)
        : apiClient.post<FeeRuleDto>('/admin/fees', payload),
    meta: { inlineErrors: true },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: FEES_QUERY_KEY })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
  })
}

export interface PromotionVariables extends PromotionRequest {
  id?: string
}

/** Create (no id) or update (with id) a zero-fee promotion window. */
export function useSavePromotion() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, ...payload }: PromotionVariables) =>
      id
        ? apiClient.put<PromotionDto>(`/admin/fees/promotions/${id}`, payload)
        : apiClient.post<PromotionDto>('/admin/fees/promotions', payload),
    meta: { inlineErrors: true },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: FEES_QUERY_KEY })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
  })
}
