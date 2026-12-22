CREATE TABLE IF NOT EXISTS invoice_number_rules (
  id BINARY(16) NOT NULL,
  created_at BIGINT,
  updated_at BIGINT,
  deleted_at BIGINT,
  created_by VARCHAR(255),
  updated_by VARCHAR(255),
  deleted_by VARCHAR(255),
  is_deleted BIT,
  tenant_id BINARY(16) NOT NULL,
  prefix VARCHAR(255) NOT NULL,
  financial_year VARCHAR(9) NOT NULL,
  suffix VARCHAR(255) NULL,
  sequence_start BIGINT NOT NULL,
  next_sequence BIGINT NOT NULL,
  next_combined_sequence BIGINT NOT NULL,
  is_default BIT NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_invoice_number_rule_tenant (tenant_id),
  INDEX idx_invoice_number_rule_tenant_default (tenant_id, is_default),
  CONSTRAINT fk_invoice_number_rule_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id)
);

CREATE TABLE IF NOT EXISTS purchase_order_number_rules (
  id BINARY(16) NOT NULL,
  created_at BIGINT,
  updated_at BIGINT,
  deleted_at BIGINT,
  created_by VARCHAR(255),
  updated_by VARCHAR(255),
  deleted_by VARCHAR(255),
  is_deleted BIT,
  vendor_id BINARY(16) NOT NULL,
  period VARCHAR(9) NOT NULL,
  suffix VARCHAR(255) NULL,
  sequence_start BIGINT NOT NULL,
  next_sequence BIGINT NOT NULL,
  is_default BIT NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_po_number_rule_vendor (vendor_id),
  INDEX idx_po_number_rule_vendor_default (vendor_id, is_default),
  CONSTRAINT fk_po_number_rule_vendor FOREIGN KEY (vendor_id) REFERENCES tenants (id)
);

CREATE TABLE IF NOT EXISTS labels (
  id BINARY(16) NOT NULL,
  created_at BIGINT,
  updated_at BIGINT,
  deleted_at BIGINT,
  created_by VARCHAR(255),
  updated_by VARCHAR(255),
  deleted_by VARCHAR(255),
  is_deleted BIT,
  name VARCHAR(255) NOT NULL,
  color VARCHAR(255) NULL,
  tenant_id BINARY(16) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_label_tenant_deleted_name (tenant_id, is_deleted, name),
  CONSTRAINT fk_label_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id)
);

CREATE TABLE IF NOT EXISTS vendor_partner_driver_vehicles (
  id BINARY(16) NOT NULL,
  created_at BIGINT,
  updated_at BIGINT,
  deleted_at BIGINT,
  created_by VARCHAR(255),
  updated_by VARCHAR(255),
  deleted_by VARCHAR(255),
  is_deleted BIT,
  primary_vendor_id BINARY(16) NOT NULL,
  partner_vendor_id BINARY(16) NOT NULL,
  type VARCHAR(16) NOT NULL,
  driver_name VARCHAR(255) NULL,
  phone VARCHAR(255) NULL,
  email VARCHAR(255) NULL,
  driver_id BINARY(16) NULL,
  vehicle_number VARCHAR(255) NULL,
  vehicle_type_id BINARY(16) NULL,
  is_attached_with_vendor BOOLEAN NOT NULL DEFAULT FALSE,
  start_date BIGINT NULL,
  end_date BIGINT NULL,
  PRIMARY KEY (id),
  INDEX idx_vpdv_primary_partner (primary_vendor_id, partner_vendor_id),
  UNIQUE KEY uq_vpdv_primary_partner_phone (primary_vendor_id, partner_vendor_id, phone),
  UNIQUE KEY uq_vpdv_primary_partner_email (primary_vendor_id, partner_vendor_id, email),
  UNIQUE KEY uq_vpdv_primary_partner_vehicle_number (primary_vendor_id, partner_vendor_id, vehicle_number),
  CONSTRAINT fk_vpdv_primary_vendor FOREIGN KEY (primary_vendor_id)
    REFERENCES tenants (id),
  CONSTRAINT fk_vpdv_partner_vendor FOREIGN KEY (partner_vendor_id)
    REFERENCES tenants (id),
  CONSTRAINT fk_vpdv_driver FOREIGN KEY (driver_id)
    REFERENCES drivers (id),
  CONSTRAINT fk_vpdv_vehicle_type FOREIGN KEY (vehicle_type_id)
    REFERENCES vehicle_types (id)
);

-- Vehicle model names are labels, not identifiers. Remove the legacy
-- tenant/model-name unique index while keeping tenant/vehicle-number unique.
SELECT index_name INTO @legacy_vehicle_model_unique_index
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'vehicles'
  AND non_unique = 0 AND index_name <> 'PRIMARY'
GROUP BY index_name
HAVING COUNT(DISTINCT column_name) = 2
  AND SUM(column_name IN ('tenant_id', 'model_name')) = 2
LIMIT 1;
SET @legacy_vehicle_model_unique_sql := IF(@legacy_vehicle_model_unique_index IS NULL,
  'SELECT 1',
  CONCAT('ALTER TABLE vehicles DROP INDEX `', @legacy_vehicle_model_unique_index, '`')
);
PREPARE legacy_vehicle_model_unique_statement FROM @legacy_vehicle_model_unique_sql;
EXECUTE legacy_vehicle_model_unique_statement;
DEALLOCATE PREPARE legacy_vehicle_model_unique_statement;

