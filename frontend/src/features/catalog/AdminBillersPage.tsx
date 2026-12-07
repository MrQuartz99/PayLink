import { Building2 } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function AdminBillersPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Manage billers"
        description="Configure billers, services, required input fields, limits, and active state."
      />
      <EmptyState
        icon={Building2}
        title="Coming in Phase 2"
        description="Owner: A · FR-6, FR-7 (Catalog administration)"
      />
    </div>
  )
}
