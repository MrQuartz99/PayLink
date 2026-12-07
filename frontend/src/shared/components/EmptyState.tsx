import type { ComponentType, ReactNode } from 'react'
import { Card } from '@/components/ui/card'

interface EmptyStateProps {
  icon: ComponentType<{ className?: string }>
  title: string
  description: string
  action?: ReactNode
}

export function EmptyState({ icon: Icon, title, description, action }: EmptyStateProps) {
  return (
    <Card className="items-center justify-center py-12 text-center">
      <div className="flex size-14 items-center justify-center rounded-full bg-muted text-foreground">
        <Icon className="size-6" aria-hidden="true" />
      </div>
      <div className="space-y-1.5">
        <h2 className="text-[18px] font-semibold tracking-[-0.02em]">{title}</h2>
        <p className="mx-auto max-w-md text-[15px] text-muted-foreground">{description}</p>
      </div>
      {action && <div>{action}</div>}
    </Card>
  )
}
