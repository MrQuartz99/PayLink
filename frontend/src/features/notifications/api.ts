import { useInfiniteQuery } from '@tanstack/react-query'
import { apiClient } from '@/shared/api/client'
import type { PageResponse } from '@/shared/api/types/common'
import type { NotificationChannel, NotificationDto } from '@/shared/api/types/notifications'

export const NOTIFICATIONS_PAGE_SIZE = 20
export const NOTIFICATIONS_QUERY_KEY = ['notifications', 'inbox'] as const

/** Newest first. `channel` null means all channels. Pages load on demand ("Load more"). */
export function useNotifications(channel: NotificationChannel | null) {
  return useInfiniteQuery({
    queryKey: [...NOTIFICATIONS_QUERY_KEY, { channel }],
    initialPageParam: 0,
    queryFn: ({ pageParam, signal }) => {
      const params = new URLSearchParams({
        page: String(pageParam),
        size: String(NOTIFICATIONS_PAGE_SIZE),
      })
      if (channel) params.set('channel', channel)
      return apiClient.get<PageResponse<NotificationDto>>(`/notifications?${params}`, { signal })
    },
    getNextPageParam: (lastPage) =>
      (lastPage.page + 1) * lastPage.size < lastPage.total ? lastPage.page + 1 : undefined,
  })
}
