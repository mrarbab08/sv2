#!/usr/bin/env bash
# =============================================================================
# AZURE INFRASTRUCTURE SETUP — Simplify Server Phase 2
# =============================================================================
# Creates:
#   - Azure SQL Server + 3 databases (dev/qa/prod)
#   - 3 Container Apps (dev/qa/prod) using EXISTING infra
#   - Service Principal for GitHub Actions
#   - Prints all GitHub Secrets you need to add
#
# DOES NOT recreate:
#   - Resource Group (rg-simplify)
#   - ACR (simplifyacrshahid2026)
#   - Container Apps Environment (simplify-env)
#   - Log Analytics Workspace (simplify-logs)
#
# USAGE:
#   chmod +x azure-setup.sh
#   ./azure-setup.sh
# =============================================================================
set -euo pipefail

# ═══════════════════════════════════════════════════════════════════════════════
# FIXED VARIABLES — YOUR EXISTING INFRASTRUCTURE
# ═══════════════════════════════════════════════════════════════════════════════
SUBSCRIPTION="ede94834-8203-4863-b866-f97476bb4233"
RESOURCE_GROUP="rg-simplify"
LOCATION="westus2"
ACR_NAME="simplifyacrshahid2026"
ACR_SERVER="${ACR_NAME}.azurecr.io"
ACA_ENV="simplify-env"

# ═══════════════════════════════════════════════════════════════════════════════
# NEW RESOURCES TO CREATE
# ═══════════════════════════════════════════════════════════════════════════════
SQL_SERVER_NAME="simplify-sql-${RANDOM}"
SQL_ADMIN_USER="simplifyadmin"
SQL_ADMIN_PASS="Simplify@$(openssl rand -hex 6)!"

DB_DEV="simplify_dev_db"
DB_QA="simplify_qa_db"
DB_PROD="simplify_prod_db"

APP_DEV="simplify-server-dev"
APP_QA="simplify-server-qa"
APP_PROD="simplify-server-prod"

# Generate unique JWT secrets per environment
JWT_DEV=$(openssl rand -hex 32)
JWT_QA=$(openssl rand -hex 32)
JWT_PROD=$(openssl rand -hex 32)

# ═══════════════════════════════════════════════════════════════════════════════
echo ""
echo "╔═══════════════════════════════════════════════════════════════╗"
echo "║  SIMPLIFY SERVER — AZURE SETUP STARTING                     ║"
echo "╚═══════════════════════════════════════════════════════════════╝"
echo ""

# ── 1. Set subscription ───────────────────────────────────────────────────────
echo "==> [1/9] Setting Azure subscription..."
az account set --subscription "$SUBSCRIPTION"
echo "   ✅ Subscription: $SUBSCRIPTION"

# ── 2. Register providers ─────────────────────────────────────────────────────
echo ""
echo "==> [2/9] Registering required providers..."
az provider register --namespace Microsoft.App --wait 2>/dev/null || true
az provider register --namespace Microsoft.ContainerRegistry --wait 2>/dev/null || true
az provider register --namespace Microsoft.OperationalInsights --wait 2>/dev/null || true
az provider register --namespace Microsoft.Sql --wait 2>/dev/null || true
echo "   ✅ Providers registered"

# ── 3. Verify existing resources ─────────────────────────────────────────────
echo ""
echo "==> [3/9] Verifying existing infrastructure..."
az group show --name "$RESOURCE_GROUP" -o none
echo "   ✅ Resource Group: $RESOURCE_GROUP"
az acr show --name "$ACR_NAME" -o none
echo "   ✅ ACR: $ACR_NAME"
az containerapp env show --name "$ACA_ENV" --resource-group "$RESOURCE_GROUP" -o none
echo "   ✅ Container Environment: $ACA_ENV"

# ── 4. Create Azure SQL Server ────────────────────────────────────────────────
echo ""
echo "==> [4/9] Creating Azure SQL Server: $SQL_SERVER_NAME ..."
az sql server create \
  --name "$SQL_SERVER_NAME" \
  --resource-group "$RESOURCE_GROUP" \
  --location "$LOCATION" \
  --admin-user "$SQL_ADMIN_USER" \
  --admin-password "$SQL_ADMIN_PASS" \
  --output none

