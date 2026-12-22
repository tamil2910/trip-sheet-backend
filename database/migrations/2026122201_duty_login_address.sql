SET @location_sql := (
  SELECT CONCAT('ALTER TABLE vendor_employee_attendance ', CONCAT_WS(', ',
    IF(COUNT(CASE WHEN column_name = 'duty_login_address' THEN 1 END) = 0,
       'ADD COLUMN duty_login_address TEXT NULL', NULL)
  )) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'vendor_employee_attendance'
);
SET @location_sql := IF(@location_sql = 'ALTER TABLE vendor_employee_attendance ', 'SELECT 1', @location_sql);
PREPARE location_stmt FROM @location_sql;
EXECUTE location_stmt;
DEALLOCATE PREPARE location_stmt;

SET @location_sql := (
  SELECT CONCAT('ALTER TABLE driver_attendance ', CONCAT_WS(', ',
    IF(COUNT(CASE WHEN column_name = 'duty_login_lat' THEN 1 END) = 0,
       'ADD COLUMN duty_login_lat DOUBLE NULL', NULL),
    IF(COUNT(CASE WHEN column_name = 'duty_login_lng' THEN 1 END) = 0,
       'ADD COLUMN duty_login_lng DOUBLE NULL', NULL),
    IF(COUNT(CASE WHEN column_name = 'duty_login_address' THEN 1 END) = 0,
       'ADD COLUMN duty_login_address TEXT NULL', NULL)
  )) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'driver_attendance'
);
SET @location_sql := IF(@location_sql = 'ALTER TABLE driver_attendance ', 'SELECT 1', @location_sql);
PREPARE location_stmt FROM @location_sql;
EXECUTE location_stmt;
DEALLOCATE PREPARE location_stmt;
