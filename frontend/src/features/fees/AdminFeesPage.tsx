import { useMemo, useState } from 'react'
import {
  CalendarClock,
  MoreHorizontal,
  Pencil,
  Percent,
  Plus,
  Power,
  PowerOff,
} from 'lucide-react'
import { toast } from 'sonner'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { useBillers } from '@/features/catalog/api'
import { errorMessage } from '@/features/catalog/catalogLabels'
import { FeeRuleSheet } from '@/features/fees/components/FeeRuleSheet'
import { PromotionSheet } from '@/features/fees/components/PromotionSheet'
import {
  buildServiceIndex,
  describeFee,
  describeTiers,
  formatWindow,
  promotionState,
  promotionToRequest,
  RULE_TYPE_LABELS,
  ruleToRequest,
} from '@/features/fees/feeLabels'
import { useFeeCatalog, useSaveFeeRule, useSavePromotion } from '@/features/fees/api'
import type { FeeRuleDto, PromotionDto } from '@/shared/api/types/fees'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { DataTable, type DataTableColumn } from '@/shared/components/DataTable'
import { EmptyState } from '@/shared/components/EmptyState'
import { ErrorState } from '@/shared/components/ErrorState'
import { PageHeader } from '@/shared/components/PageHeader'
import { StatusBadge } from '@/shared/components/StatusBadge'

type Tab = 'rules' | 'promotions'

type ToggleTarget = { kind: 'rule'; rule: FeeRuleDto } | { kind: 'promotion'; promotion: PromotionDto }

const PROMOTION_STATE_LABELS = {
  ACTIVE: 'ACTIVE',
  SCHEDULED: 'SCHEDULED',
  ENDED: 'ENDED',
  DISABLED: 'DISABLED',
} as const

