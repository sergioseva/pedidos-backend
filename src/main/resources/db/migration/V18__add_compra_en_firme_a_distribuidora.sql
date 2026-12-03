-- Marca una distribuidora de la que se compra en firme (queda en stock propio), para sacarla del
-- desplegable de distribuidora al crear una Cuenta de Proveedor (ver CuentaProveedorComponent):
-- esa cuenta es para la que vende primero y factura despues, con un margen que no aplica a una
-- compra en firme. No afecta a las demas pantallas, que siguen listando todas las distribuidoras.
--
-- Mismo motivo que V10/V14/V17 para el chequeo de information_schema: MySQL no tiene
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

CALL pedidos_add_column('ed_editorial', 'ed_compra_en_firme', 'TINYINT(1) NOT NULL DEFAULT 0');

DROP PROCEDURE pedidos_add_column;
