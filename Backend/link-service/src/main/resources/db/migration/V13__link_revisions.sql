ALTER TABLE urls ADD COLUMN revision bigint NOT NULL DEFAULT 1, ADD COLUMN deleted_at timestamptz;
CREATE OR REPLACE VIEW redirect_access.urls AS
 SELECT id,original_url,short_code,created_at,user_id,expires_at,password_hash IS NOT NULL AS locked,revision
 FROM public.urls WHERE deleted_at IS NULL;
CREATE INDEX active_link_revision ON urls(short_code) INCLUDE (revision) WHERE deleted_at IS NULL;

CREATE OR REPLACE FUNCTION link_change() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
 item urls%ROWTYPE;
 seq bigint;
BEGIN
 IF TG_OP='DELETE' THEN item:=OLD; ELSE item:=NEW; END IF;
 seq:=nextval('link_outbox_revision_seq');
 INSERT INTO link_outbox(revision,payload) VALUES(seq,jsonb_build_object(
 'revision',seq,'eventId',gen_random_uuid(),'schemaVersion',1,'occurredAt',now(),
 'type',CASE WHEN TG_OP='DELETE' OR item.deleted_at IS NOT NULL THEN 'LinkDeleted' WHEN TG_OP='INSERT' THEN 'LinkCreated' ELSE 'LinkUpdated' END,
 'id',item.id,'userId',item.user_id,'shortCode',item.short_code,'createdAt',item.created_at,
 'originalUrl',item.original_url));
 RETURN NULL;
END $$;
