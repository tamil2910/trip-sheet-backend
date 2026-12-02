ALTER TABLE vendor_partner_driver_vehicles
  ADD COLUMN is_attached_with_vendor BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN start_date BIGINT NULL,
  ADD COLUMN end_date BIGINT NULL;
