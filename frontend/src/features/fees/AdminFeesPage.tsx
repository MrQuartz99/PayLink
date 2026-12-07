import { Percent } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function AdminFeesPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Fee rules & promotions"
        description="Manage fixed, percentage, tiered fee rules and scheduled promotional periods."
      />
      <EmptyState
        icon={Percent}
        title="Coming in Phase 2"
        description="Owner: D · FR-16, FR-24 (Fee strategies and promotions)"
      />
    </div>
  )
}
