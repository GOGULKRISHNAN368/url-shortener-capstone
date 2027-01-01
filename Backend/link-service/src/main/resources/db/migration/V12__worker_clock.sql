CREATE TABLE snowflake_workers (
    worker_id smallint PRIMARY KEY CHECK (worker_id BETWEEN 0 AND 31),
    last_tick bigint NOT NULL
);
