$ErrorActionPreference = 'Stop'
if ($env:DEV_SEED_CONFIRM -ne 'YES') {
    throw 'Set DEV_SEED_CONFIRM=YES to enable development-only seed cleanup.'
}
$dbUrl = if ($env:DB_URL) { $env:DB_URL } else { 'jdbc:postgresql://localhost:5432/url_shortener' }
if ($dbUrl -notmatch 'localhost|127\.0\.0\.1') { throw 'This cleanup script only permits localhost databases.' }
$env:PGPASSWORD = $env:DB_PASSWORD
$dbUser = if ($env:DB_USERNAME) { $env:DB_USERNAME } else { 'postgres' }
$psqlUrl = $dbUrl -replace '^jdbc:', ''
& psql --dbname $psqlUrl --username $dbUser --command "DELETE FROM urls WHERE seeded_at IS NOT NULL;"
if ($LASTEXITCODE -ne 0) { throw "psql failed with exit code $LASTEXITCODE" }
Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
Write-Host 'Development-seeded URLs removed. User-created rows were not targeted.'
