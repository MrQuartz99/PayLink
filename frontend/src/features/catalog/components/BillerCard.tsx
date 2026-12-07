import { ArrowRight } from 'lucide-react'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { cn } from '@/lib/utils'
import type { BillerResponse } from '@/shared/api/types/catalog'
import type { UserRole } from '@/shared/auth/authStore'
import { BillerIcon } from '@/shared/components/BillerIcon'
import { IconCircle } from '@/shared/components/IconCircle'
import { Money } from '@/shared/components/Money'
import { StatusBadge } from '@/shared/components/StatusBadge'

interface BillerCardProps {
  biller: BillerResponse
  role: UserRole | undefined
}

export function BillerCard({ biller, role }: BillerCardProps) {
  const isAgent = role === 'AGENT'
  const count = biller.services.length

  return (
    <Card className="justify-between">
      <CardHeader className="flex flex-row items-center gap-3.5">
        <IconCircle size="lg">
          <BillerIcon category={biller.category} className="size-6" />
        </IconCircle>
        <div className="min-w-0">
          <CardTitle className="truncate">{biller.name}</CardTitle>
          <p className="text-[13px] text-muted-foreground">
            {count} {count === 1 ? 'service' : 'services'}
          </p>
        </div>
      </CardHeader>

      <CardContent className="flex flex-1 flex-col gap-3">
        {biller.services.map((service) => {
          const isDisabled = (service as { active?: boolean }).active === false
          const targetPath = isAgent
            ? `/agent/pay?serviceId=${service.id}`
            : `/pay/${service.id}`
          const ctaLabel = isAgent ? 'Pay for customer' : 'Pay'

          return (
            <div
              key={service.id}
              className={cn(
                'flex flex-col gap-3 rounded-2xl p-4',
                isDisabled ? 'bg-muted/60 opacity-75' : 'bg-surface-2',
              )}
            >
              <div className="flex items-start justify-between gap-3">
                <div className="space-y-1">
                  <p className="text-[15px] font-semibold">{service.name}</p>
                  <p className="text-[13px] text-muted-foreground">
                    Allowed:{' '}
                    <Money value={service.minAmount} size="sm" showCurrency={false} />
                    {' – '}
                    <Money value={service.maxAmount} size="sm" />
                  </p>
                </div>
                {isDisabled ? (
                  <StatusBadge status="DISABLED" />
                ) : (
                  <Button
                    size="sm"
                    nativeButton={false}
                    render={<Link to={targetPath} />}
                  >
                    {ctaLabel}
                    <ArrowRight className="size-4" aria-hidden="true" />
                  </Button>
                )}
              </div>

              {service.inputFields.length > 0 && (
                <div className="flex flex-wrap items-center gap-1.5">
                  <span className="text-[13px] text-muted-foreground">Requires:</span>
                  {service.inputFields.map((field) => (
                    <span
                      key={field.name}
                      className="rounded-full bg-card px-2.5 py-0.5 font-mono text-[13px] text-foreground"
                    >
                      {field.name}
                    </span>
                  ))}
                </div>
              )}
            </div>
          )
        })}
      </CardContent>
    </Card>
  )
}
