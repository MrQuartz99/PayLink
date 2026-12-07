import { UserCheck } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function AdminCustomersPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Customers"
        description="Review customer KYC verification tiers and upgrade eligible accounts."
      />
      <EmptyState
        icon={UserCheck}
        title="Coming in Phase 2"
        description="Owner: A · FR-2 (Admin customer verification)"
      />
    </div>
  )
}