-- Private payable raised for each adjacent vendor delegation hop.
CREATE TABLE IF NOT EXISTS purchase_invoices (
  id BINARY(16) NOT NULL,
  created_at BIGINT,
  updated_at BIGINT,
  deleted_at BIGINT,
  created_by VARCHAR(255),
  updated_by VARCHAR(255),
  deleted_by VARCHAR(255),
  is_deleted BIT,
  invoice_number VARCHAR(255) NULL,
  purchase_invoice_number VARCHAR(255) NULL,
  source_invoice_id BINARY(16) NULL,
  delegation_history_id BINARY(16) NOT NULL,
  trip_summary_id BINARY(16) NOT NULL,
  payer_vendor_id BINARY(16) NOT NULL,
  payee_vendor_id BINARY(16) NOT NULL,
  amount_payable DECIMAL(12,2) NOT NULL,
  amount_receivable DECIMAL(12,2) NOT NULL,
  earning DECIMAL(12,2) NOT NULL,
  currency_code VARCHAR(255),
  rate_card_package_name VARCHAR(255),
  notes VARCHAR(255),
  status VARCHAR(32) NOT NULL DEFAULT 'GENERATED',
  PRIMARY KEY (id),
  UNIQUE KEY uk_purchase_invoice_delegation (delegation_history_id),
  UNIQUE KEY uk_purchase_invoice_source_invoice (source_invoice_id),
  INDEX idx_purchase_invoice_payer (payer_vendor_id),
  INDEX idx_purchase_invoice_payee (payee_vendor_id),
  CONSTRAINT fk_purchase_invoice_delegation FOREIGN KEY (delegation_history_id)
    REFERENCES trip_vendor_delegation_history (id),
  CONSTRAINT fk_purchase_invoice_summary FOREIGN KEY (trip_summary_id)
    REFERENCES trip_summaries (id),
  CONSTRAINT fk_purchase_invoice_payer FOREIGN KEY (payer_vendor_id)
    REFERENCES tenants (id),
  CONSTRAINT fk_purchase_invoice_payee FOREIGN KEY (payee_vendor_id)
    REFERENCES tenants (id),
  CONSTRAINT fk_purchase_invoice_source_invoice FOREIGN KEY (source_invoice_id)
    REFERENCES invoices (id)
);

-- Vendor-to-vendor invoice workflow fields for databases that already had
-- purchase_invoices before the linked Vendor B PO was introduced.
SET @purchase_invoice_number_exists := (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'purchase_invoices'
    AND column_name = 'purchase_invoice_number'
);
SET @purchase_invoice_number_sql := IF(@purchase_invoice_number_exists = 0,
  'ALTER TABLE purchase_invoices ADD COLUMN purchase_invoice_number VARCHAR(255) NULL',
  'SELECT 1'
);
PREPARE purchase_invoice_number_statement FROM @purchase_invoice_number_sql;
EXECUTE purchase_invoice_number_statement;
DEALLOCATE PREPARE purchase_invoice_number_statement;

SET @purchase_invoice_source_invoice_exists := (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'purchase_invoices'
    AND column_name = 'source_invoice_id'
);
SET @purchase_invoice_source_invoice_sql := IF(@purchase_invoice_source_invoice_exists = 0,
  'ALTER TABLE purchase_invoices ADD COLUMN source_invoice_id BINARY(16) NULL',
  'SELECT 1'
);
PREPARE purchase_invoice_source_invoice_statement FROM @purchase_invoice_source_invoice_sql;
EXECUTE purchase_invoice_source_invoice_statement;
DEALLOCATE PREPARE purchase_invoice_source_invoice_statement;

SET @purchase_invoice_source_invoice_index_exists := (
  SELECT COUNT(*) FROM information_schema.statistics
  WHERE table_schema = DATABASE() AND table_name = 'purchase_invoices'
    AND index_name = 'uk_purchase_invoice_source_invoice'
);
SET @purchase_invoice_source_invoice_index_sql := IF(@purchase_invoice_source_invoice_index_exists = 0,
  'ALTER TABLE purchase_invoices ADD UNIQUE KEY uk_purchase_invoice_source_invoice (source_invoice_id)',
  'SELECT 1'
);
PREPARE purchase_invoice_source_invoice_index_statement FROM @purchase_invoice_source_invoice_index_sql;
EXECUTE purchase_invoice_source_invoice_index_statement;
DEALLOCATE PREPARE purchase_invoice_source_invoice_index_statement;

-- ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS supplier_vendor_id BINARY(16) NULL;
UPDATE purchase_orders po
JOIN tenants t ON t.tenant_name = po.supplier_name AND t.tenant_type = 'VENDOR'
SET po.supplier_vendor_id = t.id
WHERE po.supplier_vendor_id IS NULL;

-- A trip summary has one organisation PO plus one PO for each delegation hop.
-- Older versions mapped this relation as one-to-one, which made the first PO
-- consume the unique trip_summary_id and blocked the Vendor B PO.
SET @po_trip_summary_index_exists := (
  SELECT COUNT(*) FROM information_schema.statistics
  WHERE table_schema = DATABASE() AND table_name = 'purchase_orders'
    AND index_name = 'idx_purchase_orders_trip_summary'
);
SET @po_trip_summary_index_sql := IF(@po_trip_summary_index_exists = 0,
  'ALTER TABLE purchase_orders ADD INDEX idx_purchase_orders_trip_summary (trip_summary_id)',
  'SELECT 1'
);
PREPARE po_trip_summary_index_statement FROM @po_trip_summary_index_sql;
EXECUTE po_trip_summary_index_statement;
DEALLOCATE PREPARE po_trip_summary_index_statement;

SELECT index_name INTO @legacy_po_trip_summary_unique_index
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'purchase_orders'
  AND column_name = 'trip_summary_id' AND non_unique = 0 AND index_name <> 'PRIMARY'
LIMIT 1;
SET @legacy_po_trip_summary_unique_sql := IF(@legacy_po_trip_summary_unique_index IS NULL,
  'SELECT 1',
  CONCAT('ALTER TABLE purchase_orders DROP INDEX `', @legacy_po_trip_summary_unique_index, '`')
);
PREPARE legacy_po_trip_summary_unique_statement FROM @legacy_po_trip_summary_unique_sql;
EXECUTE legacy_po_trip_summary_unique_statement;
DEALLOCATE PREPARE legacy_po_trip_summary_unique_statement;

