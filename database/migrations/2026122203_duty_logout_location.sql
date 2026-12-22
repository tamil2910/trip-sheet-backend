SET @logout_columns := (
  SELECT CONCAT_WS(', ',
    IF(COUNT(CASE WHEN column_name = 'duty_logout_lat' THEN 1 END) = 0,
       'ADD COLUMN duty_logout_lat DOUBLE NULL', NULL),
    IF(COUNT(CASE WHEN column_name = 'duty_logout_lng' THEN 1 END) = 0,
       'ADD COLUMN duty_logout_lng DOUBLE NULL', NULL),
    IF(COUNT(CASE WHEN column_name = 'duty_logout_address' THEN 1 END) = 0,
       'ADD COLUMN duty_logout_address TEXT NULL', NULL)
  ) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'vendor_employee_attendance'
);
SET @logout_sql := IF(@logout_columns = '', 'SELECT 1', CONCAT('ALTER TABLE vendor_employee_attendance ', @logout_columns));
PREPARE logout_stmt FROM @logout_sql;
EXECUTE logout_stmt;
DEALLOCATE PREPARE logout_stmt;

SET @logout_columns := (
  SELECT CONCAT_WS(', ',
    IF(COUNT(CASE WHEN column_name = 'duty_logout_lat' THEN 1 END) = 0,
       'ADD COLUMN duty_logout_lat DOUBLE NULL', NULL),
    IF(COUNT(CASE WHEN column_name = 'duty_logout_lng' THEN 1 END) = 0,
       'ADD COLUMN duty_logout_lng DOUBLE NULL', NULL),
    IF(COUNT(CASE WHEN column_name = 'duty_logout_address' THEN 1 END) = 0,
       'ADD COLUMN duty_logout_address TEXT NULL', NULL)
  ) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'driver_attendance'
);
SET @logout_sql := IF(@logout_columns = '', 'SELECT 1', CONCAT('ALTER TABLE driver_attendance ', @logout_columns));
PREPARE logout_stmt FROM @logout_sql;
EXECUTE logout_stmt;
DEALLOCATE PREPARE logout_stmt;
