-- Run after 20261218_add_owner_cum_drivers.sql. Combined orders have no trip summary.
ALTER TABLE purchase_orders
    ADD COLUMN owner_cum_driver_id BINARY(16) NULL,
    ADD CONSTRAINT fk_po_owner_driver FOREIGN KEY (owner_cum_driver_id) REFERENCES owner_cum_drivers(id),
    ADD CONSTRAINT chk_po_owner_supplier CHECK (owner_cum_driver_id IS NULL OR supplier_vendor_id IS NULL),
    ADD COLUMN active_owner_summary_id BINARY(16) GENERATED ALWAYS AS
        (CASE WHEN owner_cum_driver_id IS NOT NULL AND is_deleted = b'0' THEN trip_summary_id END) STORED,
    ADD UNIQUE KEY uq_active_owner_po (active_owner_summary_id);
