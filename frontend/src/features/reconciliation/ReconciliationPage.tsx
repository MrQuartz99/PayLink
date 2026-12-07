import { ClipboardCheck } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function ReconciliationPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Reconciliation"
        description="Upload nightly biller settlement CSV files and review mismatch reports."
      />
      <EmptyState
        icon={ClipboardCheck}
        title="Coming in Phase 2"
        description="Owner: D · FR-26 (Settlement comparison and difference report)"
      />
    </div>
  )
}
