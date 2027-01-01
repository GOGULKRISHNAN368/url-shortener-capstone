ALTER TABLE urls ADD COLUMN expires_at timestamptz, ADD COLUMN password_hash text;
CREATE OR REPLACE VIEW redirect_access.urls AS
 SELECT id,original_url,short_code,created_at,user_id,expires_at,password_hash IS NOT NULL AS locked
 FROM public.urls;
CREATE VIEW redirect_access.passwords AS SELECT id,password_hash FROM public.urls WHERE password_hash IS NOT NULL;

-- A cached policy is valid for the lifetime of its code. Never relax or tighten it in place.
CREATE FUNCTION immutable_policy() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF (OLD.password_hash, OLD.expires_at, OLD.short_code) IS DISTINCT FROM
    (NEW.password_hash, NEW.expires_at, NEW.short_code) THEN
   RAISE EXCEPTION 'Create a new code to change access policy';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER immutable_policy BEFORE UPDATE ON urls FOR EACH ROW EXECUTE FUNCTION immutable_policy();
