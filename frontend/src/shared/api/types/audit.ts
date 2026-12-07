// draft, owner A (FR-25)
export interface AuditLogDto {
  id: string
  actor: string
  actorRole: string
  action: string
  entityType: string
  entityId: string
  reason: string
  occurredAt: string
}
