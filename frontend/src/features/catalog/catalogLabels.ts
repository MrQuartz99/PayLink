import type { BillerCategory } from '@/shared/api/types/common'
import { ApiError } from '@/shared/api/client'

export const CATEGORY_LABELS: Record<BillerCategory, string> = {
  ELECTRICITY: 'Electricity',
  WATER: 'Water',
  MOBILE_TOPUP: 'Mobile top-up',
  INTERNET: 'Internet',
}

export const CATEGORIES = Object.keys(CATEGORY_LABELS) as BillerCategory[]

/** Same rules as the backend (#32): codes are fixed after creation, so get them right first time. */
export const BILLER_CODE_PATTERN = /^[A-Z][A-Z0-9_]{2,19}$/
export const SERVICE_CODE_PATTERN = /^[A-Z][A-Z0-9_]{2,29}$/
export const FIELD_NAME_PATTERN = /^[a-z][a-z0-9_]{1,39}$/

/** A server field path like inputFields[1].name becomes react-hook-form's inputFields.1.name. */
export function toFormPath(field: string): string {
  return field.replace(/\[(\d+)\]/g, '.$1')
}

export function errorMessage(error: unknown, fallback: string): string {
  return error instanceof ApiError ? error.message : fallback
}

export function describedBy(id: string, error?: string, hint?: string): string | undefined {
  if (error) return `${id}-error`
  return hint ? `${id}-hint` : undefined
}
