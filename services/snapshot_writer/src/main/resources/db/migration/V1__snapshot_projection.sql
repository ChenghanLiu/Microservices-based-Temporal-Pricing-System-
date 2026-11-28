CREATE TABLE IF NOT EXISTS price_snapshot_interval (
  interval_id VARCHAR(36) NOT NULL PRIMARY KEY,
  tenant_id VARCHAR(64) NOT NULL,
  store_id VARCHAR(64) NOT NULL,
  sku_id VARCHAR(128) NOT NULL,
  user_seg_id VARCHAR(64) NOT NULL DEFAULT '',
  channel_id VARCHAR(64) NOT NULL DEFAULT '',
  start_at_utc DATETIME(6) NOT NULL,
  end_at_utc DATETIME(6),
  effective_price_cents INT NOT NULL,
  currency VARCHAR(3) NOT NULL,
  price_components JSON NOT NULL,
  provenance JSON,
  calc_hash VARCHAR(64),
  CONSTRAINT uq_price_snapshot_key_start UNIQUE (tenant_id,store_id,sku_id,user_seg_id,channel_id,start_at_utc),
  CONSTRAINT chk_price_nonnegative CHECK (effective_price_cents >= 0),
  CONSTRAINT chk_price_interval CHECK (end_at_utc IS NULL OR end_at_utc > start_at_utc),
  INDEX idx_price_sku_time (sku_id,start_at_utc,end_at_utc)
);
CREATE TABLE writer_aggregate_progress (
  source_aggregate_id VARCHAR(128) NOT NULL PRIMARY KEY,
  last_version BIGINT NOT NULL
);
CREATE TABLE writer_price_key_lock (
  price_key VARCHAR(400) NOT NULL PRIMARY KEY,
  lock_value INT NOT NULL DEFAULT 0
);
