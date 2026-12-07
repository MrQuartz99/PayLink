// Reference page: copy this structure (api.ts hook -> page -> components; loading / empty / error states) for every new screen.
import { useMemo, useState } from 'react'
import {
  Building2,
  Droplet,
  Search,
  Smartphone,
  Wifi,
  Zap,
  type LucideIcon,
} from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { useBillers } from '@/features/catalog/api'
import { BillerCard } from '@/features/catalog/components/BillerCard'
import type { BillerCategory } from '@/shared/api/types/common'
import { getAuthSession } from '@/shared/auth/authStore'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { LoadingState } from '@/shared/components/LoadingState'
import { PageHeader } from '@/shared/components/PageHeader'

type CategoryFilter = 'ALL' | BillerCategory

const CATEGORY_CHIPS: Array<{
  value: CategoryFilter
  label: string
  icon?: LucideIcon
}> = [
  { value: 'ALL', label: 'All' },
  { value: 'ELECTRICITY', label: 'Electricity', icon: Zap },
  { value: 'WATER', label: 'Water', icon: Droplet },
  { value: 'MOBILE_TOPUP', label: 'Mobile top-up', icon: Smartphone },
  { value: 'INTERNET', label: 'Internet', icon: Wifi },
]

export function BillersPage() {
  const session = getAuthSession()
  const { data, isLoading, isError, error, refetch } = useBillers()
  const [search, setSearch] = useState('')
  const [category, setCategory] = useState<CategoryFilter>('ALL')

  const billers = useMemo(() => data?.items ?? [], [data])

  const filteredBillers = useMemo(() => {
    const query = search.trim().toLowerCase()
    return billers.filter((biller) => {
      if (category !== 'ALL' && biller.category !== category) {
        return false
      }
      if (!query) return true
      const matchesBiller =
        biller.name.toLowerCase().includes(query) ||
        biller.code.toLowerCase().includes(query)
      const matchesService = biller.services.some((s) =>
        s.name.toLowerCase().includes(query),
      )
      return matchesBiller || matchesService
    })
  }, [billers, category, search])

  const hasFilters = search.trim().length > 0 || category !== 'ALL'

  function clearFilters() {
    setSearch('')
    setCategory('ALL')
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Pay a bill"
        description="Choose a biller to see what you need and what it costs."
      />

      <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
        <div className="relative w-full lg:max-w-xs">
          <Search
            className="pointer-events-none absolute top-1/2 left-4 size-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            type="search"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search biller or service..."
            aria-label="Search biller or service"
            className="rounded-full pl-11"
          />
        </div>

        <Tabs
          value={category}
          onValueChange={(value) => setCategory(value as CategoryFilter)}
        >
          <TabsList aria-label="Filter by category" className="h-auto">
            {CATEGORY_CHIPS.map((chip) => {
              const Icon = chip.icon
              return (
                <TabsTrigger key={chip.value} value={chip.value}>
                  {Icon && <Icon className="size-4" aria-hidden="true" />}
                  <span>{chip.label}</span>
                </TabsTrigger>
              )
            })}
          </TabsList>
        </Tabs>
      </div>

      {isLoading ? (
        <LoadingState variant="cards" count={4} />
      ) : isError ? (
        <ErrorState error={error} onRetry={() => void refetch()} />
      ) : billers.length === 0 ? (
        <EmptyState
          icon={Building2}
          title="No active billers available"
          description="There are no enabled billers in the catalog right now. Check back shortly."
        />
      ) : filteredBillers.length === 0 ? (
        <EmptyState
          icon={Search}
          title="No matching billers"
          description={
            hasFilters
              ? 'No billers or services match your current search and category filter.'
              : 'No billers found.'
          }
          action={
            <Button type="button" variant="outline" onClick={clearFilters}>
              Clear filters
            </Button>
          }
        />
      ) : (
        <div className="grid grid-cols-1 gap-[18px] sm:grid-cols-2 xl:grid-cols-3">
          {filteredBillers.map((biller) => (
            <BillerCard key={biller.id} biller={biller} role={session?.role} />
          ))}
        </div>
      )}
    </div>
  )
}
