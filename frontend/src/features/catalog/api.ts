import { useQuery } from '@tanstack/react-query'
import { apiClient } from '@/shared/api/client'
import type { BillerResponse } from '@/shared/api/types/catalog'
import type { PageResponse } from '@/shared/api/types/common'

export const BILLERS_QUERY_KEY = ['catalog', 'billers'] as const

export function useBillers() {
  return useQuery({
    queryKey: BILLERS_QUERY_KEY,
    queryFn: ({ signal }) =>
      apiClient.get<PageResponse<BillerResponse>>('/billers', { signal }),
  })
}
