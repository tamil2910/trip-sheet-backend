SET @seal_signature_sql := IF(EXISTS (
  SELECT 1 FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'tenants' AND column_name = 'seal_url'
), 'SELECT 1', 'ALTER TABLE tenants ADD COLUMN seal_url VARCHAR(512) NULL');
PREPARE seal_signature_statement FROM @seal_signature_sql;
EXECUTE seal_signature_statement;
DEALLOCATE PREPARE seal_signature_statement;

SET @seal_signature_sql := IF(EXISTS (
  SELECT 1 FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'tenants' AND column_name = 'signature_url'
), 'SELECT 1', 'ALTER TABLE tenants ADD COLUMN signature_url VARCHAR(512) NULL');
PREPARE seal_signature_statement FROM @seal_signature_sql;
EXECUTE seal_signature_statement;
DEALLOCATE PREPARE seal_signature_statement;

SET @seal_signature_sql := IF(EXISTS (
  SELECT 1 FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'tenants' AND column_name = 'signatory_name'
), 'SELECT 1', 'ALTER TABLE tenants ADD COLUMN signatory_name VARCHAR(255) NULL');
PREPARE seal_signature_statement FROM @seal_signature_sql;
EXECUTE seal_signature_statement;
DEALLOCATE PREPARE seal_signature_statement;

SET @seal_signature_sql := IF(EXISTS (
  SELECT 1 FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'tenants' AND column_name = 'signatory_title'
), 'SELECT 1', 'ALTER TABLE tenants ADD COLUMN signatory_title VARCHAR(255) NULL');
PREPARE seal_signature_statement FROM @seal_signature_sql;
EXECUTE seal_signature_statement;
DEALLOCATE PREPARE seal_signature_statement;
