SET @trip_feedback_table_exists := (
  SELECT COUNT(*) FROM information_schema.tables
  WHERE table_schema = DATABASE() AND table_name = 'trip_feedbacks'
);

SET @trip_feedback_column_exists := (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'trip_feedbacks'
    AND column_name = 'driver_professionalism_rating'
);
SET @trip_feedback_column_sql := IF(@trip_feedback_table_exists = 0 OR @trip_feedback_column_exists > 0,
  'SELECT 1', 'ALTER TABLE trip_feedbacks ADD COLUMN driver_professionalism_rating INT NULL');
PREPARE trip_feedback_column_statement FROM @trip_feedback_column_sql;
EXECUTE trip_feedback_column_statement;
DEALLOCATE PREPARE trip_feedback_column_statement;

SET @trip_feedback_column_exists := (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'trip_feedbacks'
    AND column_name = 'punctuality_rating'
);
SET @trip_feedback_column_sql := IF(@trip_feedback_table_exists = 0 OR @trip_feedback_column_exists > 0,
  'SELECT 1', 'ALTER TABLE trip_feedbacks ADD COLUMN punctuality_rating INT NULL');
PREPARE trip_feedback_column_statement FROM @trip_feedback_column_sql;
EXECUTE trip_feedback_column_statement;
DEALLOCATE PREPARE trip_feedback_column_statement;

SET @trip_feedback_column_exists := (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'trip_feedbacks'
    AND column_name = 'recommendation'
);
SET @trip_feedback_column_sql := IF(@trip_feedback_table_exists = 0 OR @trip_feedback_column_exists > 0,
  'SELECT 1', 'ALTER TABLE trip_feedbacks ADD COLUMN recommendation VARCHAR(10) NULL');
PREPARE trip_feedback_column_statement FROM @trip_feedback_column_sql;
EXECUTE trip_feedback_column_statement;
DEALLOCATE PREPARE trip_feedback_column_statement;

SET @trip_feedback_column_exists := (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'trip_feedbacks'
    AND column_name = 'suggestions'
);
SET @trip_feedback_column_sql := IF(@trip_feedback_table_exists = 0 OR @trip_feedback_column_exists > 0,
  'SELECT 1', 'ALTER TABLE trip_feedbacks ADD COLUMN suggestions VARCHAR(2000) NULL');
PREPARE trip_feedback_column_statement FROM @trip_feedback_column_sql;
EXECUTE trip_feedback_column_statement;
DEALLOCATE PREPARE trip_feedback_column_statement;

SET @trip_feedback_nullable_columns := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trip_feedbacks'
    AND column_name IN (
      'driver_behaviour_rating',
      'driver_cleanliness_rating',
      'vehicle_condition_rating',
      'executed_vendor_id',
      'origin_vendor_id',
      'organisation_id'
    )
    AND is_nullable = 'NO'
);
SET @trip_feedback_nullable_sql := IF(
  @trip_feedback_table_exists = 0 OR @trip_feedback_nullable_columns = 0,
  'SELECT 1',
  'ALTER TABLE trip_feedbacks
    MODIFY COLUMN driver_behaviour_rating INT NULL,
    MODIFY COLUMN driver_cleanliness_rating INT NULL,
    MODIFY COLUMN vehicle_condition_rating INT NULL,
    MODIFY COLUMN executed_vendor_id BINARY(16) NULL,
    MODIFY COLUMN origin_vendor_id BINARY(16) NULL,
    MODIFY COLUMN organisation_id BINARY(16) NULL'
);
PREPARE trip_feedback_nullable_statement FROM @trip_feedback_nullable_sql;
EXECUTE trip_feedback_nullable_statement;
DEALLOCATE PREPARE trip_feedback_nullable_statement;
