SET @trip_vehicle_sql := IF(EXISTS (
  SELECT 1 FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'trips' AND column_name = 'supplier_vehicle_id'
), 'SELECT 1', 'ALTER TABLE trips ADD COLUMN supplier_vehicle_id BINARY(16) NULL');
PREPARE trip_vehicle_stmt FROM @trip_vehicle_sql;
EXECUTE trip_vehicle_stmt;
DEALLOCATE PREPARE trip_vehicle_stmt;

-- MySQL rechecks existing foreign keys when rebuilding trips. Retry after
-- missing tenant references have been repaired, leaving historical rows intact.
SET @trip_vehicle_sql := IF(EXISTS (
  SELECT 1 FROM information_schema.key_column_usage
  WHERE table_schema = DATABASE() AND table_name = 'trips' AND column_name = 'supplier_vehicle_id'
    AND referenced_table_name = 'vendor_partner_driver_vehicles' AND referenced_column_name = 'id'
) OR EXISTS (
  SELECT 1 FROM trips t
  WHERE t.tenant_id IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM tenants tenant WHERE tenant.id = t.tenant_id)
), 'SELECT 1', 'ALTER TABLE trips ADD CONSTRAINT fk_trip_supplier_vehicle FOREIGN KEY (supplier_vehicle_id) REFERENCES vendor_partner_driver_vehicles(id)');
PREPARE trip_vehicle_stmt FROM @trip_vehicle_sql;
EXECUTE trip_vehicle_stmt;
DEALLOCATE PREPARE trip_vehicle_stmt;
