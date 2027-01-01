'use strict'
const { run } = require('./shortly-db-task.cjs')
const { lookup } = require('./check-redirect-db.cjs')

// Connect with the application roles. Do not use the bootstrap administrator.
const script = String.raw`unset PGPASSWORD
link() { PGPASSWORD="$LINK_PASSWORD" psql -XqAtw -v ON_ERROR_STOP=1 -U link_app -d url_shortener "$@"; }
analytics() { PGPASSWORD="$ANALYTICS_PASSWORD" psql -XqAtw -v ON_ERROR_STOP=1 -U analytics_app -d shortly_analytics "$@"; }
link <<'SQL'
BEGIN;
SET LOCAL lock_timeout='5s';
INSERT INTO users(google_id,name,email) VALUES('shortly-synthetic-v1','Synthetic','synthetic@example.invalid') ON CONFLICT(google_id) DO NOTHING;
-- PostgreSQL holds the writer lock through COMMIT and rolls back the trigger change on failure.
ALTER TABLE urls DISABLE TRIGGER link_change;
INSERT INTO urls(id,user_id,short_code,original_url,seeded_at)
SELECT 2000000000+n,u.id,'Demo'||n,'https://example.invalid/demo/'||n||'/'||md5(n::text),now()
FROM generate_series(1,600000) n CROSS JOIN users u
WHERE u.google_id='shortly-synthetic-v1' ON CONFLICT(id) DO NOTHING;
ALTER TABLE urls ENABLE TRIGGER link_change;
DO $$ BEGIN
 IF (SELECT count(*) FROM urls l JOIN users u ON l.user_id=u.id
   WHERE u.google_id='shortly-synthetic-v1' AND l.id BETWEEN 2000000001 AND 2000600000
   AND l.short_code='Demo'||(l.id-2000000000) AND l.seeded_at IS NOT NULL AND l.deleted_at IS NULL) <> 600000
 THEN RAISE EXCEPTION 'Seed range conflict'; END IF;
END $$;
COMMIT;
ANALYZE urls;
SQL
uid=$(link -c "SELECT id FROM users WHERE google_id='shortly-synthetic-v1'")
case "$uid" in ''|*[!0-9]*) exit 51;; esac
analytics -v owner="$uid" <<'SQL'
BEGIN;
INSERT INTO urls(id,user_id,short_code,original_url,created_at,revision)
SELECT 2000000000+n,:'owner'::bigint,'Demo'||n,'https://example.invalid/demo/'||n||'/'||md5(n::text),now(),0
FROM generate_series(1,600000) n ON CONFLICT(id) DO NOTHING;
SELECT count(*)=600000 AS complete FROM urls WHERE id BETWEEN 2000000001 AND 2000600000
AND short_code='Demo'||(id-2000000000) AND user_id=:'owner'::bigint
\gset
\if :complete
COMMIT;
\else
ROLLBACK;
SELECT 1/0;
\endif
ANALYZE urls;
SQL
# One separate synthetic smoke link exercises the normal lifecycle trigger.
link -v owner="$uid" <<'SQL'
INSERT INTO urls(id,user_id,short_code,original_url) VALUES
(2000600002,:'owner'::bigint,'Fresh302','https://example.com/shortly-fresh') ON CONFLICT(id) DO NOTHING;
SQL
result=$(PGPASSWORD="$READER_PASSWORD" psql -XqAtw -v ON_ERROR_STOP=1 -U redirect_reader -d url_shortener <<'SQL'
BEGIN READ ONLY;
SELECT count(*) FROM redirect_access.urls WHERE id BETWEEN 2000000001 AND 2000600000;
${lookup}
\bind 'Fresh302'
\g /dev/null
\echo :ROW_COUNT
SELECT count(*) FROM redirect_access.urls WHERE id=2000600002 AND short_code='Fresh302' AND original_url='https://example.com/shortly-fresh' AND NOT locked AND expires_at IS NULL;
COMMIT;
SQL
)
set -- $result
[ "$*" = "600000 1 1" ] || exit 52
[ "$(analytics -c 'SELECT count(*) FROM urls WHERE id BETWEEN 2000000001 AND 2000600000')" = 600000 ] || exit 53
exit 71`

if (require.main === module) {
  const code = run(script)
  if (code !== 71) throw Error('Seed did not confirm completion, exit ' + code)
  console.log('Committed and independently verified 600000 demo links, 600000 projections and Fresh302')
}
module.exports = { script }
