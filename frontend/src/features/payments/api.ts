import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiClient } from '@/shared/api/client'
import type { PageResponse, PaymentStatus } from '@/shared/api/types/common'
import type {
  AdminDashboardTotalsDto,
  BillInquiryResponse,
  InquiryRequest,
  PaymentDetailDto,
  PaymentResultDto,
  PaymentSummaryDto,
  PayRequest,
  RefundDecisionRequest,
  RefundRequestDto,
} from '@/shared/api/types/payments'

export const PAYMENTS_QUERY_KEYS = {
  all: ['payments'] as const,
  list: (page: number, size: number) => ['payments', 'list', page, size] as const,
  detail: (ref: string) => ['payments', 'detail', ref] as const,
  supportList: (filters: SupportPaymentSearchFilters) =>
    ['payments', 'support', 'list', filters] as const,
  supportDetail: (ref: string) => ['payments', 'support', 'detail', ref] as const,
  adminDashboard: (date: string) => ['payments', 'admin', 'dashboard', date] as const,
}

export interface SupportPaymentSearchFilters {
  reference?: string
  status?: PaymentStatus | ''
  billerCode?: string
  page: number
  size: number
}

export function useInquireBill() {
  return useMutation({
    mutationFn: (payload: InquiryRequest) =>
      apiClient.post<BillInquiryResponse>('/payments/inquiries', payload),
    meta: { inlineErrors: true },
  })
}

export function usePayBill() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ payload, idempotencyKey }: { payload: PayRequest; idempotencyKey: string }) =>
      apiClient.post<PaymentResultDto>('/payments', payload, { idempotencyKey }),
    meta: { inlineErrors: true },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: PAYMENTS_QUERY_KEYS.all })
      void queryClient.invalidateQueries({ queryKey: ['accounts', 'wallet'] })
      void queryClient.invalidateQueries({ queryKey: ['accounts', 'ledger'] })
    },
  })
}

export function useMyPayments(page: number, size = 20) {
  return useQuery({
    queryKey: PAYMENTS_QUERY_KEYS.list(page, size),
    queryFn: ({ signal }) =>
      apiClient.get<PageResponse<PaymentSummaryDto>>(`/payments?page=${page}&size=${size}`, {
        signal,
      }),
    placeholderData: keepPreviousData,
  })
}

export function usePaymentDetail(ref: string | undefined) {
  return useQuery({
    queryKey: PAYMENTS_QUERY_KEYS.detail(ref ?? ''),
    enabled: Boolean(ref),
    queryFn: ({ signal }) =>
      apiClient.get<PaymentDetailDto>(`/payments/${encodeURIComponent(ref ?? '')}`, { signal }),
  })
}

export function useRequestRefund(ref: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload: RefundDecisionRequest) =>
      apiClient.post<RefundRequestDto>(
        `/payments/${encodeURIComponent(ref)}/refunds`,
        payload,
      ),
    meta: { inlineErrors: true },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: PAYMENTS_QUERY_KEYS.detail(ref) })
      void queryClient.invalidateQueries({ queryKey: PAYMENTS_QUERY_KEYS.all })
    },
  })
}

export function useSupportPayments(filters: SupportPaymentSearchFilters) {
  return useQuery({
    queryKey: PAYMENTS_QUERY_KEYS.supportList(filters),
    queryFn: ({ signal }) => {
      const params = new URLSearchParams()
      if (filters.reference?.trim()) params.set('reference', filters.reference.trim())
      if (filters.status) params.set('status', filters.status)
      if (filters.billerCode?.trim()) params.set('billerCode', filters.billerCode.trim())
      params.set('page', String(filters.page))
      params.set('size', String(filters.size))
      return apiClient.get<PageResponse<PaymentSummaryDto>>(
        `/support/payments?${params.toString()}`,
        { signal },
      )
    },
    placeholderData: keepPreviousData,
  })
}

export function useSupportPaymentDetail(ref: string | null) {
  return useQuery({
    queryKey: PAYMENTS_QUERY_KEYS.supportDetail(ref ?? ''),
    enabled: Boolean(ref),
    queryFn: ({ signal }) =>
      apiClient.get<PaymentDetailDto>(`/support/payments/${encodeURIComponent(ref ?? '')}`, {
        signal,
      }),
  })
}

export function useApproveRefund() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ ref, reason }: { ref: string; reason: string }) =>
      apiClient.post<RefundRequestDto>(
        `/support/payments/${encodeURIComponent(ref)}/refunds/approve`,
        { reason },
      ),
    meta: { inlineErrors: true },
    onSuccess: (_data, variables) => {
      void queryClient.invalidateQueries({
        queryKey: PAYMENTS_QUERY_KEYS.supportDetail(variables.ref),
      })
      void queryClient.invalidateQueries({ queryKey: PAYMENTS_QUERY_KEYS.all })
      void queryClient.invalidateQueries({ queryKey: ['accounts', 'wallet'] })
      void queryClient.invalidateQueries({ queryKey: ['accounts', 'ledger'] })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
  })
}

export function useDeclineRefund() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ ref, reason }: { ref: string; reason: string }) =>
      apiClient.post<RefundRequestDto>(
        `/support/payments/${encodeURIComponent(ref)}/refunds/decline`,
        { reason },
      ),
    meta: { inlineErrors: true },
    onSuccess: (_data, variables) => {
      void queryClient.invalidateQueries({
        queryKey: PAYMENTS_QUERY_KEYS.supportDetail(variables.ref),
      })
      void queryClient.invalidateQueries({ queryKey: PAYMENTS_QUERY_KEYS.all })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
  })
}

export function useAdminDashboard(date: string) {
  return useQuery({
    queryKey: PAYMENTS_QUERY_KEYS.adminDashboard(date),
    queryFn: ({ signal }) => {
      const query = date ? `?date=${encodeURIComponent(date)}` : ''
      return apiClient.get<AdminDashboardTotalsDto>(`/admin/dashboard${query}`, { signal })
    },
  })
}
