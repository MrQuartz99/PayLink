import Decimal from 'decimal.js'
import { z } from 'zod'

/**
 * Money helpers using decimal.js end-to-end. Never convert monetary strings with Number() or
 * parseFloat().
 */
export function parseMoney(value: string): Decimal {
  return new Decimal(value.trim())
}

export function addMoney(a: string, b: string): string {
  return parseMoney(a).plus(parseMoney(b)).toFixed(2)
}

export function splitMoney(value: string): { whole: string; decimals: string } {
  const fixed = parseMoney(value).toFixed(2)
  const [intPart, decPart] = fixed.split('.')
  const formattedInt = intPart.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  return {
    whole: formattedInt,
    decimals: `.${decPart}`,
  }
}

export function formatMoney(
  value: string,
  options?: { sign?: '+' | '-' | 'none'; includeCurrency?: boolean },
): string {
  const { whole, decimals } = splitMoney(value)
  const numberText = `${whole}${decimals}`
  const signPrefix =
    options?.sign === '+' ? '+ ' : options?.sign === '-' ? '− ' : ''
  const currencySuffix = options?.includeCurrency ? ' EGP' : ''
  return `${signPrefix}${numberText}${currencySuffix}`
}

export function moneySchema(bounds?: { min?: string; max?: string }) {
  return z
    .string()
    .trim()
    .regex(/^\d{1,9}(\.\d{1,2})?$/, 'Enter a valid amount with up to 2 decimal places')
    .refine(
      (val) => {
        if (!bounds?.min) return true
        return parseMoney(val).gte(parseMoney(bounds.min))
      },
      { message: `Amount must be at least ${bounds?.min ?? '0.00'} EGP` },
    )
    .refine(
      (val) => {
        if (!bounds?.max) return true
        return parseMoney(val).lte(parseMoney(bounds.max))
      },
      { message: `Amount must be at most ${bounds?.max ?? '0.00'} EGP` },
    )
}
