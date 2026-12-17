import type { Money } from '@/shared/api/types/common'

// draft, owner A (FR-25)
export interface AuditLogDto {
  id: string
  actor: string
  actorRole: string
  action: string
  entityType: string
  entityId: string
  /** Set for money movements, null for admin actions. */
  amount: Money | null
  reason: string | null
  occurredAt: string
}
