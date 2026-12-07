import { CreditCard } from 'lucide-react'
import { useParams } from 'react-router'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function PayBillPage() {
  const { serviceId } = useParams()

  return (
    <div className="space-y-6">
      <PageHeader
        title="Pay bill"
        description={`Service ${serviceId ?? ''}: enter details, review fees, and confirm payment.`}
      />
      <EmptyState
        icon={CreditCard}
        title="Coming in Phase 2"
        description="Owner: B · FR-8, FR-9, FR-10, FR-12 (Inquiry, fee quote, idempotent pay)"
      />
    </div>
  )
}
