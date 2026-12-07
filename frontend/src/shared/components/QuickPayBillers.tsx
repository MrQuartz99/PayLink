import { Link } from 'react-router'
import type { BillerCategory } from '@/shared/api/types/common'
import { BillerIcon } from '@/shared/components/BillerIcon'
import { IconCircle } from '@/shared/components/IconCircle'

export interface QuickPayBillerItem {
  id: string
  name: string
  category: BillerCategory
  serviceId: string
}

interface QuickPayBillersProps {
  billers: QuickPayBillerItem[]
}

/**
 * Four circular quick-pay biller shortcuts displayed inside the ink card; highlights the first
 * biller with the brand circle and keys all icons strictly by category.
 */
export function QuickPayBillers({ billers }: QuickPayBillersProps) {
  return (
    <div className="grid grid-cols-4 gap-2.5">
      {billers.slice(0, 4).map((biller, index) => {
        const isFirst = index === 0
        return (
          <Link
            key={biller.id}
            to={`/pay/${biller.serviceId}`}
            className="group flex flex-col items-center gap-2 rounded-2xl p-1 text-center text-[13px] text-ink-card-foreground/80 transition-colors hover:text-white focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
          >
            <IconCircle
              size="xl"
              tone={isFirst ? 'brand' : 'ink'}
              className="transition-transform duration-150 group-hover:scale-105"
            >
              <BillerIcon
                category={biller.category}
                onBrand={isFirst}
                onInk={!isFirst}
                className="size-6"
              />
            </IconCircle>
            <span className="max-w-full truncate font-medium">{biller.name}</span>
          </Link>
        )
      })}
    </div>
  )
}
