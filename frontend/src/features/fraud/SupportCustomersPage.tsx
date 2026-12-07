import { ShieldAlert } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function SupportCustomersPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Customer fraud controls"
        description="Find customer accounts and block or unblock with an audited reason."
      />
      <EmptyState
        icon={ShieldAlert}
        title="Coming in Phase 2"
        description="Owner: D · FR-21 (Support block and unblock)"
      />
    </div>
  )
}
