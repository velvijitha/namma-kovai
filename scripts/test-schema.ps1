# =============================================================================
# NAMMA KOVAI - test the database schema
#
# Applies V1 + V2 to a fresh THROWAWAY database called "schema_test" inside
# the PostgreSQL container, runs backend/src/test/resources/db/schema_tests.sql,
# then drops "schema_test". Your real development database is not touched.
#
# Run from the project root:
#   powershell -ExecutionPolicy Bypass -File scripts\test-schema.ps1
# =============================================================================

Set-Location (Split-Path $PSScriptRoot -Parent)
$testDb = 'schema_test'

function Stop-WithError([string]$Message) {
    Write-Host "FAILED: $Message" -ForegroundColor Red
    exit 1
}

function Invoke-Psql([string]$Database, [string[]]$Arguments) {
    & docker compose exec -T postgres psql -U $script:pgUser -d $Database -v ON_ERROR_STOP=1 -q @Arguments
    if ($LASTEXITCODE -ne 0) { Stop-WithError "psql exited with code $LASTEXITCODE (see the messages above)" }
}

if (-not (Test-Path '.env')) {
    Stop-WithError "No .env file. Run:  Copy-Item .env.example .env   then edit the password."
}

Write-Host '1/5 Starting PostgreSQL and waiting until it is healthy...' -ForegroundColor Cyan
& docker compose up -d --wait postgres
if ($LASTEXITCODE -ne 0) { Stop-WithError 'could not start the postgres container. Is Docker Desktop running?' }

$script:pgUser = (& docker compose exec -T postgres printenv POSTGRES_USER).Trim()

Write-Host "2/5 Creating a fresh throwaway database '$testDb'..." -ForegroundColor Cyan
Invoke-Psql 'postgres' @('-c', "DROP DATABASE IF EXISTS $testDb", '-c', "CREATE DATABASE $testDb")

Write-Host '3/5 Applying V1__init_schema.sql (in one transaction, like Flyway)...' -ForegroundColor Cyan
Invoke-Psql $testDb @('--single-transaction', '-f', '/schema/migration/V1__init_schema.sql')

Write-Host '4/5 Applying V2__seed_reference_data.sql...' -ForegroundColor Cyan
Invoke-Psql $testDb @('--single-transaction', '-f', '/schema/migration/V2__seed_reference_data.sql')

Write-Host '5/5 Running the schema tests...' -ForegroundColor Cyan
Invoke-Psql $testDb @('-f', '/schema/tests/schema_tests.sql')

Invoke-Psql 'postgres' @('-c', "DROP DATABASE $testDb")
Write-Host 'SUCCESS: schema applied cleanly and every check passed.' -ForegroundColor Green
