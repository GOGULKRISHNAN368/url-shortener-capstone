param(
    [int]$Count = 1000,
    [int]$BatchSize = 1000
)

$ErrorActionPreference = 'Stop'
if ($env:DEV_SEED_CONFIRM -ne 'YES') {
    throw 'Set DEV_SEED_CONFIRM=YES to enable development-only URL seeding.'
}
if ($Count -lt 1 -or $Count -gt 600000) { throw 'Count must be between 1 and 600000.' }
if ($BatchSize -lt 1 -or $BatchSize -gt 5000) { throw 'BatchSize must be between 1 and 5000.' }

$dbUrl = if ($env:DB_URL) { $env:DB_URL } else { 'jdbc:postgresql://localhost:5432/url_shortener' }
if ($dbUrl -notmatch 'localhost|127\.0\.0\.1') {
    throw 'This seed script only permits localhost databases.'
}
$psqlUrl = $dbUrl -replace '^jdbc:', ''
$env:PGPASSWORD = $env:DB_PASSWORD
$dbUser = if ($env:DB_USERNAME) { $env:DB_USERNAME } else { 'postgres' }
$seedPrefix = 'seed' + [Convert]::ToBase64String([BitConverter]::GetBytes([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds())).Replace('+', 'A').Replace('/', 'B').Replace('=', '')

function Invoke-Sql([string]$sql) {
    & psql --dbname $psqlUrl --username $dbUser --no-align --tuples-only --command $sql
    if ($LASTEXITCODE -ne 0) { throw "psql failed with exit code $LASTEXITCODE" }
}

$maxIdText = Invoke-Sql 'SELECT COALESCE(MAX(id), 0) FROM urls;'
$nextId = [Int64]$maxIdText.Trim() + 1
for ($offset = 0; $offset -lt $Count; $offset += $BatchSize) {
    $end = [Math]::Min($offset + $BatchSize, $Count)
    $values = [System.Collections.Generic.List[string]]::new()
    for ($index = $offset; $index -lt $end; $index++) {
        $id = $nextId + $index
        $shortCode = "$seedPrefix$index"
        $destination = "https://seed.shortly.local/link/$index"
        $values.Add("($id, '$destination', '$shortCode', CURRENT_TIMESTAMP)")
    }
    $sql = "INSERT INTO urls (id, original_url, short_code, seeded_at) VALUES $($values -join ',');"
    Invoke-Sql $sql | Out-Null
    Write-Host "Inserted $end of $Count seeded URLs"
}

Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
Write-Host 'Seeding complete. These rows are marked with seeded_at and can be removed using cleanup-seeded-urls.ps1.'
