import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiClient } from '@/shared/api/client'
import type { ReconciliationReportDto } from '@/shared/api/types/reconciliation'

export const RECONCILIATION_QUERY_KEY = ['reconciliation', 'reports'] as const

export interface ReportFilters {
  /** yyyy-mm-dd, or empty for any date. */
  businessDate: string
  /** Biller code, or empty for all billers. */
  billerCode: string
}

export function useReconciliationReports({ businessDate, billerCode }: ReportFilters) {
  return useQuery({
    queryKey: [...RECONCILIATION_QUERY_KEY, { businessDate, billerCode }],
    queryFn: ({ signal }) => {
      const params = new URLSearchParams()
      if (businessDate) params.set('businessDate', businessDate)
      if (billerCode) params.set('billerCode', billerCode)
      const query = params.toString()
      return apiClient.get<ReconciliationReportDto[]>(
        `/support/reconciliation/reports${query ? `?${query}` : ''}`,
        { signal },
      )
    },
  })
}

/** A single report with its differences. Fetches nothing while `id` is null. */
export function useReconciliationReport(id: string | null) {
  return useQuery({
    queryKey: [...RECONCILIATION_QUERY_KEY, 'detail', id],
    queryFn: ({ signal }) =>
      apiClient.get<ReconciliationReportDto>(`/support/reconciliation/reports/${id}`, { signal }),
    enabled: id !== null,
  })
}

export interface ImportSettlementVariables {
  billerCode: string
  /** yyyy-mm-dd */
  businessDate: string
  file: File
}

export function useImportSettlement() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ billerCode, businessDate, file }: ImportSettlementVariables) => {
      const form = new FormData()
      form.append('billerCode', billerCode)
      form.append('businessDate', businessDate)
      form.append('file', file)
      return apiClient.postForm<ReconciliationReportDto>('/support/reconciliation/import', form)
    },
    meta: { inlineErrors: true },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: RECONCILIATION_QUERY_KEY })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
  })
}