-- Add the PO-equivalent snapshot fields to databases created by the first
-- PurchaseInvoice version (safe to run repeatedly on MySQL 8).
-- ALTER TABLE purchase_invoices
--   ADD COLUMN IF NOT EXISTS order_number VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS document_type VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS document_date BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS due_date BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS billing_period_start BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS billing_period_end BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS bill_to_name VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS bill_to_code VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS bill_to_gstin VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS bill_to_address VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS supplier_name VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS supplier_phone VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS supplier_address VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS line_item_count INT NULL,
--   ADD COLUMN IF NOT EXISTS line_items_snapshot LONGTEXT NULL,
--   ADD COLUMN IF NOT EXISTS garage_start_time BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS garage_end_time BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_start_time BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_start_km_odo BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_start_km_odo_image BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_end_time BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_end_km_odo BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_end_km_odo_image BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_duration BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_distance BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_extra_km_odo BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_extra_km BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_extra_hr BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_startgpskm BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_endgpskm BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_gps_duration BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS trip_gps_distance BIGINT NULL,
--   ADD COLUMN IF NOT EXISTS dispatch_lat DOUBLE NULL,
--   ADD COLUMN IF NOT EXISTS dispatch_lng DOUBLE NULL,
--   ADD COLUMN IF NOT EXISTS arrived_lat DOUBLE NULL,
--   ADD COLUMN IF NOT EXISTS arrived_lng DOUBLE NULL,
--   ADD COLUMN IF NOT EXISTS trip_start_lat DOUBLE NULL,
--   ADD COLUMN IF NOT EXISTS trip_start_lng DOUBLE NULL,
--   ADD COLUMN IF NOT EXISTS trip_end_lat DOUBLE NULL,
--   ADD COLUMN IF NOT EXISTS trip_end_lng DOUBLE NULL,
--   ADD COLUMN IF NOT EXISTS garage_end_lat DOUBLE NULL,
--   ADD COLUMN IF NOT EXISTS garage_end_lng DOUBLE NULL,
--   ADD COLUMN IF NOT EXISTS trip_calculation_field_name VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS extra_hr_calculation_field_name VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS extra_km_calculation_field_name VARCHAR(255) NULL,
--   ADD COLUMN IF NOT EXISTS base_fare_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS base_fare_qty DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS base_fare_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS extra_km_charge_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS extra_km_qty DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS extra_km_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS extra_hr_charge_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS extra_hr_qty DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS extra_hr_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS daily_allowance_charge_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS daily_allowance_qty DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS daily_allowance_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS early_allowance_charge_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS early_allowance_qty DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS early_allowance_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS late_allowance_charge_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS late_allowance_qty DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS late_allowance_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS hourly_allowance_charge DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS hourly_allowance_qty DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS hourly_allowance_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS toll_charge_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS toll_qty DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS toll_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS parking_charge_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS parking_qty DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS parking_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS other_charge_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS other_qty DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS other_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS taxable_sub_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS gst_percentage DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS gst_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS cgst_percentage DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS cgst_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS sgst_percentage DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS sgst_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS igst_percentage DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS igst_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS taxable_total_with_gst DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS non_taxable_total DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS round_off_amount DECIMAL(12,2) NULL,
--   ADD COLUMN IF NOT EXISTS total_amount DECIMAL(12,2) NULL;
-- ALTER TABLE purchase_invoices
--   ADD COLUMN IF NOT EXISTS status VARCHAR(32) NOT NULL DEFAULT 'GENERATED';

SET @trip_arrived_time_exists := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trip_summaries'
    AND column_name = 'trip_arrived_time'
);
SET @trip_arrived_time_sql := IF(
  @trip_arrived_time_exists = 0,
  'ALTER TABLE trip_summaries ADD COLUMN trip_arrived_time BIGINT NULL',
  'SELECT 1'
);
PREPARE trip_arrived_time_statement FROM @trip_arrived_time_sql;
EXECUTE trip_arrived_time_statement;
DEALLOCATE PREPARE trip_arrived_time_statement;

SET @trip_airport_transfer_type_exists := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trips'
    AND column_name = 'airport_transfer_type'
);
SET @trip_airport_transfer_type_sql := IF(
  @trip_airport_transfer_type_exists = 0,
  'ALTER TABLE trips ADD COLUMN airport_transfer_type VARCHAR(255) NULL',
  'SELECT 1'
);
PREPARE trip_airport_transfer_type_statement FROM @trip_airport_transfer_type_sql;
EXECUTE trip_airport_transfer_type_statement;
DEALLOCATE PREPARE trip_airport_transfer_type_statement;

SET @trip_summary_id_exists := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trips'
    AND column_name = 'trip_summary_id'
);
SET @trip_summary_id_sql := IF(
  @trip_summary_id_exists = 0,
  'ALTER TABLE trips ADD COLUMN trip_summary_id BINARY(16) NULL',
  'SELECT 1'
);
PREPARE trip_summary_id_statement FROM @trip_summary_id_sql;
EXECUTE trip_summary_id_statement;
DEALLOCATE PREPARE trip_summary_id_statement;

SET @trip_label_id_exists := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trips'
    AND column_name = 'label_id'
);
SET @trip_label_id_sql := IF(
  @trip_label_id_exists = 0,
  'ALTER TABLE trips ADD COLUMN label_id BINARY(16) NULL',
  'SELECT 1'
);
PREPARE trip_label_id_statement FROM @trip_label_id_sql;
EXECUTE trip_label_id_statement;
DEALLOCATE PREPARE trip_label_id_statement;

SET @trip_share_to_partner_exists := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trips'
    AND column_name = 'is_share_to_partner'
);
SET @trip_share_to_partner_sql := IF(
  @trip_share_to_partner_exists = 0,
  'ALTER TABLE trips ADD COLUMN is_share_to_partner BOOLEAN NOT NULL DEFAULT FALSE',
  'SELECT 1'
);
PREPARE trip_share_to_partner_statement FROM @trip_share_to_partner_sql;
EXECUTE trip_share_to_partner_statement;
DEALLOCATE PREPARE trip_share_to_partner_statement;

SET @trip_partner_response_status_exists := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'trips'
    AND column_name = 'partner_response_status'
);
SET @trip_partner_response_status_sql := IF(
  @trip_partner_response_status_exists = 0,
  'ALTER TABLE trips ADD COLUMN partner_response_status VARCHAR(20) NOT NULL DEFAULT ''NOT_SHARED''',
  'SELECT 1'
);
PREPARE trip_partner_response_status_statement FROM @trip_partner_response_status_sql;
EXECUTE trip_partner_response_status_statement;
DEALLOCATE PREPARE trip_partner_response_status_statement;

SET @delegation_status_exists := (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'trip_vendor_delegation_history'
    AND column_name = 'delegation_status'
);
SET @delegation_status_sql := IF(
  @delegation_status_exists = 0,
  'ALTER TABLE trip_vendor_delegation_history ADD COLUMN delegation_status VARCHAR(30) NULL',
  'SELECT 1'
);
PREPARE delegation_status_statement FROM @delegation_status_sql;
EXECUTE delegation_status_statement;
DEALLOCATE PREPARE delegation_status_statement;

