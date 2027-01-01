\set ON_ERROR_STOP on
\timing on
BEGIN;
SET LOCAL ROLE link_app;
INSERT INTO users(google_id,name,email) VALUES('shortly-synthetic-v1','Synthetic','synthetic@example.invalid')
ON CONFLICT(google_id) DO NOTHING;
-- Lock this isolated fixture table until the trigger is restored at commit.
ALTER TABLE urls DISABLE TRIGGER link_change;
INSERT INTO urls(id,user_id,short_code,original_url,seeded_at)
SELECT 2000000000+n,u.id,'Demo'||n,'https://example.invalid/demo/'||n||'/'||repeat(md5(n::text),1+n%5),now()
FROM generate_series(1,600000) n CROSS JOIN users u
WHERE u.google_id='shortly-synthetic-v1'
ON CONFLICT(id) DO NOTHING;
ALTER TABLE urls ENABLE TRIGGER link_change;
DO $$ BEGIN
 IF (SELECT count(*) FROM urls JOIN users ON user_id=users.id
     WHERE google_id='shortly-synthetic-v1' AND seeded_at IS NOT NULL)<>600000 THEN
   RAISE EXCEPTION 'unexpected seed count';
 END IF;
END $$;
COMMIT;
ANALYZE urls;
SELECT count(*),pg_database_size(current_database()),pg_indexes_size('urls') FROM urls WHERE id BETWEEN 2000000001 AND 2000600000;
EXPLAIN ANALYZE SELECT * FROM urls WHERE short_code='Demo325001';
EXPLAIN ANALYZE SELECT id FROM urls WHERE user_id=(SELECT id FROM users WHERE google_id='shortly-synthetic-v1') ORDER BY created_at DESC,id DESC LIMIT 20;
