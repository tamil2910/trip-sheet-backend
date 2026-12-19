-- Assign this permission to the intended tenant's fleet manager group
-- when fleet managers are employees rather than FLEET_MANAGER accounts.
INSERT INTO permissions (id, name, description, module_name, created_at, updated_at, is_deleted)
SELECT UNHEX(REPLACE(UUID(), '-', '')), 'CAN_CREATE_DRIVER_ATTENDANCE',
       'Create manual driver attendance', 'ATTENDANCE',
       UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000, FALSE
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE name = 'CAN_CREATE_DRIVER_ATTENDANCE');
