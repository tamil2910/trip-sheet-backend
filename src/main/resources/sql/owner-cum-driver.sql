-- MySQL 8. Spring runs this after schema.sql and before Hibernate validation.
-- Each ALTER is atomic. Skip previously installed columns and constraints on restart.

SET @owner_changes = CONCAT_WS(', ',
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'driver_tenant_mappings'
          AND column_name = 'is_owner_cum_driver'),
        'ADD COLUMN is_owner_cum_driver BIT NOT NULL DEFAULT b''0''', NULL)
);
SET @owner_sql = IF(@owner_changes = '', 'SELECT 1', CONCAT('ALTER TABLE driver_tenant_mappings ', @owner_changes));
PREPARE owner_statement FROM @owner_sql;
EXECUTE owner_statement;
DEALLOCATE PREPARE owner_statement;

CREATE TABLE IF NOT EXISTS owner_cum_drivers (
    id BINARY(16) PRIMARY KEY,
    tenant_id BINARY(16) NOT NULL,
    driver_id BINARY(16) NOT NULL UNIQUE,
    vehicle_id BINARY(16) NOT NULL UNIQUE,
    licence_number VARCHAR(255) NOT NULL UNIQUE,
    registration_number VARCHAR(255) NOT NULL UNIQUE,
    created_at BIGINT, updated_at BIGINT, deleted_at BIGINT,
    created_by VARCHAR(255), updated_by VARCHAR(255), deleted_by VARCHAR(255),
    is_deleted BIT,
    FOREIGN KEY (tenant_id) REFERENCES tenants(id),
    FOREIGN KEY (driver_id) REFERENCES drivers(id),
    FOREIGN KEY (vehicle_id) REFERENCES vehicles(id)
);

SET @owner_changes = CONCAT_WS(', ',
    IF(EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_packages'
          AND constraint_name = 'chk_rate_card_package_owner'),
        'DROP CHECK chk_rate_card_package_owner', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_packages'
          AND column_name = 'owner_cum_driver_id'),
        'ADD COLUMN owner_cum_driver_id BINARY(16)', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.key_column_usage
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_packages'
          AND column_name = 'owner_cum_driver_id' AND referenced_table_name IS NOT NULL),
        'ADD FOREIGN KEY (owner_cum_driver_id) REFERENCES owner_cum_drivers(id)', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_packages'
          AND constraint_name = 'chk_package_single_owner'),
        'ADD CONSTRAINT chk_package_single_owner CHECK (
        (vendor_partner_id IS NOT NULL) + (vendor_organisation_id IS NOT NULL)
        + (owner_cum_driver_id IS NOT NULL) = 1
    )', NULL)
);
SET @owner_sql = IF(@owner_changes = '', 'SELECT 1', CONCAT('ALTER TABLE rate_card_packages ', @owner_changes));
PREPARE owner_statement FROM @owner_sql;
EXECUTE owner_statement;
DEALLOCATE PREPARE owner_statement;

