import { LayoutDashboard } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function AdminDashboardPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Admin dashboard"
        description="Daily payment volume, fees earned, agent commissions, and biller failure summary."
      />
      <EmptyState
        icon={LayoutDashboard}
        title="Coming in Phase 2"
        description="Owner: B · FR-28 (Daily payment and financial totals)"
      />
    </div>
  )
}
