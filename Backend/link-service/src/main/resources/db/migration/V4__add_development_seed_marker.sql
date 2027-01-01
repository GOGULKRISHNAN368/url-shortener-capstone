ALTER TABLE urls ADD COLUMN IF NOT EXISTS seeded_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS urls_seeded_at_idx
    ON urls (seeded_at)
    WHERE seeded_at IS NOT NULL;
