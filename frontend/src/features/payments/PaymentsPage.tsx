import { History } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function PaymentsPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="My payments"
        description="Track payment statuses, inspect receipts, and request refunds."
      />
      <EmptyState
        icon={History}
        title="Coming in Phase 2"
        description="Owner: B · FR-11, FR-27 (Payment history and refund requests)"
      />
    </div>
  )
}
