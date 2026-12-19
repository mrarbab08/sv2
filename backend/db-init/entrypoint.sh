#!/usr/bin/env bash
# ---------------------------------------------------------------------------
# One-shot database initialization for Classroom Observation / S-Implify.
#
# Runs only on a truly fresh SQL Server volume:
#   * simplify_db does not exist  -> create it and apply the SQL scripts in order
#   * simplify_db exists and is initialized (dbo.Users present) -> no-op
#   * simplify_db exists but is not initialized -> fail loudly, never overwrite
#
# Every sqlcmd invocation uses -b so a SQL error aborts this script (and the
# compose service) instead of leaving a half-initialized database behind.
# ---------------------------------------------------------------------------
set -Eeuo pipefail

SQLCMD="${SQLCMD:-/opt/mssql-tools18/bin/sqlcmd}"
DB_HOST="${DB_HOST:-db}"
DB_NAME="${DB_NAME:-simplify_db}"
SA_PASSWORD="${MSSQL_SA_PASSWORD:?MSSQL_SA_PASSWORD is required}"

SQL_FILES=(
  complete_schema
  seed_data
  classroom_observation_schema
  classroom_observation_v5
  classroom_observation_seed
  classroom_observation_year_scope
  classroom_observation_teacher_identity_v2
  user_role_feature_access
)

# Additive, idempotent migrations also applied to an already-initialized DB.
MIGRATIONS=(
  classroom_observation_teacher_identity_v2
  user_role_feature_access
)

log() { printf '[db-init] %s\n' "$*"; }

export SQLCMDPASSWORD="$SA_PASSWORD"
base=("$SQLCMD" -S "$DB_HOST" -U sa -C -l 5)

log "waiting for SQL Server at ${DB_HOST}..."
reachable=0
for attempt in $(seq 1 60); do
  if "${base[@]}" -Q "SELECT 1" >/dev/null 2>&1; then
    reachable=1
    break
  fi
  sleep 2
done
if [ "$reachable" -ne 1 ]; then
  log "ERROR: SQL Server at ${DB_HOST} did not become reachable."
  exit 1
fi
log "SQL Server is reachable."

scalar() {
  "${base[@]}" -b -h -1 -W -Q "SET NOCOUNT ON; $1" | tr -d '[:space:]'
}

db_exists="$(scalar "SELECT CASE WHEN DB_ID('${DB_NAME}') IS NULL THEN 0 ELSE 1 END;")"
if [ "$db_exists" = "1" ]; then
  initialized="$(scalar "SELECT CASE WHEN OBJECT_ID('${DB_NAME}.dbo.Users','U') IS NULL THEN 0 ELSE 1 END;")"
  if [ "$initialized" = "1" ]; then
    # Never reseed or overwrite an initialized database. Only the additive,
    # idempotent migrations below are applied, so a redeploy can add schema
    # that a new application version validates at startup.
    log "${DB_NAME} is already initialized; applying additive migrations only."
    for file in "${MIGRATIONS[@]}"; do
      log "applying migration ${file}.sql"
      "${base[@]}" -b -I -d "$DB_NAME" -i "/sql/${file}.sql"
    done
    exit 0
  fi
  log "ERROR: ${DB_NAME} exists but has no dbo.Users. Refusing to modify a partial database."
  exit 1
fi

log "creating ${DB_NAME}..."
"${base[@]}" -b -Q "CREATE DATABASE [${DB_NAME}];"

for file in "${SQL_FILES[@]}"; do
  log "applying ${file}.sql"
  "${base[@]}" -b -I -d "$DB_NAME" -i "/sql/${file}.sql"
done

log "database initialization finished."
