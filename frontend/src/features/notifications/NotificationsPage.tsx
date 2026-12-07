import { Bell } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function NotificationsPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Notifications"
        description="In-app delivery log for payment confirmations, failures, and refunds."
      />
      <EmptyState
        icon={Bell}
        title="Coming in Phase 2"
        description="Owner: D · FR-22, FR-23 (Notifications)"
      />
    </div>
  )
}
