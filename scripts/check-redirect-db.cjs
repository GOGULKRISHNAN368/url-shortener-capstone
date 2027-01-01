'use strict'
const { run } = require('./shortly-db-task.cjs')
const lookup = 'SELECT id, original_url, short_code, created_at, user_id, expires_at, locked FROM redirect_access.urls WHERE short_code = $1'
const session = `SELECT CASE
 WHEN current_database() <> 'url_shortener' THEN 41
 WHEN current_user <> 'redirect_reader' OR session_user <> current_user THEN 42
 WHEN current_schema() IS DISTINCT FROM 'redirect_access' OR current_setting('search_path') <> 'redirect_access' THEN 43
 WHEN current_setting('transaction_isolation') <> 'read committed' THEN 44
 WHEN inet_server_addr() IS DISTINCT FROM '10.0.2.106'::inet OR pg_is_in_recovery() THEN 45
 WHEN EXISTS (SELECT 1 FROM pg_class WHERE oid IN ('public.urls'::regclass,'redirect_access.urls'::regclass)
 AND (relrowsecurity OR relforcerowsecurity OR EXISTS (SELECT FROM pg_options_to_table(reloptions) WHERE option_name='security_invoker' AND option_value::boolean))) THEN 46
 WHEN EXISTS (SELECT 1 FROM pg_policies WHERE tablename='urls' AND schemaname IN ('public','redirect_access')) THEN 47
 WHEN pg_get_viewdef('redirect_access.urls'::regclass,true) !~* 'FROM (public[.])?urls[[:space:]]+WHERE (urls[.])?deleted_at IS NULL;?$' THEN 48
 WHEN concat(current_setting('app.tenant_id',true),current_setting('app.current_tenant',true),current_setting('shortly.tenant_id',true)) <> '' THEN 49
 WHEN EXISTS (SELECT 1 FROM pg_stat_activity WHERE usename=current_user AND datname=current_database() AND state LIKE 'idle in transaction%') THEN 50
 ELSE 71 END`
const script = String.raw`export PGOPTIONS='-c default_transaction_read_only=on -c statement_timeout=30000'
unset PGPASSWORD
result=$(PGPASSWORD="$READER_PASSWORD" psql -XqAtw -v ON_ERROR_STOP=1 -U redirect_reader -d url_shortener <<'SQL'
BEGIN READ ONLY;
${session};
${lookup}
\bind 'Fresh302'
\g /dev/null
\echo :ROW_COUNT
SELECT count(*) FROM redirect_access.urls;
COMMIT;
SQL
)
set -- $result
[ "$#" = 3 ] || exit 60
[ "$1" = 71 ] || exit "$1"
base=$(PGPASSWORD="$LINK_PASSWORD" psql -XqAtw -v ON_ERROR_STOP=1 -U link_app -d url_shortener -c "SELECT count(*),count(*) FILTER(WHERE short_code='Fresh302'),count(*) FILTER(WHERE seeded_at IS NOT NULL) FROM public.urls")
projection=$(PGPASSWORD="$ANALYTICS_PASSWORD" psql -XqAtw -v ON_ERROR_STOP=1 -U analytics_app -d shortly_analytics -c "SELECT count(*) FROM public.urls")
if [ "$base" = '0|0|0' ] && [ "$2" = 0 ] && [ "$3" = 0 ] && [ "$projection" = 0 ]; then exit 81; fi
if [ "$2" = 1 ]; then
  committed=$(PGPASSWORD="$LINK_PASSWORD" psql -XqAtw -v ON_ERROR_STOP=1 -U link_app -d url_shortener -c "SELECT pg_xact_status(xmin::text::xid8) FROM public.urls WHERE id=2000600002 AND short_code='Fresh302'")
  [ "$committed" = committed ] || exit 51
  exit 82
fi
if [ "$3" = 0 ]; then exit 83; fi
exit 84`
if (require.main === module) {
  const code = run(script)
  console.log('Probe result', code, ({81:'Both base tables and view empty, Fresh302 absent',82:'Fresh302 visible',83:'View empty, other data exists',84:'Other rows visible, Fresh302 absent'})[code] || 'Check failed')
  if (![81,82,83,84].includes(code)) process.exitCode = 1
}
module.exports = { session, lookup, script }