# Allow Azure services to connect
az sql server firewall-rule create \
  --resource-group "$RESOURCE_GROUP" \
  --server "$SQL_SERVER_NAME" \
  --name "AllowAzureServices" \
  --start-ip-address 0.0.0.0 \
  --end-ip-address 0.0.0.0 \
  --output none

echo "   ✅ SQL Server created: ${SQL_SERVER_NAME}.database.windows.net"
echo "   ✅ Firewall: AllowAzureServices"

# ── 5. Create 3 databases ────────────────────────────────────────────────────
echo ""
echo "==> [5/9] Creating databases (Serverless, cheapest tier)..."

for DB_NAME in "$DB_DEV" "$DB_QA" "$DB_PROD"; do
  echo "   Creating: $DB_NAME ..."
  az sql db create \
    --resource-group "$RESOURCE_GROUP" \
    --server "$SQL_SERVER_NAME" \
    --name "$DB_NAME" \
    --edition GeneralPurpose \
    --family Gen5 \
    --capacity 1 \
    --compute-model Serverless \
    --auto-pause-delay 60 \
    --min-capacity 0.5 \
    --backup-storage-redundancy Local \
    --output none
  echo "   ✅ $DB_NAME created"
done

# ── 6. Get ACR credentials ───────────────────────────────────────────────────
echo ""
echo "==> [6/9] Getting ACR credentials..."
ACR_USERNAME=$(az acr credential show --name "$ACR_NAME" --query username -o tsv)
ACR_PASSWORD=$(az acr credential show --name "$ACR_NAME" --query "passwords[0].value" -o tsv)
echo "   ✅ ACR credentials retrieved"

# ── 7. Build initial image ───────────────────────────────────────────────────
echo ""
echo "==> [7/9] Building initial Docker image in ACR (cloud build)..."
az acr build \
  --registry "$ACR_NAME" \
  --image "simplify-server:init" \
  --file Dockerfile \
  .
INIT_IMAGE="${ACR_SERVER}/simplify-server:init"
echo "   ✅ Image built: $INIT_IMAGE"

# ── 8. Create 3 Container Apps ───────────────────────────────────────────────
echo ""
echo "==> [8/9] Creating Container Apps..."

