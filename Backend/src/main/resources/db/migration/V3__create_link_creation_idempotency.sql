CREATE TABLE IF NOT EXISTS link_creation_requests (
    user_id BIGINT NOT NULL REFERENCES users(id),
    idempotency_key VARCHAR(128) NOT NULL,
    destination_url TEXT NOT NULL,
    url_id BIGINT NOT NULL REFERENCES urls(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, idempotency_key)
);

CREATE INDEX IF NOT EXISTS link_creation_requests_url_id_idx ON link_creation_requests(url_id);
