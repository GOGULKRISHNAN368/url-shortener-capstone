$ErrorActionPreference = 'Stop'
$container = 'shortly-split-db-1'
if ((docker inspect $container | ConvertFrom-Json).Config.Labels.'com.docker.compose.project' -ne 'shortly-split') { throw 'Unexpected target' }
Get-Content "$PSScriptRoot/seed-split.sql" | docker exec -i $container psql -X -U postgres -d url_shortener
if ($LASTEXITCODE) { throw 'Seed failed' }
@'
psql -X -U postgres -d url_shortener -c "COPY (SELECT id,user_id,short_code,original_url,created_at,0 FROM urls WHERE id BETWEEN 2000000001 AND 2000600000 AND seeded_at IS NOT NULL) TO STDOUT" | psql -X -U postgres -d shortly_analytics -v ON_ERROR_STOP=1 -c "CREATE TEMP TABLE seed (LIKE urls); COPY seed FROM STDIN; INSERT INTO urls SELECT * FROM seed ON CONFLICT DO NOTHING;"
'@ | ForEach-Object { $_.Trim() } | docker exec -i $container sh -e
if ($LASTEXITCODE) { throw 'Projection import failed' }
