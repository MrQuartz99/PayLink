import { UserPlus } from 'lucide-react'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function AgentPayPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Agent pay"
        description="Pay a bill on behalf of a customer and track commissions earned."
      />
      <EmptyState
        icon={UserPlus}
        title="Coming in Phase 2"
        description="Owner: C · FR-17 (Agent-assisted payment and commission)"
      />
    </div>
  )
}