SET @delegation_response_status_exists := (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'trip_vendor_delegation_history'
    AND column_name = 'response_status'
);
SET @delegation_response_status_sql := IF(
  @delegation_response_status_exists = 0,
  'ALTER TABLE trip_vendor_delegation_history ADD COLUMN response_status VARCHAR(20) NOT NULL DEFAULT ''NOT_SHARED''',
  'SELECT 1'
);
PREPARE delegation_response_status_statement FROM @delegation_response_status_sql;
EXECUTE delegation_response_status_statement;
DEALLOCATE PREPARE delegation_response_status_statement;

UPDATE trips trip
JOIN trip_summaries summary ON summary.trip_id = trip.id
SET trip.trip_summary_id = summary.id
WHERE trip.trip_summary_id IS NULL;

-- Keep legacy invoice databases compatible with the current invoice lifecycle.
ALTER TABLE invoices
  MODIFY COLUMN status ENUM(
    'DRAFT', 'VERIFIED', 'APPROVED', 'ISSUED',
    'GENERATED', 'PAYMENT_RECEIVED', 'CANCELLED'
  ) NULL;

UPDATE invoices
SET status = 'GENERATED'
WHERE status IN ('DRAFT', 'VERIFIED', 'APPROVED', 'ISSUED') OR status IS NULL;

ALTER TABLE invoices
  MODIFY COLUMN status ENUM('GENERATED', 'PAYMENT_RECEIVED', 'CANCELLED') NOT NULL;
  -- ADD COLUMN IF NOT EXISTS purchase_order_id BINARY(16) NULL,
  -- ADD COLUMN IF NOT EXISTS approved_by_side ENUM('VENDOR', 'ORGANISATION') NULL,
  -- ADD COLUMN IF NOT EXISTS approved_by_user_id VARCHAR(255) NULL,
  -- ADD COLUMN IF NOT EXISTS approved_at BIGINT NULL,
  -- ADD COLUMN IF NOT EXISTS is_printed_invoice BIT NOT NULL DEFAULT b'0',
  -- ADD COLUMN IF NOT EXISTS is_downloaded_invoice BIT NOT NULL DEFAULT b'0';

-- CREATE INDEX IF NOT EXISTS idx_invoices_purchase_order ON invoices (purchase_order_id);

SET @legacy_invoice_po_index_exists := (
  SELECT COUNT(*)
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'invoices'
    AND index_name = 'uk_invoices_purchase_order'
);
SET @legacy_invoice_po_index_sql := IF(
  @legacy_invoice_po_index_exists = 1,
  'ALTER TABLE invoices DROP INDEX uk_invoices_purchase_order',
  'SELECT 1'
);
PREPARE legacy_invoice_po_index_statement FROM @legacy_invoice_po_index_sql;
EXECUTE legacy_invoice_po_index_statement;
DEALLOCATE PREPARE legacy_invoice_po_index_statement;

-- Taxes selected for a vendor-to-vendor partnership.
CREATE TABLE IF NOT EXISTS vendor_partner_taxes (
  vendor_partner_id BINARY(16) NOT NULL,
  tax_id BINARY(16) NOT NULL,
  PRIMARY KEY (vendor_partner_id, tax_id),
  INDEX idx_vendor_partner_taxes_tax (tax_id),
  CONSTRAINT fk_vendor_partner_taxes_partner FOREIGN KEY (vendor_partner_id)
    REFERENCES vendor_partners (id),
  CONSTRAINT fk_vendor_partner_taxes_tax FOREIGN KEY (tax_id)
    REFERENCES taxes (id)
);

-- Older deployments created this join table with a BaseModel-style `id`
-- column. A @ManyToMany join table has no entity id, so remove that legacy
-- column and make the relationship columns its key.
SET @vendor_partner_tax_id_exists := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'vendor_partner_taxes'
    AND column_name = 'id'
);
SET @vendor_partner_tax_id_sql := IF(
  @vendor_partner_tax_id_exists = 1,
  'ALTER TABLE vendor_partner_taxes DROP PRIMARY KEY, DROP COLUMN id, ADD PRIMARY KEY (vendor_partner_id, tax_id)',
  'SELECT 1'
);
PREPARE vendor_partner_tax_id_statement FROM @vendor_partner_tax_id_sql;
EXECUTE vendor_partner_tax_id_statement;
DEALLOCATE PREPARE vendor_partner_tax_id_statement;

SET @vendor_partner_tax_tenant_id_exists := (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'vendor_partner_taxes'
    AND column_name = 'tenant_id'
);
SET @vendor_partner_tax_tenant_id_fk := (
  SELECT constraint_name
  FROM information_schema.key_column_usage
  WHERE table_schema = DATABASE()
    AND table_name = 'vendor_partner_taxes'
    AND column_name = 'tenant_id'
    AND referenced_table_name IS NOT NULL
  LIMIT 1
);
SET @vendor_partner_tax_tenant_id_sql := IF(
  @vendor_partner_tax_tenant_id_exists = 1,
  CONCAT(
    'ALTER TABLE vendor_partner_taxes ',
    IF(@vendor_partner_tax_tenant_id_fk IS NULL, '',
      CONCAT('DROP FOREIGN KEY `', @vendor_partner_tax_tenant_id_fk, '`, ')),
    'DROP COLUMN tenant_id'
  ),
  'SELECT 1'
);
PREPARE vendor_partner_tax_tenant_id_statement FROM @vendor_partner_tax_tenant_id_sql;
EXECUTE vendor_partner_tax_tenant_id_statement;
DEALLOCATE PREPARE vendor_partner_tax_tenant_id_statement;

