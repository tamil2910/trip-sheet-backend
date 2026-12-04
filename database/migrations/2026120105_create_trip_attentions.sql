CREATE TABLE IF NOT EXISTS trip_attentions (
  id BINARY(16) NOT NULL,
  trip_id BINARY(16) NOT NULL,
  reason VARCHAR(50) NOT NULL,
  created_at BIGINT NULL,
  updated_at BIGINT NULL,
  deleted_at BIGINT NULL,
  created_by VARCHAR(255) NULL,
  updated_by VARCHAR(255) NULL,
  deleted_by VARCHAR(255) NULL,
  is_deleted BIT(1) NULL DEFAULT b'0',
  PRIMARY KEY (id),
  UNIQUE KEY uq_trip_attention_trip_reason (trip_id, reason),
  CONSTRAINT fk_trip_attention_trip FOREIGN KEY (trip_id) REFERENCES trips (id)
);
