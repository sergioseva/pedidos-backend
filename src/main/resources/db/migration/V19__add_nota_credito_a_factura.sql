-- Una nota de credito (de cualquiera de los dos tipos de factura) reduce la deuda en vez de
-- sumarla, y no se paga ni se le asignan libros: queda aplicada apenas se carga. Es ortogonal a
-- fa_tipo (V17), por eso es una columna propia y no un tercer valor de tipo.
--
-- Mismo motivo que V10/V14/V17/V18 para el chequeo de information_schema: MySQL no tiene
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

CALL pedidos_add_column('fa_factura', 'fa_nota_credito', 'TINYINT(1) NOT NULL DEFAULT 0');

DROP PROCEDURE pedidos_add_column;
