CREATE TABLE campaigns (
 id bigserial PRIMARY KEY, owner_id bigint NOT NULL REFERENCES users(id),
 name varchar(80) NOT NULL, UNIQUE(owner_id,name)
);
CREATE TABLE campaign_links (
 link_id bigint PRIMARY KEY REFERENCES urls(id),
 campaign_id bigint NOT NULL REFERENCES campaigns(id)
);
CREATE INDEX campaign_members ON campaign_links(campaign_id);
CREATE TABLE integration_keys (
 id bigserial PRIMARY KEY, owner_id bigint NOT NULL REFERENCES users(id),
 scope text NOT NULL CHECK(scope IN ('links:read','links:create')),
 digest text UNIQUE NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
 revoked_at timestamptz
);
CREATE TABLE imports (
 id uuid PRIMARY KEY, owner_id bigint NOT NULL REFERENCES users(id),
 created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(owner_id,id)
);
CREATE TABLE import_rows (
 job uuid REFERENCES imports(id), position int NOT NULL,
 destination text NOT NULL, state text NOT NULL DEFAULT 'queued',
 short_url text, lease_until timestamptz, attempts int NOT NULL DEFAULT 0,
 PRIMARY KEY(job,position)
);
CREATE INDEX import_queue ON import_rows(lease_until,job,position) WHERE state IN ('queued','working');