create_container_app() {
  local APP_NAME="$1"
  local PROFILE="$2"
  local DB_NAME="$3"
  local JWT="$4"

  local JDBC_URL="jdbc:sqlserver://${SQL_SERVER_NAME}.database.windows.net:1433;databaseName=${DB_NAME};encrypt=true;trustServerCertificate=false;hostNameInCertificate=*.database.windows.net;loginTimeout=30;"

  echo ""
  echo "   Creating: $APP_NAME (profile=$PROFILE, db=$DB_NAME)..."

  if az containerapp show --name "$APP_NAME" --resource-group "$RESOURCE_GROUP" &>/dev/null; then
    echo "   ⚠️  $APP_NAME already exists — updating..."
    # az containerapp update does NOT support --secrets; update secrets first
    az containerapp secret set \
      --name "$APP_NAME" \
      --resource-group "$RESOURCE_GROUP" \
      --secrets \
        "db-password=${SQL_ADMIN_PASS}" \
        "jwt-secret=${JWT}" \
      --output none
    az containerapp update \
      --name "$APP_NAME" \
      --resource-group "$RESOURCE_GROUP" \
      --image "$INIT_IMAGE" \
      --min-replicas 0 \
      --max-replicas 1 \
      --cpu 0.5 \
      --memory 1.0Gi \
      --set-env-vars \
        "SPRING_PROFILES_ACTIVE=${PROFILE}" \
        "SPRING_DATASOURCE_URL=${JDBC_URL}" \
        "SPRING_DATASOURCE_USERNAME=${SQL_ADMIN_USER}" \
        "SPRING_DATASOURCE_PASSWORD=secretref:db-password" \
        "JWT_SECRET=secretref:jwt-secret" \
        "SPRING_JPA_SHOW_SQL=false" \
        "SPRING_JPA_HIBERNATE_DDL_AUTO=validate" \
        "SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE=50MB" \
        "SPRING_SERVLET_MULTIPART_MAX_REQUEST_SIZE=50MB" \
        "MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE=health,info" \
        "MANAGEMENT_ENDPOINT_HEALTH_SHOW_DETAILS=always" \
      --output none
  else
    az containerapp create \
      --name "$APP_NAME" \
      --resource-group "$RESOURCE_GROUP" \
      --environment "$ACA_ENV" \
      --image "$INIT_IMAGE" \
      --registry-server "$ACR_SERVER" \
      --registry-username "$ACR_USERNAME" \
      --registry-password "$ACR_PASSWORD" \
      --target-port 8080 \
      --ingress external \
      --transport http \
      --min-replicas 0 \
      --max-replicas 1 \
      --cpu 0.5 \
      --memory 1.0Gi \
      --secrets \
        "db-password=${SQL_ADMIN_PASS}" \
        "jwt-secret=${JWT}" \
      --env-vars \
        "SPRING_PROFILES_ACTIVE=${PROFILE}" \
        "SPRING_DATASOURCE_URL=${JDBC_URL}" \
        "SPRING_DATASOURCE_USERNAME=${SQL_ADMIN_USER}" \
        "SPRING_DATASOURCE_PASSWORD=secretref:db-password" \
        "JWT_SECRET=secretref:jwt-secret" \
        "SPRING_JPA_SHOW_SQL=false" \
        "SPRING_JPA_HIBERNATE_DDL_AUTO=validate" \
        "SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE=50MB" \
        "SPRING_SERVLET_MULTIPART_MAX_REQUEST_SIZE=50MB" \
        "MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE=health,info" \
        "MANAGEMENT_ENDPOINT_HEALTH_SHOW_DETAILS=always" \
      --output none
  fi

  local FQDN
  FQDN=$(az containerapp show --name "$APP_NAME" --resource-group "$RESOURCE_GROUP" \
    --query "properties.configuration.ingress.fqdn" -o tsv)
  echo "   ✅ $APP_NAME → https://${FQDN}"
}

create_container_app "$APP_DEV"  "dev"  "$DB_DEV"  "$JWT_DEV"
create_container_app "$APP_QA"   "qa"   "$DB_QA"   "$JWT_QA"
create_container_app "$APP_PROD" "prod" "$DB_PROD" "$JWT_PROD"

# ── 9. Create Service Principal ──────────────────────────────────────────────
echo ""
echo "==> [9/9] Creating Service Principal for GitHub Actions..."
SP_JSON=$(az ad sp create-for-rbac \
  --name "simplify-github-actions-sp" \
  --role contributor \
  --scopes "/subscriptions/${SUBSCRIPTION}/resourceGroups/${RESOURCE_GROUP}" \
  --sdk-auth 2>/dev/null || echo "ALREADY_EXISTS")

# ═══════════════════════════════════════════════════════════════════════════════
# FINAL OUTPUT — SAVE THIS!
# ═══════════════════════════════════════════════════════════════════════════════
echo ""
echo ""
echo "╔═══════════════════════════════════════════════════════════════╗"
echo "║  🎉 SETUP COMPLETE — SAVE ALL VALUES BELOW                  ║"
echo "╚═══════════════════════════════════════════════════════════════╝"
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  SQL SERVER"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  Server:   ${SQL_SERVER_NAME}.database.windows.net"
echo "  Username: ${SQL_ADMIN_USER}"
echo "  Password: ${SQL_ADMIN_PASS}"
echo "  Databases: ${DB_DEV}, ${DB_QA}, ${DB_PROD}"
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  JDBC CONNECTION STRINGS"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "  DEV:"
echo "  jdbc:sqlserver://${SQL_SERVER_NAME}.database.windows.net:1433;databaseName=${DB_DEV};encrypt=true;trustServerCertificate=false;hostNameInCertificate=*.database.windows.net;loginTimeout=30;"
echo ""
echo "  QA:"
echo "  jdbc:sqlserver://${SQL_SERVER_NAME}.database.windows.net:1433;databaseName=${DB_QA};encrypt=true;trustServerCertificate=false;hostNameInCertificate=*.database.windows.net;loginTimeout=30;"
echo ""
echo "  PROD:"
echo "  jdbc:sqlserver://${SQL_SERVER_NAME}.database.windows.net:1433;databaseName=${DB_PROD};encrypt=true;trustServerCertificate=false;hostNameInCertificate=*.database.windows.net;loginTimeout=30;"
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  CONTAINER APPS URLS"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
for APP in "$APP_DEV" "$APP_QA" "$APP_PROD"; do
  FQDN=$(az containerapp show --name "$APP" --resource-group "$RESOURCE_GROUP" \
    --query "properties.configuration.ingress.fqdn" -o tsv 2>/dev/null || echo "pending")
  echo "  ${APP} → https://${FQDN}"
