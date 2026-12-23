-- Additive upgrade for existing databases. Do not backfill historical searches.
CREATE TABLE IF NOT EXISTS agent_decision (
    log_id BIGINT PRIMARY KEY,
    focus_item_id BIGINT NOT NULL,
    pool_size INT NOT NULL,
    same_owner INT NOT NULL,
    wrong_category INT NOT NULL,
    over_budget INT NOT NULL,
    eligible INT NOT NULL,
    pair_count BIGINT NOT NULL,
    triple_count BIGINT,
    excluded_cycles BIGINT NOT NULL,
    max_gap_pct DECIMAL(5,2),
    reason_code VARCHAR(32) NOT NULL,
    search_micros BIGINT NOT NULL,
    CHECK (pool_size = 1 + same_owner + wrong_category + over_budget + eligible),
    CHECK (search_micros >= 0),
    FOREIGN KEY (log_id) REFERENCES agent_log(id),
    FOREIGN KEY (focus_item_id) REFERENCES item(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
