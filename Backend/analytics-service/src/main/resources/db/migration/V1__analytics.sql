CREATE TABLE urls (
 id bigint PRIMARY KEY, user_id bigint, short_code varchar(64) NOT NULL,
 original_url text NOT NULL, created_at timestamptz NOT NULL, revision bigint NOT NULL
);
CREATE INDEX projection_owner ON urls(user_id,created_at DESC);
CREATE TABLE IF NOT EXISTS click_events (
    id BIGSERIAL PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    link_id BIGINT NOT NULL,
    short_code VARCHAR(64) NOT NULL,
    clicked_at TIMESTAMPTZ NOT NULL,
    request_method VARCHAR(10) NOT NULL,
    user_agent VARCHAR(512) NOT NULL,
    referrer_domain VARCHAR(255),
    navigation_headers JSONB NOT NULL DEFAULT '{}'::jsonb,
    visitor_hash VARCHAR(128) NOT NULL,
    country_code CHAR(2),
    country_name VARCHAR(128),
    city VARCHAR(128),
    device_type VARCHAR(32) NOT NULL,
    browser VARCHAR(128) NOT NULL,
    browser_version VARCHAR(64) NOT NULL,
    operating_system VARCHAR(128) NOT NULL,
    operating_system_version VARCHAR(64) NOT NULL,
    traffic_source VARCHAR(32) NOT NULL,
    traffic_type VARCHAR(32) NOT NULL,
    bot_score INTEGER NOT NULL DEFAULT 0 CHECK (bot_score BETWEEN 0 AND 100),
    bot_name VARCHAR(128),
    detection_reasons TEXT NOT NULL DEFAULT '',
    detection_source VARCHAR(64) NOT NULL DEFAULT 'local-heuristics',
    detection_version VARCHAR(32) NOT NULL DEFAULT 'v1',
    processed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS click_events_link_clicked_at_idx
    ON click_events(link_id, clicked_at DESC);
CREATE INDEX IF NOT EXISTS click_events_visitor_clicked_at_idx
    ON click_events(visitor_hash, clicked_at DESC);
CREATE INDEX IF NOT EXISTS click_events_traffic_type_idx
    ON click_events(link_id, traffic_type, clicked_at DESC);

CREATE TABLE IF NOT EXISTS link_daily_analytics (
    link_id BIGINT NOT NULL,
    analytics_date DATE NOT NULL,
    total_clicks BIGINT NOT NULL DEFAULT 0 CHECK (total_clicks >= 0),
    likely_human_clicks BIGINT NOT NULL DEFAULT 0 CHECK (likely_human_clicks >= 0),
    bot_clicks BIGINT NOT NULL DEFAULT 0 CHECK (bot_clicks >= 0),
    suspicious_clicks BIGINT NOT NULL DEFAULT 0 CHECK (suspicious_clicks >= 0),
    unknown_clicks BIGINT NOT NULL DEFAULT 0 CHECK (unknown_clicks >= 0),
    PRIMARY KEY (link_id, analytics_date)
);

CREATE INDEX IF NOT EXISTS link_daily_analytics_date_idx
    ON link_daily_analytics(analytics_date DESC, link_id);
