CREATE TABLE link_click_receipts(id uuid PRIMARY KEY,link_id bigint NOT NULL,visitor_hash text NOT NULL);
CREATE INDEX receipts_link ON link_click_receipts(link_id);
CREATE TABLE link_outbox (
 revision bigserial PRIMARY KEY, payload jsonb NOT NULL, sent_at timestamptz
);
CREATE INDEX pending_events ON link_outbox(revision) WHERE sent_at IS NULL;
CREATE FUNCTION link_change() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
 item urls%ROWTYPE;
 seq bigint;
BEGIN
 IF TG_OP='DELETE' THEN item:=OLD; ELSE item:=NEW; END IF;
 seq:=nextval('link_outbox_revision_seq');
 INSERT INTO link_outbox(revision,payload) VALUES(seq,jsonb_build_object(
 'revision',seq,'eventId',gen_random_uuid(),'schemaVersion',1,'occurredAt',now(),
 'type',CASE TG_OP WHEN 'INSERT' THEN 'LinkCreated' WHEN 'UPDATE' THEN 'LinkUpdated' ELSE 'LinkDeleted' END,
 'id',item.id,'userId',item.user_id,'shortCode',item.short_code,'createdAt',item.created_at,
 'originalUrl',item.original_url));
 RETURN NULL;
END $$;
CREATE TRIGGER link_change AFTER INSERT OR UPDATE OR DELETE ON urls
FOR EACH ROW EXECUTE FUNCTION link_change();
