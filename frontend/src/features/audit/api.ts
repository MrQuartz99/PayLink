import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { apiClient } from '@/shared/api/client'
import type { AuditLogDto } from '@/shared/api/types/audit'
import type { PageResponse } from '@/shared/api/types/common'

export const AUDIT_LOGS_QUERY_KEY = ['audit', 'logs'] as const
export const AUDIT_PAGE_SIZE = 15

export interface AuditFilters {
  entityType: string
  entityId: string
  actor: string
  /** yyyy-MM-dd, inclusive whole UTC day. */
  from: string
  to: string
}

export function useAuditLogs(filters: AuditFilters, page: number, enabled = true) {
  return useQuery({
    queryKey: [...AUDIT_LOGS_QUERY_KEY, { ...filters, page }],
    queryFn: ({ signal }) => {
      const params = new URLSearchParams({ page: String(page), size: String(AUDIT_PAGE_SIZE) })
      for (const [name, value] of Object.entries(filters)) {
        if (value) params.set(name, value)
      }
      return apiClient.get<PageResponse<AuditLogDto>>(`/admin/audit-logs?${params}`, { signal })
    },
    placeholderData: keepPreviousData,
    enabled,
  })
}
