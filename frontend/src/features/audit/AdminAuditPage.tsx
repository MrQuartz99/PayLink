import { Activity } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function AdminAuditPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Audit log"
        description="Read-only trail of every money movement and administrative action."
      />
      <EmptyState
        icon={Activity}
        title="Coming in Phase 2"
        description="Owner: A · FR-25, NFR-5 (Immutable audit log viewer)"
      />
    </div>
  )
}