/** FR-16 / FR-24: service fee rules and biller zero-fee promotions. Changes apply to the next quote. */
export function AdminFeesPage() {
  const [tab, setTab] = useState<Tab>('rules')
  const catalogQuery = useFeeCatalog()
  const billersQuery = useBillers()
  const saveRule = useSaveFeeRule()
  const savePromotion = useSavePromotion()

  const [ruleSheet, setRuleSheet] = useState<{ open: boolean; rule: FeeRuleDto | null }>({
    open: false,
    rule: null,
  })
  const [promotionSheet, setPromotionSheet] = useState<{
    open: boolean
    promotion: PromotionDto | null
  }>({ open: false, promotion: null })
  const [toToggle, setToToggle] = useState<ToggleTarget | null>(null)

  const billers = useMemo(() => billersQuery.data?.items ?? [], [billersQuery.data])
  const index = useMemo(() => buildServiceIndex(billers), [billers])
  const rules = catalogQuery.data?.rules ?? []
  const promotions = catalogQuery.data?.promotions ?? []
  const [now] = useState(() => new Date())

  async function confirmToggle(reason?: string) {
    if (!toToggle || !reason) return
    try {
      if (toToggle.kind === 'rule') {
        const active = !toToggle.rule.active
        await saveRule.mutateAsync({
          id: toToggle.rule.id,
          ...ruleToRequest(toToggle.rule, active, reason),
        })
        toast.success(`Fee rule ${active ? 'activated' : 'deactivated'}`)
      } else {
        const active = !toToggle.promotion.active
        await savePromotion.mutateAsync({
          id: toToggle.promotion.id,
          ...promotionToRequest(toToggle.promotion, active, reason),
        })
        toast.success(`Promotion ${active ? 'activated' : 'deactivated'}`)
      }
      setToToggle(null)
    } catch (error) {
      toast.error(errorMessage(error, 'Could not change the status. Please try again.'))
    }
  }

  const ruleColumns: DataTableColumn<FeeRuleDto>[] = [
      {
        id: 'service',
        header: 'Service',
        cell: ({ row }) => {
          const info = index.services.get(row.original.serviceId)
          return (
            <span className="flex flex-col">
              <span className="font-medium">{info?.serviceName ?? row.original.serviceCode}</span>
              <span className="font-mono text-[13px] text-muted-foreground">
                {row.original.serviceCode}
              </span>
              {info && <span className="text-[13px] text-muted-foreground">{info.billerName}</span>}
            </span>
          )
        },
      },
      {
        id: 'strategy',
        header: 'Strategy',
        cell: ({ row }) => <Badge variant="outline">{RULE_TYPE_LABELS[row.original.type]}</Badge>,
      },
      {
        id: 'fee',
        header: 'Fee',
        cell: ({ row }) => (
          <span className="flex max-w-xs flex-col gap-1">
            <span className="tabular-nums">{describeFee(row.original)}</span>
            {row.original.type === 'TIERED' && row.original.tiers && (
              <ul className="space-y-0.5 text-[13px] text-muted-foreground tabular-nums">
                {describeTiers(row.original.tiers).map((line) => (
                  <li key={line}>{line}</li>
                ))}
              </ul>
            )}
          </span>
        ),
      },
      {
        id: 'status',
        header: 'Status',
        cell: ({ row }) => <StatusBadge status={row.original.active ? 'ACTIVE' : 'DISABLED'} />,
      },
      {
        id: 'actions',
        header: () => <span className="sr-only">Actions</span>,
        cell: ({ row }) => (
          <DropdownMenu>
            <DropdownMenuTrigger
              render={
                <Button
                  variant="ghost"
                  size="icon-sm"
                  aria-label={`Actions for ${index.services.get(row.original.serviceId)?.serviceName ?? row.original.serviceCode}`}
                />
              }
            >
              <MoreHorizontal className="size-4" aria-hidden="true" />
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-52">
              <DropdownMenuItem onClick={() => setRuleSheet({ open: true, rule: row.original })}>
                <Pencil className="size-4" aria-hidden="true" />
                Edit rule
              </DropdownMenuItem>
              <DropdownMenuItem onClick={() => setToToggle({ kind: 'rule', rule: row.original })}>
                {row.original.active ? (
                  <PowerOff className="size-4" aria-hidden="true" />
                ) : (
                  <Power className="size-4" aria-hidden="true" />
                )}
                {row.original.active ? 'Deactivate' : 'Activate'}
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        ),
      },
  ]

  const promotionColumns: DataTableColumn<PromotionDto>[] = [
      {
        id: 'name',
        header: 'Promotion',
        cell: ({ row }) => <span className="font-medium">{row.original.name}</span>,
      },
      {
        id: 'biller',
        header: 'Biller',
        cell: ({ row }) => (
          <span className="text-muted-foreground">
            {index.billersById.get(row.original.billerId)?.name ?? 'Unknown biller'}
          </span>
        ),
      },
      {
        id: 'window',
        header: 'Window',
        cell: ({ row }) => (
          <time
            dateTime={row.original.startsAt}
            className="whitespace-nowrap tabular-nums text-[13px] text-muted-foreground"
          >
            {formatWindow(row.original.startsAt, row.original.endsAt)}
          </time>
        ),
      },
      {
        id: 'state',
        header: 'State',
        cell: ({ row }) => {
          const state = promotionState(row.original, now)
          return <StatusBadge status={PROMOTION_STATE_LABELS[state]} />
        },
      },
      {
        id: 'actions',
        header: () => <span className="sr-only">Actions</span>,
        cell: ({ row }) => (
          <DropdownMenu>
            <DropdownMenuTrigger
              render={
                <Button variant="ghost" size="icon-sm" aria-label={`Actions for ${row.original.name}`} />
              }
            >
              <MoreHorizontal className="size-4" aria-hidden="true" />
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-52">
              <DropdownMenuItem
                onClick={() => setPromotionSheet({ open: true, promotion: row.original })}
              >
                <Pencil className="size-4" aria-hidden="true" />
                Edit promotion
              </DropdownMenuItem>
              <DropdownMenuItem
                onClick={() => setToToggle({ kind: 'promotion', promotion: row.original })}
              >
                {row.original.active ? (
                  <PowerOff className="size-4" aria-hidden="true" />
                ) : (
                  <Power className="size-4" aria-hidden="true" />
                )}
                {row.original.active ? 'Deactivate' : 'Activate'}
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        ),
      },
  ]

  const isRulesTab = tab === 'rules'
  const pending = saveRule.isPending || savePromotion.isPending

  return (
    <div className="space-y-6">
      <PageHeader
        density="compact"
        title="Fee rules"
        description="Service fees and zero-fee promotions. Changes apply to the next quote immediately."
        actions={
          <Button
            type="button"
            onClick={() =>
              isRulesTab
                ? setRuleSheet({ open: true, rule: null })
                : setPromotionSheet({ open: true, promotion: null })
            }
          >
            <Plus className="size-4" aria-hidden="true" />
            {isRulesTab ? 'New fee rule' : 'New promotion'}
          </Button>
        }
      />

      <Tabs value={tab} onValueChange={(value) => setTab(value as Tab)}>
        <TabsList aria-label="Fee configuration">
          <TabsTrigger value="rules">Fee rules ({rules.length})</TabsTrigger>
          <TabsTrigger value="promotions">Promotions ({promotions.length})</TabsTrigger>
        </TabsList>
      </Tabs>

      {catalogQuery.isError ? (
        <ErrorState error={catalogQuery.error} onRetry={() => void catalogQuery.refetch()} />
      ) : isRulesTab ? (
        <DataTable
          columns={ruleColumns}
          data={rules}
          isLoading={catalogQuery.isLoading}
          emptyState={
            <EmptyState
              icon={Percent}
              title="No fee rules yet"
              description="Services without a rule charge no PayLink fee. Add a rule to start charging one."
              action={
                <Button type="button" variant="outline" onClick={() => setRuleSheet({ open: true, rule: null })}>
                  <Plus className="size-4" aria-hidden="true" />
                  New fee rule
                </Button>
              }
            />
          }
        />
      ) : (
        <DataTable
          columns={promotionColumns}
          data={promotions}
          isLoading={catalogQuery.isLoading}
          emptyState={
            <EmptyState
              icon={CalendarClock}
              title="No promotions yet"
              description="A promotion waives the PayLink fee for a biller's services during its window."
              action={
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => setPromotionSheet({ open: true, promotion: null })}
                >
                  <Plus className="size-4" aria-hidden="true" />
                  New promotion
                </Button>
              }
            />
          }
        />
      )}

      <FeeRuleSheet
        open={ruleSheet.open}
        onOpenChange={(open) => setRuleSheet((current) => ({ ...current, open }))}
        rule={ruleSheet.rule}
        billers={billers}
      />
      <PromotionSheet
        open={promotionSheet.open}
        onOpenChange={(open) => setPromotionSheet((current) => ({ ...current, open }))}
        promotion={promotionSheet.promotion}
        billers={billers}
      />

      <ConfirmDialog
        open={toToggle !== null}
        onOpenChange={(open) => {
          if (!open) setToToggle(null)
        }}
        title={
          toToggle?.kind === 'rule'
            ? toToggle.rule.active
              ? 'Deactivate this fee rule?'
              : 'Activate this fee rule?'
            : toToggle?.kind === 'promotion' && toToggle.promotion.active
              ? 'Deactivate this promotion?'
              : 'Activate this promotion?'
        }
        description={
          toToggle?.kind === 'rule' && toToggle.rule.active
            ? 'The service stops charging this fee from the next quote. Payments already made keep their recorded fee.'
            : toToggle?.kind === 'promotion' && toToggle.promotion.active
              ? 'The zero-fee window stops applying from now on. This is recorded in the audit log.'
              : 'The change applies from the next quote and is recorded in the audit log.'
        }
        confirmLabel={toToggle && isActive(toToggle) ? 'Deactivate' : 'Activate'}
        destructive={toToggle !== null && isActive(toToggle)}
        requireReason
        isPending={pending}
        onConfirm={confirmToggle}
      />
    </div>
  )
}

function isActive(target: ToggleTarget): boolean {
  return target.kind === 'rule' ? target.rule.active : target.promotion.active
}
