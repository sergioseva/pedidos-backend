-- Solo tiene sentido en una nota de credito (fa_nota_credito): si ya se la uso para cubrir parte
-- de un pago real, o todavia esta pendiente de usar. Es una aclaracion manual que carga quien
-- paga (ver FacturaService.marcarAplicada), el sistema no la infiere de ningun pago en particular.
--
-- Mismo motivo que V17/V18/V19/V20 para el chequeo de information_schema: MySQL no tiene
-- ADD COLUMN IF NOT EXISTS, y ddl-auto=update puede haber creado la columna antes de que esta
-- migracion corra.

DROP PROCEDURE IF EXISTS pedidos_add_column;

CREATE PROCEDURE pedidos_add_column(IN tabla VARCHAR(64), IN columna VARCHAR(64), IN definicion VARCHAR(255))
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = tabla
                   AND COLUMN_NAME = columna) THEN
    SET @ddl = CONCAT('ALTER TABLE `', tabla, '` ADD COLUMN `', columna, '` ', definicion);
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END;

CALL pedidos_add_column('fa_factura', 'fa_aplicada', 'TINYINT(1) NOT NULL DEFAULT 0');

DROP PROCEDURE pedidos_add_column;
