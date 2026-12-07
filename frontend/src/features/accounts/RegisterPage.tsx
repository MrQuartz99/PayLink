import { UserPlus } from 'lucide-react'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { EmptyState } from '@/shared/components/EmptyState'
import { PageHeader } from '@/shared/components/PageHeader'

export function RegisterPage() {
  return (
    <div className="mx-auto max-w-2xl space-y-6 p-6 lg:p-10">
      <PageHeader
        title="Create customer account"
        description="Register for a PayLink wallet and bill payment account."
      />
      <EmptyState
        icon={UserPlus}
        title="Coming in Phase 2"
        description="Owner: A · FR-1 (Customer registration)"
        action={
          <Button variant="outline" nativeButton={false} render={<Link to="/login" />}>
            Back to sign in
          </Button>
        }
      />
    </div>
  )
}
