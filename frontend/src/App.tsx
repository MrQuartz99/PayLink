import { QueryClientProvider } from '@tanstack/react-query'
import { ReactQueryDevtools } from '@tanstack/react-query-devtools'
import { RouterProvider } from 'react-router'
import { router } from '@/app/router'
import { Toaster } from '@/components/ui/sonner'
import { TooltipProvider } from '@/components/ui/tooltip'
import { queryClient } from '@/shared/api/query'
import { applyTheme } from '@/shared/theme'

const storedTheme =
  typeof window !== 'undefined' ? window.localStorage.getItem('paylink.theme') : null
if (storedTheme === 'dark' || storedTheme === 'light') {
  applyTheme(storedTheme)
} else if (
  typeof window !== 'undefined' &&
  window.matchMedia('(prefers-color-scheme: dark)').matches
) {
  applyTheme('dark')
}

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <TooltipProvider>
        <RouterProvider router={router} />
        <Toaster position="bottom-right" richColors duration={4000} />
      </TooltipProvider>
      {import.meta.env.DEV && <ReactQueryDevtools initialIsOpen={false} />}
    </QueryClientProvider>
  )
}

export default App
