CREATE SCHEMA IF NOT EXISTS redirect_access;
CREATE VIEW redirect_access.urls AS SELECT id,original_url,short_code,created_at,user_id FROM public.urls;
