#!/usr/bin/env bash
# Local deployment of the full PayLink stack (brief section 4 item 6).
#
# Run from the repository root on the deploy machine (the self-hosted runner, or a team laptop):
#   bash scripts/deploy-local.sh
#
# Steps: back up the database, keep the running images as ":rollback", build and start the new
# stack, run the health check, and roll back to the ":rollback" images if the check fails.
# Rollback by hand: bash scripts/deploy-local.sh --rollback
set -euo pipefail

PROJECT="${PAYLINK_COMPOSE_PROJECT:-paylink}"
BUILT_SERVICES="backend frontend mock-billers"
BACKEND_HEALTH_URL="${PAYLINK_BACKEND_HEALTH_URL:-http://localhost:8080/actuator/health}"
FRONTEND_HEALTH_URL="${PAYLINK_FRONTEND_HEALTH_URL:-http://localhost:5173/health}"
HEALTH_ATTEMPTS="${PAYLINK_HEALTH_ATTEMPTS:-30}"
HEALTH_DELAY_SECONDS="${PAYLINK_HEALTH_DELAY_SECONDS:-5}"
BACKUP_DIR="${PAYLINK_BACKUP_DIR:-$HOME/paylink-backups}"

compose() { docker compose -p "$PROJECT" "$@"; }
log() { printf '[deploy] %s\n' "$*"; }

health_check() {
  local attempt
  for attempt in $(seq 1 "$HEALTH_ATTEMPTS"); do
    if curl --fail --silent --show-error "$BACKEND_HEALTH_URL" | grep -q '"status":"UP"' \
        && curl --fail --silent --show-error --output /dev/null "$FRONTEND_HEALTH_URL"; then
      log "health check passed (attempt $attempt)"
      return 0
    fi
    sleep "$HEALTH_DELAY_SECONDS"
  done
  log "health check FAILED after $HEALTH_ATTEMPTS attempts"
  return 1
}

backup_database() {
  if docker ps --format '{{.Names}}' | grep -qx paylink-postgres; then
    mkdir -p "$BACKUP_DIR"
    local file="$BACKUP_DIR/paylink-$(date +%Y%m%d-%H%M%S).sql"
    docker exec paylink-postgres pg_dump -U "${POSTGRES_USER:-paylink}" "${POSTGRES_DB:-paylink}" > "$file"
    log "database backed up to $file"
  else
    log "no running database: first deploy, nothing to back up"
  fi
}

keep_current_images() {
  local service
  for service in $BUILT_SERVICES; do
    if docker image inspect "$PROJECT-$service:latest" > /dev/null 2>&1; then
      docker tag "$PROJECT-$service:latest" "$PROJECT-$service:rollback"
    fi
  done
}

rollback() {
  local service
  for service in $BUILT_SERVICES; do
    if ! docker image inspect "$PROJECT-$service:rollback" > /dev/null 2>&1; then
      log "no :rollback image for $service; cannot roll back automatically"
      return 1
    fi
  done
  log "rolling back to the previous images"
  for service in $BUILT_SERVICES; do
    docker tag "$PROJECT-$service:rollback" "$PROJECT-$service:latest"
  done
  compose up --detach --no-build --wait --wait-timeout 300
  health_check
}

if [[ "${1:-}" == "--rollback" ]]; then
  rollback
  exit $?
fi

log "deploying commit $(git rev-parse --short HEAD)"
backup_database
keep_current_images

if compose up --detach --build --wait --wait-timeout 300 && health_check; then
  compose ps
  log "deploy succeeded"
  exit 0
fi

compose ps || true
compose logs --no-color --tail 100 backend || true
if rollback; then
  log "deploy failed; previous version restored and healthy"
else
  log "deploy failed and rollback did not pass the health check; see docs/phase-2/deployment.md"
fi
exit 1
