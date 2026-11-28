ALTER TABLE trip_delegation_financial_snapshots
    ADD COLUMN receivable_purchase_order_id BINARY(16) NULL,
    ADD COLUMN payable_purchase_order_id BINARY(16) NULL,
    ADD CONSTRAINT fk_delegation_snapshot_receivable_po
        FOREIGN KEY (receivable_purchase_order_id) REFERENCES purchase_orders (id),
    ADD CONSTRAINT fk_delegation_snapshot_payable_po
        FOREIGN KEY (payable_purchase_order_id) REFERENCES purchase_orders (id);
