-- Apply once after 20261022_add_rate_card_packages.sql (MySQL 8).
ALTER TABLE driver_tenant_mappings
    ADD COLUMN is_owner_cum_driver BIT NOT NULL DEFAULT b'0';

CREATE TABLE owner_cum_drivers (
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

ALTER TABLE rate_card_packages
    DROP CHECK chk_rate_card_package_owner,
    ADD COLUMN owner_cum_driver_id BINARY(16),
    ADD FOREIGN KEY (owner_cum_driver_id) REFERENCES owner_cum_drivers(id),
    ADD CONSTRAINT chk_package_single_owner CHECK (
        (vendor_partner_id IS NOT NULL) + (vendor_organisation_id IS NOT NULL)
        + (owner_cum_driver_id IS NOT NULL) = 1
    );

ALTER TABLE rate_card_package_items
    DROP CHECK chk_rcpi_one_rate_card,
    ADD COLUMN owner_duty_type_id BINARY(16),
    ADD COLUMN base_fare DECIMAL(14,2),
    ADD COLUMN extra_km_charges DECIMAL(14,2),
    ADD COLUMN extra_hr_charges DECIMAL(14,2),
    ADD UNIQUE KEY uq_owner_package_duty (rate_card_package_id, owner_duty_type_id),
    ADD FOREIGN KEY (owner_duty_type_id) REFERENCES duty_types(id),
    ADD CONSTRAINT chk_package_single_rate CHECK (
        (vendor_partner_rate_card_id IS NOT NULL) + (vendor_organisation_rate_card_id IS NOT NULL)
        + (owner_duty_type_id IS NOT NULL) = 1
    ),
    ADD CONSTRAINT chk_owner_rate_values CHECK (
        (owner_duty_type_id IS NULL AND base_fare IS NULL AND extra_km_charges IS NULL AND extra_hr_charges IS NULL)
        OR (owner_duty_type_id IS NOT NULL AND base_fare IS NOT NULL AND extra_km_charges IS NOT NULL
            AND extra_hr_charges IS NOT NULL AND base_fare >= 0 AND extra_km_charges >= 0 AND extra_hr_charges >= 0)
    );
