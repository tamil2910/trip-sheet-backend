CREATE TABLE trip_delegation_financial_snapshots (
    id BINARY(16) NOT NULL,
    created_at BIGINT NULL,
    updated_at BIGINT NULL,
    deleted_at BIGINT NULL,
    created_by VARCHAR(255) NULL,
    updated_by VARCHAR(255) NULL,
    deleted_by VARCHAR(255) NULL,
    is_deleted BIT NULL,
    delegation_history_id BINARY(16) NOT NULL,
    reporting_vendor_id BINARY(16) NOT NULL,
    trip_start_date BIGINT NULL,
    currency_code VARCHAR(3) NOT NULL DEFAULT 'INR',
    receivable_rate_snapshot LONGTEXT NULL,
    payable_rate_snapshot LONGTEXT NULL,
    receivable_amount DECIMAL(19,2) NULL,
    payable_amount DECIMAL(19,2) NULL,
    retained_amount DECIMAL(19,2) NULL,
    calculation_status VARCHAR(32) NOT NULL,
    calculation_note VARCHAR(500) NULL,
    calculated_at BIGINT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_trip_delegation_financial_history UNIQUE (delegation_history_id),
    CONSTRAINT fk_delegation_financial_history
        FOREIGN KEY (delegation_history_id) REFERENCES trip_vendor_delegation_history (id),
    CONSTRAINT fk_delegation_financial_vendor
        FOREIGN KEY (reporting_vendor_id) REFERENCES tenants (id),
    INDEX idx_delegation_financial_vendor_date_status
        (reporting_vendor_id, trip_start_date, calculation_status, is_deleted)
);
