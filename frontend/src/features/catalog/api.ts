import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiClient } from '@/shared/api/client'
import type {
  AdminBillerDetailDto,
  AdminBillerDto,
  BillerResponse,
  CreateBillerRequest,
  UpdateBillerRequest,
  UpdateServiceRequest,
  UpsertServiceRequest,
} from '@/shared/api/types/catalog'
import type { BillerCategory, PageResponse } from '@/shared/api/types/common'

export const BILLERS_QUERY_KEY = ['catalog', 'billers'] as const
export const ADMIN_BILLERS_QUERY_KEY = ['catalog', 'admin-billers'] as const
export const ADMIN_BILLERS_PAGE_SIZE = 10

export function useBillers() {
  return useQuery({
    queryKey: BILLERS_QUERY_KEY,
    queryFn: ({ signal }) =>
      apiClient.get<PageResponse<BillerResponse>>('/billers', { signal }),
  })
}

export interface AdminBillersParams {
  query: string
  category: BillerCategory | null
  active: boolean | null
  page: number
}

export function useAdminBillers({ query, category, active, page }: AdminBillersParams) {
  return useQuery({
    queryKey: [...ADMIN_BILLERS_QUERY_KEY, 'list', { query, category, active, page }],
    queryFn: ({ signal }) => {
      const params = new URLSearchParams({
        page: String(page),
        size: String(ADMIN_BILLERS_PAGE_SIZE),
      })
      if (query) params.set('query', query)
      if (category) params.set('category', category)
      if (active !== null) params.set('active', String(active))
      return apiClient.get<PageResponse<AdminBillerDto>>(`/admin/billers?${params}`, { signal })
    },
    placeholderData: keepPreviousData,
  })
}

export function useAdminBiller(id: string | null) {
  return useQuery({
    queryKey: [...ADMIN_BILLERS_QUERY_KEY, 'detail', id],
    queryFn: ({ signal }) => apiClient.get<AdminBillerDetailDto>(`/admin/billers/${id}`, { signal }),
    enabled: Boolean(id),
  })
}

/** FR-6: "the catalog updates immediately", so the customer list is refreshed too. */
function useCatalogMutation<TVariables>(
  mutationFn: (variables: TVariables) => Promise<AdminBillerDetailDto>,
) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn,
    meta: { inlineErrors: true },
    onSuccess: (biller) => {
      queryClient.setQueryData([...ADMIN_BILLERS_QUERY_KEY, 'detail', biller.id], biller)
      void queryClient.invalidateQueries({ queryKey: ADMIN_BILLERS_QUERY_KEY })
      void queryClient.invalidateQueries({ queryKey: BILLERS_QUERY_KEY })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
  })
}

export function useCreateBiller() {
  return useCatalogMutation((payload: CreateBillerRequest) =>
    apiClient.post<AdminBillerDetailDto>('/admin/billers', payload),
  )
}

export function useUpdateBiller() {
  return useCatalogMutation(({ id, ...payload }: UpdateBillerRequest & { id: string }) =>
    apiClient.patch<AdminBillerDetailDto>(`/admin/billers/${id}`, payload),
  )
}

export function useCreateService() {
  return useCatalogMutation(({ billerId, ...payload }: UpsertServiceRequest & { billerId: string }) =>
    apiClient.post<AdminBillerDetailDto>(`/admin/billers/${billerId}/services`, payload),
  )
}

export function useUpdateService() {
  return useCatalogMutation(
    ({ billerId, serviceId, ...payload }: UpdateServiceRequest & { billerId: string; serviceId: string }) =>
      apiClient.patch<AdminBillerDetailDto>(`/admin/billers/${billerId}/services/${serviceId}`, payload),
  )
}