CREATE TABLE IF NOT EXISTS credit_debit_notes (
  id BINARY(16) NOT NULL,
  created_at BIGINT,
  updated_at BIGINT,
  deleted_at BIGINT,
  created_by VARCHAR(255),
  updated_by VARCHAR(255),
  deleted_by VARCHAR(255),
  is_deleted BIT,
  note_number VARCHAR(255) NOT NULL,
  note_date BIGINT NOT NULL,
  apply_to VARCHAR(32) NOT NULL,
  note_type VARCHAR(255) NOT NULL,
  financial_year VARCHAR(4) NOT NULL,
  sequence_number INT NOT NULL,
  organisation_id BINARY(16) NULL,
  vendor_partner_id BINARY(16) NULL,
  is_non_taxable BIT NOT NULL,
  tax_amount DECIMAL(12,2),
  taxable_sub_total DECIMAL(12,2) NULL,
  total_amount DECIMAL(12,2) NOT NULL,
  remaining_amount DECIMAL(12,2) NOT NULL,
  attachment_url VARCHAR(255),
  comments LONGTEXT,
  PRIMARY KEY (id),
  UNIQUE KEY uk_credit_debit_note_number (note_number),
  UNIQUE KEY uk_credit_debit_note_sequence (organisation_id, note_type, financial_year, sequence_number),
  INDEX idx_credit_debit_note_organisation (organisation_id),
  INDEX idx_credit_debit_note_vendor_partner (vendor_partner_id),
  CONSTRAINT fk_credit_debit_note_organisation FOREIGN KEY (organisation_id) REFERENCES tenants (id),
  CONSTRAINT fk_credit_debit_note_vendor_partner FOREIGN KEY (vendor_partner_id) REFERENCES vendor_partners (id)
);

-- Repair legacy databases that predate the explicit note target.
SET @credit_debit_note_apply_to_exists := (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'credit_debit_notes'
    AND column_name = 'apply_to'
);
SET @credit_debit_note_apply_to_sql := IF(@credit_debit_note_apply_to_exists = 0,
  'ALTER TABLE credit_debit_notes ADD COLUMN apply_to VARCHAR(32) NULL AFTER note_date',
  'SELECT 1'
);
PREPARE credit_debit_note_apply_to_statement FROM @credit_debit_note_apply_to_sql;
EXECUTE credit_debit_note_apply_to_statement;
DEALLOCATE PREPARE credit_debit_note_apply_to_statement;

UPDATE credit_debit_notes
SET apply_to = CASE
  WHEN organisation_id IS NOT NULL THEN 'ORGANISATION'
  WHEN vendor_partner_id IS NOT NULL THEN 'VENDOR_PARTNER'
  ELSE apply_to
END
WHERE apply_to IS NULL;

-- Repair legacy databases that created either owner relation as NOT NULL.
ALTER TABLE credit_debit_notes
  MODIFY COLUMN organisation_id BINARY(16) NULL,
  MODIFY COLUMN vendor_partner_id BINARY(16) NULL;

CREATE TABLE IF NOT EXISTS credit_debit_note_taxes (
  credit_debit_note_id BINARY(16) NOT NULL,
  tax_id BINARY(16) NOT NULL,
  PRIMARY KEY (credit_debit_note_id, tax_id),
  INDEX idx_credit_debit_note_taxes_tax (tax_id),
  CONSTRAINT fk_credit_debit_note_taxes_note FOREIGN KEY (credit_debit_note_id) REFERENCES credit_debit_notes (id),
  CONSTRAINT fk_credit_debit_note_taxes_tax FOREIGN KEY (tax_id) REFERENCES taxes (id)
);

CREATE TABLE IF NOT EXISTS credit_debit_note_invoice_applications (
  id BINARY(16) NOT NULL,
  created_at BIGINT,
  updated_at BIGINT,
  deleted_at BIGINT,
  created_by VARCHAR(255),
  updated_by VARCHAR(255),
  deleted_by VARCHAR(255),
  is_deleted BIT,
  credit_debit_note_id BINARY(16) NOT NULL,
  invoice_id BINARY(16) NOT NULL,
  amount DECIMAL(12,2) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_cd_note_invoice_application_note (credit_debit_note_id),
  INDEX idx_cd_note_invoice_application_invoice (invoice_id),
  CONSTRAINT fk_cd_note_invoice_application_note FOREIGN KEY (credit_debit_note_id) REFERENCES credit_debit_notes (id),
  CONSTRAINT fk_cd_note_invoice_application_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id)
);

CREATE TABLE IF NOT EXISTS credit_debit_note_purchase_invoice_applications (
  id BINARY(16) NOT NULL,
  created_at BIGINT,
  updated_at BIGINT,
  deleted_at BIGINT,
  created_by VARCHAR(255),
  updated_by VARCHAR(255),
  deleted_by VARCHAR(255),
  is_deleted BIT,
  credit_debit_note_id BINARY(16) NOT NULL,
  purchase_invoice_id BINARY(16) NOT NULL,
  amount DECIMAL(12,2) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_cd_note_purchase_application_note (credit_debit_note_id),
  INDEX idx_cd_note_purchase_application_invoice (purchase_invoice_id),
  CONSTRAINT fk_cd_note_purchase_application_note FOREIGN KEY (credit_debit_note_id) REFERENCES credit_debit_notes (id),
  CONSTRAINT fk_cd_note_purchase_application_invoice FOREIGN KEY (purchase_invoice_id) REFERENCES purchase_invoices (id)
);

-- ALTER TABLE invoices
--   ADD COLUMN IF NOT EXISTS credit_debit_note_applied_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
--   ADD COLUMN IF NOT EXISTS current_payable_amount DECIMAL(12,2) NULL;

-- ALTER TABLE purchase_invoices
--   ADD COLUMN IF NOT EXISTS credit_debit_note_applied_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
--   ADD COLUMN IF NOT EXISTS current_payable_amount DECIMAL(12,2) NULL;

