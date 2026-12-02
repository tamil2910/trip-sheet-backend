SET @trip_sos_previous_status_exists := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trips'
    AND column_name = 'sos_previous_trip_status'
);
SET @trip_sos_previous_status_sql := IF(
  @trip_sos_previous_status_exists = 0,
  'ALTER TABLE trips ADD COLUMN sos_previous_trip_status VARCHAR(32) NULL',
  'SELECT 1'
);
PREPARE trip_sos_previous_status_statement FROM @trip_sos_previous_status_sql;
EXECUTE trip_sos_previous_status_statement;
DEALLOCATE PREPARE trip_sos_previous_status_statement;

SET @trip_sos_resolution_fields_exists := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trip_sos_events'
    AND column_name IN (
      'resolved_at',
      'resolved_by_user_id',
      'resolved_by_passenger_id',
      'resolution_reason',
      'resolution_source'
    )
);
SET @trip_sos_resolution_fields_sql := IF(
  @trip_sos_resolution_fields_exists = 5,
  'SELECT 1',
  'ALTER TABLE trip_sos_events
    ADD COLUMN resolved_at BIGINT NULL,
    ADD COLUMN resolved_by_user_id BINARY(16) NULL,
    ADD COLUMN resolved_by_passenger_id BINARY(16) NULL,
    ADD COLUMN resolution_reason VARCHAR(1000) NULL,
    ADD COLUMN resolution_source VARCHAR(32) NULL'
);
PREPARE trip_sos_resolution_fields_statement FROM @trip_sos_resolution_fields_sql;
EXECUTE trip_sos_resolution_fields_statement;
DEALLOCATE PREPARE trip_sos_resolution_fields_statement;
