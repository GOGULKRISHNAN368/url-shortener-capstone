'use strict'
const { run } = require('./shortly-db-task.cjs')
const marker = process.argv[2]
if (!/^ShortlyProbe-[0-9]{13}$/.test(marker)) throw Error('Expected synthetic request marker')
const script = String.raw`unset PGPASSWORD
export PGOPTIONS='-c default_transaction_read_only=on -c statement_timeout=15000'
result=$(PGPASSWORD="$ANALYTICS_PASSWORD" psql -XqAtw -v ON_ERROR_STOP=1 -U analytics_app -d shortly_analytics <<'SQL'
WITH clicks AS (
 SELECT link_id, count(*) AS n, count(*) FILTER (WHERE user_agent='${marker}' AND request_method='GET'
   AND short_code='Fresh302' AND detection_version='v1') AS probes
 FROM click_events WHERE link_id=2000600002 GROUP BY link_id
)
SELECT CASE
 WHEN NOT EXISTS (SELECT 1 FROM clicks WHERE probes>0) THEN 41
 WHEN NOT EXISTS (SELECT 1 FROM clicks WHERE probes=2) THEN 42
 WHEN (SELECT sum(total_clicks) FROM link_daily_analytics WHERE link_id=2000600002) IS DISTINCT FROM (SELECT n FROM clicks) THEN 43
 WHEN NOT EXISTS (SELECT 1 FROM urls WHERE id=2000600002 AND short_code='Fresh302' AND user_id IS NOT NULL) THEN 44
 ELSE 71 END;
SQL
)
exit "$result"`
const result = run(script)
console.log('Analytics', result, ({41:'No matching events',42:'Unexpected event count',43:'Aggregate mismatch',44:'Missing owner projection',71:'Two marked clicks, matching totals and owner projection'})[result])
if (result !== 71) process.exitCode=1