CREATE TABLE IF NOT EXISTS receipt_invoice_applications (
  id BINARY(16) NOT NULL,
  created_at BIGINT,
  updated_at BIGINT,
  deleted_at BIGINT,
  created_by VARCHAR(255),
  updated_by VARCHAR(255),
  deleted_by VARCHAR(255),
  is_deleted BIT,
  receipt_id BINARY(16) NOT NULL,
  invoice_id BINARY(16) NOT NULL,
  amount DECIMAL(12,2) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_receipt_invoice_application_receipt (receipt_id),
  INDEX idx_receipt_invoice_application_invoice (invoice_id),
  CONSTRAINT fk_receipt_invoice_application_receipt FOREIGN KEY (receipt_id) REFERENCES receipts (id),
  CONSTRAINT fk_receipt_invoice_application_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id)
);
CREATE TABLE IF NOT EXISTS chat_booking_drafts (
  id BINARY(16) NOT NULL,
  created_at BIGINT,
  updated_at BIGINT,
  deleted_at BIGINT,
  created_by VARCHAR(255),
  updated_by VARCHAR(255),
  deleted_by VARCHAR(255),
  is_deleted BIT,
  tenant_id BINARY(16) NOT NULL,
  request_text TEXT NOT NULL,
  booking_json TEXT NOT NULL,
  status VARCHAR(20) NOT NULL,
  expires_at BIGINT,
  trip_id VARCHAR(255),
  PRIMARY KEY (id),
  INDEX idx_chat_booking_draft_tenant (tenant_id, status),
  CONSTRAINT fk_chat_booking_draft_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id)
);
CREATE TABLE IF NOT EXISTS trip_location_updates (
  id BINARY(16) NOT NULL,
  trip_id BINARY(16) NOT NULL,
  latitude DOUBLE NOT NULL,
  longitude DOUBLE NOT NULL,
  recorded_at BIGINT NOT NULL,
  accuracy_meters DOUBLE NULL,
  speed_meters_per_second DOUBLE NULL,
  event_type VARCHAR(40) NULL,
  previous_speed_meters_per_second DOUBLE NULL,
  acceleration_meters_per_second_squared DOUBLE NULL,
  event_source VARCHAR(20) NULL,
  received_at BIGINT NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_trip_location_trip_recorded (trip_id, recorded_at),
  CONSTRAINT fk_trip_location_trip FOREIGN KEY (trip_id) REFERENCES trips (id)
);

CREATE TABLE IF NOT EXISTS trip_sos_events (
  id BINARY(16) NOT NULL,
  trip_id BINARY(16) NOT NULL,
  passenger_id BINARY(16) NOT NULL,
  triggered_at BIGINT NOT NULL,
  resolved_at BIGINT NULL,
  resolved_by_user_id BINARY(16) NULL,
  resolved_by_passenger_id BINARY(16) NULL,
  resolution_reason VARCHAR(1000) NULL,
  resolution_source VARCHAR(32) NULL,
  latitude DOUBLE NULL,
  longitude DOUBLE NULL,
  trigger_source VARCHAR(32) NOT NULL,
  created_at BIGINT NULL,
  updated_at BIGINT NULL,
  deleted_at BIGINT NULL,
  created_by VARCHAR(255) NULL,
  updated_by VARCHAR(255) NULL,
  deleted_by VARCHAR(255) NULL,
  is_deleted BIT(1) NULL DEFAULT b'0',
  PRIMARY KEY (id),
  INDEX idx_trip_sos_event_trip_triggered (trip_id, triggered_at),
  INDEX idx_trip_sos_event_passenger (passenger_id),
  CONSTRAINT fk_trip_sos_event_trip FOREIGN KEY (trip_id) REFERENCES trips (id),
  CONSTRAINT fk_trip_sos_event_passenger FOREIGN KEY (passenger_id) REFERENCES people_tenant (id)
);

CREATE TABLE IF NOT EXISTS trip_attentions (
  id BINARY(16) NOT NULL,
  trip_id BINARY(16) NOT NULL,
  reason VARCHAR(50) NOT NULL,
  created_at BIGINT NULL,
  updated_at BIGINT NULL,
  deleted_at BIGINT NULL,
  created_by VARCHAR(255) NULL,
  updated_by VARCHAR(255) NULL,
  deleted_by VARCHAR(255) NULL,
  is_deleted BIT(1) NULL DEFAULT b'0',
  PRIMARY KEY (id),
  UNIQUE KEY uq_trip_attention_trip_reason (trip_id, reason),
  CONSTRAINT fk_trip_attention_trip FOREIGN KEY (trip_id) REFERENCES trips (id)
);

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

CREATE TABLE IF NOT EXISTS rate_card_packages (
  id BINARY(16) NOT NULL,
  created_at BIGINT NULL,
  updated_at BIGINT NULL,
  deleted_at BIGINT NULL,
  created_by VARCHAR(255) NULL,
  updated_by VARCHAR(255) NULL,
  deleted_by VARCHAR(255) NULL,
  is_deleted BIT NULL,
  name VARCHAR(255) NOT NULL,
  valid_from BIGINT NULL,
  valid_to BIGINT NULL,
  is_default BIT NOT NULL DEFAULT b'0',
  vendor_partner_id BINARY(16) NULL,
  vendor_organisation_id BINARY(16) NULL,
  PRIMARY KEY (id),
  KEY idx_rate_card_package_partner_default (vendor_partner_id, is_default, is_deleted),
  KEY idx_rate_card_package_organisation_default (vendor_organisation_id, is_default, is_deleted),
  CONSTRAINT fk_rate_card_package_partner FOREIGN KEY (vendor_partner_id) REFERENCES vendor_partners (id),
  CONSTRAINT fk_rate_card_package_organisation FOREIGN KEY (vendor_organisation_id) REFERENCES vendor_organisations (id),
  CONSTRAINT chk_rate_card_package_owner CHECK (
    (vendor_partner_id IS NOT NULL AND vendor_organisation_id IS NULL)
    OR (vendor_partner_id IS NULL AND vendor_organisation_id IS NOT NULL)
  )
);

CREATE TABLE IF NOT EXISTS rate_card_package_items (
  id BINARY(16) NOT NULL,
  created_at BIGINT NULL,
  updated_at BIGINT NULL,
  deleted_at BIGINT NULL,
  created_by VARCHAR(255) NULL,
  updated_by VARCHAR(255) NULL,
  deleted_by VARCHAR(255) NULL,
  is_deleted BIT NULL,
  rate_card_package_id BINARY(16) NOT NULL,
  vendor_partner_rate_card_id BINARY(16) NULL,
  vendor_organisation_rate_card_id BINARY(16) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_rate_card_package_partner_item (rate_card_package_id, vendor_partner_rate_card_id),
  UNIQUE KEY uq_rate_card_package_organisation_item (rate_card_package_id, vendor_organisation_rate_card_id),
  CONSTRAINT fk_rcpi_package FOREIGN KEY (rate_card_package_id) REFERENCES rate_card_packages (id),
  CONSTRAINT fk_rcpi_partner_rate FOREIGN KEY (vendor_partner_rate_card_id) REFERENCES vendor_partner_rate_cards (id),
  CONSTRAINT fk_rcpi_organisation_rate FOREIGN KEY (vendor_organisation_rate_card_id) REFERENCES vendor_organisation_rate_cards (id),
  CONSTRAINT chk_rcpi_one_rate_card CHECK (
    (vendor_partner_rate_card_id IS NOT NULL AND vendor_organisation_rate_card_id IS NULL)
    OR (vendor_partner_rate_card_id IS NULL AND vendor_organisation_rate_card_id IS NOT NULL)
  )
);

