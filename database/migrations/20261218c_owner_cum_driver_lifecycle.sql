ALTER TABLE owner_cum_drivers
    ADD COLUMN active BIT NOT NULL DEFAULT b'1',
    ADD COLUMN converted_partner_id BINARY(16) NULL,
    ADD COLUMN supplier_linked_at BIGINT NULL,
    ADD CONSTRAINT fk_owner_converted_partner FOREIGN KEY (converted_partner_id) REFERENCES vendor_partners(id);
