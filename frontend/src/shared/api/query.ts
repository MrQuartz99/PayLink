import { MutationCache, QueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { ApiError } from '@/shared/api/client'
import { getFriendlyErrorMessage } from '@/shared/api/errorMessages'

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      retry: (failureCount, error) => {
        if (error instanceof ApiError && error.status >= 400 && error.status < 500) {
          return false
        }
        return failureCount < 2
      },
      refetchOnWindowFocus: false,
    },
  },
  mutationCache: new MutationCache({
    onError: (error, _variables, _context, mutation) => {
      // Forms that show the error inline set meta.inlineErrors to skip this global toast.
      if (mutation.meta?.inlineErrors) {
        return
      }
      if (error instanceof ApiError) {
        toast.error(getFriendlyErrorMessage(error.code, error.detail))
      } else {
        toast.error(getFriendlyErrorMessage('INTERNAL_ERROR'))
      }
    },
  }),
})
