ALTER TABLE trips
  ADD COLUMN supplier_vehicle_id BINARY(16) NULL,
  ADD CONSTRAINT fk_trip_supplier_vehicle FOREIGN KEY (supplier_vehicle_id)
    REFERENCES vendor_partner_driver_vehicles(id);