done
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  ACR CREDENTIALS"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  ACR_NAME:     ${ACR_NAME}"
echo "  ACR_USERNAME: ${ACR_USERNAME}"
echo "  ACR_PASSWORD: ${ACR_PASSWORD}"
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  JWT SECRETS"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  DEV_JWT_SECRET:  ${JWT_DEV}"
echo "  QA_JWT_SECRET:   ${JWT_QA}"
echo "  PROD_JWT_SECRET: ${JWT_PROD}"
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  AZURE_CREDENTIALS (Service Principal)"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
if [[ "$SP_JSON" == "ALREADY_EXISTS" ]]; then
  echo "  ⚠️  SP already exists. Recreate with:"
  echo "  az ad sp create-for-rbac --name simplify-github-actions-sp --role contributor --scopes /subscriptions/${SUBSCRIPTION}/resourceGroups/${RESOURCE_GROUP} --sdk-auth"
else
  echo "$SP_JSON"
fi
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  GITHUB SECRETS TO ADD"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "  # Common"
echo "  AZURE_CREDENTIALS     = (JSON above)"
echo "  ACR_USERNAME          = ${ACR_USERNAME}"
echo "  ACR_PASSWORD          = ${ACR_PASSWORD}"
echo ""
echo "  # DEV"
echo "  DEV_DB_URL            = jdbc:sqlserver://${SQL_SERVER_NAME}.database.windows.net:1433;databaseName=${DB_DEV};encrypt=true;trustServerCertificate=false;hostNameInCertificate=*.database.windows.net;loginTimeout=30;"
echo "  DEV_DB_USERNAME       = ${SQL_ADMIN_USER}"
echo "  DEV_DB_PASSWORD       = ${SQL_ADMIN_PASS}"
echo "  DEV_JWT_SECRET        = ${JWT_DEV}"
echo ""
echo "  # QA"
echo "  QA_DB_URL             = jdbc:sqlserver://${SQL_SERVER_NAME}.database.windows.net:1433;databaseName=${DB_QA};encrypt=true;trustServerCertificate=false;hostNameInCertificate=*.database.windows.net;loginTimeout=30;"
echo "  QA_DB_USERNAME        = ${SQL_ADMIN_USER}"
echo "  QA_DB_PASSWORD        = ${SQL_ADMIN_PASS}"
echo "  QA_JWT_SECRET         = ${JWT_QA}"
echo ""
echo "  # PROD"
echo "  PROD_DB_URL           = jdbc:sqlserver://${SQL_SERVER_NAME}.database.windows.net:1433;databaseName=${DB_PROD};encrypt=true;trustServerCertificate=false;hostNameInCertificate=*.database.windows.net;loginTimeout=30;"
echo "  PROD_DB_USERNAME      = ${SQL_ADMIN_USER}"
echo "  PROD_DB_PASSWORD      = ${SQL_ADMIN_PASS}"
echo "  PROD_JWT_SECRET       = ${JWT_PROD}"
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "NEXT STEPS:"
echo "  1. Copy ALL secrets above → GitHub Repo → Settings → Secrets"
echo "  2. Run database schema:"
echo "     sqlcmd -S ${SQL_SERVER_NAME}.database.windows.net -U ${SQL_ADMIN_USER} -P '${SQL_ADMIN_PASS}' -d ${DB_DEV} -i database/complete_schema.sql"
echo "  3. Push to 'dev' branch to trigger deployment"
echo "  4. Verify: curl https://<dev-app-url>/actuator/health"
echo ""
