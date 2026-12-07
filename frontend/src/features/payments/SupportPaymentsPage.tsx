import { FileSearch } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function SupportPaymentsPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Support payments"
        description="Search payments by reference, review event history, and approve or reject refunds."
      />
      <EmptyState
        icon={FileSearch}
        title="Coming in Phase 2"
        description="Owner: B · FR-20, FR-27 (Support payment lookup and refund decisions)"
      />
    </div>
  )
}
