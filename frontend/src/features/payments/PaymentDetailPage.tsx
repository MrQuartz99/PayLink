import { FileText } from 'lucide-react'
import { useParams } from 'react-router'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function PaymentDetailPage() {
  const { ref } = useParams()

  return (
    <div className="space-y-6">
      <PageHeader
        title={`Payment ${ref ?? ''}`}
        description="Summary, status timeline, and refund actions."
      />
      <EmptyState
        icon={FileText}
        title="Coming in Phase 2"
        description="Owner: B · FR-11, FR-27 (Payment detail and status timeline)"
      />
    </div>
  )
}