CREATE TABLE IF NOT EXISTS vendor_employees (
  id BINARY(16) NOT NULL,
  created_at BIGINT NULL,
  updated_at BIGINT NULL,
  deleted_at BIGINT NULL,
  created_by VARCHAR(255) NULL,
  updated_by VARCHAR(255) NULL,
  deleted_by VARCHAR(255) NULL,
  is_deleted BIT NULL,
  name VARCHAR(255) NULL,
  email VARCHAR(255) NULL,
  phone VARCHAR(255) NULL,
  employee_number VARCHAR(255) NULL,
  is_user BIT NOT NULL DEFAULT b'0',
  tenant_id BINARY(16) NOT NULL,
  user_account_id BINARY(16) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_vendor_employee_user_account (user_account_id),
  KEY idx_vendor_employee_tenant (tenant_id),
  UNIQUE KEY uq_vendor_employee_tenant_number (tenant_id, employee_number),
  CONSTRAINT fk_vendor_employee_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
  CONSTRAINT fk_vendor_employee_user_account FOREIGN KEY (user_account_id) REFERENCES user_accounts (id)
);


-- Optional invoice references attached to expenses.
CREATE TABLE IF NOT EXISTS expense_invoices (
  expense_id BINARY(16) NOT NULL,
  invoice_id BINARY(16) NULL,
  invoice_number VARCHAR(100) NULL,
  INDEX idx_expense_invoice_expense (expense_id),
  INDEX idx_expense_invoice_invoice (invoice_id),
  CONSTRAINT fk_expense_invoice_expense FOREIGN KEY (expense_id) REFERENCES expenses (id),
  CONSTRAINT fk_expense_invoice_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id)
);

CREATE TABLE IF NOT EXISTS vendor_employee_attendance (
  id BINARY(16) NOT NULL,
  created_at BIGINT NULL,
  updated_at BIGINT NULL,
  deleted_at BIGINT NULL,
  created_by VARCHAR(255) NULL,
  updated_by VARCHAR(255) NULL,
  deleted_by VARCHAR(255) NULL,
  is_deleted BIT NULL,
  vendor_employee_id BINARY(16) NOT NULL,
  tenant_id BINARY(16) NOT NULL,
  attendance_date DATE NOT NULL,
  attendance_status VARCHAR(16) NULL,
  clock_in_at BIGINT NULL,
  clock_out_at BIGINT NULL,
  worked_duration_minutes BIGINT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_vendor_employee_attendance_day (vendor_employee_id, attendance_date),
  KEY idx_vendor_employee_attendance_tenant_day (tenant_id, attendance_date),
  CONSTRAINT fk_vendor_employee_attendance_employee FOREIGN KEY (vendor_employee_id) REFERENCES vendor_employees (id),
  CONSTRAINT fk_vendor_employee_attendance_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id)
);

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

CREATE TABLE IF NOT EXISTS driver_attendance (
  id BINARY(16) NOT NULL,
  created_at BIGINT NULL,
  updated_at BIGINT NULL,
  deleted_at BIGINT NULL,
  created_by VARCHAR(255) NULL,
  updated_by VARCHAR(255) NULL,
  deleted_by VARCHAR(255) NULL,
  is_deleted BIT NULL,
  driver_id BINARY(16) NOT NULL,
  tenant_id BINARY(16) NOT NULL,
  attendance_date DATE NOT NULL,
  attendance_status VARCHAR(16) NULL,
  clock_in_at BIGINT NULL,
  clock_out_at BIGINT NULL,
  worked_duration_minutes BIGINT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_driver_attendance_day (driver_id, attendance_date),
  KEY idx_driver_attendance_tenant_day (tenant_id, attendance_date),
  CONSTRAINT fk_driver_attendance_driver FOREIGN KEY (driver_id) REFERENCES drivers (id),
  CONSTRAINT fk_driver_attendance_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id)
);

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

CREATE TABLE IF NOT EXISTS vendor_employee_addresses (
  id BINARY(16) NOT NULL,
  created_at BIGINT NULL,
  updated_at BIGINT NULL,
  deleted_at BIGINT NULL,
  created_by VARCHAR(255) NULL,
  updated_by VARCHAR(255) NULL,
  deleted_by VARCHAR(255) NULL,
  is_deleted BIT NULL,
  vendor_employee_id BINARY(16) NOT NULL,
  category VARCHAR(20) NOT NULL,
  address_line_1 VARCHAR(255) NOT NULL,
  address_line_2 VARCHAR(255) NULL,
  landmark VARCHAR(255) NULL,
  city VARCHAR(255) NULL,
  district VARCHAR(255) NULL,
  state VARCHAR(255) NULL,
  postal_code VARCHAR(255) NULL,
  country VARCHAR(255) NULL,
  latitude DOUBLE NULL,
  longitude DOUBLE NULL,
  home_employee_slot BINARY(16) GENERATED ALWAYS AS (CASE WHEN category = 'HOME' THEN vendor_employee_id ELSE NULL END) STORED,
  office_employee_slot BINARY(16) GENERATED ALWAYS AS (CASE WHEN category = 'OFFICE' THEN vendor_employee_id ELSE NULL END) STORED,
  UNIQUE KEY uq_vendor_employee_home_address (home_employee_slot),
  UNIQUE KEY uq_vendor_employee_office_address (office_employee_slot),
  PRIMARY KEY (id),
  KEY idx_vendor_employee_address_employee (vendor_employee_id),
  CONSTRAINT fk_vendor_employee_address_employee FOREIGN KEY (vendor_employee_id) REFERENCES vendor_employees (id)
);

