SET @trip_status_data_type := (
  SELECT data_type
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trips'
    AND column_name = 'trip_status'
);
SET @trip_status_nullable := (
  SELECT is_nullable
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trips'
    AND column_name = 'trip_status'
);
SET @trip_status_default := (
  SELECT column_default
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trips'
    AND column_name = 'trip_status'
);
SET @trip_status_migration_sql := IF(
  @trip_status_data_type = 'enum',
  CONCAT(
    'ALTER TABLE trips MODIFY COLUMN trip_status ENUM(',
    '''ALLOTTED'',''ARRIVED'',''CANCELLED'',''CLOSED'',''COMPLETED'',''CONFIRMED'',',
    '''CREATED'',''DISPATCHED'',''EXPIRED'',''FAILED'',''NO_SHOW'',''REQUESTING'',',
    '''STARTED'',''DRIVER_ACCEPTED'',''DRIVER_REJECTED'',''REALLOCATED'',''SOS'',''VENDOR_CANCELLED'') ',
    IF(@trip_status_nullable = 'NO', 'NOT NULL', 'NULL'),
    IF(@trip_status_default IS NULL, '', CONCAT(' DEFAULT ', QUOTE(@trip_status_default)))
  ),
  'SELECT 1'
);
PREPARE trip_status_migration_statement FROM @trip_status_migration_sql;
EXECUTE trip_status_migration_statement;
DEALLOCATE PREPARE trip_status_migration_statement;
