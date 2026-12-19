SET @duty_location_sql := (
  SELECT CASE
    WHEN COUNT(CASE WHEN column_name = 'duty_login_lat' THEN 1 END) > 0 THEN 'SELECT 1'
    WHEN COUNT(CASE WHEN column_name = 'duty_login_latitude' THEN 1 END) > 0
      THEN 'ALTER TABLE vendor_employee_attendance CHANGE COLUMN duty_login_latitude duty_login_lat DOUBLE NULL'
    ELSE 'ALTER TABLE vendor_employee_attendance ADD COLUMN duty_login_lat DOUBLE NULL'
  END FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'vendor_employee_attendance'
);
PREPARE duty_location_stmt FROM @duty_location_sql;
EXECUTE duty_location_stmt;
DEALLOCATE PREPARE duty_location_stmt;

SET @duty_location_sql := (
  SELECT CASE
    WHEN COUNT(CASE WHEN column_name = 'duty_login_lng' THEN 1 END) > 0 THEN 'SELECT 1'
    WHEN COUNT(CASE WHEN column_name = 'duty_login_longitude' THEN 1 END) > 0
      THEN 'ALTER TABLE vendor_employee_attendance CHANGE COLUMN duty_login_longitude duty_login_lng DOUBLE NULL'
    ELSE 'ALTER TABLE vendor_employee_attendance ADD COLUMN duty_login_lng DOUBLE NULL'
  END FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'vendor_employee_attendance'
);
PREPARE duty_location_stmt FROM @duty_location_sql;
EXECUTE duty_location_stmt;
DEALLOCATE PREPARE duty_location_stmt;