SET @owner_changes = CONCAT_WS(', ',
    IF(EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_package_items'
          AND constraint_name = 'chk_rcpi_one_rate_card'),
        'DROP CHECK chk_rcpi_one_rate_card', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_package_items'
          AND column_name = 'owner_duty_type_id'),
        'ADD COLUMN owner_duty_type_id BINARY(16)', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_package_items'
          AND column_name = 'base_fare'),
        'ADD COLUMN base_fare DECIMAL(14,2)', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_package_items'
          AND column_name = 'extra_km_charges'),
        'ADD COLUMN extra_km_charges DECIMAL(14,2)', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_package_items'
          AND column_name = 'extra_hr_charges'),
        'ADD COLUMN extra_hr_charges DECIMAL(14,2)', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_package_items'
          AND constraint_name = 'uq_owner_package_duty'),
        'ADD UNIQUE KEY uq_owner_package_duty (rate_card_package_id, owner_duty_type_id)', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.key_column_usage
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_package_items'
          AND column_name = 'owner_duty_type_id' AND referenced_table_name IS NOT NULL),
        'ADD FOREIGN KEY (owner_duty_type_id) REFERENCES duty_types(id)', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_package_items'
          AND constraint_name = 'chk_package_single_rate'),
        'ADD CONSTRAINT chk_package_single_rate CHECK (
        (vendor_partner_rate_card_id IS NOT NULL) + (vendor_organisation_rate_card_id IS NOT NULL)
        + (owner_duty_type_id IS NOT NULL) = 1
    )', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'rate_card_package_items'
          AND constraint_name = 'chk_owner_rate_values'),
        'ADD CONSTRAINT chk_owner_rate_values CHECK (
        (owner_duty_type_id IS NULL AND base_fare IS NULL AND extra_km_charges IS NULL AND extra_hr_charges IS NULL)
        OR (owner_duty_type_id IS NOT NULL AND base_fare IS NOT NULL AND extra_km_charges IS NOT NULL
            AND extra_hr_charges IS NOT NULL AND base_fare >= 0 AND extra_km_charges >= 0 AND extra_hr_charges >= 0)
    )', NULL)
);
SET @owner_sql = IF(@owner_changes = '', 'SELECT 1', CONCAT('ALTER TABLE rate_card_package_items ', @owner_changes));
PREPARE owner_statement FROM @owner_sql;
EXECUTE owner_statement;
DEALLOCATE PREPARE owner_statement;

SET @owner_changes = CONCAT_WS(', ',
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'purchase_orders'
          AND column_name = 'owner_cum_driver_id'),
        'ADD COLUMN owner_cum_driver_id BINARY(16) NULL', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'purchase_orders'
          AND constraint_name = 'fk_po_owner_driver'),
        'ADD CONSTRAINT fk_po_owner_driver FOREIGN KEY (owner_cum_driver_id) REFERENCES owner_cum_drivers(id)', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'purchase_orders'
          AND constraint_name = 'chk_po_owner_supplier'),
        'ADD CONSTRAINT chk_po_owner_supplier CHECK (owner_cum_driver_id IS NULL OR supplier_vendor_id IS NULL)', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'purchase_orders'
          AND column_name = 'active_owner_summary_id'),
        'ADD COLUMN active_owner_summary_id BINARY(16) GENERATED ALWAYS AS
        (CASE WHEN owner_cum_driver_id IS NOT NULL AND is_deleted = b''0'' THEN trip_summary_id END) STORED', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'purchase_orders'
          AND constraint_name = 'uq_active_owner_po'),
        'ADD UNIQUE KEY uq_active_owner_po (active_owner_summary_id)', NULL)
);
SET @owner_sql = IF(@owner_changes = '', 'SELECT 1', CONCAT('ALTER TABLE purchase_orders ', @owner_changes));
PREPARE owner_statement FROM @owner_sql;
EXECUTE owner_statement;
DEALLOCATE PREPARE owner_statement;

SET @owner_changes = CONCAT_WS(', ',
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'owner_cum_drivers'
          AND column_name = 'active'),
        'ADD COLUMN active BIT NOT NULL DEFAULT b''1''', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'owner_cum_drivers'
          AND column_name = 'converted_partner_id'),
        'ADD COLUMN converted_partner_id BINARY(16) NULL', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'owner_cum_drivers'
          AND column_name = 'supplier_linked_at'),
        'ADD COLUMN supplier_linked_at BIGINT NULL', NULL),
    IF(NOT EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'owner_cum_drivers'
          AND constraint_name = 'fk_owner_converted_partner'),
        'ADD CONSTRAINT fk_owner_converted_partner FOREIGN KEY (converted_partner_id) REFERENCES vendor_partners(id)', NULL)
);
SET @owner_sql = IF(@owner_changes = '', 'SELECT 1', CONCAT('ALTER TABLE owner_cum_drivers ', @owner_changes));
PREPARE owner_statement FROM @owner_sql;
EXECUTE owner_statement;
DEALLOCATE PREPARE owner_statement;
