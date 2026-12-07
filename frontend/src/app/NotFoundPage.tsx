import { Compass } from 'lucide-react'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { getAuthSession, roleHomePath } from '@/shared/auth/authStore'

export function NotFoundPage() {
  const session = getAuthSession()
  const home = session ? roleHomePath(session.role) : '/login'

  return (
    <div className="flex min-h-screen items-center justify-center bg-background p-6">
      <Card className="w-full max-w-md items-center text-center">
        <div className="flex size-14 items-center justify-center rounded-full bg-muted text-muted-foreground">
          <Compass className="size-6" aria-hidden="true" />
        </div>
        <p className="font-mono text-[13px] font-medium text-muted-foreground">404 · Not found</p>
        <h1 className="text-[22px] font-semibold tracking-[-0.02em]">Page not found</h1>
        <p className="text-[15px] text-muted-foreground">
          The page you requested does not exist or has moved.
        </p>
        <Button className="mt-2" nativeButton={false} render={<Link to={home} />}>
          Return home
        </Button>
      </Card>
    </div>
  )
}