CREATE TABLE IF NOT EXISTS tenant_join_requests (
  id BINARY(16) NOT NULL,
  created_at BIGINT NULL,
  updated_at BIGINT NULL,
  deleted_at BIGINT NULL,
  created_by VARCHAR(255) NULL,
  updated_by VARCHAR(255) NULL,
  deleted_by VARCHAR(255) NULL,
  is_deleted BIT NULL,
  user_account_id BINARY(16) NOT NULL,
  tenant_id BINARY(16) NOT NULL,
  status VARCHAR(20) NOT NULL,
  approved_person_type VARCHAR(20) NULL,
  request_message VARCHAR(1000) NULL,
  decision_note VARCHAR(1000) NULL,
  decided_at BIGINT NULL,
  decided_by_user_id BINARY(16) NULL,
  approver_user_account_id BINARY(16) NULL,
  approver_name VARCHAR(255) NULL,
  approver_email VARCHAR(255) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_tenant_join_request_user_tenant (user_account_id, tenant_id),
  KEY idx_tenant_join_request_tenant_status (tenant_id, status),
  CONSTRAINT fk_tenant_join_request_user FOREIGN KEY (user_account_id) REFERENCES user_accounts (id),
  CONSTRAINT fk_tenant_join_request_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
  CONSTRAINT fk_tenant_join_request_decided_by FOREIGN KEY (decided_by_user_id) REFERENCES user_accounts (id),
  CONSTRAINT fk_tenant_join_request_approver FOREIGN KEY (approver_user_account_id) REFERENCES user_accounts (id)
);
CREATE TABLE IF NOT EXISTS shifts (
    id BINARY(16) NOT NULL,
    created_at BIGINT NULL,
    updated_at BIGINT NULL,
    deleted_at BIGINT NULL,
    created_by VARCHAR(255) NULL,
    updated_by VARCHAR(255) NULL,
    deleted_by VARCHAR(255) NULL,
    is_deleted BIT NULL,
    shift_name VARCHAR(255) NOT NULL,
    start_time VARCHAR(255) NOT NULL,
    end_time VARCHAR(255) NOT NULL,
    shift_type VARCHAR(255) NOT NULL,
    tenant_id BINARY(16) NOT NULL,
    organisation_id BINARY(16) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_shift_tenant_deleted (tenant_id, is_deleted),
    KEY idx_shift_organisation_deleted (organisation_id, is_deleted),
    CONSTRAINT fk_shift_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_shift_organisation FOREIGN KEY (organisation_id) REFERENCES tenants (id)
);

CREATE TABLE IF NOT EXISTS transport_routes (
    id BINARY(16) NOT NULL,
    created_at BIGINT NULL,
    updated_at BIGINT NULL,
    deleted_at BIGINT NULL,
    created_by VARCHAR(255) NULL,
    updated_by VARCHAR(255) NULL,
    deleted_by VARCHAR(255) NULL,
    is_deleted BIT NULL,
    organisation_id BINARY(16) NOT NULL,
    shift_id BINARY(16) NOT NULL,
    route_direction VARCHAR(255) NOT NULL,
    pickup_address VARCHAR(255) NOT NULL,
    pickup_latitude DECIMAL(10,7) NOT NULL,
    pickup_longitude DECIMAL(10,7) NOT NULL,
    dropoff_address VARCHAR(255) NOT NULL,
    dropoff_latitude DECIMAL(10,7) NOT NULL,
    dropoff_longitude DECIMAL(10,7) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_transport_route_org_shift (organisation_id, shift_id, is_deleted),
    CONSTRAINT fk_transport_route_organisation FOREIGN KEY (organisation_id) REFERENCES tenants (id),
    CONSTRAINT fk_transport_route_shift FOREIGN KEY (shift_id) REFERENCES shifts (id)
);

-- Feedback form fields are added conditionally because the feedback table is part of
-- the application's existing database baseline and may not exist in every deployment.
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

CREATE TABLE IF NOT EXISTS transport_requests (
    id BINARY(16) NOT NULL,
    created_at BIGINT NULL,
    updated_at BIGINT NULL,
    deleted_at BIGINT NULL,
    created_by VARCHAR(255) NULL,
    updated_by VARCHAR(255) NULL,
    deleted_by VARCHAR(255) NULL,
    is_deleted BIT NULL,
    tenant_id BINARY(16) NOT NULL,
    organisation_id BINARY(16) NULL,
    shift_id BINARY(16) NULL,
    route_id BINARY(16) NULL,
    requested_by_user_id BINARY(16) NULL,
    passenger_id BINARY(16) NULL,
    passenger_type VARCHAR(255) NULL,
    passenger_name VARCHAR(255) NULL,
    passenger_email VARCHAR(255) NULL,
    passenger_phone VARCHAR(255) NULL,
    trip_type VARCHAR(255) NOT NULL,
    start_date BIGINT NOT NULL,
    pickup_time BIGINT NULL,
    end_date BIGINT NULL,
    recurrence_frequency VARCHAR(255) NULL,
    recurrence_interval INT NULL,
    days_of_week VARCHAR(255) NULL,
    pickup_address VARCHAR(255) NOT NULL,
    pickup_latitude DECIMAL(10,7) NOT NULL,
    pickup_longitude DECIMAL(10,7) NOT NULL,
    dropoff_address VARCHAR(255) NOT NULL,
    dropoff_latitude DECIMAL(10,7) NOT NULL,
    dropoff_longitude DECIMAL(10,7) NOT NULL,
    request_status VARCHAR(255) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_transport_request_tenant_dates (tenant_id, start_date, end_date),
    KEY idx_transport_request_organisation_dates (organisation_id, start_date, end_date),
    KEY idx_transport_request_shift (shift_id),
    KEY idx_transport_request_route (route_id),
    KEY idx_transport_request_passenger (passenger_id),
    CONSTRAINT fk_transport_request_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_transport_request_organisation FOREIGN KEY (organisation_id) REFERENCES tenants (id),
    CONSTRAINT fk_transport_request_shift FOREIGN KEY (shift_id) REFERENCES shifts (id),
    CONSTRAINT fk_transport_request_route FOREIGN KEY (route_id) REFERENCES transport_routes (id),
    CONSTRAINT fk_transport_request_user FOREIGN KEY (requested_by_user_id) REFERENCES user_accounts (id),
    CONSTRAINT fk_transport_request_passenger FOREIGN KEY (passenger_id) REFERENCES people_tenant (id)
);
