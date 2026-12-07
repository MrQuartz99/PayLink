import type { ReactNode } from 'react'
import { Link } from 'react-router'
import {
  Breadcrumb,
  BreadcrumbItem,
  BreadcrumbLink,
  BreadcrumbList,
  BreadcrumbPage,
  BreadcrumbSeparator,
} from '@/components/ui/breadcrumb'
import { cn } from '@/lib/utils'

export interface BreadcrumbSegment {
  label: string
  to?: string
}

interface PageHeaderProps {
  title: string
  description?: string
  eyebrow?: string
  density?: 'customer' | 'compact'
  actions?: ReactNode
  breadcrumbs?: BreadcrumbSegment[]
}

export function PageHeader({
  title,
  description,
  eyebrow,
  density = 'customer',
  actions,
  breadcrumbs,
}: PageHeaderProps) {
  const isCompact = density === 'compact'

  return (
    <div className="flex flex-col gap-2">
      {breadcrumbs && breadcrumbs.length > 0 && (
        <Breadcrumb>
          <BreadcrumbList className="text-[13px]">
            {breadcrumbs.map((crumb, index) => {
              const isLast = index === breadcrumbs.length - 1
              return (
                <BreadcrumbItem key={crumb.label}>
                  {index > 0 && <BreadcrumbSeparator />}
                  {isLast || !crumb.to ? (
                    <BreadcrumbPage>{crumb.label}</BreadcrumbPage>
                  ) : (
                    <BreadcrumbLink render={<Link to={crumb.to} />}>
                      {crumb.label}
                    </BreadcrumbLink>
                  )}
                </BreadcrumbItem>
              )
            })}
          </BreadcrumbList>
        </Breadcrumb>
      )}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div className="space-y-1">
          {eyebrow && (
            <p className="text-[15px] text-muted-foreground">{eyebrow}</p>
          )}
          <h1
            className={cn(
              isCompact
                ? 'text-[28px] leading-tight font-semibold tracking-[-0.02em]'
                : 'text-[40px] leading-[1.02] font-medium tracking-[-0.035em] sm:text-[46px]',
            )}
          >
            {title}
          </h1>
          {description && (
            <p className="text-[15px] text-muted-foreground">{description}</p>
          )}
        </div>
        {actions && <div className="flex shrink-0 items-center gap-2.5">{actions}</div>}
      </div>
    </div>
  )
}
