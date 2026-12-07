import { Gauge } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function AdminLimitsPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Fraud limits"
        description="Configure single-payment, daily tier, and velocity fraud thresholds at runtime."
      />
      <EmptyState
        icon={Gauge}
        title="Coming in Phase 2"
        description="Owner: D · FR-18, FR-19, FR-24 (Fraud limits configuration)"
      />
    </div>
  )
}
