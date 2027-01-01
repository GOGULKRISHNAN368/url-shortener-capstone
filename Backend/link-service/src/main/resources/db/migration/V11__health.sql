CREATE TABLE link_health(
 link_id bigint PRIMARY KEY REFERENCES urls(id),
 next_check timestamptz NOT NULL DEFAULT now(),
 checked_at timestamptz,
 status int,
 outcome text NOT NULL DEFAULT 'pending'
);
CREATE INDEX due_checks ON link_health(next_check);
