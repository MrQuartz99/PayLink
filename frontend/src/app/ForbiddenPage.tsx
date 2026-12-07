import { ShieldX } from 'lucide-react'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { getAuthSession, roleHomePath } from '@/shared/auth/authStore'

export function ForbiddenPage() {
  const session = getAuthSession()
  const home = session ? roleHomePath(session.role) : '/login'

  return (
    <div className="flex min-h-[60vh] items-center justify-center p-6">
      <Card className="w-full max-w-md items-center text-center">
        <div className="flex size-14 items-center justify-center rounded-full bg-danger-tint text-danger">
          <ShieldX className="size-6" aria-hidden="true" />
        </div>
        <p className="font-mono text-[13px] font-medium text-muted-foreground">403 · Forbidden</p>
        <h1 className="text-[22px] font-semibold tracking-[-0.02em]">Access restricted</h1>
        <p className="text-[15px] text-muted-foreground">
          Your current role does not have permission to view this page.
        </p>
        <Button className="mt-2" nativeButton={false} render={<Link to={home} />}>
          Go to your home page
        </Button>
      </Card>
    </div>
  )
}
