ALTER TABLE base_price_change_request ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'CAD';
ALTER TABLE base_price_change_request ALTER COLUMN base_price SET NOT NULL;
ALTER TABLE base_price_change_request ADD CONSTRAINT valid_base_price CHECK (base_price >= 0 AND base_price <= 21474836.47 AND base_price = round(base_price, 2));
CREATE TABLE price_outbox (
  id BIGSERIAL PRIMARY KEY,
  aggregate_key VARCHAR(400) NOT NULL,
  payload TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  published_at TIMESTAMPTZ
);
CREATE INDEX idx_price_outbox_pending ON price_outbox(id) WHERE published_at IS NULL;
