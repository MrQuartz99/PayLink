import Decimal from 'decimal.js'
import type { BillerResponse } from '@/shared/api/types/catalog'
import type {
  FeeRuleDto,
  FeeRuleRequest,
  FeeRuleType,
  FeeTierDto,
  PromotionDto,
  PromotionRequest,
} from '@/shared/api/types/fees'
import { formatMoney } from '@/shared/money'

export const RULE_TYPE_LABELS: Record<FeeRuleType, string> = {
  FIXED: 'Fixed',
  PERCENTAGE: 'Percentage',
  TIERED: 'Tiered',
}

export const RULE_TYPES = Object.keys(RULE_TYPE_LABELS) as FeeRuleType[]

export type PromotionState = 'ACTIVE' | 'SCHEDULED' | 'ENDED' | 'DISABLED'

/** Amounts in the UI: up to 9 whole digits and 2 decimals, the same as the backend Money type. */
export const MONEY_PATTERN = /^\d{1,9}(\.\d{1,2})?$/

export const dateTimeFormat = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

export interface ServiceInfo {
  serviceName: string
  billerName: string
}

/** Lookup tables built from the billers list, so rows can show names instead of ids. */
export function buildServiceIndex(billers: BillerResponse[]) {
  const services = new Map<string, ServiceInfo>()
  const billersById = new Map<string, BillerResponse>()
  for (const biller of billers) {
    billersById.set(biller.id, biller)
    for (const service of biller.services) {
      services.set(service.id, { serviceName: service.name, billerName: biller.name })
    }
  }
  return { services, billersById }
}

/** Fraction stored by the backend ("0.015") to the percent a person types ("1.5"). */
export function fractionToPercent(fraction: string): string {
  return new Decimal(fraction).times(100).toFixed()
}

/** Percent typed in the UI ("1.5") to the fraction the backend expects ("0.015"). */
export function percentToFraction(percent: string): string {
  return new Decimal(percent).div(100).toFixed()
}

/** Mirrors the backend percentage strategy: amount x rate rounded HALF_UP to 2 dp, floored at the minimum. */
export function percentageFee(amount: string, fraction: string, minFee: string | null): string {
  const calculated = new Decimal(amount).times(fraction).toDecimalPlaces(2, Decimal.ROUND_HALF_UP)
  const floor = minFee ? new Decimal(minFee) : new Decimal(0)
  return Decimal.max(calculated, floor).toFixed(2)
}

/** Mirrors the backend tiered strategy: the first bracket whose upper bound covers the amount. */
export function tieredFee(amount: string, tiers: FeeTierDto[]): string | null {
  const value = new Decimal(amount)
  const bounded = tiers
    .filter((tier) => tier.upTo !== null)
    .sort((a, b) => new Decimal(a.upTo as string).comparedTo(new Decimal(b.upTo as string)))
  const open = tiers.find((tier) => tier.upTo === null)
  const match = bounded.find((tier) => value.lte(new Decimal(tier.upTo as string)))
  return (match ?? open)?.fee ?? null
}

/** Short sentence for the table: "2.50 EGP per payment", "1.5% (minimum 1.00 EGP)". */
export function describeFee(rule: FeeRuleDto): string {
  if (rule.type === 'FIXED') {
    return `${formatMoney(rule.fixedAmount ?? '0')} EGP per payment`
  }
  if (rule.type === 'PERCENTAGE') {
    const percent = fractionToPercent(rule.percentageRate ?? '0')
    return rule.minFee
      ? `${percent}% (minimum ${formatMoney(rule.minFee)} EGP)`
      : `${percent}% of the bill`
  }
  const count = rule.tiers?.length ?? 0
  return `${count} ${count === 1 ? 'tier' : 'tiers'}`
}

/** Compact bracket lines shown under a tiered rule, e.g. "up to 200.00: 2.00" and "above: 5.00". */
export function describeTiers(tiers: FeeTierDto[]): string[] {
  const bounded = tiers.filter((tier) => tier.upTo !== null)
  const open = tiers.find((tier) => tier.upTo === null)
  const lines = bounded.map((tier) => `up to ${formatMoney(tier.upTo ?? '0')}: ${formatMoney(tier.fee)}`)
  if (open) {
    const lastBound = bounded.at(-1)?.upTo
    const prefix = lastBound ? `above ${formatMoney(lastBound)}` : 'all amounts'
    lines.push(`${prefix}: ${formatMoney(open.fee)}`)
  }
  return lines
}

export function promotionState(promotion: PromotionDto, now: Date): PromotionState {
  if (!promotion.active) return 'DISABLED'
  if (now < new Date(promotion.startsAt)) return 'SCHEDULED'
  if (now > new Date(promotion.endsAt)) return 'ENDED'
  return 'ACTIVE'
}

export function formatWindow(startsAt: string, endsAt: string): string {
  return `${dateTimeFormat.format(new Date(startsAt))} to ${dateTimeFormat.format(new Date(endsAt))}`
}

/** ISO string to the value a datetime-local input expects, in the user's own time zone. */
export function toLocalInputValue(iso: string): string {
  const date = new Date(iso)
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/** datetime-local value (the user's local time) to an ISO string in UTC. */
export function fromLocalInputValue(local: string): string {
  return new Date(local).toISOString()
}

/** Rebuilds a full request from a stored rule, used to flip its active flag. */
export function ruleToRequest(rule: FeeRuleDto, active: boolean, reason?: string): FeeRuleRequest {
  return {
    serviceId: rule.serviceId,
    type: rule.type,
    fixedAmount: rule.fixedAmount,
    percentageRate: rule.percentageRate,
    minFee: rule.minFee,
    tiers: rule.tiers,
    active,
    ...(reason ? { reason } : {}),
  }
}

/** Rebuilds a full request from a stored promotion, used to flip its active flag. */
export function promotionToRequest(
  promotion: PromotionDto,
  active: boolean,
  reason?: string,
): PromotionRequest {
  return {
    billerId: promotion.billerId,
    name: promotion.name,
    startsAt: promotion.startsAt,
    endsAt: promotion.endsAt,
    active,
    ...(reason ? { reason } : {}),
  }
}
